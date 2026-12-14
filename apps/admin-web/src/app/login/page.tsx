'use client';

import { FormEvent, useEffect, useState } from 'react';
import { useRouter } from 'next/navigation';
import { useSystemBrand } from '@/features/settings/general/components/SystemBrandProvider';
import {
  clearTokens,
  getRememberMe,
  getTokens,
  refreshSession,
  setTokens,
} from '@/lib/api';
import { clearAuthUser, setAuthUser } from '@/lib/authSession';
import type { LoginResponse } from '@isp/shared';

export default function LoginPage() {
  const router = useRouter();
  const { systemName, logoSrc } = useSystemBrand();
  const [username, setUsername] = useState('admin');
  const [password, setPassword] = useState('');
  const [rememberMe, setRememberMe] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [loading, setLoading] = useState(false);
  const [bootstrapping, setBootstrapping] = useState(true);

  /** إزالة بيانات دخلت الرابط بمحاولات GET سابقة */
  useEffect(() => {
    if (typeof window === 'undefined') return;
    if (!window.location.search) return;
    router.replace('/login');
  }, [router]);

  /** دخول تلقائي عبر refresh token إن وُجد */
  useEffect(() => {
    let cancelled = false;

    async function tryTokenLogin() {
      setRememberMe(getRememberMe());
      const existing = getTokens();
      if (!existing?.refreshToken) {
        if (!cancelled) setBootstrapping(false);
        return;
      }

      const result = await refreshSession();
      if (cancelled) return;

      if (!result?.tokens) {
        clearAuthUser();
        setBootstrapping(false);
        return;
      }

      if (result.user) {
        setAuthUser(result.user);
      }
      router.replace('/');
    }

    void tryTokenLogin();
    return () => {
      cancelled = true;
    };
  }, [router]);

  async function onSubmit(e: FormEvent<HTMLFormElement>) {
    e.preventDefault();
    setLoading(true);
    setError(null);
    try {
      const res = await fetch('/api/auth/login', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ username, password, rememberMe }),
      });
      const data = (await res.json().catch(() => null)) as
        | (LoginResponse & { message?: string | string[] })
        | null;
      if (!res.ok) {
        const message = Array.isArray(data?.message)
          ? data.message.join(', ')
          : data?.message;
        throw new Error(message ?? 'فشل تسجيل الدخول');
      }
      if (!data?.tokens) {
        throw new Error('استجابة غير صالحة من الخادم');
      }
      setTokens(data.tokens, { remember: rememberMe });
      if (data.user) setAuthUser(data.user, { remember: rememberMe });
      router.replace('/');
    } catch (err) {
      clearTokens();
      clearAuthUser();
      setError(err instanceof Error ? err.message : 'حدث خطأ');
    } finally {
      setLoading(false);
    }
  }

  const brandHeading = (
    <div className="login-brand-heading">
      {logoSrc ? (
        // eslint-disable-next-line @next/next/no-img-element
        <img src={logoSrc} alt="" className="login-brand-logo" />
      ) : null}
      <h1>{systemName}</h1>
    </div>
  );

  if (bootstrapping) {
    return (
      <div className="login-wrap">
        <div className="login-card">
          {brandHeading}
          <p>جاري التحقق من الجلسة…</p>
        </div>
      </div>
    );
  }

  return (
    <div className="login-wrap">
      <div className="login-card">
        {brandHeading}
        <p>تسجيل الدخول إلى لوحة الإدارة</p>
        {error ? <div className="error">{error}</div> : null}
        <form
          className="form"
          method="post"
          action="/login"
          onSubmit={onSubmit}
        >
          <label>
            اسم المستخدم
            <input
              value={username}
              onChange={(e) => setUsername(e.target.value)}
              autoComplete="username"
              name="username"
              required
            />
          </label>
          <label>
            كلمة المرور
            <input
              type="password"
              value={password}
              onChange={(e) => setPassword(e.target.value)}
              autoComplete="current-password"
              name="password"
              required
            />
          </label>
          <label className="check-row">
            <input
              type="checkbox"
              checked={rememberMe}
              onChange={(e) => setRememberMe(e.target.checked)}
              name="rememberMe"
            />
            تذكرني 
          </label>
          <button className="btn" type="submit" disabled={loading}>
            {loading ? 'جاري الدخول...' : 'دخول'}
          </button>
        </form>
      </div>
    </div>
  );
}
