'use client';

import type { ReactNode } from 'react';
import { SystemBrandProvider } from '@/features/settings/general/components/SystemBrandProvider';
import { ToastProvider } from '@/shared/ui';

/** مزوّدات عامة للجذر — إشعارات + اسم/شعار النظام */
export function AppProviders({ children }: { children: ReactNode }) {
  return (
    <ToastProvider>
      <SystemBrandProvider>{children}</SystemBrandProvider>
    </ToastProvider>
  );
}
