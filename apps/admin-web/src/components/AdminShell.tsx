'use client';

import { useEffect, useMemo, useState } from 'react';
import { usePathname, useRouter } from 'next/navigation';
import { PERMISSIONS } from '@isp/shared';
import { useSystemBrand } from '@/features/settings/general/components/SystemBrandProvider';
import { clearTokens, getTokens, api } from '@/lib/api';
import { clearAuthUser } from '@/lib/authSession';
import { usePermissions } from '@/lib/usePermissions';
import {
  IconClose,
  IconMenu,
  SidebarNav,
  type NavItem,
} from '@/shared/ui';

export function AdminShell({ children }: { children: React.ReactNode }) {
  const router = useRouter();
  const pathname = usePathname();
  const { can, canAny } = usePermissions();
  const { systemName, logoSrc } = useSystemBrand();
  const [navOpen, setNavOpen] = useState(false);

  useEffect(() => {
    setNavOpen(false);
  }, [pathname]);

  useEffect(() => {
    document.documentElement.classList.toggle('shell-nav-open', navOpen);
    return () => document.documentElement.classList.remove('shell-nav-open');
  }, [navOpen]);

  useEffect(() => {
    if (!navOpen) return;
    const onKey = (e: KeyboardEvent) => {
      if (e.key === 'Escape') setNavOpen(false);
    };
    window.addEventListener('keydown', onKey);
    return () => window.removeEventListener('keydown', onKey);
  }, [navOpen]);

  const navItems = useMemo(() => {
    const pageChildren: NavItem['children'] = [];
    if (
      canAny([
        PERMISSIONS.PAGE_MANAGEMENT_READ,
        PERMISSIONS.PAGE_LOGIN_IMAGES_READ,
        PERMISSIONS.PAGE_LOGIN_TICKER_READ,
        PERMISSIONS.PAGE_LOGIN_SERVICES_READ,
        PERMISSIONS.PAGE_LOGIN_CONTACTS_READ,
        PERMISSIONS.PAGE_LOGIN_PACKAGES_READ,
        PERMISSIONS.PAGE_LOGIN_IMAGES_CREATE,
        PERMISSIONS.PAGE_LOGIN_IMAGES_UPDATE,
        PERMISSIONS.PAGE_LOGIN_IMAGES_DELETE,
        PERMISSIONS.PAGE_LOGIN_IMAGES_TOGGLE,
        PERMISSIONS.PAGE_LOGIN_IMAGES_MANAGE,
        PERMISSIONS.PAGE_LOGIN_TICKER_CREATE,
        PERMISSIONS.PAGE_LOGIN_TICKER_UPDATE,
        PERMISSIONS.PAGE_LOGIN_TICKER_DELETE,
        PERMISSIONS.PAGE_LOGIN_TICKER_TOGGLE,
        PERMISSIONS.PAGE_LOGIN_TICKER_MANAGE,
        PERMISSIONS.PAGE_LOGIN_SERVICES_CREATE,
        PERMISSIONS.PAGE_LOGIN_SERVICES_UPDATE,
        PERMISSIONS.PAGE_LOGIN_SERVICES_DELETE,
        PERMISSIONS.PAGE_LOGIN_SERVICES_TOGGLE,
        PERMISSIONS.PAGE_LOGIN_SERVICES_MANAGE,
        PERMISSIONS.PAGE_LOGIN_CONTACTS_CREATE,
        PERMISSIONS.PAGE_LOGIN_CONTACTS_UPDATE,
        PERMISSIONS.PAGE_LOGIN_CONTACTS_DELETE,
        PERMISSIONS.PAGE_LOGIN_CONTACTS_TOGGLE,
        PERMISSIONS.PAGE_LOGIN_CONTACTS_MANAGE,
        PERMISSIONS.PAGE_LOGIN_PACKAGES_CREATE,
        PERMISSIONS.PAGE_LOGIN_PACKAGES_UPDATE,
        PERMISSIONS.PAGE_LOGIN_PACKAGES_DELETE,
        PERMISSIONS.PAGE_LOGIN_PACKAGES_TOGGLE,
        PERMISSIONS.PAGE_LOGIN_PACKAGES_MANAGE,
      ])
    ) {
      pageChildren.push({ href: '/pages/login', label: 'ص تسجيل الدخول' });
    }
    if (
      canAny([
        PERMISSIONS.PAGE_MANAGEMENT_READ,
        PERMISSIONS.PAGE_STATUS_SERVICES_READ,
        PERMISSIONS.PAGE_STATUS_SERVICES_CREATE,
        PERMISSIONS.PAGE_STATUS_SERVICES_UPDATE,
        PERMISSIONS.PAGE_STATUS_SERVICES_DELETE,
        PERMISSIONS.PAGE_STATUS_SERVICES_TOGGLE,
        PERMISSIONS.PAGE_STATUS_SERVICES_MANAGE,
      ])
    ) {
      pageChildren.push({ href: '/pages/status', label: 'ص الحالة' });
    }
    if (
      canAny([
        PERMISSIONS.PAGE_MANAGEMENT_READ,
        PERMISSIONS.PAGE_SPEED_READ,
        PERMISSIONS.PAGE_SPEED_UPDATE,
        PERMISSIONS.PAGE_SPEED_MANAGE,
      ])
    ) {
      pageChildren.push({ href: '/pages/speed', label: 'خيارات السرعة' });
    }
    if (
      canAny([
        PERMISSIONS.PAGE_MANAGEMENT_READ,
        PERMISSIONS.PAGE_MORE_SETTINGS_READ,
        PERMISSIONS.PAGE_MORE_SETTINGS_UPDATE,
        PERMISSIONS.PAGE_MORE_SETTINGS_TOGGLE,
        PERMISSIONS.PAGE_MORE_SETTINGS_MANAGE,
        PERMISSIONS.PAGE_MORE_ITEMS_READ,
        PERMISSIONS.PAGE_MORE_ITEMS_CREATE,
        PERMISSIONS.PAGE_MORE_ITEMS_UPDATE,
        PERMISSIONS.PAGE_MORE_ITEMS_DELETE,
        PERMISSIONS.PAGE_MORE_ITEMS_TOGGLE,
        PERMISSIONS.PAGE_MORE_ITEMS_MANAGE,
        PERMISSIONS.PAGE_MORE_ABOUT_READ,
        PERMISSIONS.PAGE_MORE_ABOUT_CREATE,
        PERMISSIONS.PAGE_MORE_ABOUT_UPDATE,
        PERMISSIONS.PAGE_MORE_ABOUT_DELETE,
        PERMISSIONS.PAGE_MORE_ABOUT_TOGGLE,
        PERMISSIONS.PAGE_MORE_ABOUT_MANAGE,
        PERMISSIONS.PAGE_MORE_STORY_READ,
        PERMISSIONS.PAGE_MORE_STORY_CREATE,
        PERMISSIONS.PAGE_MORE_STORY_UPDATE,
        PERMISSIONS.PAGE_MORE_STORY_DELETE,
        PERMISSIONS.PAGE_MORE_STORY_TOGGLE,
        PERMISSIONS.PAGE_MORE_STORY_MANAGE,
      ])
    ) {
      pageChildren.push({ href: '/pages/more', label: 'ص المزيد' });
    }
    if (
      canAny([
        PERMISSIONS.PAGE_MANAGEMENT_READ,
        PERMISSIONS.PAGE_ANDROID_PUSH_READ,
        PERMISSIONS.PAGE_ANDROID_PUSH_CREATE,
        PERMISSIONS.PAGE_ANDROID_PUSH_MANAGE,
      ])
    ) {
      pageChildren.push({ href: '/pages/notifications', label: 'الإشعارات' });
    }
    if (
      canAny([
        PERMISSIONS.PARTNERS_READ,
        PERMISSIONS.PARTNERS_CREATE,
        PERMISSIONS.PARTNERS_UPDATE,
        PERMISSIONS.PARTNERS_DELETE,
      ])
    ) {
      pageChildren.push({ href: '/partners', label: 'الوكلاء' });
    }

    const items: NavItem[] = [];
    if (can(PERMISSIONS.DASHBOARD_READ)) {
      items.push({ href: '/', label: 'نظرة عامة' });
    }
    if (pageChildren.length) {
      items.push({
        href: '/pages',
        label: 'إدارة الصفحة',
        children: pageChildren,
      });
    }
    if (
      canAny([
        PERMISSIONS.LIVE_READ,
        PERMISSIONS.LIVE_CHANNELS_READ,
        PERMISSIONS.LIVE_ENCODING_READ,
        PERMISSIONS.LIVE_VIEWING_PAGE_READ,
        PERMISSIONS.LIVE_VIEWING_REPORTS_READ,
        PERMISSIONS.LIVE_SPORTS_EVENTS_READ,
        PERMISSIONS.LIVE_MANAGE,
        PERMISSIONS.LIVE_CHANNELS_MANAGE,
        PERMISSIONS.LIVE_CHANNELS_CREATE,
        PERMISSIONS.LIVE_CHANNELS_UPDATE,
        PERMISSIONS.LIVE_CHANNELS_DELETE,
        PERMISSIONS.LIVE_CHANNELS_TOGGLE,
        PERMISSIONS.LIVE_CHANNELS_CONTROL,
        PERMISSIONS.LIVE_VIEWING_PAGE_MANAGE,
        PERMISSIONS.LIVE_VIEWING_PAGE_UPDATE,
        PERMISSIONS.LIVE_VIEWING_PAGE_TOGGLE,
        PERMISSIONS.LIVE_ENCODING_MANAGE,
        PERMISSIONS.LIVE_ENCODING_UPDATE,
        PERMISSIONS.LIVE_SPORTS_EVENTS_MANAGE,
        PERMISSIONS.LIVE_SPORTS_EVENTS_CREATE,
        PERMISSIONS.LIVE_SPORTS_EVENTS_UPDATE,
        PERMISSIONS.LIVE_SPORTS_EVENTS_DELETE,
        PERMISSIONS.LIVE_VIEWING_REPORTS_MANAGE,
        PERMISSIONS.LIVE_VIEWING_REPORTS_UPDATE,
        PERMISSIONS.LIVE_VIEWING_REPORTS_DELETE,
      ])
    ) {
      const liveChildren: NonNullable<NavItem['children']> = [];
      if (
        canAny([
          PERMISSIONS.LIVE_READ,
          PERMISSIONS.LIVE_CHANNELS_READ,
          PERMISSIONS.LIVE_MANAGE,
          PERMISSIONS.LIVE_CHANNELS_MANAGE,
          PERMISSIONS.LIVE_CHANNELS_CREATE,
          PERMISSIONS.LIVE_CHANNELS_UPDATE,
          PERMISSIONS.LIVE_CHANNELS_DELETE,
          PERMISSIONS.LIVE_CHANNELS_TOGGLE,
          PERMISSIONS.LIVE_CHANNELS_CONTROL,
        ])
      ) {
        liveChildren.push({ href: '/live/channels', label: 'القنوات' });
      }
      if (
        canAny([
          PERMISSIONS.LIVE_READ,
          PERMISSIONS.LIVE_SPORTS_EVENTS_READ,
          PERMISSIONS.LIVE_MANAGE,
          PERMISSIONS.LIVE_SPORTS_EVENTS_MANAGE,
          PERMISSIONS.LIVE_SPORTS_EVENTS_CREATE,
          PERMISSIONS.LIVE_SPORTS_EVENTS_UPDATE,
          PERMISSIONS.LIVE_SPORTS_EVENTS_DELETE,
        ])
      ) {
        liveChildren.push({
          href: '/live/sports-events',
          label: 'الأحداث الرياضية',
        });
      }
      if (
        canAny([
          PERMISSIONS.LIVE_READ,
          PERMISSIONS.LIVE_VIEWING_PAGE_READ,
          PERMISSIONS.LIVE_MANAGE,
          PERMISSIONS.LIVE_VIEWING_PAGE_MANAGE,
          PERMISSIONS.LIVE_VIEWING_PAGE_UPDATE,
          PERMISSIONS.LIVE_VIEWING_PAGE_TOGGLE,
        ])
      ) {
        liveChildren.push({
          href: '/live/viewing-page',
          label: 'صفحة المشاهدة',
        });
      }
      if (
        canAny([
          PERMISSIONS.LIVE_READ,
          PERMISSIONS.LIVE_VIEWING_REPORTS_READ,
          PERMISSIONS.LIVE_MANAGE,
          PERMISSIONS.LIVE_VIEWING_REPORTS_MANAGE,
          PERMISSIONS.LIVE_VIEWING_REPORTS_UPDATE,
          PERMISSIONS.LIVE_VIEWING_REPORTS_DELETE,
        ])
      ) {
        liveChildren.push({
          href: '/live/viewing-reports',
          label: 'تقارير المشاهدة',
        });
      }
      if (
        canAny([
          PERMISSIONS.LIVE_READ,
          PERMISSIONS.LIVE_ENCODING_READ,
          PERMISSIONS.LIVE_MANAGE,
          PERMISSIONS.LIVE_ENCODING_MANAGE,
          PERMISSIONS.LIVE_ENCODING_UPDATE,
        ])
      ) {
        liveChildren.push({
          href: '/live/encoding',
          label: 'الجودة والترميز',
        });
      }
      if (liveChildren.length) {
        items.push({
          href: '/live',
          label: 'البث المباشر',
          children: liveChildren,
        });
      }
    }
    if (can(PERMISSIONS.TEAM_READ)) {
      items.push({ href: '/team', label: 'الفريق' });
    }
    if (
      canAny([
        PERMISSIONS.SERVICE_MONITOR_READ,
        PERMISSIONS.SERVICE_MONITOR_MANAGE,
        PERMISSIONS.SERVICE_MONITOR_UPDATE,
      ])
    ) {
      items.push({ href: '/service-monitor', label: 'مراقب خدمات' });
    }
    if (
      canAny([
        PERMISSIONS.COMMS_READ,
        PERMISSIONS.COMMS_CREATE,
        PERMISSIONS.COMMS_UPDATE,
        PERMISSIONS.COMMS_DELETE,
        PERMISSIONS.COMMS_MANAGE,
      ])
    ) {
      items.push({ href: '/comms', label: 'الاتصال' });
    }
    if (
      canAny([
        PERMISSIONS.SETTINGS_READ,
        PERMISSIONS.SETTINGS_MANAGE,
        PERMISSIONS.SETTINGS_GENERAL_READ,
        PERMISSIONS.SETTINGS_GENERAL_MANAGE,
        PERMISSIONS.SETTINGS_GENERAL_REBOOT,
        PERMISSIONS.SETTINGS_GENERAL_SHUTDOWN,
        PERMISSIONS.SETTINGS_DISKS_READ,
        PERMISSIONS.SETTINGS_DISKS_MANAGE,
        PERMISSIONS.SETTINGS_DISKS_MOUNT,
        PERMISSIONS.SETTINGS_DISKS_UNMOUNT,
        PERMISSIONS.SETTINGS_DATABASES_READ,
        PERMISSIONS.SETTINGS_DATABASES_MANAGE,
        PERMISSIONS.SETTINGS_DATABASES_BACKUP,
        PERMISSIONS.SETTINGS_DATABASES_RESTORE,
        PERMISSIONS.SETTINGS_UPDATES_READ,
        PERMISSIONS.SETTINGS_UPDATES_MANAGE,
        PERMISSIONS.SETTINGS_UPDATES_APPLY,
        PERMISSIONS.NETWORK_READ,
        PERMISSIONS.NETWORK_MANAGE,
        PERMISSIONS.NETWORK_INTERFACES_READ,
        PERMISSIONS.NETWORK_INTERFACES_MANAGE,
        PERMISSIONS.NETWORK_ROUTES_READ,
        PERMISSIONS.NETWORK_ROUTES_MANAGE,
        PERMISSIONS.NETWORK_DNS_READ,
        PERMISSIONS.NETWORK_SSTP_READ,
        PERMISSIONS.NETWORK_SSTP_MANAGE,
      ])
    ) {
      const settingsChildren: NonNullable<NavItem['children']> = [];
      if (
        canAny([
          PERMISSIONS.SETTINGS_READ,
          PERMISSIONS.SETTINGS_MANAGE,
          PERMISSIONS.SETTINGS_GENERAL_READ,
          PERMISSIONS.SETTINGS_GENERAL_MANAGE,
          PERMISSIONS.SETTINGS_GENERAL_REBOOT,
          PERMISSIONS.SETTINGS_GENERAL_SHUTDOWN,
        ])
      ) {
        settingsChildren.push({
          href: '/settings/general',
          label: 'عامة',
        });
      }
      if (
        canAny([
          PERMISSIONS.SETTINGS_READ,
          PERMISSIONS.SETTINGS_MANAGE,
          PERMISSIONS.SETTINGS_DISKS_READ,
          PERMISSIONS.SETTINGS_DISKS_MANAGE,
          PERMISSIONS.SETTINGS_DISKS_MOUNT,
          PERMISSIONS.SETTINGS_DISKS_UNMOUNT,
        ])
      ) {
        settingsChildren.push({
          href: '/settings/disks',
          label: 'إدارة الأقراص',
        });
      }
      if (
        canAny([
          PERMISSIONS.SETTINGS_READ,
          PERMISSIONS.SETTINGS_MANAGE,
          PERMISSIONS.SETTINGS_DATABASES_READ,
          PERMISSIONS.SETTINGS_DATABASES_MANAGE,
          PERMISSIONS.SETTINGS_DATABASES_BACKUP,
          PERMISSIONS.SETTINGS_DATABASES_RESTORE,
        ])
      ) {
        settingsChildren.push({
          href: '/settings/databases',
          label: 'قواعد البيانات',
        });
      }
      if (
        canAny([
          PERMISSIONS.SETTINGS_READ,
          PERMISSIONS.SETTINGS_MANAGE,
          PERMISSIONS.SETTINGS_UPDATES_READ,
          PERMISSIONS.SETTINGS_UPDATES_MANAGE,
          PERMISSIONS.SETTINGS_UPDATES_APPLY,
        ])
      ) {
        settingsChildren.push({
          href: '/settings/updates',
          label: 'التحديث',
        });
      }
      if (
        canAny([
          PERMISSIONS.NETWORK_READ,
          PERMISSIONS.NETWORK_MANAGE,
          PERMISSIONS.NETWORK_INTERFACES_READ,
          PERMISSIONS.NETWORK_INTERFACES_MANAGE,
          PERMISSIONS.NETWORK_ROUTES_READ,
          PERMISSIONS.NETWORK_ROUTES_MANAGE,
          PERMISSIONS.NETWORK_DNS_READ,
          PERMISSIONS.NETWORK_SSTP_READ,
          PERMISSIONS.NETWORK_SSTP_MANAGE,
        ])
      ) {
        settingsChildren.push({
          href: '/settings/network',
          label: 'الشبكة',
        });
      }
      if (settingsChildren.length) {
        items.push({
          href: '/settings',
          label: 'الإعدادات',
          children: settingsChildren,
        });
      }
    }
    if (can(PERMISSIONS.ROLES_READ)) {
      items.push({ href: '/roles', label: 'الأدوار' });
    }
    if (can(PERMISSIONS.AUDIT_READ)) {
      items.push({ href: '/audit', label: 'سجلات التدقيق' });
    }
    return items;
  }, [can, canAny]);

  async function logout() {
    const tokens = getTokens();
    try {
      if (tokens) {
        await api('/auth/logout', {
          method: 'POST',
          body: JSON.stringify({ refreshToken: tokens.refreshToken }),
        });
      }
    } catch {
      // ignore
    }
    clearTokens();
    clearAuthUser();
    router.replace('/login');
  }

  return (
    <div className={`shell${navOpen ? ' nav-open' : ''}`}>
        <header className="shell-topbar">
          <button
            type="button"
            className="icon-btn tone-default shell-nav-toggle"
            aria-label={navOpen ? 'إغلاق القائمة' : 'فتح القائمة'}
            aria-expanded={navOpen}
            onClick={() => setNavOpen((v) => !v)}
          >
            {navOpen ? <IconClose /> : <IconMenu />}
          </button>
          <div className="shell-topbar-brand">
            {logoSrc ? (
              // eslint-disable-next-line @next/next/no-img-element
              <img src={logoSrc} alt="" className="shell-brand-logo" />
            ) : null}
            <span>{systemName}</span>
          </div>
        </header>

        <div
          className="shell-nav-backdrop"
          aria-hidden={!navOpen}
          onClick={() => setNavOpen(false)}
        />

        <aside className={`sidebar${navOpen ? ' is-open' : ''}`}>
          <div className="brand">
            <div className="brand-main">
              {logoSrc ? (
                // eslint-disable-next-line @next/next/no-img-element
                <img src={logoSrc} alt="" className="shell-brand-logo" />
              ) : null}
              <span className="brand-title">{systemName}</span>
            </div>
            <span>نظام إدارة مكتب خدمات إنترنت</span>
          </div>
          <SidebarNav
            items={navItems}
            onNavigate={() => setNavOpen(false)}
          />
          <button className="btn secondary" type="button" onClick={logout}>
            تسجيل الخروج
          </button>
        </aside>
        <main className="content content-compact">{children}</main>
    </div>
  );
}
