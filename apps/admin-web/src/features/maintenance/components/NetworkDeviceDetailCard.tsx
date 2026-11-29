'use client';

import { FormEvent, useEffect, useState } from 'react';
import Link from 'next/link';
import { PERMISSIONS } from '@isp/shared';
import {
  createDeviceChangeLog,
  getNetworkDevice,
} from '@/features/maintenance/api';
import type { NetworkDeviceDetail } from '@/features/maintenance/types';
import { formatDt } from '@/features/maintenance/types';
import { usePermissions } from '@/lib/usePermissions';
import {
  DataTable,
  Modal,
  TaskCard,
  notifyMutation,
  useToast,
  type Column,
} from '@/shared/ui';

type Props = { id: string };

export function NetworkDeviceDetailCard({ id }: Props) {
  const toast = useToast();
  const { canAny } = usePermissions();
  const canWrite = canAny([
    PERMISSIONS.MAINTENANCE_TRIAGE,
    PERMISSIONS.MAINTENANCE_SUPERVISE,
    PERMISSIONS.MAINTENANCE_EXECUTE,
  ]);

  const [device, setDevice] = useState<NetworkDeviceDetail | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [open, setOpen] = useState(false);
  const [title, setTitle] = useState('');
  const [occurredAt, setOccurredAt] = useState(() =>
    new Date().toISOString().slice(0, 16),
  );
  const [details, setDetails] = useState('');

  async function reload() {
    try {
      setDevice(await getNetworkDevice(id));
      setError(null);
    } catch (err) {
      setError(err instanceof Error ? err.message : 'خطأ');
    }
  }

  useEffect(() => {
    void reload();
  }, [id]);

  if (error) {
    return (
      <div>
        <p className="error">{error}</p>
        <Link href="/maintenance/devices" className="btn secondary">
          العودة
        </Link>
      </div>
    );
  }

  if (!device) return <p className="muted">جاري التحميل…</p>;

  const logColumns: Column<NetworkDeviceDetail['changeLogs'][number]>[] = [
    { key: 'title', header: 'العنوان', render: (r) => r.title },
    {
      key: 'when',
      header: 'التاريخ',
      render: (r) => formatDt(r.occurredAt),
    },
    {
      key: 'details',
      header: 'التفاصيل',
      render: (r) => r.details || '—',
    },
    {
      key: 'by',
      header: 'المسجّل',
      render: (r) => r.recordedBy?.name ?? '—',
    },
  ];

  async function onCreateLog(e: FormEvent) {
    e.preventDefault();
    try {
      await notifyMutation(
        toast,
        () =>
          createDeviceChangeLog(id, {
            title: title.trim(),
            occurredAt: new Date(occurredAt).toISOString(),
            details: details.trim() || undefined,
          }),
        { success: 'تم إضافة سجل التغيّر' },
      );
      setOpen(false);
      setTitle('');
      setDetails('');
      await reload();
    } catch {
      /* toast */
    }
  }

  return (
    <div className="task-stack">
      <div className="row-actions">
        <Link href="/maintenance/devices" className="btn secondary">
          ← الأجهزة
        </Link>
        {device.inventoryDeviceId ? (
          <Link
            href="/inventory/devices?status=installed"
            className="btn"
          >
            في المخزن (مركّب)
          </Link>
        ) : null}
      </div>

      <article className="card" style={{ padding: '1.25rem' }}>
        <h2 style={{ margin: '0 0 0.35rem' }}>{device.code}</h2>
        <p className="muted" style={{ margin: 0 }}>
          {device.type}
          {device.model ? ` · ${device.model}` : ''}
        </p>
        <div className="form-grid-2" style={{ marginTop: '1rem' }}>
          <div>
            <div className="muted">الرقم التسلسلي</div>
            <strong>{device.serial}</strong>
          </div>
          <div>
            <div className="muted">عنوان الـ IP</div>
            <strong>{device.ipAddress || '—'}</strong>
          </div>
          <div>
            <div className="muted">أضافه</div>
            <strong>{device.createdBy?.name ?? '—'}</strong>
          </div>
          <div>
            <div className="muted">تاريخ الإضافة</div>
            <strong>{formatDt(device.createdAt)}</strong>
          </div>
        </div>
      </article>

      <TaskCard
        title="سجل التغيّرات"
        actions={
          canWrite ? (
            <button type="button" className="btn" onClick={() => setOpen(true)}>
              إضافة سجل
            </button>
          ) : null
        }
      >
        <DataTable
          columns={logColumns}
          rows={device.changeLogs}
          rowKey={(r) => r.id}
          emptyText="لا سجلات بعد"
        />
      </TaskCard>

      <Modal
        open={open}
        title="سجل تغيّر جديد"
        onClose={() => setOpen(false)}
        footer={
          <>
            <button
              type="button"
              className="btn secondary"
              onClick={() => setOpen(false)}
            >
              إلغاء
            </button>
            <button type="submit" form="device-change-log-form" className="btn">
              حفظ
            </button>
          </>
        }
      >
        <form
          id="device-change-log-form"
          className="form form-wide"
          onSubmit={onCreateLog}
        >
          <label>
            العنوان
            <input
              value={title}
              onChange={(e) => setTitle(e.target.value)}
              required
            />
          </label>
          <label>
            التاريخ
            <input
              type="datetime-local"
              value={occurredAt}
              onChange={(e) => setOccurredAt(e.target.value)}
              required
            />
          </label>
          <label>
            التفاصيل
            <textarea
              value={details}
              onChange={(e) => setDetails(e.target.value)}
              rows={4}
            />
          </label>
          <p className="muted" style={{ marginBottom: 0 }}>
            يُسجَّل باسم المستخدم الحالي تلقائياً.
          </p>
        </form>
      </Modal>
    </div>
  );
}
