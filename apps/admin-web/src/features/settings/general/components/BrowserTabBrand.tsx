'use client';

import { useEffect } from 'react';
import { usePathname } from 'next/navigation';
import { useSystemBrand } from '@/features/settings/general/components/SystemBrandProvider';
import {
  applyBrowserFavicon,
  applyBrowserTitle,
} from '@/features/settings/general/lib/apply-browser-brand';

/**
 * يفرض title وfavicon في تبويب المتصفح.
 * Next metadata قد يعيد العنوان عند التنقل — نعيد التطبيق مع كل مسار.
 */
export function BrowserTabBrand() {
  const pathname = usePathname();
  const { systemName, logoSrc, ready } = useSystemBrand();

  useEffect(() => {
    if (!ready) return;
    applyBrowserTitle(systemName);
    applyBrowserFavicon(logoSrc);
  }, [ready, systemName, logoSrc, pathname]);

  return null;
}
