export const ANDROID_PUSH_EVENT_KEYS = [
  'on_network',
  'switch_user',
  'disconnect',
] as const;

export type AndroidPushEventKey = (typeof ANDROID_PUSH_EVENT_KEYS)[number];

export const ANDROID_PUSH_EVENT_DEFAULTS: Record<
  AndroidPushEventKey,
  { title: string; body: string }
> = {
  on_network: {
    title: 'شبكة {brand}',
    body: 'أنت متصل بشبكة {brand}، يرجى تسجيل الدخول',
  },
  switch_user: {
    title: 'تبديل مستخدم',
    body: 'تم تسجيل الخروج. يمكنك إدخال مستخدم أو كرت آخر على شبكة {brand}.',
  },
  disconnect: {
    title: 'إلى اللقاء',
    body: 'شكراً لاستخدامك شبكتنا، ننتظر عودتك',
  },
};

export function fillBrand(text: string, brandName: string): string {
  const brand = brandName.trim() || 'Match';
  return text.replace(/\{brand\}/g, brand);
}
