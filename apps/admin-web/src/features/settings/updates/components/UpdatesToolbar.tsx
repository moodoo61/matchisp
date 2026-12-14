type Props = {
  canApply: boolean;
  busy: boolean;
  checking: boolean;
  inProgress: boolean;
  canDownload: boolean;
  showReset: boolean;
  onCheck: () => void;
  onApply: () => void;
  onReset: () => void;
};

/** أزرار فحص / تطبيق / إعادة ضبط حالة التحديث */
export function UpdatesToolbar({
  canApply,
  busy,
  checking,
  inProgress,
  canDownload,
  showReset,
  onCheck,
  onApply,
  onReset,
}: Props) {
  return (
    <div className="updates-toolbar">
      <button
        type="button"
        className="btn secondary"
        disabled={busy || checking || inProgress}
        onClick={onCheck}
      >
        {checking ? 'جارٍ الفحص…' : 'فحص التحديثات'}
      </button>
      {canApply ? (
        <button
          type="button"
          className="btn"
          disabled={busy || checking || inProgress || !canDownload}
          onClick={onApply}
        >
          {inProgress ? 'جارٍ التطبيق…' : 'تنزيل التحديثات'}
        </button>
      ) : null}
      {canApply && showReset ? (
        <button
          type="button"
          className="btn secondary"
          disabled={busy || checking}
          onClick={onReset}
        >
          إعادة ضبط الحالة
        </button>
      ) : null}
    </div>
  );
}
