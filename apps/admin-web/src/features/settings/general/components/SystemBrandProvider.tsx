'use client';

import {
  createContext,
  useCallback,
  useContext,
  useEffect,
  useMemo,
  useState,
  type ReactNode,
} from 'react';
import { getGeneralUiTheme } from '@/features/settings/general/api';
import { BrowserTabBrand } from '@/features/settings/general/components/BrowserTabBrand';
import { DEFAULT_GENERAL_SETTINGS } from '@/features/settings/general/constants';
import {
  applyBrowserFavicon,
  applyBrowserTitle,
} from '@/features/settings/general/lib/apply-browser-brand';

export type SystemBrand = {
  systemName: string;
  logoUrl: string;
  logoSrc: string | null;
};

type SystemBrandApi = SystemBrand & {
  ready: boolean;
  refresh: () => Promise<void>;
};

const SystemBrandContext = createContext<SystemBrandApi | null>(null);

const FALLBACK: SystemBrand = {
  systemName: DEFAULT_GENERAL_SETTINGS.systemName,
  logoUrl: '',
  logoSrc: null,
};

/** اسم النظام وشعاره عبر الواجهة كاملة (شِل + دخول + تبويب المتصفح) */
export function SystemBrandProvider({ children }: { children: ReactNode }) {
  const [brand, setBrand] = useState<SystemBrand>(FALLBACK);
  const [ready, setReady] = useState(false);

  const refresh = useCallback(async () => {
    try {
      const theme = await getGeneralUiTheme();
      const name = theme.systemName?.trim() || FALLBACK.systemName;
      const logoUrl = theme.logoUrl?.trim() || '';
      const logoSrc =
        (logoUrl.startsWith('/') ? logoUrl : '') ||
        theme.logoAbsoluteUrl?.trim() ||
        null;
      setBrand({ systemName: name, logoUrl, logoSrc });
      applyBrowserTitle(name);
      applyBrowserFavicon(logoSrc);
    } catch {
      /* الإبقاء على القيمة الحالية / الافتراضية */
    } finally {
      setReady(true);
    }
  }, []);

  useEffect(() => {
    void refresh();
  }, [refresh]);

  const value = useMemo<SystemBrandApi>(
    () => ({ ...brand, ready, refresh }),
    [brand, ready, refresh],
  );

  return (
    <SystemBrandContext.Provider value={value}>
      <BrowserTabBrand />
      {children}
    </SystemBrandContext.Provider>
  );
}

export function useSystemBrand(): SystemBrandApi {
  const ctx = useContext(SystemBrandContext);
  if (!ctx) {
    return {
      ...FALLBACK,
      ready: false,
      refresh: async () => undefined,
    };
  }
  return ctx;
}
