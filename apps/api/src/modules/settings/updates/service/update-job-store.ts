import { Injectable, Logger } from '@nestjs/common';
import { existsSync } from 'fs';
import { mkdir, readFile, rename, writeFile } from 'fs/promises';
import { dirname, join } from 'path';
import {
  PHASE_RANK,
  UPDATE_JOB_LOG_REL,
  isActiveJobPhase,
  type UpdateJobPhase,
  type UpdateJobStatus,
} from '../types/update-job';

const LOG_TAIL_BYTES = 8_000;

export type UpdateJobWriteInput = {
  jobId?: string | null;
  phase: UpdateJobPhase;
  ok: boolean;
  message: string;
  startedAt: string | null;
  updatedAt?: string | null;
  finishedAt?: string | null;
  error?: string | null;
  pid?: number | null;
};

type WriteOptions = {
  /** تجاوز الرتبة الأحادية (reset / idle / فشل يدوي) */
  force?: boolean;
};

@Injectable()
export class UpdateJobStore {
  private readonly logger = new Logger(UpdateJobStore.name);
  private chain: Promise<unknown> = Promise.resolve();

  statusFilePath(repoRoot: string) {
    return join(repoRoot, 'var', 'logs', 'system-update-status.json');
  }

  logFilePath(repoRoot: string) {
    return join(repoRoot, 'var', 'logs', 'system-update.log');
  }

  idle(logTail = ''): UpdateJobStatus {
    return {
      jobId: null,
      seq: 0,
      phase: 'idle',
      ok: true,
      message: 'لا توجد مهمة تحديث جارية',
      startedAt: null,
      updatedAt: null,
      finishedAt: null,
      error: null,
      pid: null,
      logPath: UPDATE_JOB_LOG_REL,
      logTail,
      running: false,
    };
  }

  async read(repoRoot: string): Promise<UpdateJobStatus> {
    const logTail = await this.readLogTail(repoRoot);
    const statusPath = this.statusFilePath(repoRoot);
    if (!existsSync(statusPath)) {
      return this.idle(logTail);
    }

    try {
      const raw = await readFile(statusPath, 'utf8');
      const parsed = JSON.parse(raw) as Partial<UpdateJobStatus> & {
        pid?: number | null;
      };
      const phase = this.normalizePhase(parsed.phase);
      const pid =
        typeof parsed.pid === 'number' && Number.isFinite(parsed.pid)
          ? parsed.pid
          : null;
      const seq =
        typeof parsed.seq === 'number' && Number.isFinite(parsed.seq)
          ? parsed.seq
          : 0;

      return {
        jobId: parsed.jobId?.trim() || null,
        seq,
        phase,
        ok: parsed.ok !== false,
        message: parsed.message ?? '',
        startedAt: parsed.startedAt ?? null,
        updatedAt: parsed.updatedAt ?? null,
        finishedAt: parsed.finishedAt ?? null,
        error: parsed.error ?? null,
        pid,
        logPath: parsed.logPath ?? UPDATE_JOB_LOG_REL,
        logTail,
        running: isActiveJobPhase(phase),
      };
    } catch (err) {
      this.logger.warn(
        `تعذر قراءة حالة مهمة التحديث: ${err instanceof Error ? err.message : err}`,
      );
      return this.idle(logTail);
    }
  }

  async write(
    repoRoot: string,
    data: UpdateJobWriteInput,
    options?: WriteOptions,
  ): Promise<UpdateJobStatus> {
    return this.enqueue(async () => {
      const current = await this.read(repoRoot);
      const now = new Date().toISOString();
      const nextJobId = data.jobId !== undefined ? data.jobId : current.jobId;
      const sameJob =
        Boolean(nextJobId) &&
        Boolean(current.jobId) &&
        nextJobId === current.jobId;
      const force = Boolean(options?.force);
      const newJob = !sameJob && Boolean(nextJobId);

      if (!force && !newJob && sameJob) {
        if (current.phase === 'done' && data.phase !== 'done') {
          this.logger.warn(
            `تجاهل كتابة ${data.phase} فوق done (jobId=${current.jobId})`,
          );
          return current;
        }
        if (
          PHASE_RANK[data.phase] < PHASE_RANK[current.phase] &&
          data.phase !== 'failed'
        ) {
          this.logger.warn(
            `تجاهل تراجع المرحلة ${current.phase} ← ${data.phase} (jobId=${current.jobId})`,
          );
          return current;
        }
      }

      const seq = newJob ? 1 : current.seq + 1;
      const payload: Omit<UpdateJobStatus, 'logTail' | 'running' | 'recovered'> =
        {
          jobId: nextJobId,
          seq,
          phase: data.phase,
          ok: data.ok,
          message: data.message,
          startedAt: data.startedAt,
          updatedAt: data.updatedAt ?? now,
          finishedAt: data.finishedAt ?? null,
          error: data.error ?? null,
          pid: data.pid ?? null,
          logPath: UPDATE_JOB_LOG_REL,
        };

      await this.writeAtomic(repoRoot, payload);
      const logTail = await this.readLogTail(repoRoot);
      return {
        ...payload,
        logTail,
        running: isActiveJobPhase(payload.phase),
      };
    });
  }

  private enqueue<T>(fn: () => Promise<T>): Promise<T> {
    const next = this.chain.then(fn, fn);
    this.chain = next.then(
      () => undefined,
      () => undefined,
    );
    return next;
  }

  private async writeAtomic(
    repoRoot: string,
    payload: Omit<UpdateJobStatus, 'logTail' | 'running' | 'recovered'>,
  ) {
    const path = this.statusFilePath(repoRoot);
    await mkdir(dirname(path), { recursive: true });
    const tmp = `${path}.${process.pid}.${Date.now()}.tmp`;
    await writeFile(tmp, `${JSON.stringify(payload, null, 2)}\n`, 'utf8');
    await rename(tmp, path);
  }

  private async readLogTail(repoRoot: string): Promise<string> {
    const logPath = this.logFilePath(repoRoot);
    if (!existsSync(logPath)) return '';
    try {
      const raw = await readFile(logPath, 'utf8');
      return raw.length > LOG_TAIL_BYTES ? raw.slice(-LOG_TAIL_BYTES) : raw;
    } catch {
      return '';
    }
  }

  private normalizePhase(value: unknown): UpdateJobPhase {
    if (typeof value === 'string' && value in PHASE_RANK) {
      return value as UpdateJobPhase;
    }
    return 'idle';
  }
}
