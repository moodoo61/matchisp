'use client';

import Link from 'next/link';
import { FormEvent, useEffect, useState } from 'react';
import { PERMISSIONS } from '@isp/shared';
import {
  PUBLIC_LOGIN_ENDPOINTS,
  getLoginBrand,
  updateLoginBrand,
  uploadLoginBrandFile,
} from '@/features/page_management/api';
import type { LoginBrandSettings } from '@/features/page_management/types';
import { usePermissions } from '@/lib/usePermissions';
import {
  CompactLogoUpload,
  CopyApiIcon,
  TaskCard,
  notifyMutation,
  useToast,
} from '@/shared/ui';

/** بطاقة العلامة — أول خيارات صفحة الدخول العامة */
export function LoginBrandCard() {
  const toast = useToast();
  const [settings, setSettings] = useState<LoginBrandSettings | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  const { can } = usePermissions();
  const canRead = can(PERMISSIONS.PAGE_LOGIN_BRAND_READ);
  const canUpdate = can(PERMISSIONS.PAGE_LOGIN_BRAND_UPDATE);

  async function reload() {
    try {
      setSettings(await getLoginBrand());
      setError(null);
    } catch (err) {
      setError(err instanceof Error ? err.message : 'خطأ');
    }
  }

  useEffect(() => {
    reload();
  }, []);

  if (!canRead) return null;

  async function submit(e: FormEvent) {
    e.preventDefault();
    if (!settings || !canUpdate) return;
    setBusy(true);
    try {
      await notifyMutation(
        toast,
        () =>
          updateLoginBrand({
            useCustom: settings.useCustom,
            name: settings.name,
            logoUrl: settings.logoUrl,
          }),
        { success: 'تم حفظ إعدادات العلامة' },
      );
      await reload();
    } catch {
      // notifyMutation
    } finally {
      setBusy(false);
    }
  }

  function setUseCustom(next: boolean) {
    setSettings((prev) => {
      if (!prev) return prev;
      if (!next) {
        return { ...prev, useCustom: false };
      }
      return {
        ...prev,
        useCustom: true,
        name: prev.name.trim() || prev.general.brandName,
        logoUrl: prev.logoUrl.trim() || prev.general.brandLogoUrl,
      };
    });
  }

  const useCustom = !!settings?.useCustom;
  const nameValue = useCustom
    ? (settings?.name ?? '')
    : (settings?.general.brandName ?? '');
  const logoValue = useCustom
    ? (settings?.logoUrl ?? '')
    : (settings?.general.brandLogoUrl ?? '');
  const logoPreview = useCustom
    ? settings?.logoAbsoluteUrl || settings?.logoUrl || ''
    : settings?.general.brandLogoAbsoluteUrl ||
      settings?.general.brandLogoUrl ||
      '';

  return (
    <>
      {error ? <div className="error">{error}</div> : null}
      <TaskCard
        title="العلامة"
        actions={<CopyApiIcon path={PUBLIC_LOGIN_ENDPOINTS.brand} />}
      >
        {!settings ? (
          <p className="muted">جاري التحميل…</p>
        ) : (
          <form className="login-brand-form" onSubmit={submit}>
            <div className="login-brand-source">
              <label className="check-row">
                <input
                  type="checkbox"
                  checked={useCustom}
                  onChange={(e) => setUseCustom(e.target.checked)}
                  disabled={!canUpdate || busy}
                />
                تخصيص مستقل
              </label>
              {!useCustom ? (
                <Link href="/settings/general" className="login-brand-link">
                  الإعدادات العامة
                </Link>
              ) : null}
            </div>

            <div className="login-brand-fields">
              <label className="login-brand-logo-field">
                الشعار
                {useCustom && canUpdate ? (
                  <CompactLogoUpload
                    value={logoValue}
                    previewUrl={logoPreview}
                    disabled={busy}
                    onUploaded={(url) =>
                      setSettings((prev) =>
                        prev
                          ? {
                              ...prev,
                              logoUrl: url,
                              logoAbsoluteUrl: url,
                            }
                          : prev,
                      )
                    }
                    onUpload={async (file) => {
                      const res = await uploadLoginBrandFile(file);
                      return res.logoUrl;
                    }}
                  />
                ) : logoPreview ? (
                  <span className="general-logo-box">
                    {/* eslint-disable-next-line @next/next/no-img-element */}
                    <img
                      src={logoPreview}
                      alt=""
                      className="general-logo-thumb"
                    />
                  </span>
                ) : (
                  <span className="muted">لا يوجد شعار</span>
                )}
              </label>

              <div className="login-brand-name-field">
                <span>الاسم</span>
                <div className="login-brand-name-row">
                  <input
                    type="text"
                    value={nameValue}
                    onChange={(e) =>
                      setSettings((prev) =>
                        prev ? { ...prev, name: e.target.value } : prev,
                      )
                    }
                    maxLength={120}
                    disabled={!canUpdate || !useCustom || busy}
                  />
                  {canUpdate ? (
                    <button className="btn" type="submit" disabled={busy}>
                      حفظ
                    </button>
                  ) : null}
                </div>
              </div>
            </div>
          </form>
        )}
      </TaskCard>
    </>
  );
}
