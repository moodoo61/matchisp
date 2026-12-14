'use client';

import { FormEvent, useEffect, useState } from 'react';
import { PERMISSIONS } from '@isp/shared';
import {
  PUBLIC_ANDROID_PUSH_ENDPOINTS,
  androidPushDeviceCount,
  listAndroidPush,
  sendAndroidPush,
} from '@/features/page_management/api';
import type { AndroidPushMessage } from '@/features/page_management/types';
import { usePermissions } from '@/lib/usePermissions';
import {
  CopyApiIcon,
  DataTable,
  TaskCard,
  notifyMutation,
  useToast,
  type Column,
} from '@/shared/ui';

export function AndroidPushCard() {
  const toast = useToast();
  const { can } = usePermissions();
  const canRead = can(PERMISSIONS.PAGE_ANDROID_PUSH_READ);
  const canSend = can(PERMISSIONS.PAGE_ANDROID_PUSH_CREATE);
  const [items, setItems] = useState<AndroidPushMessage[]>([]);
  const [devices, setDevices] = useState(0);
  const [title, setTitle] = useState('');
  const [body, setBody] = useState('');
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  async function reload() {
    try {
      const [list, count] = await Promise.all([
        listAndroidPush(),
        androidPushDeviceCount(),
      ]);
      setItems(list);
      setDevices(count.count);
      setError(null);
    } catch (err) {
      setError(err instanceof Error ? err.message : 'خطأ');
    }
  }

  useEffect(() => {
    reload();
  }, []);

  if (!canRead) return null;

  async function submit(e: FormEvent) {
    e.preventDefault();
    if (!canSend) return;
    setBusy(true);
    try {
      await notifyMutation(
        toast,
        () => sendAndroidPush({ title: title.trim(), body: body.trim() }),
        { success: 'تم إرسال الإشعار للتطبيق' },
      );
      setTitle('');
      setBody('');
      await reload();
    } catch {
      /* toast */
    } finally {
      setBusy(false);
    }
  }

  const columns: Column<AndroidPushMessage>[] = [
    { key: 'title', header: 'العنوان', render: (row) => row.title },
    { key: 'body', header: 'النص', render: (row) => row.body },
    {
      key: 'at',
      header: 'الوقت',
      render: (row) =>
        new Date(row.createdAt).toLocaleString('ar-IQ', {
          hour12: false,
        }),
    },
  ];

  return (
    <TaskCard
      title="إشعارات تطبيق أندرويد"
      actions={
        <CopyApiIcon path={PUBLIC_ANDROID_PUSH_ENDPOINTS.pending} />
      }
    >
      <p className="muted">
        الأجهزة المسجّلة: {devices}. يصل الإشعار عند فتح التطبيق أو خلال دقيقة.
      </p>
      {error ? <p className="form-error">{error}</p> : null}
      {canSend ? (
        <form className="form-grid" onSubmit={submit}>
          <label>
            العنوان
            <input
              value={title}
              onChange={(e) => setTitle(e.target.value)}
              maxLength={80}
              required
            />
          </label>
          <label>
            النص
            <textarea
              value={body}
              onChange={(e) => setBody(e.target.value)}
              maxLength={500}
              rows={3}
              required
            />
          </label>
          <button type="submit" className="btn primary" disabled={busy}>
            {busy ? 'جارٍ الإرسال…' : 'إرسال'}
          </button>
        </form>
      ) : null}
      <DataTable columns={columns} rows={items} rowKey={(row) => row.id} />
    </TaskCard>
  );
}
