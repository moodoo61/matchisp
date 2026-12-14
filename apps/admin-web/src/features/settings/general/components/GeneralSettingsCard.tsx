'use client';

import { useCallback, useEffect, useState, type FormEvent } from 'react';
import { PERMISSIONS } from '@isp/shared';
import {
  getGeneralSettings,
  updateGeneralSettings,
  uploadGeneralBrandLogo,
  uploadGeneralLogo,
} from '@/features/settings/general/api';
import { GeneralFontSelect } from '@/features/settings/general/components/GeneralFontSelect';
import { useSystemBrand } from '@/features/settings/general/components/SystemBrandProvider';
import { applyUiFont } from '@/features/settings/general/lib/apply-ui-font';
import type { GeneralSettings } from '@/features/settings/general/types';
import { usePermissions } from '@/lib/usePermissions';
import {
  CompactLogoUpload,
  TaskCard,
  notifyMutation,
  useToast,
} from '@/shared/ui';

export function GeneralSettingsCard() {
  const { can } = usePermissions();
  const canRead = can(PERMISSIONS.SETTINGS_GENERAL_READ);
  const canManage = can(PERMISSIONS.SETTINGS_GENERAL_MANAGE);
  const toast = useToast();
  const { refresh: refreshBrand } = useSystemBrand();

  const [data, setData] = useState<GeneralSettings | null>(null);
  const [systemName, setSystemName] = useState('');
  const [logoUrl, setLogoUrl] = useState('');
  const [brandName, setBrandName] = useState('');
  const [brandLogoUrl, setBrandLogoUrl] = useState('');
  const [uiFontId, setUiFontId] = useState('ibm-plex-sans-arabic');
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  const reload = useCallback(async () => {
    setBusy(true);
    try {
      const row = await getGeneralSettings();
      setData(row);
      setSystemName(row.systemName);
      setLogoUrl(row.logoUrl);
      setBrandName(row.brandName);
      setBrandLogoUrl(row.brandLogoUrl);
      setUiFontId(row.uiFontId);
      applyUiFont({
        family: row.uiFontFamily,
        faces: row.uiFontFaces,
      });
      setError(null);
    } catch (err) {
      setError(err instanceof Error ? err.message : 'تعذر جلب الإعدادات العامة');
    } finally {
      setBusy(false);
    }
  }, []);

  useEffect(() => {
    if (!canRead) return;
    void reload();
  }, [canRead, reload]);

  async function onSubmit(e: FormEvent) {
    e.preventDefault();
    if (!canManage) return;
    try {
      const saved = await notifyMutation(
        toast,
        () =>
          updateGeneralSettings({
            systemName: systemName.trim(),
            logoUrl: logoUrl.trim(),
            brandName: brandName.trim(),
            brandLogoUrl: brandLogoUrl.trim(),
            uiFontId,
          }),
        {
          success: 'تم حفظ الإعدادات العامة',
          error: 'تعذر حفظ الإعدادات',
        },
      );
      applyUiFont({
        family: saved.uiFontFamily,
        faces: saved.uiFontFaces,
      });
      await refreshBrand();
      await reload();
    } catch {
      // أُبلِغ عبر toast
    }
  }

  if (!canRead) return null;

  return (
    <TaskCard
      title="البيانات العامة"
      footer={
        canManage && data ? (
          <button
            className="btn"
            type="submit"
            form="general-settings-form"
            disabled={busy}
          >
            حفظ
          </button>
        ) : undefined
      }
    >
      {error ? <p className="error">{error}</p> : null}
      {!data && !error ? <p className="muted">جاري التحميل…</p> : null}
      {data ? (
        <form
          id="general-settings-form"
          className="form form-full general-settings-form"
          onSubmit={onSubmit}
        >
          <div className="general-settings-row">
            <label>
              اسم النظام
              <input
                value={systemName}
                onChange={(e) => setSystemName(e.target.value)}
                minLength={2}
                maxLength={120}
                required
                disabled={!canManage || busy}
              />
            </label>
            <label>
              الشعار
              {canManage ? (
                <CompactLogoUpload
                  value={logoUrl}
                  previewUrl={data.logoAbsoluteUrl || logoUrl}
                  disabled={busy}
                  onUploaded={(url) => {
                    setLogoUrl(url);
                    setData((prev) =>
                      prev
                        ? { ...prev, logoUrl: url, logoAbsoluteUrl: url }
                        : prev,
                    );
                    void refreshBrand();
                  }}
                  onUpload={uploadGeneralLogo}
                />
              ) : logoUrl ? (
                <span className="general-logo-box">
                  {/* eslint-disable-next-line @next/next/no-img-element */}
                  <img
                    src={data.logoAbsoluteUrl || logoUrl}
                    alt="شعار النظام"
                    className="general-logo-thumb"
                  />
                </span>
              ) : (
                <p className="muted">لا يوجد شعار</p>
              )}
            </label>
          </div>

          <div className="general-settings-row">
            <label>
              اسم العلامة
              <input
                value={brandName}
                onChange={(e) => setBrandName(e.target.value)}
                maxLength={120}
                disabled={!canManage || busy}
              />
            </label>
            <label>
              شعار العلامة
              {canManage ? (
                <CompactLogoUpload
                  value={brandLogoUrl}
                  previewUrl={data.brandLogoAbsoluteUrl || brandLogoUrl}
                  disabled={busy}
                  onUploaded={(url) => {
                    setBrandLogoUrl(url);
                    setData((prev) =>
                      prev
                        ? {
                            ...prev,
                            brandLogoUrl: url,
                            brandLogoAbsoluteUrl: url,
                          }
                        : prev,
                    );
                  }}
                  onUpload={uploadGeneralBrandLogo}
                />
              ) : brandLogoUrl ? (
                <span className="general-logo-box">
                  {/* eslint-disable-next-line @next/next/no-img-element */}
                  <img
                    src={data.brandLogoAbsoluteUrl || brandLogoUrl}
                    alt="شعار العلامة"
                    className="general-logo-thumb"
                  />
                </span>
              ) : (
                <p className="muted">لا يوجد شعار</p>
              )}
            </label>
          </div>

          <label className="general-font-field">
            خط الواجهة
            {canManage ? (
              <GeneralFontSelect
                value={uiFontId}
                disabled={busy}
                onChange={setUiFontId}
                onLocalReadyChange={(fontId, ready) => {
                  setData((prev) =>
                    prev && prev.uiFontId === fontId
                      ? { ...prev, uiFontLocalReady: ready }
                      : prev,
                  );
                }}
              />
            ) : (
              <p className="muted">
                {data.uiFontFamily}
                {data.uiFontLocalReady ? ' (محلي)' : ' (غير منزّل)'}
              </p>
            )}
          </label>
        </form>
      ) : null}
    </TaskCard>
  );
}
