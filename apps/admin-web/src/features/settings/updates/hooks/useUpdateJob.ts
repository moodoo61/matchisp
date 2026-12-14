'use client';

import { useCallback, useEffect, useRef, useState } from 'react';
import { getUpdateJob } from '@/features/settings/updates/api';
import {
  UPDATE_DONE_MESSAGE,
  isStaleJobUpdate,
  isTerminalJobPhase,
  type UpdateJobPhase,
  type UpdateJobStatus,
} from '@/features/settings/updates/types';
import { useToast } from '@/shared/ui';

const JOB_POLL_MS = 2000;

type TerminalKind = 'done' | 'failed';

/** استطلاع مهمة التحديث: طلب واحد، تجاهل القديم، لا رجوع بعد الاكتمال */
export function useUpdateJob(enabled: boolean) {
  const toast = useToast();
  const [job, setJob] = useState<UpdateJobStatus | null>(null);
  const [polling, setPolling] = useState(false);
  const [awaitingApi, setAwaitingApi] = useState(false);
  const lastActivePhaseRef = useRef<UpdateJobPhase | null>(null);
  const notifiedRef = useRef<TerminalKind | null>(null);
  const jobRef = useRef<UpdateJobStatus | null>(null);
  const inFlightRef = useRef(false);
  const onTerminalRef = useRef<((kind: TerminalKind) => void) | null>(null);
  const ignoreTerminalUntilActiveRef = useRef(false);

  const applyJob = useCallback((next: UpdateJobStatus) => {
    const prev = jobRef.current;
    if (
      ignoreTerminalUntilActiveRef.current &&
      isTerminalJobPhase(next.phase)
    ) {
      return prev;
    }
    if (next.running && !isTerminalJobPhase(next.phase)) {
      ignoreTerminalUntilActiveRef.current = false;
    }
    if (isStaleJobUpdate(prev, next)) {
      return prev;
    }
    if (
      next.running &&
      next.phase !== 'failed' &&
      next.phase !== 'done' &&
      next.phase !== 'idle'
    ) {
      lastActivePhaseRef.current = next.phase;
    }
    jobRef.current = next;
    setJob(next);
    return next;
  }, []);

  const refreshJob = useCallback(async () => {
    if (inFlightRef.current) return jobRef.current;
    inFlightRef.current = true;
    try {
      const next = applyJob(await getUpdateJob());
      setAwaitingApi(false);
      return next;
    } catch {
      const current = jobRef.current;
      if (current && (current.running || current.phase === 'restart')) {
        setAwaitingApi(true);
      }
      return null;
    } finally {
      inFlightRef.current = false;
    }
  }, [applyJob]);

  const startPolling = useCallback(() => {
    notifiedRef.current = null;
    setPolling(true);
  }, []);

  const stopPolling = useCallback(() => {
    setPolling(false);
    setAwaitingApi(false);
  }, []);

  const seedFromApply = useCallback((phase: UpdateJobPhase = 'pulling') => {
    lastActivePhaseRef.current = phase;
    notifiedRef.current = null;
    ignoreTerminalUntilActiveRef.current = true;
    const optimistic: UpdateJobStatus = {
      jobId: jobRef.current?.jobId ?? null,
      seq: (jobRef.current?.seq ?? 0) + 1,
      phase,
      ok: true,
      message: 'جارٍ تنزيل التحديث من المستودع…',
      startedAt: new Date().toISOString(),
      updatedAt: new Date().toISOString(),
      finishedAt: null,
      error: null,
      pid: null,
      logPath: 'var/logs/system-update.log',
      logTail: '',
      running: true,
    };
    jobRef.current = optimistic;
    setJob(optimistic);
    setPolling(true);
  }, []);

  const markNotified = useCallback((kind: TerminalKind) => {
    notifiedRef.current = kind;
  }, []);

  useEffect(() => {
    if (!enabled) return;
    void refreshJob().then((j) => {
      if (j?.running) setPolling(true);
    });
  }, [enabled, refreshJob]);

  useEffect(() => {
    if (!polling || !enabled) return;

    let cancelled = false;

    const finish = (kind: TerminalKind, next: UpdateJobStatus) => {
      if (notifiedRef.current === kind) {
        setPolling(false);
        setAwaitingApi(false);
        return;
      }
      notifiedRef.current = kind;
      setPolling(false);
      setAwaitingApi(false);
      if (kind === 'done') {
        toast.success(UPDATE_DONE_MESSAGE);
      } else {
        toast.error(next.error || next.message || 'فشل التحديث');
      }
      onTerminalRef.current?.(kind);
    };

    const tick = async () => {
      if (cancelled || inFlightRef.current) return;
      const next = await refreshJob();
      if (cancelled || !next) return;

      if (next.recovered && notifiedRef.current !== 'failed') {
        finish('failed', next);
        return;
      }
      if (next.phase === 'done') {
        finish('done', next);
        return;
      }
      if (next.phase === 'failed') {
        finish('failed', next);
        return;
      }
      if (!next.running && isTerminalJobPhase(next.phase)) {
        setPolling(false);
        setAwaitingApi(false);
      }
    };

    void tick();
    const id = window.setInterval(() => void tick(), JOB_POLL_MS);
    return () => {
      cancelled = true;
      window.clearInterval(id);
    };
  }, [polling, enabled, refreshJob, toast]);

  const setOnTerminal = useCallback((fn: ((kind: TerminalKind) => void) | null) => {
    onTerminalRef.current = fn;
  }, []);

  const replaceJob = useCallback((next: UpdateJobStatus) => {
    jobRef.current = next;
    setJob(next);
    if (isTerminalJobPhase(next.phase)) {
      setPolling(false);
      setAwaitingApi(false);
    }
  }, []);

  const inProgress =
    (polling && (!job || !isTerminalJobPhase(job.phase))) ||
    Boolean(job && job.running && !isTerminalJobPhase(job.phase));

  return {
    job,
    polling,
    awaitingApi,
    inProgress,
    lastActivePhase: lastActivePhaseRef.current,
    refreshJob,
    startPolling,
    stopPolling,
    seedFromApply,
    markNotified,
    setOnTerminal,
    replaceJob,
  };
}
