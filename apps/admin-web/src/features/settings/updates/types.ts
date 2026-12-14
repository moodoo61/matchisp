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
  recovered?: boolean;
};

export const UPDATE_DONE_MESSAGE = 'اكتمل التحديث';

export type PipelineStepState = 'pending' | 'active' | 'done' | 'failed';

export const PIPELINE_STEPS: {
  id: string;
  label: string;
  phases: UpdateJobPhase[];
}[] = [
  { id: 'pull', label: 'تنزيل', phases: ['pulling', 'queued'] },
  { id: 'deps', label: 'اعتماديات', phases: ['install', 'build', 'env'] },
  { id: 'db', label: 'قواعد', phases: ['databases', 'generate'] },
  { id: 'migrate', label: 'ترحيل', phases: ['migrate'] },
  { id: 'restart', label: 'إعادة تشغيل', phases: ['restart'] },
  { id: 'done', label: 'اكتمل', phases: ['done'] },
];

export function isTerminalJobPhase(phase: UpdateJobPhase): boolean {
  return phase === 'done' || phase === 'failed' || phase === 'idle';
}

export function isStaleJobUpdate(
  prev: UpdateJobStatus | null,
  next: UpdateJobStatus,
): boolean {
  if (!prev) return false;
  if (prev.jobId && next.jobId && prev.jobId !== next.jobId) {
    return false;
  }
  if (prev.jobId && next.jobId && prev.jobId === next.jobId) {
    if ((next.seq ?? 0) < (prev.seq ?? 0)) return true;
    if (prev.phase === 'done' && next.phase !== 'done' && next.phase !== 'failed') {
      return true;
    }
  }
  return false;
}

export function resolveStepStates(
  phase: UpdateJobPhase,
  lastActivePhase: UpdateJobPhase | null,
): PipelineStepState[] {
  if (phase === 'idle') {
    return PIPELINE_STEPS.map(() => 'pending');
  }
  if (phase === 'done') {
    return PIPELINE_STEPS.map(() => 'done');
  }

  const effectivePhase =
    phase === 'failed' && lastActivePhase ? lastActivePhase : phase;
  const currentStep = PIPELINE_STEPS.findIndex((s) =>
    s.phases.includes(effectivePhase),
  );

  return PIPELINE_STEPS.map((_, stepIndex) => {
    if (phase === 'failed') {
      if (currentStep < 0) {
        return stepIndex === 0 ? 'failed' : 'pending';
      }
      if (stepIndex < currentStep) return 'done';
      if (stepIndex === currentStep) return 'failed';
      return 'pending';
    }
    if (currentStep < 0) return 'pending';
    if (stepIndex < currentStep) return 'done';
    if (stepIndex === currentStep) return 'active';
    return 'pending';
  });
}
