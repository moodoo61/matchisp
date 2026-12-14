/** يحدّث عنوان تبويب المتصفح وfavicon من إعدادات النظام */

export function applyBrowserTitle(title: string) {
  if (typeof document === 'undefined') return;
  const next = title.trim();
  if (!next) return;
  if (document.title !== next) {
    document.title = next;
  }
}

export function applyBrowserFavicon(href: string | null) {
  if (typeof document === 'undefined') return;
  const head = document.head;
  head
    .querySelectorAll('link[data-system-brand-icon="1"]')
    .forEach((el) => el.remove());

  if (!href?.trim()) return;

  const url = href.trim();
  const rels = ['icon', 'shortcut icon', 'apple-touch-icon'] as const;
  for (const rel of rels) {
    const link = document.createElement('link');
    link.rel = rel;
    link.href = url;
    link.setAttribute('data-system-brand-icon', '1');
    if (rel === 'icon') {
      link.type = guessIconType(url);
    }
    head.appendChild(link);
  }
}

function guessIconType(url: string): string {
  const lower = url.split('?')[0]?.toLowerCase() ?? '';
  if (lower.endsWith('.svg')) return 'image/svg+xml';
  if (lower.endsWith('.png')) return 'image/png';
  if (lower.endsWith('.webp')) return 'image/webp';
  if (lower.endsWith('.gif')) return 'image/gif';
  if (lower.endsWith('.ico')) return 'image/x-icon';
  return 'image/png';
}
