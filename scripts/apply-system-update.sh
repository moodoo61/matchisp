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
UPDATE_PID="$$"
JOB_ID="${UPDATE_JOB_ID:-}"
STARTED_AT="${UPDATE_STARTED_AT:-$(date -u +%Y-%m-%dT%H:%M:%SZ)}"
SEQ=0

# إعادة تشغيل tsetisp تقتل كل عمليات مجموعته (KillMode=control-group).
# ننقل السكربت إلى وحدة systemd مستقلة قبل أي تثبيت حتى لا تصل إشارة الإيقاف.
if [[ "${UPDATE_OUTSIDE_CAGE:-}" != "1" ]] && command -v systemd-run >/dev/null 2>&1; then
  if grep -q 'tsetisp' /proc/self/cgroup 2>/dev/null; then
    unit="match-update-${JOB_ID:-$$}"
    unit="${unit//[^a-zA-Z0-9-]/}"
    echo "==== $(date -Is) نقل التحديث خارج مجموعة tsetisp (unit=$unit) ====" >>"$LOG_FILE"
    if systemd-run --collect --no-block \
      --unit="$unit" \
      --working-directory="$ROOT" \
      --setenv=UPDATE_OUTSIDE_CAGE=1 \
      --setenv=UPDATE_JOB_ID="$JOB_ID" \
      --setenv=UPDATE_STARTED_AT="$STARTED_AT" \
      --setenv=PATH="${PATH:-/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin}" \
      --setenv=HOME="${HOME:-/root}" \
      bash "$ROOT/scripts/apply-system-update.sh"; then
      exit 0
    fi
    echo "==== $(date -Is) تعذر النقل خارج tsetisp — المتابعة داخل الخدمة ====" >>"$LOG_FILE"
  fi
fi

# إعادة توجيه كل المخرجات للسجل بعد تعريف دوال الحالة
exec >>"$LOG_FILE" 2>&1

phase_rank() {
  case "$1" in
    idle) echo 0 ;;
    pulling) echo 1 ;;
    queued) echo 2 ;;
    install) echo 3 ;;
    build) echo 4 ;;
    env) echo 5 ;;
    databases) echo 6 ;;
    generate) echo 7 ;;
    migrate) echo 8 ;;
    restart) echo 9 ;;
    done) echo 10 ;;
    failed) echo 11 ;;
    *) echo 0 ;;
  esac
}

read_status_field() {
  local key="$1"
  if [[ ! -f "$STATUS_FILE" ]]; then
    echo ""
    return 0
  fi
  python3 - "$STATUS_FILE" "$key" <<'PY' 2>/dev/null || true
import json, sys
path, key = sys.argv[1], sys.argv[2]
try:
    with open(path, encoding="utf-8") as fh:
        data = json.load(fh)
    val = data.get(key)
    if val is None:
        print("")
    else:
        print(val)
except Exception:
    print("")
PY
}

hydrate_from_status() {
  local existing_id existing_seq existing_started
  existing_id="$(read_status_field jobId)"
  existing_seq="$(read_status_field seq)"
  existing_started="$(read_status_field startedAt)"
  if [[ -z "$JOB_ID" && -n "$existing_id" ]]; then
    JOB_ID="$existing_id"
  fi
  if [[ -z "$JOB_ID" ]]; then
    JOB_ID="script-$(date -u +%Y%m%dT%H%M%SZ)-$UPDATE_PID"
  fi
  if [[ -n "$JOB_ID" && -n "$existing_id" && "$JOB_ID" != "$existing_id" ]]; then
    SEQ=0
  elif [[ "$existing_seq" =~ ^[0-9]+$ ]]; then
    SEQ="$existing_seq"
  fi
  if [[ -z "${UPDATE_STARTED_AT:-}" && -n "$existing_started" ]]; then
    STARTED_AT="$existing_started"
  fi
}

json_escape() {
  printf '%s' "$1" | python3 -c 'import json,sys; print(json.dumps(sys.stdin.read()))' 2>/dev/null \
    || printf '"%s"' "${1//\"/\\\"}"
}

write_status() {
  local phase="$1"
  local ok="$2"
  local message="$3"
  local error="${4:-}"
  local finished="${5:-}"
  local force="${WRITE_FORCE:-0}"

  local current_phase current_rank next_rank current_job same_job
  current_phase="$(read_status_field phase)"
  current_job="$(read_status_field jobId)"
  current_rank="$(phase_rank "${current_phase:-idle}")"
  next_rank="$(phase_rank "$phase")"
  same_job=0
  if [[ -n "$current_job" && "$current_job" == "$JOB_ID" ]]; then
    same_job=1
  fi

  # المنع يخص المهمة نفسها فقط — مهمة جديدة تستبدل حالة done السابقة
  if [[ "$force" != "1" && "$same_job" == "1" && "$current_phase" == "done" && "$phase" != "done" ]]; then
    echo "تجاهل كتابة $phase فوق done"
    return 0
  fi
  if [[ "$force" != "1" && "$same_job" == "1" && "$next_rank" -lt "$current_rank" && "$phase" != "failed" ]]; then
    echo "تجاهل تراجع المرحلة ${current_phase} ← ${phase}"
    return 0
  fi

  SEQ=$((SEQ + 1))
  local updated finished_json error_json message_json job_json tmp
  updated="$(date -u +%Y-%m-%dT%H:%M:%SZ)"
  finished_json="null"
  if [[ -n "$finished" ]]; then
    finished_json=$(json_escape "$finished")
  fi
  error_json="null"
  if [[ -n "$error" ]]; then
    error_json=$(json_escape "$error")
  fi
  message_json=$(json_escape "$message")
  job_json=$(json_escape "$JOB_ID")

  tmp="$(mktemp "${STATUS_FILE}.XXXXXX")"
  cat >"$tmp" <<EOF
{
  "jobId": $job_json,
  "seq": $SEQ,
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
  mv -f "$tmp" "$STATUS_FILE"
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
  if [[ "$code" -eq 0 ]]; then
    return 0
  fi
  local current_phase
  current_phase="$(read_status_field phase)"
  if [[ "$current_phase" == "done" || "$current_phase" == "failed" ]]; then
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

hydrate_from_status

LOCK_FILE="$LOG_DIR/system-update.lock"
exec 9>"$LOCK_FILE"
if ! flock -n 9; then
  echo "==== $(date -Is) تحديث آخر قيد التشغيل — تم تجاهل هذا الإطلاق ===="
  exit 0
fi

on_stop_signal() {
  local current
  current="$(read_status_field phase)"
  if [[ "$current" == "done" ]]; then
    echo "إشارة إيقاف بعد اكتمال التحديث — لا يُسجَّل فشل"
    trap - ERR EXIT INT TERM
    exit 0
  fi
  fail_update "أُلغي التحديث (إشارة إيقاف)"
}

trap 'fail_update "توقّف غير متوقع أثناء تطبيق التحديث (سطر ${LINENO})"' ERR
trap on_unexpected_exit EXIT
trap on_stop_signal INT TERM

echo "==== $(date -Is) بدء تطبيق ما بعد التحديث (pid=$UPDATE_PID jobId=$JOB_ID) ===="

# إيقاف الخدمة قبل pnpm حتى لا يعيد systemd تشغيلها ويقتل السكربت بإشارة TERM
if [[ "${UPDATE_OUTSIDE_CAGE:-}" == "1" ]] && command -v systemctl >/dev/null 2>&1; then
  if systemctl is-active --quiet tsetisp.service 2>/dev/null; then
    echo "إيقاف tsetisp مؤقتاً أثناء التثبيت..."
    systemctl stop tsetisp.service || echo "تحذير: تعذر إيقاف tsetisp"
  fi
fi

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
  write_status "done" true "اكتمل التحديث" "" "$(date -u +%Y-%m-%dT%H:%M:%SZ)"
  echo "إعادة تشغيل خدمة tsetisp..."
  trap - ERR EXIT INT TERM
  if systemctl restart tsetisp.service; then
    echo "==== $(date -Is) انتهى (systemd) ===="
    exit 0
  fi
  WRITE_FORCE=1 write_status "failed" false "فشل إعادة تشغيل tsetisp.service" "فشل إعادة تشغيل tsetisp.service" "$(date -u +%Y-%m-%dT%H:%M:%SZ)"
  exit 1
fi

if [[ "$RESTART_MODE" == "devsh" ]]; then
  write_status "done" true "اكتمل التحديث" "" "$(date -u +%Y-%m-%dT%H:%M:%SZ)"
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
  WRITE_FORCE=1 write_status "failed" false "فشل ./dev.sh restart (رمز $rc)" "فشل ./dev.sh restart (رمز $rc)" "$(date -u +%Y-%m-%dT%H:%M:%SZ)"
  exit 1
fi

write_status "done" true "اكتمل التحديث" "" "$(date -u +%Y-%m-%dT%H:%M:%SZ)"
trap - ERR EXIT INT TERM
echo "لا توجد خدمة معروفة لإعادة التشغيل — أعد التشغيل يدوياً"
echo "==== $(date -Is) انتهى بدون إعادة تشغيل ===="
