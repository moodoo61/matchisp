/**
 * نفس الأصل عبر Next rewrite إلى Nest.
 * لا تعتمد على IP ثابت في المتصفح — يعمل مع localhost والدومين.
 */
export function getApiBase(): string {
  return '';
}

export type Tokens = {
  accessToken: string;
  refreshToken: string;
};

export type TokenPersistOptions = {
  remember?: boolean;
};

const ACCESS_KEY = 'isp_access_token';
const REFRESH_KEY = 'isp_refresh_token';
const REMEMBER_KEY = 'isp_remember_me';

function tokenStores(): Storage[] {
  if (typeof window === 'undefined') return [];
  return [localStorage, sessionStorage];
}

function preferredStore(remember: boolean): Storage {
  return remember ? localStorage : sessionStorage;
}

function otherStore(remember: boolean): Storage {
  return remember ? sessionStorage : localStorage;
}

/** هل الجلسة محفوظة عبر تذكرني (localStorage) */
export function getRememberMe(): boolean {
  if (typeof window === 'undefined') return true;
  const flag = localStorage.getItem(REMEMBER_KEY);
  if (flag === '0') return false;
  if (flag === '1') return true;
  // توافق مع جلسات قديمة كانت في localStorage فقط
  if (localStorage.getItem(REFRESH_KEY)) return true;
  if (sessionStorage.getItem(REFRESH_KEY)) return false;
  return true;
}

export function getTokens(): Tokens | null {
  if (typeof window === 'undefined') return null;
  for (const store of tokenStores()) {
    const accessToken = store.getItem(ACCESS_KEY);
    const refreshToken = store.getItem(REFRESH_KEY);
    if (accessToken && refreshToken) {
      return { accessToken, refreshToken };
    }
  }
  return null;
}

export function setTokens(
  tokens: Tokens,
  options?: TokenPersistOptions,
) {
  const remember =
    options?.remember !== undefined ? options.remember : getRememberMe();
  const store = preferredStore(remember);
  const other = otherStore(remember);

  store.setItem(ACCESS_KEY, tokens.accessToken);
  store.setItem(REFRESH_KEY, tokens.refreshToken);
  other.removeItem(ACCESS_KEY);
  other.removeItem(REFRESH_KEY);

  if (remember) {
    localStorage.setItem(REMEMBER_KEY, '1');
  } else {
    localStorage.setItem(REMEMBER_KEY, '0');
    sessionStorage.removeItem(REMEMBER_KEY);
  }
}

export function clearTokens() {
  for (const store of tokenStores()) {
    store.removeItem(ACCESS_KEY);
    store.removeItem(REFRESH_KEY);
  }
  if (typeof window !== 'undefined') {
    localStorage.removeItem(REMEMBER_KEY);
  }
}

/** تجديد الجلسة عبر refresh token — يُستخدم من صفحة الدخول وapi() */
export async function refreshSession(): Promise<{
  tokens: Tokens;
  user?: import('@isp/shared').AuthUser;
} | null> {
  const current = getTokens();
  if (!current) return null;
  const res = await fetch(`${getApiBase()}/api/auth/refresh`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ refreshToken: current.refreshToken }),
  });
  if (!res.ok) {
    clearTokens();
    return null;
  }
  const data = (await res.json()) as {
    tokens: Tokens;
    user?: import('@isp/shared').AuthUser;
  };
  setTokens(data.tokens);
  return data;
}

async function refreshAccess(): Promise<Tokens | null> {
  const result = await refreshSession();
  return result?.tokens ?? null;
}

export async function api<T>(
  path: string,
  options: RequestInit = {},
  retry = true,
): Promise<T> {
  const tokens = getTokens();
  const headers = new Headers(options.headers);
  headers.set('Content-Type', 'application/json');
  if (tokens?.accessToken) {
    headers.set('Authorization', `Bearer ${tokens.accessToken}`);
  }

  const res = await fetch(`${getApiBase()}/api${path}`, {
    ...options,
    headers,
  });

  if (res.status === 401 && retry) {
    const refreshed = await refreshAccess();
    if (refreshed) {
      return api<T>(path, options, false);
    }
    if (typeof window !== 'undefined') {
      window.location.href = '/login';
    }
    throw new Error('غير مصرح');
  }

  if (!res.ok) {
    const body = (await res.json().catch(() => null)) as {
      message?: string | string[];
    } | null;
    const message = Array.isArray(body?.message)
      ? body.message.join(', ')
      : body?.message;
    throw new Error(message ?? `خطأ ${res.status}`);
  }

  if (res.status === 204) {
    return undefined as T;
  }

  return (await res.json()) as T;
}

/** رفع ملف multipart دون Content-Type: application/json */
export async function apiUpload<T>(
  path: string,
  file: File,
  fieldName = 'file',
  retry = true,
): Promise<T> {
  const tokens = getTokens();
  const body = new FormData();
  body.append(fieldName, file);

  const headers = new Headers();
  if (tokens?.accessToken) {
    headers.set('Authorization', `Bearer ${tokens.accessToken}`);
  }

  const res = await fetch(`${getApiBase()}/api${path}`, {
    method: 'POST',
    headers,
    body,
  });

  if (res.status === 401 && retry) {
    const refreshed = await refreshAccess();
    if (refreshed) {
      return apiUpload<T>(path, file, fieldName, false);
    }
    if (typeof window !== 'undefined') {
      window.location.href = '/login';
    }
    throw new Error('غير مصرح');
  }

  if (!res.ok) {
    const data = (await res.json().catch(() => null)) as {
      message?: string | string[];
    } | null;
    const message = Array.isArray(data?.message)
      ? data.message.join(', ')
      : data?.message;
    throw new Error(message ?? `خطأ ${res.status}`);
  }

  return (await res.json()) as T;
}

/** @deprecated استخدم getApiBase() — الإبقاء للتوافق */
export const API_URL = '';
