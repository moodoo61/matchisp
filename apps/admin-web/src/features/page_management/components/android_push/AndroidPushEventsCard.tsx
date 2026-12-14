'use client';

import { FormEvent, useEffect, useState } from 'react';
import { PERMISSIONS } from '@isp/shared';
import {
  PUBLIC_ANDROID_PUSH_ENDPOINTS,
  listAndroidPushEvents,
  updateAndroidPushEvents,
} from '@/features/page_management/api';
import type { AndroidPushEvent } from '@/features/page_management/types';
import { usePermissions } from '@/lib/usePermissions';
import {
  CopyApiIcon,
  TaskCard,
  notifyMutation,
  useToast,
} from '@/shared/ui';

const EVENT_LABELS: Record<string, string> = {
  on_network: 'عند دخول شبكة Match (قبل تسجيل الدخول)',
  switch_user: 'عند تبديل مستخدم / كرت',
  disconnect: 'عند قطع الاتصال',
};

const EVENT_ORDER = ['on_network', 'switch_user', 'disconnect'];

export function AndroidPushEventsCard() {
  const toast = useToast();
  const { can } = usePermissions();
  const canRead = can(PERMISSIONS.PAGE_ANDROID_PUSH_READ);
  const canUpdate = can(PERMISSIONS.PAGE_ANDROID_PUSH_MANAGE);
  const [items, setItems] = useState<AndroidPushEvent[]>([]);
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  async function reload() {
    try {
      const list = await listAndroidPushEvents();
      setItems(
        [...list].sort(
          (a, b) =>
            EVENT_ORDER.indexOf(a.eventKey) - EVENT_ORDER.indexOf(b.eventKey),
        ),
      );
      setError(null);
    } catch (err) {
      setError(err instanceof Error ? err.message : 'خطأ');
    }
  }

  useEffect(() => {
    reload();
  }, []);

  if (!canRead) return null;

  function patch(key: string, field: keyof AndroidPushEvent, value: string | boolean) {
    setItems((prev) =>
      prev.map((row) =>
        row.eventKey === key ? { ...row, [field]: value } : row,
      ),
    );
  }

  async function submit(e: FormEvent) {
    e.preventDefault();
    if (!canUpdate) return;
    setBusy(true);
    try {
      await notifyMutation(
        toast,
        () =>
          updateAndroidPushEvents(
            items.map((row) => ({
              eventKey: row.eventKey,
              title: row.title.trim(),
              body: row.body.trim(),
              enabled: row.enabled,
            })),
          ),
        { success: 'تم حفظ إشعارات الأحداث' },
      );
      await reload();
    } catch {
      /* toast */
    } finally {
      setBusy(false);
    }
  }

  return (
    <TaskCard
      title="إشعارات الأحداث الافتراضية"
      actions={<CopyApiIcon path={PUBLIC_ANDROID_PUSH_ENDPOINTS.hello} />}
    >
      <p className="muted">
        تظهر فقط بعد أن يرد الخادم من نقطة التأكيد (hello) عبر apiBase في
        match-config — لا تُعرض على أي شبكة أخرى. استخدم {'{brand}'} لاسم الشبكة.
      </p>
      {error ? <p className="form-error">{error}</p> : null}
      <form className="form" onSubmit={submit}>
        {items.map((row) => (
          <fieldset key={row.eventKey}>
            <legend>{EVENT_LABELS[row.eventKey] ?? row.eventKey}</legend>
            <label className="check-row">
              <input
                type="checkbox"
                checked={row.enabled}
                disabled={!canUpdate}
                onChange={(e) =>
                  patch(row.eventKey, 'enabled', e.target.checked)
                }
              />
              مفعّل
            </label>
            <label>
              العنوان
              <input
                value={row.title}
                disabled={!canUpdate}
                maxLength={80}
                onChange={(e) => patch(row.eventKey, 'title', e.target.value)}
                required
              />
            </label>
            <label>
              النص
              <textarea
                value={row.body}
                disabled={!canUpdate}
                maxLength={500}
                rows={2}
                onChange={(e) => patch(row.eventKey, 'body', e.target.value)}
                required
              />
            </label>
          </fieldset>
        ))}
        {canUpdate ? (
          <button type="submit" className="btn primary" disabled={busy}>
            {busy ? 'جارٍ الحفظ…' : 'حفظ النصوص'}
          </button>
        ) : null}
      </form>
    </TaskCard>
  );
}
