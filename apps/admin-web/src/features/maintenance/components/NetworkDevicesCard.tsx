'use client';

import { FormEvent, useEffect, useState } from 'react';
import Link from 'next/link';
import { PERMISSIONS } from '@isp/shared';
import {
  createNetworkDevice,
  listNetworkDevices,
} from '@/features/maintenance/api';
import type { NetworkDevice } from '@/features/maintenance/types';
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

export function NetworkDevicesCard() {
  const toast = useToast();
  const { can, canAny } = usePermissions();
  const canRead = can(PERMISSIONS.MAINTENANCE_READ);
  const canCreate = canAny([
    PERMISSIONS.MAINTENANCE_TRIAGE,
    PERMISSIONS.MAINTENANCE_SUPERVISE,
    PERMISSIONS.MAINTENANCE_EXECUTE,
  ]);

  const [items, setItems] = useState<NetworkDevice[]>([]);
  const [error, setError] = useState<string | null>(null);
  const [open, setOpen] = useState(false);
  const [code, setCode] = useState('');
  const [type, setType] = useState('');
  const [model, setModel] = useState('');
  const [serial, setSerial] = useState('');
  const [ipAddress, setIpAddress] = useState('');

  async function reload() {
    try {
      setItems(await listNetworkDevices());
      setError(null);
    } catch (err) {
      setError(err instanceof Error ? err.message : 'خطأ');
    }
  }

  useEffect(() => {
    if (canRead) void reload();
  }, [canRead]);

  if (!canRead) return null;

  const columns: Column<NetworkDevice>[] = [
    {
      key: 'code',
      header: 'المعرف',
      render: (r) => (
        <Link href={`/maintenance/devices/${r.id}`}>{r.code}</Link>
      ),
    },
    { key: 'type', header: 'النوع', render: (r) => r.type },
    { key: 'model', header: 'الموديل', render: (r) => r.model || '—' },
    { key: 'serial', header: 'التسلسلي', render: (r) => r.serial },
    { key: 'ip', header: 'IP', render: (r) => r.ipAddress || '—' },
    {
      key: 'logs',
      header: 'سجلات',
      render: (r) => r.changeLogsCount ?? 0,
    },
    {
      key: 'when',
      header: 'أُضيف',
      render: (r) => formatDt(r.createdAt),
    },
  ];

  async function onCreate(e: FormEvent) {
    e.preventDefault();
    try {
      await notifyMutation(
        toast,
        () =>
          createNetworkDevice({
            code: code.trim(),
            type: type.trim(),
            model: model.trim() || undefined,
            serial: serial.trim(),
            ipAddress: ipAddress.trim() || undefined,
          }),
        { success: 'تم إضافة الجهاز ومزامنته مع المخزن كمركّب' },
      );
      setOpen(false);
      setCode('');
      setType('');
      setModel('');
      setSerial('');
      setIpAddress('');
      await reload();
    } catch {
      /* toast */
    }
  }

  return (
    <>
      <TaskCard
        title="أجهزة الشبكة"
        actions={
          canCreate ? (
            <button type="button" className="btn" onClick={() => setOpen(true)}>
              إضافة جهاز
            </button>
          ) : null
        }
      >
        {error ? <p className="error">{error}</p> : null}
        <DataTable
          columns={columns}
          rows={items}
          rowKey={(r) => r.id}
          emptyText="لا توجد أجهزة"
        />
      </TaskCard>

      <Modal
        open={open}
        title="إضافة جهاز"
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
            <button type="submit" form="create-network-device-form" className="btn">
              حفظ
            </button>
          </>
        }
      >
        <form
          id="create-network-device-form"
          className="form form-wide"
          onSubmit={onCreate}
        >
          <div className="form-grid-2">
            <label>
              المعرف
              <input
                value={code}
                onChange={(e) => setCode(e.target.value)}
                required
              />
            </label>
            <label>
              النوع
              <input
                value={type}
                onChange={(e) => setType(e.target.value)}
                placeholder="ONU / Router / Switch"
                required
              />
            </label>
            <label>
              الموديل
              <input value={model} onChange={(e) => setModel(e.target.value)} />
            </label>
            <label>
              الرقم التسلسلي
              <input
                value={serial}
                onChange={(e) => setSerial(e.target.value)}
                required
              />
            </label>
            <label>
              عنوان الـ IP
              <input
                value={ipAddress}
                onChange={(e) => setIpAddress(e.target.value)}
                placeholder="192.168.1.10"
              />
            </label>
          </div>
          <p className="muted" style={{ marginBottom: 0 }}>
            سيظهر الجهاز تلقائياً في المخازن ضمن الأجهزة المركّبة.
          </p>
        </form>
      </Modal>
    </>
  );
}
