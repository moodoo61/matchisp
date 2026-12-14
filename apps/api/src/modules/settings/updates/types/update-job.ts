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
  jobId: string | null;
  seq: number;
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

export const UPDATE_JOB_LOG_REL = 'var/logs/system-update.log';

/** رسالة الاكتمال المعروضة بعد انتهاء إعادة التشغيل */
export const UPDATE_DONE_MESSAGE = 'اكتمل التحديث';

export const ACTIVE_JOB_PHASES = new Set<UpdateJobPhase>([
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

export const PHASE_RANK: Record<UpdateJobPhase, number> = {
  idle: 0,
  pulling: 1,
  queued: 2,
  install: 3,
  build: 4,
  env: 5,
  databases: 6,
  generate: 7,
  migrate: 8,
  restart: 9,
  done: 10,
  failed: 11,
};

export function isActiveJobPhase(phase: UpdateJobPhase): boolean {
  return ACTIVE_JOB_PHASES.has(phase);
}

export function isTerminalJobPhase(phase: UpdateJobPhase): boolean {
  return phase === 'done' || phase === 'failed' || phase === 'idle';
}
