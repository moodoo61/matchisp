'use client';

import { useCallback, useEffect, useState, type ReactNode } from 'react';
import Link from 'next/link';
import { PERMISSIONS } from '@isp/shared';
import {
  getViewingPageSettings,
  updateViewingPageSettings,
} from '@/features/live/client_live/api';
import type { ViewingPageSettings } from '@/features/live/client_live/types';
import { ViewingReportsEnableRow } from '@/features/live/viewing_reports/components/ViewingReportsEnableRow';
import { usePermissions } from '@/lib/usePermissions';
import {
  CardEnableToggle,
  IconCalendar,
  IconEdit,
  IconEye,
  IconImage,
  IconMonitor,
  IconPlay,
  IconQuote,
  IconSave,
  IconShield,
  IconSourceFFpass,
  IconTag,
  IconType,
  TaskCard,
  notifyMutation,
  useToast,
} from '@/shared/ui';

const EMPTY: ViewingPageSettings = {
  enabled: true,
  brandTitle: '',
  brandLogoUrl: '',
  brandLogoAbsoluteUrl: null,
  showBrandTitle: true,
  showBrandLogo: true,
  brandSubtitle: 'LIVE • HD',
  showBrandSubtitle: true,
  liveBadgeText: 'بث مباشر',
  showLiveBadge: true,
  pageTitle: '',
  tagline: '',
  showMatchSchedule: true,
  autoplayOnEnter: false,
  jwtPlaybackEnabled: false,
  playerTsEnabled: true,
  playerHlsEnabled: true,
};

type VisibilityKey =
  | 'showBrandTitle'
  | 'showBrandLogo'
  | 'showBrandSubtitle'
  | 'showLiveBadge'
  | 'showMatchSchedule'
  | 'autoplayOnEnter'
  | 'jwtPlaybackEnabled'
  | 'playerTsEnabled'
  | 'playerHlsEnabled';

function SettingsLabel({
  icon,
  children,
}: {
  icon: ReactNode;
  children: ReactNode;
}) {
  return (
    <span className="viewing-settings-label">
      <span className="viewing-settings-icon" aria-hidden>
        {icon}
      </span>
      {children}
    </span>
  );
}

/** أزرار الصف (LTR ثابت): تفعيل ثم تعديل/معاينة — نفس العمود في كل الصفوف */
function SettingsActions({
  toggle,
  extra,
}: {
  toggle: ReactNode;
  extra?: ReactNode;
}) {
  return (
    <div className="viewing-settings-actions">
      <span className="viewing-settings-action-slot">{toggle}</span>
      <span className="viewing-settings-action-slot">
        {extra ?? <span className="viewing-settings-action-placeholder" />}
      </span>
    </div>
  );
}

/** بطاقة إعدادات صفحة بث العميل */
export function ViewingPageSettingsCard() {
  const { can } = usePermissions();
  const canRead = can(PERMISSIONS.LIVE_VIEWING_PAGE_READ);
  const canUpdate = can(PERMISSIONS.LIVE_VIEWING_PAGE_UPDATE);
  const canToggle = can(PERMISSIONS.LIVE_VIEWING_PAGE_TOGGLE);
  const toast = useToast();
  const [form, setForm] = useState<ViewingPageSettings>(EMPTY);
  const [loaded, setLoaded] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  const [busyKey, setBusyKey] = useState<VisibilityKey | null>(null);

  const reload = useCallback(async () => {
    try {
      const next = await getViewingPageSettings();
      setForm(next);
      setLoaded(true);
      setError(null);
    } catch (err) {
      setError(err instanceof Error ? err.message : 'تعذر جلب الإعدادات');
    }
  }, []);

  useEffect(() => {
    if (!canRead) return;
    void reload();
  }, [canRead, reload]);

  const togglePageEnabled = async () => {
    if (!canToggle || busy) return;
    const nextEnabled = !form.enabled;
    setBusy(true);
    try {
      const next = await notifyMutation(
        toast,
        () => updateViewingPageSettings({ enabled: nextEnabled }),
        {
          success: nextEnabled
            ? 'تم تفعيل الصفحة العامة'
            : 'تم إيقاف الصفحة العامة',
        },
      );
      setForm(next);
    } catch {
      /* toast */
    } finally {
      setBusy(false);
    }
  };

  const toggleVisibility = async (
    key: VisibilityKey,
    labels: [string, string],
  ) => {
    if (!canUpdate || busy) return;
    const nextValue = !form[key];
    setBusy(true);
    setBusyKey(key);
    try {
      const next = await notifyMutation(
        toast,
        () => updateViewingPageSettings({ [key]: nextValue }),
        {
          success: nextValue ? labels[0] : labels[1],
        },
      );
      setForm(next);
    } catch {
      /* toast */
    } finally {
      setBusy(false);
      setBusyKey(null);
    }
  };

  const saveTexts = async () => {
    if (!canUpdate || busy) return;
    setBusy(true);
    try {
      const next = await notifyMutation(
        toast,
        () =>
          updateViewingPageSettings({
            brandSubtitle: form.brandSubtitle.trim(),
            liveBadgeText: form.liveBadgeText.trim(),
          }),
        { success: 'تم حفظ عبارات الترويسة' },
      );
      setForm(next);
    } catch {
      /* toast */
    } finally {
      setBusy(false);
    }
  };

  if (!canRead) return null;

  const brandLogoSrc =
    form.brandLogoAbsoluteUrl || form.brandLogoUrl || null;

  return (
    <TaskCard title="إعدادات">
      {error ? <p className="error">{error}</p> : null}
      {!loaded && !error ? <p className="muted">جاري التحميل…</p> : null}
      {loaded ? (
        <div className="viewing-settings-form">
          <fieldset className="viewing-settings-group">
            <legend>الصفحة</legend>
            <div className="viewing-settings-row">
              <SettingsLabel icon={<IconMonitor />}>
                الحالة
                <span
                  className={`badge ${form.enabled ? 'ok' : 'off'}`}
                >
                  {form.enabled ? 'مفعّلة' : 'متوقفة'}
                </span>
              </SettingsLabel>
              <span className="viewing-settings-meta" />
              <SettingsActions
                toggle={
                  canToggle ? (
                    <CardEnableToggle
                      enabled={form.enabled}
                      busy={busy && busyKey === null}
                      onToggle={() => void togglePageEnabled()}
                    />
                  ) : (
                    <span className="muted">
                      {form.enabled ? 'مفعّلة' : 'متوقفة'}
                    </span>
                  )
                }
                extra={
                  <a
                    className="icon-btn tone-default viewing-preview-link"
                    href="/client-live"
                    target="_blank"
                    rel="noreferrer"
                    title="معاينة"
                    aria-label="معاينة"
                  >
                    <IconEye />
                  </a>
                }
              />
            </div>
          </fieldset>

          <fieldset className="viewing-settings-group">
            <legend>المحتويات</legend>

            <div className="viewing-settings-row">
              <SettingsLabel icon={<IconImage />}>الشعار</SettingsLabel>
              <span className="viewing-settings-meta">
                {brandLogoSrc ? (
                  <span className="viewing-settings-logo-box">
                    {/* eslint-disable-next-line @next/next/no-img-element */}
                    <img
                      className="viewing-settings-logo"
                      src={brandLogoSrc}
                      alt=""
                    />
                  </span>
                ) : (
                  <span className="muted">—</span>
                )}
              </span>
              <SettingsActions
                toggle={
                  canUpdate ? (
                    <CardEnableToggle
                      enabled={form.showBrandLogo}
                      busy={busyKey === 'showBrandLogo'}
                      onToggle={() =>
                        void toggleVisibility('showBrandLogo', [
                          'تم إظهار الشعار',
                          'تم إخفاء الشعار',
                        ])
                      }
                    />
                  ) : (
                    <span className="muted">
                      {form.showBrandLogo ? 'ظاهر' : 'مخفي'}
                    </span>
                  )
                }
                extra={
                  <Link
                    href="/settings/general"
                    className="icon-btn tone-default"
                    title="تعديل من الإعدادات العامة"
                    aria-label="تعديل الشعار من الإعدادات العامة"
                  >
                    <IconEdit />
                  </Link>
                }
              />
            </div>

            <div className="viewing-settings-row">
              <SettingsLabel icon={<IconType />}>الاسم</SettingsLabel>
              <span className="viewing-settings-meta viewing-settings-value">
                {form.brandTitle.trim() || '—'}
              </span>
              <SettingsActions
                toggle={
                  canUpdate ? (
                    <CardEnableToggle
                      enabled={form.showBrandTitle}
                      busy={busyKey === 'showBrandTitle'}
                      onToggle={() =>
                        void toggleVisibility('showBrandTitle', [
                          'تم إظهار الاسم',
                          'تم إخفاء الاسم',
                        ])
                      }
                    />
                  ) : (
                    <span className="muted">
                      {form.showBrandTitle ? 'ظاهر' : 'مخفي'}
                    </span>
                  )
                }
                extra={
                  <Link
                    href="/settings/general"
                    className="icon-btn tone-default"
                    title="تعديل من الإعدادات العامة"
                    aria-label="تعديل الاسم من الإعدادات العامة"
                  >
                    <IconEdit />
                  </Link>
                }
              />
            </div>

            <div className="viewing-settings-row">
              <SettingsLabel icon={<IconQuote />}>العبارة</SettingsLabel>
              <span className="viewing-settings-meta">
                <input
                  className="viewing-settings-input"
                  value={form.brandSubtitle}
                  disabled={!canUpdate || busy}
                  maxLength={80}
                  placeholder="LIVE • HD"
                  dir="ltr"
                  onChange={(e) =>
                    setForm((prev) => ({
                      ...prev,
                      brandSubtitle: e.target.value,
                    }))
                  }
                />
              </span>
              <SettingsActions
                toggle={
                  canUpdate ? (
                    <CardEnableToggle
                      enabled={form.showBrandSubtitle}
                      busy={busyKey === 'showBrandSubtitle'}
                      onToggle={() =>
                        void toggleVisibility('showBrandSubtitle', [
                          'تم إظهار العبارة',
                          'تم إخفاء العبارة',
                        ])
                      }
                    />
                  ) : (
                    <span className="muted">
                      {form.showBrandSubtitle ? 'ظاهر' : 'مخفي'}
                    </span>
                  )
                }
              />
            </div>

            <div className="viewing-settings-row">
              <SettingsLabel icon={<IconTag />}>شارة البث</SettingsLabel>
              <span className="viewing-settings-meta viewing-settings-meta-save">
                <input
                  className="viewing-settings-input"
                  value={form.liveBadgeText}
                  disabled={!canUpdate || busy}
                  maxLength={40}
                  placeholder="بث مباشر"
                  onChange={(e) =>
                    setForm((prev) => ({
                      ...prev,
                      liveBadgeText: e.target.value,
                    }))
                  }
                />
                {canUpdate ? (
                  <button
                    className="btn"
                    type="button"
                    disabled={busy || !loaded}
                    onClick={() => void saveTexts()}
                  >
                    <IconSave />
                    حفظ
                  </button>
                ) : null}
              </span>
              <SettingsActions
                toggle={
                  canUpdate ? (
                    <CardEnableToggle
                      enabled={form.showLiveBadge}
                      busy={busyKey === 'showLiveBadge'}
                      onToggle={() =>
                        void toggleVisibility('showLiveBadge', [
                          'تم إظهار شارة البث',
                          'تم إخفاء شارة البث',
                        ])
                      }
                    />
                  ) : (
                    <span className="muted">
                      {form.showLiveBadge ? 'ظاهر' : 'مخفي'}
                    </span>
                  )
                }
              />
            </div>
          </fieldset>

          <fieldset className="viewing-settings-group">
            <legend>العرض</legend>
            <div className="viewing-settings-row">
              <SettingsLabel icon={<IconCalendar />}>
                جدول المباريات
              </SettingsLabel>
              <span className="viewing-settings-meta" />
              <SettingsActions
                toggle={
                  canUpdate ? (
                    <CardEnableToggle
                      enabled={form.showMatchSchedule}
                      busy={busyKey === 'showMatchSchedule'}
                      onToggle={() =>
                        void toggleVisibility('showMatchSchedule', [
                          'تم إظهار جدول المباريات',
                          'تم إخفاء جدول المباريات',
                        ])
                      }
                    />
                  ) : (
                    <span className="muted">
                      {form.showMatchSchedule ? 'ظاهر' : 'مخفي'}
                    </span>
                  )
                }
              />
            </div>
          </fieldset>

          <fieldset className="viewing-settings-group">
            <legend>المشغّل</legend>
            <div className="viewing-settings-row">
              <SettingsLabel icon={<IconPlay />}>التشغيل التلقائي</SettingsLabel>
              <span className="viewing-settings-meta" />
              <SettingsActions
                toggle={
                  canUpdate ? (
                    <CardEnableToggle
                      enabled={form.autoplayOnEnter}
                      busy={busyKey === 'autoplayOnEnter'}
                      onToggle={() =>
                        void toggleVisibility('autoplayOnEnter', [
                          'تم السماح بالتشغيل التلقائي',
                          'تم منع التشغيل التلقائي',
                        ])
                      }
                    />
                  ) : (
                    <span className="muted">
                      {form.autoplayOnEnter ? 'مسموح' : 'ممنوع'}
                    </span>
                  )
                }
              />
            </div>

            <div className="viewing-settings-row">
              <SettingsLabel icon={<IconSourceFFpass />}>مشغّل TS</SettingsLabel>
              <span className="viewing-settings-meta" />
              <SettingsActions
                toggle={
                  canUpdate ? (
                    <CardEnableToggle
                      enabled={form.playerTsEnabled}
                      busy={busyKey === 'playerTsEnabled'}
                      onToggle={() =>
                        void toggleVisibility('playerTsEnabled', [
                          'تم تفعيل مشغّل TS',
                          'تم تعطيل مشغّل TS',
                        ])
                      }
                    />
                  ) : (
                    <span className="muted">
                      {form.playerTsEnabled ? 'مفعّل' : 'معطّل'}
                    </span>
                  )
                }
              />
            </div>

            <div className="viewing-settings-row">
              <SettingsLabel icon={<IconSourceFFpass />}>مشغّل HLS</SettingsLabel>
              <span className="viewing-settings-meta" />
              <SettingsActions
                toggle={
                  canUpdate ? (
                    <CardEnableToggle
                      enabled={form.playerHlsEnabled}
                      busy={busyKey === 'playerHlsEnabled'}
                      onToggle={() =>
                        void toggleVisibility('playerHlsEnabled', [
                          'تم تفعيل مشغّل HLS',
                          'تم تعطيل مشغّل HLS',
                        ])
                      }
                    />
                  ) : (
                    <span className="muted">
                      {form.playerHlsEnabled ? 'مفعّل' : 'معطّل'}
                    </span>
                  )
                }
              />
            </div>
          </fieldset>

          <fieldset className="viewing-settings-group">
            <legend>الحماية والتقارير</legend>
            <div className="viewing-settings-row">
              <SettingsLabel icon={<IconShield />}>حماية الروابط</SettingsLabel>
              <span className="viewing-settings-meta" />
              <SettingsActions
                toggle={
                  canUpdate ? (
                    <CardEnableToggle
                      enabled={form.jwtPlaybackEnabled}
                      busy={busyKey === 'jwtPlaybackEnabled'}
                      onToggle={() =>
                        void toggleVisibility('jwtPlaybackEnabled', [
                          'تم تفعيل حماية الروابط',
                          'تم تعطيل حماية الروابط',
                        ])
                      }
                    />
                  ) : (
                    <span className="muted">
                      {form.jwtPlaybackEnabled ? 'مفعّل' : 'معطّل'}
                    </span>
                  )
                }
              />
            </div>

            <ViewingReportsEnableRow />
          </fieldset>

          {!canUpdate && !canToggle ? (
            <p className="muted">عرض فقط — لا صلاحية تعديل</p>
          ) : null}
        </div>
      ) : null}
    </TaskCard>
  );
}
