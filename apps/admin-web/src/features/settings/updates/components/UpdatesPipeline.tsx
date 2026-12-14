import {
  PIPELINE_STEPS,
  UPDATE_DONE_MESSAGE,
  resolveStepStates,
  type UpdateJobPhase,
  type UpdateJobStatus,
} from '@/features/settings/updates/types';

type Props = {
  job: UpdateJobStatus;
  lastActivePhase: UpdateJobPhase | null;
  awaitingApi?: boolean;
};

/** شريط مراحل التحديث */
export function UpdatesPipeline({ job, lastActivePhase, awaitingApi }: Props) {
  if (job.phase === 'idle') return null;

  const stepStates = resolveStepStates(job.phase, lastActivePhase);
  const message =
    job.phase === 'done'
      ? UPDATE_DONE_MESSAGE
      : awaitingApi && (job.phase === 'restart' || job.running)
        ? 'بانتظار عودة الخدمات بعد إعادة التشغيل…'
        : job.message;

  return (
    <div
      className={[
        'updates-pipeline',
        job.phase === 'failed' ? 'is-failed' : '',
        job.phase === 'done' ? 'is-done' : '',
        awaitingApi ? 'is-waiting' : '',
      ]
        .filter(Boolean)
        .join(' ')}
    >
      <p className="updates-pipeline-msg">{message}</p>
      <ol className="updates-steps">
        {PIPELINE_STEPS.map((step, idx) => (
          <li key={step.id} className={`updates-step is-${stepStates[idx]}`}>
            <span className="updates-step-dot" aria-hidden />
            <span className="updates-step-label">{step.label}</span>
          </li>
        ))}
      </ol>
      {job.phase === 'failed' && job.error ? (
        <p className="error-text updates-job-error">{job.error}</p>
      ) : null}
      {job.phase === 'failed' && job.logTail ? (
        <pre className="updates-log-tail" dir="ltr">
          {job.logTail.trim().slice(-2000)}
        </pre>
      ) : null}
    </div>
  );
}
