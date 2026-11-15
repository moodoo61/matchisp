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
import { appendFileSync, existsSync, openSync } from 'fs';
import { readFile, writeFile, mkdir } from 'fs/promises';
import { dirname, join } from 'path';
import { promisify } from 'util';
import { AuditService } from '../../../audit/audit.service';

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

export type UpdateJobPhase =
  | 'idle'
  | 'pulling'
  | 'queued'
  | 'install'
  | 'build'
  | 'env'
  | 'databases'
  | 'generate'
  | 'migrate'
  | 'restart'
  | 'done'
  | 'failed';

export type UpdateJobStatus = {
  phase: UpdateJobPhase;
  ok: boolean;
  message: string;
  startedAt: string | null;
  updatedAt: string | null;
  finishedAt: string | null;
  error: string | null;
  pid: number | null;
  logPath: string;
  logTail: string;
  running: boolean;
  /** true إذا أُغلقت مهمة عالقة تلقائياً */
  recovered?: boolean;
};

const ACTIVE_JOB_PHASES = new Set<UpdateJobPhase>([
  'pulling',
  'queued',
  'install',
  'build',
  'env',
  'databases',
  'generate',
  'migrate',
  'restart',
]);

const GIT_TIMEOUT_MS = 120_000;
const LOG_TAIL_BYTES = 8_000;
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

  constructor(private readonly audit: AuditService) {}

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
    await this.writeJobStatus(repoRoot, {
      phase: 'failed',
      ok: false,
      message: 'أُلغي التحديث يدوياً وأُعيد ضبط الحالة',
      startedAt: current.startedAt,
      updatedAt: now,
      finishedAt: now,
      error: 'أُلغي التحديث يدوياً وأُعيد ضبط الحالة',
      pid: null,
    });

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
    try {
      await this.writeJobStatus(repoRoot, {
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
      await this.writeJobStatus(before.repoRoot, {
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
      await this.launchPostUpdate(before.repoRoot, startedAt);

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
      await this.failJob(repoRoot, startedAt, msg);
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
  private async launchPostUpdate(repoRoot: string, startedAt: string) {
    const script = join(repoRoot, 'scripts', 'apply-system-update.sh');
    if (!existsSync(script)) {
      this.logger.warn(`سكربت ما بعد التحديث غير موجود: ${script}`);
      await this.failJob(
        repoRoot,
        startedAt,
        `سكربت ما بعد التحديث غير موجود: ${script}`,
      );
      return;
    }

    const logPath = this.logFilePath(repoRoot);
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
      // detached + stdio على ملف السجل مباشرة مع PID حقيقي يمكن تتبعه
      const logFd = openSync(logPath, 'a');
      const child = spawn('bash', [script], {
        cwd: repoRoot,
        detached: true,
        stdio: ['ignore', logFd, logFd],
        env: process.env,
      });
      child.on('error', (err) => {
        this.logger.error(`فشل تشغيل سكربت التحديث: ${err.message}`);
        void this.failJob(
          repoRoot,
          startedAt,
          `فشل تشغيل سكربت التحديث: ${err.message}`,
        );
      });
      child.unref();

      await this.writeJobStatus(repoRoot, {
        phase: 'install',
        ok: true,
        message: 'تم إطلاق سكربت التحديث — جارٍ تثبيت الاعتماديات…',
        startedAt,
        updatedAt: new Date().toISOString(),
        finishedAt: null,
        error: null,
        pid: child.pid ?? null,
      });
    } catch (err) {
      const msg = err instanceof Error ? err.message : String(err);
      this.logger.error(`فشل إطلاق سكربت التحديث: ${msg}`);
      await this.failJob(repoRoot, startedAt, `فشل إطلاق سكربت التحديث: ${msg}`);
    }
  }

  private statusFilePath(repoRoot: string) {
    return join(repoRoot, 'var', 'logs', 'system-update-status.json');
  }

  private logFilePath(repoRoot: string) {
    return join(repoRoot, 'var', 'logs', 'system-update.log');
  }

  private async clearJob(repoRoot: string) {
    const now = new Date().toISOString();
    await this.writeJobStatus(repoRoot, {
      phase: 'idle',
      ok: true,
      message: 'لا توجد مهمة تحديث جارية',
      startedAt: null,
      updatedAt: now,
      finishedAt: null,
      error: null,
      pid: null,
    });
  }

  private async failJob(
    repoRoot: string,
    startedAt: string | null,
    error: string,
  ) {
    const now = new Date().toISOString();
    await this.writeJobStatus(repoRoot, {
      phase: 'failed',
      ok: false,
      message: error,
      startedAt,
      updatedAt: now,
      finishedAt: now,
      error,
      pid: null,
    });
  }

  private async writeJobStatus(
    repoRoot: string,
    data: {
      phase: UpdateJobPhase;
      ok: boolean;
      message: string;
      startedAt: string | null;
      updatedAt: string | null;
      finishedAt: string | null;
      error: string | null;
      pid?: number | null;
    },
  ) {
    const path = this.statusFilePath(repoRoot);
    await mkdir(dirname(path), { recursive: true });
    const payload = {
      ...data,
      pid: data.pid ?? null,
      logPath: 'var/logs/system-update.log',
    };
    await writeFile(path, `${JSON.stringify(payload, null, 2)}\n`, 'utf8');
  }

  private async readJobStatus(
    repoRoot: string,
    options?: { reconcile?: boolean },
  ): Promise<UpdateJobStatus> {
    const statusPath = this.statusFilePath(repoRoot);
    const logPath = this.logFilePath(repoRoot);
    let logTail = '';
    if (existsSync(logPath)) {
      try {
        const raw = await readFile(logPath, 'utf8');
        logTail = raw.length > LOG_TAIL_BYTES ? raw.slice(-LOG_TAIL_BYTES) : raw;
      } catch {
        logTail = '';
      }
    }

    const idle = (): UpdateJobStatus => ({
      phase: 'idle',
      ok: true,
      message: 'لا توجد مهمة تحديث جارية',
      startedAt: null,
      updatedAt: null,
      finishedAt: null,
      error: null,
      pid: null,
      logPath: 'var/logs/system-update.log',
      logTail,
      running: false,
    });

    if (!existsSync(statusPath)) {
      return idle();
    }

    try {
      const raw = await readFile(statusPath, 'utf8');
      const parsed = JSON.parse(raw) as Partial<UpdateJobStatus> & {
        pid?: number | null;
      };
      const phase = (parsed.phase ?? 'idle') as UpdateJobPhase;
      const pid =
        typeof parsed.pid === 'number' && Number.isFinite(parsed.pid)
          ? parsed.pid
          : null;
      const job: UpdateJobStatus = {
        phase,
        ok: parsed.ok !== false,
        message: parsed.message ?? '',
        startedAt: parsed.startedAt ?? null,
        updatedAt: parsed.updatedAt ?? null,
        finishedAt: parsed.finishedAt ?? null,
        error: parsed.error ?? null,
        pid,
        logPath: parsed.logPath ?? 'var/logs/system-update.log',
        logTail,
        running: ACTIVE_JOB_PHASES.has(phase),
      };

      if (options?.reconcile !== false && job.running) {
        return this.reconcileActiveJob(repoRoot, job);
      }
      return job;
    } catch (err) {
      this.logger.warn(
        `تعذر قراءة حالة مهمة التحديث: ${err instanceof Error ? err.message : err}`,
      );
      return idle();
    }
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

    // مرحلة pulling/queued داخل Nest — إن لم تعد العملية مشغولة وطال الوقت
    if (job.phase === 'pulling' || job.phase === 'queued') {
      const nestStillBusy = this.busy && job.phase === 'pulling';
      if (!nestStillBusy && !scriptAlive && ageFromUpdate > PULLING_STALE_MS) {
        const msg =
          'توقّف التحديث أثناء التنزيل/الإطلاق — أُعيد ضبط الحالة تلقائياً';
        await this.failJob(repoRoot, job.startedAt, msg);
        return {
          ...(await this.readJobStatus(repoRoot, { reconcile: false })),
          recovered: true,
        };
      }
      return job;
    }

    if (!processAlive && ageFromUpdate > STALE_WITHOUT_PROCESS_MS) {
      const msg =
        'توقّفت عملية التحديث بشكل غير متوقع (لا توجد عملية نشطة بعد إعادة التشغيل أو الانهيار). أُغلقت المهمة تلقائياً.';
      this.logger.warn(msg);
      await this.failJob(repoRoot, job.startedAt, msg);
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
      await this.failJob(repoRoot, job.startedAt, msg);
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
