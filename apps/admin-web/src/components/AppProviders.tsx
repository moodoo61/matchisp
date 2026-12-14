'use client';

import type { ReactNode } from 'react';
import { ToastProvider } from '@/shared/ui';

/** مزوّدات عامة للجذر — حتى تعمل الإشعارات أثناء البناء والصفحات خارج الشِل */
export function AppProviders({ children }: { children: ReactNode }) {
  return <ToastProvider>{children}</ToastProvider>;
}
