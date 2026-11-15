#!/usr/bin/env bash
# يُستدعى بعد git pull من واجهة الإعدادات ← التحديث
# يثبت الاعتماديات، يلحق مفاتيح env الناقصة، ينشئ قواعد جديدة، يرحّل Prisma، ثم يعيد تشغيل الخدمات.
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT"
LOG_DIR="$ROOT/var/logs"
mkdir -p "$LOG_DIR"
LOG_FILE="$LOG_DIR/system-update.log"
STATUS_FILE="$LOG_DIR/system-update-status.json"
STARTED_AT="$(date -u +%Y-%m-%dT%H:%M:%SZ)"
UPDATE_PID="$$"

# إعادة توجيه كل المخرجات للسجل بعد تعريف دوال الحالة
exec >>"$LOG_FILE" 2>&1

write_status() {
  local phase="$1"
  local ok="$2"
  local message="$3"
  local error="${4:-}"
  local finished="${5:-}"
  local updated
  updated="$(date -u +%Y-%m-%dT%H:%M:%SZ)"
  local finished_json="null"
  if [[ -n "$finished" ]]; then
    finished_json="\"$finished\""
  fi
  local error_json="null"
  if [[ -n "$error" ]]; then
    error_json=$(printf '%s' "$error" | python3 -c 'import json,sys; print(json.dumps(sys.stdin.read()))' 2>/dev/null \
      || printf '"%s"' "${error//\"/\\\"}")
  fi
  local message_json
  message_json=$(printf '%s' "$message" | python3 -c 'import json,sys; print(json.dumps(sys.stdin.read()))' 2>/dev/null \
    || printf '"%s"' "${message//\"/\\\"}")

  cat >"$STATUS_FILE" <<EOF
{
  "phase": "$phase",
  "ok": $ok,
  "message": $message_json,
  "startedAt": "$STARTED_AT",
  "updatedAt": "$updated",
  "finishedAt": $finished_json,
  "error": $error_json,
  "pid": $UPDATE_PID,
  "logPath": "var/logs/system-update.log"
}
EOF
}

fail_update() {
  trap - ERR EXIT INT TERM
  local msg="$1"
  echo "فشل: $msg"
  write_status "failed" false "$msg" "$msg" "$(date -u +%Y-%m-%dT%H:%M:%SZ)"
  exit 1
}

on_unexpected_exit() {
  local code=$?
  # لا نكتب failed إذا خرجنا بنجاح أو بعد fail_update
  if [[ "$code" -eq 0 ]]; then
    return 0
  fi
  if [[ -f "$STATUS_FILE" ]] && grep -qE '"phase": "(done|failed)"' "$STATUS_FILE" 2>/dev/null; then
    return 0
  fi
  fail_update "توقّف التحديث بشكل غير متوقع (رمز الخروج $code، سطر ${BASH_LINENO[0]:-?})"
}

append_missing_env_keys() {
  local example="$ROOT/.env.example"
  local envfile="$ROOT/.env"
  if [[ ! -f "$example" ]]; then
    echo "لا يوجد .env.example — تخطّي إلحاق المفاتيح"
    return 0
  fi
  if [[ ! -f "$envfile" ]]; then
    echo "لا يوجد .env — نسخ من .env.example"
    cp "$example" "$envfile"
    return 0
  fi

  local key value appended=0
  while IFS= read -r line || [[ -n "$line" ]]; do
    [[ -z "$line" || "$line" =~ ^[[:space:]]*# ]] && continue
    [[ "$line" =~ ^DATABASE_URL_[A-Z0-9_]+= ]] || continue
    key="${line%%=*}"
    if grep -qE "^${key}=" "$envfile" 2>/dev/null; then
      continue
    fi
    value="${line#*=}"
    echo "${key}=${value}" >>"$envfile"
    echo "أُضيف المفتاح الناقص: $key"
    appended=1
  done <"$example"

  if [[ "$appended" -eq 0 ]]; then
    echo "لا مفاتيح DATABASE_URL_* ناقصة في .env"
  fi
}

trap 'fail_update "توقّف غير متوقع أثناء تطبيق التحديث (سطر ${LINENO})"' ERR
trap on_unexpected_exit EXIT
trap 'fail_update "أُلغي التحديث (إشارة إيقاف)"' INT TERM

echo "==== $(date -Is) بدء تطبيق ما بعد التحديث (pid=$UPDATE_PID) ===="
write_status "install" true "جارٍ تثبيت الاعتماديات…"

if [[ -f "$ROOT/.env" ]]; then
  set -a
  # shellcheck disable=SC1091
  source "$ROOT/.env"
  set +a
fi

echo "pnpm install..."
pnpm install || fail_update "فشل pnpm install"

write_status "build" true "جارٍ بناء الحزم المشتركة…"
echo "بناء @isp/shared..."
pnpm --filter @isp/shared build || fail_update "فشل بناء @isp/shared"

write_status "env" true "جارٍ إلحاق مفاتيح البيئة الناقصة…"
echo "إلحاق DATABASE_URL_* الناقصة من .env.example..."
append_missing_env_keys

if [[ -f "$ROOT/.env" ]]; then
  set -a
  # shellcheck disable=SC1091
  source "$ROOT/.env"
  set +a
fi

write_status "databases" true "جارٍ إنشاء قواعد البيانات الجديدة إن وُجدت…"
echo "ensure databases (init-local)..."
if [[ -x "$ROOT/infra/docker/postgres/init-local.sh" ]] || [[ -f "$ROOT/infra/docker/postgres/init-local.sh" ]]; then
  bash "$ROOT/infra/docker/postgres/init-local.sh" || fail_update "فشل إنشاء قواعد البيانات"
else
  echo "تحذير: init-local.sh غير موجود — تخطّي إنشاء القواعد"
fi

write_status "generate" true "جارٍ توليد عملاء Prisma…"
echo "prisma generate..."
pnpm --filter @isp/api prisma:generate || fail_update "فشل prisma generate"

write_status "migrate" true "جارٍ ترحيل قواعد البيانات…"
echo "prisma migrate..."
pnpm --filter @isp/api prisma:migrate || fail_update "فشل prisma migrate — لم تُعد تشغيل الخدمات"

# مهم: نسجّل النجاح قبل إعادة التشغيل لأن restart يقتل العملية
# وقد تبقى الحالة عالقة على «restart» إلى الأبد.
write_status "restart" true "اكتملت خطوات التثبيت — جارٍ إعادة تشغيل الخدمات…"

RESTART_MODE=""
if command -v systemctl >/dev/null 2>&1 && systemctl list-unit-files tsetisp.service >/dev/null 2>&1; then
  if systemctl is-enabled --quiet tsetisp.service 2>/dev/null || systemctl is-active --quiet tsetisp.service 2>/dev/null; then
    RESTART_MODE="systemd"
  fi
fi

if [[ -z "$RESTART_MODE" && -x "$ROOT/dev.sh" ]]; then
  RESTART_MODE="devsh"
fi

if [[ "$RESTART_MODE" == "systemd" ]]; then
  write_status "done" true "اكتمل التحديث — جارٍ إعادة تشغيل tsetisp" "" "$(date -u +%Y-%m-%dT%H:%M:%SZ)"
  echo "إعادة تشغيل خدمة tsetisp..."
  trap - ERR EXIT INT TERM
  if systemctl restart tsetisp.service; then
    echo "==== $(date -Is) انتهى (systemd) ===="
    exit 0
  fi
  # إن فشل restart بعد كتابة done: نحدّث الحالة إن أمكن
  write_status "failed" false "فشل إعادة تشغيل tsetisp.service" "فشل إعادة تشغيل tsetisp.service" "$(date -u +%Y-%m-%dT%H:%M:%SZ)"
  exit 1
fi

if [[ "$RESTART_MODE" == "devsh" ]]; then
  write_status "done" true "اكتمل التحديث — جارٍ إعادة التشغيل عبر dev.sh" "" "$(date -u +%Y-%m-%dT%H:%M:%SZ)"
  echo "إعادة تشغيل عبر ./dev.sh restart..."
  trap - ERR EXIT INT TERM
  set +e
  bash "$ROOT/dev.sh" restart
  rc=$?
  set -e
  if [[ $rc -eq 0 ]]; then
    echo "==== $(date -Is) انتهى (dev.sh) ===="
    exit 0
  fi
  write_status "failed" false "فشل ./dev.sh restart (رمز $rc)" "فشل ./dev.sh restart (رمز $rc)" "$(date -u +%Y-%m-%dT%H:%M:%SZ)"
  exit 1
fi

write_status "done" true "اكتمل التحديث — أعد التشغيل يدوياً إن لزم" "" "$(date -u +%Y-%m-%dT%H:%M:%SZ)"
trap - ERR EXIT INT TERM
echo "لا توجد خدمة معروفة لإعادة التشغيل — أعد التشغيل يدوياً"
echo "==== $(date -Is) انتهى بدون إعادة تشغيل ===="
