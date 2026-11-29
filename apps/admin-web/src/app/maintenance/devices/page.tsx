'use client';

import { AdminShell } from '@/components/AdminShell';
import { AuthGate } from '@/components/AuthGate';
import { NetworkDevicesCard } from '@/features/maintenance/components/NetworkDevicesCard';

export default function MaintenanceDevicesPage() {
  return (
    <AuthGate>
      <AdminShell>
        <div className="toolbar">
          <div>
            <h1 className="page-title">الأجهزة</h1>
            <p className="page-sub">
              أجهزة الشبكة الميدانية — تُزامَن مع المخزن كأجهزة مركّبة
            </p>
          </div>
        </div>
        <NetworkDevicesCard />
      </AdminShell>
    </AuthGate>
  );
}
