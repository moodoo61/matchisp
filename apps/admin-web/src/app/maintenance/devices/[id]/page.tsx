'use client';

import { use } from 'react';
import { AdminShell } from '@/components/AdminShell';
import { AuthGate } from '@/components/AuthGate';
import { NetworkDeviceDetailCard } from '@/features/maintenance/components/NetworkDeviceDetailCard';

type Props = { params: Promise<{ id: string }> };

export default function MaintenanceDeviceDetailPage({ params }: Props) {
  const { id } = use(params);

  return (
    <AuthGate>
      <AdminShell>
        <div className="toolbar">
          <div>
            <h1 className="page-title">تفاصيل الجهاز</h1>
            <p className="page-sub">البيانات وسجل التغيّرات</p>
          </div>
        </div>
        {id ? (
          <NetworkDeviceDetailCard id={id} />
        ) : (
          <p className="error">معرّف غير صالح</p>
        )}
      </AdminShell>
    </AuthGate>
  );
}
