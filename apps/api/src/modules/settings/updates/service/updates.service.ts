import {
  BadRequestException,
  ConflictException,
  Injectable,
  InternalServerErrorException,
  Logger,
  OnModuleInit,
  ServiceUnavailableException,
} from '@nestjs/common';
import { spawn, execFile, execFileSync } from 'child_process';
import { randomUUID } from 'crypto';
import { appendFileSync, existsSync, openSync } from 'fs';
import { mkdir } from 'fs/promises';
import { dirname, join } from 'path';
import { promisify } from 'util';
import { AuditService } from '../../../audit/audit.service';
import {
  UPDATE_DONE_MESSAGE,
  type UpdateJobStatus,
} from '../types/update-job';
import { UpdateJobStore } from './update-job-store';

export type {
  UpdateJobPhase,
  UpdateJobStatus,
} from '../types/update-job';

const execFileAsync = promisify(execFile);

export type UpdateCommitInfo = {
  hash: string;
  shortHash: string;
  subject: string;
  author: string;
  date: string;
};

export type UpdateStatus = {
  repoRoot: string;
  remoteName: string;
  remoteUrl: string;
  branch: string;
  upstream: string | null;
  currentHash: string;
  currentShortHash: string;
  currentVersion: string;
  remoteHash: string | null;
  remoteShortHash: string | null;
  behindBy: number;
  aheadBy: number;
  updateAvailable: boolean;
  dirty: boolean;
  dirtySummary: string[];
  commits: UpdateCommitInfo[];
  checkedAt: string;
  lastFetchOk: boolean;
  message: string;
};

export type ApplyUpdateResult = {
  success: true;
  previousHash: string;
  currentHash: string;
  currentShortHash: string;
  currentVersion: string;
  pulledCommits: number;
  postUpdateScheduled: boolean;
  message: string;
};

const GIT_TIMEOUT_MS = 120_000;
/** إن اختفت عملية التحديث ولم تُحدَّث الحالة خلال هذه المدة → فشل */
const STALE_WITHOUT_PROCESS_MS = 90_000;
/** مهلة قصوى لأي مهمة تحديث نشطة */
const ABSOLUTE_JOB_TIMEOUT_MS = 90 * 60_000;
/** مهلة قصيرة لمرحلة pulling/queued داخل Nest فقط */
const PULLING_STALE_MS = 2 * 60_000;

@Injectable()
export class UpdatesService implements OnModuleInit {
  private readonly logger = new Logger(UpdatesService.name);
  private busy = false;

  constructor(
    private readonly audit: AuditService,
    private readonly jobs: UpdateJobStore,
  ) {}

  async onModuleInit() {
    try {
      const repoRoot = await this.resolveRepoRoot();
      const job = await this.readJobStatus(repoRoot, { reconcile: true });
      if (job.recovered) {
        this.logger.warn(
          `أُغلقت مهمة تحديث عالقة عند الإقلاع (phase كان نشطاً): ${job.message}`,
        );
      }
    } catch (err) {
      this.logger.warn(
        `تعذر فحص مهمة التحديث عند الإقلاع: ${err instanceof Error ? err.message : err}`,
      );
    }
  }

  async getStatus(options?: { fetch?: boolean }): Promise<UpdateStatus> {
    const repoRoot = await this.resolveRepoRoot();
    await this.assertGitRepo(repoRoot);

    let lastFetchOk = true;
    if (options?.fetch) {
      try {
        await this.git(repoRoot, ['fetch', '--prune', 'origin']);
      } catch (err) {
        lastFetchOk = false;
        this.logger.warn(
          `فشل git fetch: ${err instanceof Error ? err.message : err}`,
        );
      }
    }

    return this.buildStatus(repoRoot, lastFetchOk, Boolean(options?.fetch));
  }

  async check(actorId: string): Promise<UpdateStatus> {
    const status = await this.getStatus({ fetch: true });
    await this.audit.log({
      actorId,
      action: 'check',
      resource: 'settings.updates',
      resourceId: status.currentShortHash,
      metadata: {
        behindBy: status.behindBy,
        updateAvailable: status.updateAvailable,
        lastFetchOk: status.lastFetchOk,
      },
    });
    return status;
  }

  async getJob(): Promise<UpdateJobStatus> {
    const repoRoot = await this.resolveRepoRoot();
    return this.readJobStatus(repoRoot, { reconcile: true });
  }

  /** إلغاء مهمة عالقة أو إنهاء حالة فاشلة للسماح بتحديث جديد */
  async resetJob(actorId: string): Promise<UpdateJobStatus> {
    const repoRoot = await this.resolveRepoRoot();
    const current = await this.readJobStatus(repoRoot, { reconcile: true });

    if (current.pid && this.isPidAlive(current.pid)) {
      try {
        process.kill(current.pid, 'SIGTERM');
      } catch {
        /* قد تكون انتهت للتو */
      }
    }

    const now = new Date().toISOString();
    await this.jobs.write(
      repoRoot,
      {
        jobId: current.jobId,
        phase: 'failed',
        ok: false,
        message: 'أُلغي التحديث يدوياً وأُعيد ضبط الحالة',
        startedAt: current.startedAt,
        updatedAt: now,
        finishedAt: now,
        error: 'أُلغي التحديث يدوياً وأُعيد ضبط الحالة',
        pid: null,
      },
      { force: true },
    );

    await this.audit.log({
      actorId,
      action: 'reset',
      resource: 'settings.updates',
      resourceId: current.phase,
      metadata: {
        previousPhase: current.phase,
        previousPid: current.pid,
      },
    });

    return this.readJobStatus(repoRoot, { reconcile: false });
  }

  async apply(actorId: string): Promise<ApplyUpdateResult> {
    if (this.busy) {
      throw new ConflictException('عملية تحديث جارية بالفعل');
    }

    const repoRoot = await this.resolveRepoRoot();
    const existingJob = await this.readJobStatus(repoRoot, {
      reconcile: true,
    });
    if (existingJob.running) {
      throw new ConflictException(
        'عملية تحديث جارية بالفعل — إن كانت عالقة استخدم «إعادة ضبط الحالة»',
      );
    }

    this.busy = true;
    const startedAt = new Date().toISOString();
    const jobId = randomUUID();
    try {
      await this.jobs.write(repoRoot, {
        jobId,
        phase: 'pulling',
        ok: true,
        message: 'جارٍ تنزيل التحديث من المستودع…',
        startedAt,
        updatedAt: startedAt,
        finishedAt: null,
        error: null,
        pid: process.pid,
      });

      const before = await this.getStatus({ fetch: true });
      if (!before.lastFetchOk) {
        await this.clearJob(repoRoot);
        throw new ServiceUnavailableException(
          'تعذر الاتصال بالمستودع. تحقق من الشبكة أو صلاحية الوصول',
        );
      }
      if (!before.upstream) {
        await this.clearJob(repoRoot);
        throw new BadRequestException(
          'الفرع الحالي غير مرتبط بمستودع بعيد',
        );
      }
      if (before.dirty) {
        await this.clearJob(repoRoot);
        throw new BadRequestException(
          'توجد تعديلات محلية غير محفوظة. احفظها أو تراجع عنها قبل التحديث',
        );
      }
      if (!before.updateAvailable || before.behindBy <= 0) {
        await this.clearJob(repoRoot);
        throw new BadRequestException('لا توجد تحديثات جديدة للتنزيل');
      }
      if (before.aheadBy > 0) {
        await this.clearJob(repoRoot);
        throw new BadRequestException(
          'الفرع المحلي متقدّم على المستودع. التحديث التلقائي غير متاح',
        );
      }

      const previousHash = before.currentHash;
      await this.git(before.repoRoot, [
        'pull',
        '--ff-only',
        '--no-rebase',
        'origin',
        before.branch,
      ]);

      const after = await this.buildStatus(before.repoRoot, true, false);
      const queuedAt = new Date().toISOString();
      await this.jobs.write(before.repoRoot, {
        jobId,
        phase: 'queued',
        ok: true,
        message:
          'تم التنزيل. جارٍ إطلاق تثبيت الاعتماديات وترحيل القواعد وإعادة التشغيل…',
        startedAt,
        updatedAt: queuedAt,
        finishedAt: null,
        error: null,
        pid: process.pid,
      });
      // فوراً — لا setTimeout: nest --watch يُعاد بعد git pull ويلغي المؤقتات
      await this.launchPostUpdate(before.repoRoot, jobId, startedAt);

      await this.audit.log({
        actorId,
        action: 'apply',
        resource: 'settings.updates',
        resourceId: after.currentShortHash,
        metadata: {
          previousHash,
          currentHash: after.currentHash,
          pulledCommits: before.behindBy,
        },
      });

      return {
        success: true,
        previousHash,
        currentHash: after.currentHash,
        currentShortHash: after.currentShortHash,
        currentVersion: after.currentVersion,
        pulledCommits: before.behindBy,
        postUpdateScheduled: true,
        message:
          'تم تنزيل التحديث. جارٍ تثبيت الاعتماديات وإنشاء القواعد وترحيلها وإعادة تشغيل الخدمات',
      };
    } catch (err) {
      if (
        err instanceof BadRequestException ||
        err instanceof ServiceUnavailableException ||
        err instanceof ConflictException
      ) {
        throw err;
      }
      const msg =
        err instanceof Error ? err.message : 'فشل غير متوقع أثناء التحديث';
      await this.failJob(repoRoot, jobId, startedAt, msg);
      throw err;
    } finally {
      this.busy = false;
    }
  }

  /**
   * يطلق سكربت ما بعد التحديث كعملية منفصلة فوراً.
   * مهم: لا تؤجّل بـ setTimeout — بعد git pull يعيد nest --watch تشغيل
   * العملية ويلغي أي مؤقت معلّق فيتنهي التحديث عند «queued».
   */
  private async launchPostUpdate(
    repoRoot: string,
    jobId: string,
    startedAt: string,
  ) {
    const script = join(repoRoot, 'scripts', 'apply-system-update.sh');
    if (!existsSync(script)) {
      this.logger.warn(`سكربت ما بعد التحديث غير موجود: ${script}`);
      await this.failJob(
        repoRoot,
        jobId,
        startedAt,
        `سكربت ما بعد التحديث غير موجود: ${script}`,
      );
      return;
    }

    const logPath = this.jobs.logFilePath(repoRoot);
    await mkdir(dirname(logPath), { recursive: true });
    const stamp = new Date().toISOString();
    try {
      appendFileSync(
        logPath,
        `\n==== ${stamp} إطلاق apply-system-update.sh من Nest ====\n`,
        'utf8',
      );
    } catch {
      /* غير حرج */
    }

    this.logger.warn(`إطلاق ما بعد التحديث فوراً: ${script}`);
    try {
      const logFd = openSync(logPath, 'a');
      const child = this.spawnUpdateScript(
        repoRoot,
        script,
        jobId,
        startedAt,
        logFd,
      );
      child.on('error', (err) => {
        this.logger.error(`فشل تشغيل سكربت التحديث: ${err.message}`);
        void this.failJob(
          repoRoot,
          jobId,
          startedAt,
          `فشل تشغيل سكربت التحديث: ${err.message}`,
        );
      });
      child.unref();
      // السكربت يملك المراحل اللاحقة — لا نكتب install هنا حتى لا نرجع المرحلة للخلف
    } catch (err) {
      const msg = err instanceof Error ? err.message : String(err);
      this.logger.error(`فشل إطلاق سكربت التحديث: ${msg}`);
      await this.failJob(repoRoot, jobId, startedAt, `فشل إطلاق سكربت التحديث: ${msg}`);
    }
  }

  /** وحدة systemd مستقلة حتى لا يقتل restart tsetisp سكربت التحديث */
  private spawnUpdateScript(
    repoRoot: string,
    script: string,
    jobId: string,
    startedAt: string,
    logFd: number,
  ) {
    const unit = `match-update-${jobId.replace(/[^a-zA-Z0-9]/g, '').slice(0, 24)}`;
    if (existsSync('/run/systemd/system')) {
      return spawn(
        'systemd-run',
        [
          '--collect',
          '--no-block',
          `--unit=${unit}`,
          `--working-directory=${repoRoot}`,
          '--setenv=UPDATE_OUTSIDE_CAGE=1',
          `--setenv=UPDATE_JOB_ID=${jobId}`,
          `--setenv=UPDATE_STARTED_AT=${startedAt}`,
          `--setenv=PATH=${process.env.PATH ?? '/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin'}`,
          `--setenv=HOME=${process.env.HOME ?? '/root'}`,
          'bash',
          script,
        ],
        { cwd: repoRoot, detached: true, stdio: 'ignore' },
      );
    }

    return spawn('bash', [script], {
      cwd: repoRoot,
      detached: true,
      stdio: ['ignore', logFd, logFd],
      env: {
        ...process.env,
        UPDATE_JOB_ID: jobId,
        UPDATE_STARTED_AT: startedAt,
      },
    });
  }

  private async clearJob(repoRoot: string) {
    const now = new Date().toISOString();
    await this.jobs.write(
      repoRoot,
      {
        jobId: null,
        phase: 'idle',
        ok: true,
        message: 'لا توجد مهمة تحديث جارية',
        startedAt: null,
        updatedAt: now,
        finishedAt: null,
        error: null,
        pid: null,
      },
      { force: true },
    );
  }

  private async failJob(
    repoRoot: string,
    jobId: string | null,
    startedAt: string | null,
    error: string,
  ) {
    const now = new Date().toISOString();
    await this.jobs.write(
      repoRoot,
      {
        jobId,
        phase: 'failed',
        ok: false,
        message: error,
        startedAt,
        updatedAt: now,
        finishedAt: now,
        error,
        pid: null,
      },
      { force: true },
    );
  }

  private async readJobStatus(
    repoRoot: string,
    options?: { reconcile?: boolean },
  ): Promise<UpdateJobStatus> {
    const job = await this.normalizeCompletedJob(
      repoRoot,
      await this.jobs.read(repoRoot),
    );
    if (options?.reconcile !== false && job.running) {
      return this.reconcileActiveJob(repoRoot, job);
    }
    return job;
  }

  /** يزيل رسالة «جارٍ إعادة التشغيل» إن بقيت بعد اكتمال المهمة */
  private async normalizeCompletedJob(
    repoRoot: string,
    job: UpdateJobStatus,
  ): Promise<UpdateJobStatus> {
    if (job.phase !== 'done' || job.message === UPDATE_DONE_MESSAGE) {
      return job;
    }
    return this.jobs.write(repoRoot, {
      jobId: job.jobId,
      phase: 'done',
      ok: true,
      message: UPDATE_DONE_MESSAGE,
      startedAt: job.startedAt,
      updatedAt: job.updatedAt,
      finishedAt: job.finishedAt,
      error: null,
      pid: null,
    });
  }

  private async reconcileActiveJob(
    repoRoot: string,
    job: UpdateJobStatus,
  ): Promise<UpdateJobStatus> {
    const now = Date.now();
    const updatedMs = job.updatedAt ? Date.parse(job.updatedAt) : NaN;
    const startedMs = job.startedAt ? Date.parse(job.startedAt) : NaN;
    const ageFromUpdate = Number.isFinite(updatedMs) ? now - updatedMs : now;
    const ageFromStart = Number.isFinite(startedMs) ? now - startedMs : now;

    const pidAlive = job.pid != null ? this.isPidAlive(job.pid) : false;
    const scriptAlive = this.isUpdateScriptRunning();
    const processAlive = pidAlive || scriptAlive;

    if (job.phase === 'pulling' || job.phase === 'queued') {
      const nestStillBusy = this.busy && job.phase === 'pulling';
      if (!nestStillBusy && !scriptAlive && ageFromUpdate > PULLING_STALE_MS) {
        const msg =
          'توقّف التحديث أثناء التنزيل/الإطلاق — أُعيد ضبط الحالة تلقائياً';
        await this.failJob(repoRoot, job.jobId, job.startedAt, msg);
        return {
          ...(await this.readJobStatus(repoRoot, { reconcile: false })),
          recovered: true,
        };
      }
      return job;
    }

    // عودة الـ API بعد إعادة التشغيل = نجاح، وليست مهمة ميتة
    if (job.phase === 'restart' && !scriptAlive) {
      const nowIso = new Date().toISOString();
      const promoted = await this.jobs.write(repoRoot, {
        jobId: job.jobId,
        phase: 'done',
        ok: true,
        message: UPDATE_DONE_MESSAGE,
        startedAt: job.startedAt,
        updatedAt: nowIso,
        finishedAt: nowIso,
        error: null,
        pid: null,
      });
      this.logger.log(
        `رُقّيت مهمة ${job.jobId ?? '—'} من restart إلى done بعد الإقلاع`,
      );
      return promoted;
    }

    if (!processAlive && ageFromUpdate > STALE_WITHOUT_PROCESS_MS) {
      const msg =
        'توقّفت عملية التحديث بشكل غير متوقع (لا توجد عملية نشطة بعد إعادة التشغيل أو الانهيار). أُغلقت المهمة تلقائياً.';
      this.logger.warn(msg);
      await this.failJob(repoRoot, job.jobId, job.startedAt, msg);
      return {
        ...(await this.readJobStatus(repoRoot, { reconcile: false })),
        recovered: true,
      };
    }

    if (ageFromStart > ABSOLUTE_JOB_TIMEOUT_MS) {
      const msg =
        'انتهت مهلة التحديث (تجاوزت 90 دقيقة) — أُغلقت المهمة تلقائياً';
      this.logger.warn(msg);
      if (job.pid && this.isPidAlive(job.pid)) {
        try {
          process.kill(job.pid, 'SIGTERM');
        } catch {
          /* ignore */
        }
      }
      await this.failJob(repoRoot, job.jobId, job.startedAt, msg);
      return {
        ...(await this.readJobStatus(repoRoot, { reconcile: false })),
        recovered: true,
      };
    }

    return job;
  }

  private isPidAlive(pid: number): boolean {
    if (!pid || pid <= 0) return false;
    try {
      process.kill(pid, 0);
      return true;
    } catch {
      return false;
    }
  }

  private isUpdateScriptRunning(): boolean {
    try {
      const out = execFileSync(
        'pgrep',
        ['-f', 'scripts/apply-system-update\\.sh'],
        { encoding: 'utf8' },
      );
      return out.trim().length > 0;
    } catch {
      return false;
    }
  }

  private async buildStatus(
    repoRoot: string,
    lastFetchOk: boolean,
    didFetch: boolean,
  ): Promise<UpdateStatus> {
    const branch = (await this.git(repoRoot, ['rev-parse', '--abbrev-ref', 'HEAD'])).trim();
    const currentHash = (await this.git(repoRoot, ['rev-parse', 'HEAD'])).trim();
    const currentShortHash = currentHash.slice(0, 7);
    const currentVersion = await this.describeVersion(repoRoot);

    let remoteName = 'origin';
    let remoteUrl = '';
    try {
      remoteUrl = this.sanitizeRemoteUrl(
        (await this.git(repoRoot, ['remote', 'get-url', 'origin'])).trim(),
      );
    } catch {
      remoteUrl = '';
      remoteName = '';
    }

    let upstream: string | null = null;
    try {
      upstream = (
        await this.git(repoRoot, [
          'rev-parse',
          '--abbrev-ref',
          '--symbolic-full-name',
          '@{u}',
        ])
      ).trim();
    } catch {
      upstream = remoteName && branch ? `${remoteName}/${branch}` : null;
    }

    let remoteHash: string | null = null;
    let behindBy = 0;
    let aheadBy = 0;
    let commits: UpdateCommitInfo[] = [];

    if (upstream) {
      try {
        remoteHash = (await this.git(repoRoot, ['rev-parse', upstream])).trim();
        const counts = (
          await this.git(repoRoot, [
            'rev-list',
            '--left-right',
            '--count',
            `HEAD...${upstream}`,
          ])
        )
          .trim()
          .split(/\s+/);
        aheadBy = Number(counts[0] || 0);
        behindBy = Number(counts[1] || 0);
        if (behindBy > 0) {
          commits = await this.listCommits(repoRoot, `HEAD..${upstream}`, 30);
        }
      } catch (err) {
        this.logger.warn(
          `تعذر مقارنة الفرع البعيد: ${err instanceof Error ? err.message : err}`,
        );
      }
    }

    const dirtySummary = await this.listDirty(repoRoot);
    const updateAvailable = behindBy > 0 && aheadBy === 0;

    let message = 'النظام محدّث لآخر نسخة في المستودع';
    if (!lastFetchOk && didFetch) {
      message = 'تعذر جلب آخر حالة من المستودع — تُعرض الحالة المحلية';
    } else if (dirtySummary.length) {
      message = 'توجد تعديلات محلية — أصلحها قبل تنزيل التحديثات';
    } else if (aheadBy > 0 && behindBy > 0) {
      message = 'الفرع متباعد عن المستودع (محلي متقدّم ومتأخّر معاً)';
    } else if (aheadBy > 0) {
      message = 'الفرع المحلي متقدّم على المستودع';
    } else if (behindBy > 0) {
      message = `يتوفر ${behindBy} تحديث${behindBy === 1 ? '' : 'ات'} جديدة`;
    } else if (!upstream) {
      message = 'لا يوجد فرع بعيد مرتبط';
    }

    return {
      repoRoot,
      remoteName: remoteName || '—',
      remoteUrl: remoteUrl || '—',
      branch,
      upstream,
      currentHash,
      currentShortHash,
      currentVersion,
      remoteHash,
      remoteShortHash: remoteHash ? remoteHash.slice(0, 7) : null,
      behindBy,
      aheadBy,
      updateAvailable,
      dirty: dirtySummary.length > 0,
      dirtySummary,
      commits,
      checkedAt: new Date().toISOString(),
      lastFetchOk,
      message,
    };
  }

  private async listCommits(
    repoRoot: string,
    range: string,
    limit: number,
  ): Promise<UpdateCommitInfo[]> {
    const format = ['%H', '%h', '%s', '%an', '%cI'].join('%x1f');
    const stdout = await this.git(repoRoot, [
      'log',
      `--max-count=${limit}`,
      `--pretty=format:${format}`,
      range,
    ]);
    if (!stdout.trim()) return [];
    return stdout
      .trim()
      .split('\n')
      .map((line) => {
        const [hash, shortHash, subject, author, date] = line.split('\x1f');
        return {
          hash: hash || '',
          shortHash: shortHash || '',
          subject: subject || '',
          author: author || '',
          date: date || '',
        };
      })
      .filter((item) => item.hash);
  }

  private async listDirty(repoRoot: string): Promise<string[]> {
    const stdout = await this.git(repoRoot, [
      'status',
      '--porcelain=v1',
      '-uall',
    ]);
    return stdout
      .split('\n')
      .map((line) => line.trimEnd())
      .filter(Boolean)
      .slice(0, 40);
  }

  private async describeVersion(repoRoot: string): Promise<string> {
    try {
      return (
        await this.git(repoRoot, [
          'describe',
          '--tags',
          '--always',
          '--dirty',
        ])
      ).trim();
    } catch {
      return (
        await this.git(repoRoot, ['rev-parse', '--short', 'HEAD'])
      ).trim();
    }
  }

  private sanitizeRemoteUrl(url: string): string {
    return url.replace(/\/\/([^/@]+)@/, '//***@');
  }

  private async resolveRepoRoot(): Promise<string> {
    const fromEnv =
      process.env.UPDATE_REPO_ROOT?.trim() ||
      process.env.PROJECT_ROOT?.trim();
    if (fromEnv && existsSync(join(fromEnv, '.git'))) {
      return fromEnv;
    }

    const candidates = [
      process.cwd(),
      join(process.cwd(), '..'),
      join(process.cwd(), '../..'),
      '/opt/match',
    ];
    for (const candidate of candidates) {
      try {
        const root = (
          await this.git(candidate, ['rev-parse', '--show-toplevel'])
        ).trim();
        if (root && existsSync(join(root, '.git'))) return root;
      } catch {
        /* try next */
      }
    }
    throw new InternalServerErrorException(
      'تعذر تحديد مجلد المستودع. اضبط UPDATE_REPO_ROOT',
    );
  }

  private async assertGitRepo(repoRoot: string) {
    if (!existsSync(join(repoRoot, '.git'))) {
      throw new InternalServerErrorException(
        `المجلد ليس مستودع Git: ${repoRoot}`,
      );
    }
  }

  private async git(cwd: string, args: string[]): Promise<string> {
    try {
      const { stdout } = await execFileAsync('git', args, {
        cwd,
        timeout: GIT_TIMEOUT_MS,
        maxBuffer: 4 * 1024 * 1024,
        env: {
          ...process.env,
          GIT_TERMINAL_PROMPT: '0',
          LANG: 'C.UTF-8',
        },
      });
      return stdout;
    } catch (err) {
      const detail =
        err instanceof Error
          ? (
              err as Error & {
                stderr?: string;
              }
            ).stderr || err.message
          : String(err);
      throw new InternalServerErrorException(
        `فشل أمر git ${args[0] ?? ''}: ${String(detail).trim().slice(0, 400)}`,
      );
    }
  }
}
