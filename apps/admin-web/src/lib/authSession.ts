/**
 * جلسة المستخدم وصلاحياته في المتصفح.
 * تتبع نفس مخزن «تذكرني» المستخدم للتوكنات.
 */
import type { AuthUser } from '@isp/shared';
import { getRememberMe } from '@/lib/api';

const USER_KEY = 'isp_auth_user';
/** يُبث عند تغيّر المستخدم المخزَّن حتى تُحدَّث الصلاحيات في الواجهة */
export const AUTH_USER_CHANGED_EVENT = 'isp-auth-user-changed';

function emitAuthUserChanged() {
  if (typeof window === 'undefined') return;
  window.dispatchEvent(new Event(AUTH_USER_CHANGED_EVENT));
}

function stores(): Storage[] {
  if (typeof window === 'undefined') return [];
  return [localStorage, sessionStorage];
}

export function getAuthUser(): AuthUser | null {
  if (typeof window === 'undefined') return null;
  for (const store of stores()) {
    const raw = store.getItem(USER_KEY);
    if (!raw) continue;
    try {
      return JSON.parse(raw) as AuthUser;
    } catch {
      store.removeItem(USER_KEY);
    }
  }
  return null;
}

export function setAuthUser(
  user: AuthUser,
  options?: { remember?: boolean },
) {
  const remember =
    options?.remember !== undefined ? options.remember : getRememberMe();
  const primary = remember ? localStorage : sessionStorage;
  const secondary = remember ? sessionStorage : localStorage;
  primary.setItem(USER_KEY, JSON.stringify(user));
  secondary.removeItem(USER_KEY);
  emitAuthUserChanged();
}

export function clearAuthUser() {
  for (const store of stores()) {
    store.removeItem(USER_KEY);
  }
  emitAuthUserChanged();
}

export function getUserPermissions(): string[] {
  return getAuthUser()?.permissions ?? [];
}
