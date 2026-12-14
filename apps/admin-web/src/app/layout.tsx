import type { Metadata } from 'next';
import { AppProviders } from '@/components/AppProviders';
import { UiFontApplicator } from '@/features/settings/general/components/UiFontApplicator';
import { DEFAULT_GENERAL_SETTINGS } from '@/features/settings/general/constants';
import './globals.css';

async function loadBrandMetadata(): Promise<Metadata> {
  const api =
    process.env.API_INTERNAL_URL?.trim() || 'http://127.0.0.1:3001';
  try {
    const res = await fetch(`${api}/api/settings/general/ui-theme`, {
      cache: 'no-store',
    });
    if (!res.ok) {
      return { title: DEFAULT_GENERAL_SETTINGS.systemName };
    }
    const theme = (await res.json()) as {
      systemName?: string;
      logoUrl?: string;
      logoAbsoluteUrl?: string | null;
    };
    const title =
      theme.systemName?.trim() || DEFAULT_GENERAL_SETTINGS.systemName;
    const icon =
      theme.logoUrl?.trim() ||
      theme.logoAbsoluteUrl?.trim() ||
      '';
    return {
      title,
      description: 'نظام إدارة خدمات الشبكة',
      icons: icon
        ? {
            icon: [{ url: icon }],
            shortcut: [icon],
            apple: [icon],
          }
        : undefined,
    };
  } catch {
    return {
      title: DEFAULT_GENERAL_SETTINGS.systemName,
      description: 'نظام إدارة خدمات الشبكة',
    };
  }
}

export async function generateMetadata(): Promise<Metadata> {
  return loadBrandMetadata();
}

export default function RootLayout({
  children,
}: {
  children: React.ReactNode;
}) {
  return (
    <html lang="ar" dir="rtl" suppressHydrationWarning>
      <body suppressHydrationWarning>
        <AppProviders>
          <UiFontApplicator />
          {children}
        </AppProviders>
      </body>
    </html>
  );
}
