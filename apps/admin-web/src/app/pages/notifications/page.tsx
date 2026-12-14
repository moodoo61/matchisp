'use client';

import { AdminShell } from '@/components/AdminShell';
import { AuthGate } from '@/components/AuthGate';
import { AndroidPushCard } from '@/features/page_management/components/android_push/AndroidPushCard';
import { AndroidPushEventsCard } from '@/features/page_management/components/android_push/AndroidPushEventsCard';

export default function PageNotifications() {
  return (
    <AuthGate>
      <AdminShell>
        <div className="task-stack">
          <AndroidPushEventsCard />
          <AndroidPushCard />
        </div>
      </AdminShell>
    </AuthGate>
  );
}
