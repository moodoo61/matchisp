#!/usr/bin/env bash
# رفع التعديلات إلى origin/main فقط (المشروع فرع واحد).
#
# الاستخدام:
#   1) عدّل COMMIT_MSG أدناه، أو مرّر الرسالة كوسيط:
#        bash scripts/push-to-origin.sh "v1.1.3"
#   2) شغّل من جذر المشروع.

set -euo pipefail

# ── عدّل رسالة الـ commit هنا (أو مرّرها كوسيط للأمر) ──
COMMIT_MSG="v1.1.3"

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT"

BRANCH="main"
REMOTE="origin"

if ! git rev-parse --is-inside-work-tree >/dev/null 2>&1; then
  echo "هذا المجلد ليس مستودع git" >&2
  exit 1
fi

# الوسيط يتجاوز القيمة داخل الملف
if [[ $# -ge 1 ]]; then
  COMMIT_MSG="$*"
fi

msg="$(printf '%s' "$COMMIT_MSG" | sed 's/^[[:space:]]*//;s/[[:space:]]*$//')"
if [[ -z "$msg" ]]; then
  echo "ضع رسالة في COMMIT_MSG أعلى السكربت، أو مرّرها: bash scripts/push-to-origin.sh \"رسالتك\"" >&2
  exit 1
fi

current="$(git rev-parse --abbrev-ref HEAD)"

# 1) احفظ التعديلات أولاً على الفرع الحالي — قبل أي checkout
git add -A
if git diff --cached --quiet; then
  echo "لا توجد تغييرات جديدة للالتزام"
else
  git commit -m "$msg"
fi

git fetch "$REMOTE"

# 2) انتقل إلى main وادمج عمل الفرع الحالي إن لزم
if [[ "$current" != "$BRANCH" ]]; then
  echo "المستودع على $current — الانتقال إلى $BRANCH (المشروع فرع واحد)"
  git checkout "$BRANCH"

  if git rev-parse --verify "$REMOTE/$BRANCH" >/dev/null 2>&1 \
    && git merge-base --is-ancestor HEAD "$REMOTE/$BRANCH"; then
    git merge --ff-only "$REMOTE/$BRANCH"
  fi

  if git merge-base --is-ancestor HEAD "$current"; then
    git merge --ff-only "$current"
  else
    git merge --no-edit -m "دمج $current في $BRANCH" "$current"
  fi
else
  if git rev-parse --verify "$REMOTE/$BRANCH" >/dev/null 2>&1 \
    && git merge-base --is-ancestor HEAD "$REMOTE/$BRANCH"; then
    git merge --ff-only "$REMOTE/$BRANCH"
  fi
fi

# 3) ارفع main فقط
git push -u "$REMOTE" "$BRANCH"
echo "تم الرفع إلى $REMOTE/$BRANCH"
