#!/usr/bin/env bash
# Polaris 发版 jar 清理脚本
#   1) /opt/polaris/jars/*.jar.bak*      每个服务保留最近 KEEP_BACKUPS 个（默认 2）
#      *.jar.bak-pre-* 是具名回滚点，不参与计数，单独保留 30 天
#   2) /opt/polaris/upload-stage 下的 jar 超过 STAGE_MAX_AGE_DAYS 天（默认 7）清理
#   3) --with-backups-dir 时，额外清理 backups 目录下超过 30 天的 jar（默认关闭）
# 默认只演练；必须显式加 --apply 才会真正删除。
set -euo pipefail

JARS_DIR="${JARS_DIR:-/opt/polaris/jars}"
STAGE_DIR="${STAGE_DIR:-/opt/polaris/upload-stage}"
BACKUPS_DIR="${BACKUPS_DIR:-/opt/polaris/backups}"
LOG_FILE="${LOG_FILE:-/opt/polaris/logs/jar-cleanup.log}"
KEEP_BACKUPS="${KEEP_BACKUPS:-2}"
STAGE_MAX_AGE_DAYS="${STAGE_MAX_AGE_DAYS:-7}"
NAMED_BACKUP_MAX_AGE_DAYS="${NAMED_BACKUP_MAX_AGE_DAYS:-30}"
BACKUP_MAX_AGE_DAYS="${BACKUP_MAX_AGE_DAYS:-30}"
WITH_BACKUPS=0
APPLY=0

usage() {
  cat <<'EOF'
用法: cleanup-jars.sh [选项]
  --apply                真正删除（默认只演练，列出候选不删除）
  --keep N               jars 目录每个服务保留的 .bak 个数，默认 2
  --stage-days N         upload-stage 中 jar 超过 N 天删除，默认 7
  --named-days N         .bak-pre-* 具名回滚点超过 N 天删除，默认 30
  --with-backups-dir     额外清理 backups 目录中超过 30 天的 jar（默认关闭）
  --log FILE             日志文件，默认 /opt/polaris/logs/jar-cleanup.log
  -h, --help             显示帮助

可用环境变量同名覆盖默认路径/阈值。
EOF
}

while [[ $# -gt 0 ]]; do
  case "$1" in
    --apply) APPLY=1 ;;
    --keep) KEEP_BACKUPS="${2:?--keep 需要一个数字}"; shift ;;
    --stage-days) STAGE_MAX_AGE_DAYS="${2:?--stage-days 需要一个数字}"; shift ;;
    --named-days) NAMED_BACKUP_MAX_AGE_DAYS="${2:?--named-days 需要一个数字}"; shift ;;
    --with-backups-dir) WITH_BACKUPS=1 ;;
    --log) LOG_FILE="${2:?--log 需要一个路径}"; shift ;;
    -h|--help) usage; exit 0 ;;
    *) echo "未知参数: $1" >&2; usage >&2; exit 2 ;;
  esac
  shift
done

[[ "$KEEP_BACKUPS" =~ ^[0-9]+$ ]] || { echo "--keep 必须是数字" >&2; exit 2; }
[[ "$STAGE_MAX_AGE_DAYS" =~ ^[0-9]+$ ]] || { echo "--stage-days 必须是数字" >&2; exit 2; }
[[ "$NAMED_BACKUP_MAX_AGE_DAYS" =~ ^[0-9]+$ ]] || { echo "--named-days 必须是数字" >&2; exit 2; }
[[ -d "$JARS_DIR" ]] || { echo "目录不存在: $JARS_DIR" >&2; exit 1; }
[[ -d "$STAGE_DIR" ]] || { echo "目录不存在: $STAGE_DIR" >&2; exit 1; }

log() {
  local line="[$(date '+%Y-%m-%d %H:%M:%S')] $*"
  echo "$line"
  if [[ $APPLY -eq 1 ]]; then
    mkdir -p "$(dirname "$LOG_FILE")" 2>/dev/null || true
    echo "$line" 2>/dev/null >> "$LOG_FILE" || true
  fi
}

# 正在运行的 jar 文件名，绝不清理
active_jars() {
  {
    ps -eo args 2>/dev/null || true
    local ids
    ids=$(docker ps -q 2>/dev/null || true)
    if [[ -n "$ids" ]]; then
      docker inspect --format '{{.Config.Cmd}}' $ids 2>/dev/null || true
    fi
  } | grep -oE '/jars/[A-Za-z0-9._-]+\.jar([^.]|$)' | sed -E 's#.*/([A-Za-z0-9._-]+\.jar).*#\1#' | sort -u || true
}

# 备份文件名里的 yyyyMMddHHmmss 作为排序键；没有则从 mtime 取
ts_key() {
  local f="$1" base digits mtime
  base=$(basename "$f")
  digits=$(printf '%s' "$base" | grep -oE '[0-9]{8}([_-]?[0-9]{4,6})?$' | tr -d '_-' || true)
  if [[ -z "$digits" ]]; then
    mtime=$(stat -c %Y "$f" 2>/dev/null || echo 0)
    digits=$(date -d "@$mtime" '+%Y%m%d%H%M%S' 2>/dev/null || echo 00000000000000)
  fi
  case ${#digits} in
    8)  digits="${digits}000000" ;;
    12) digits="${digits}00" ;;
    14) ;;
    *)  digits="${digits:0:14}"; digits="${digits}$(printf '%0.s0' $(seq 1 $((14 - ${#digits}))))" ;;
  esac
  printf '%s' "$digits"
}

ACTIVE_LIST=$(active_jars)
is_active() {
  grep -Fxq "$(basename "$1")" <<< "$ACTIVE_LIST"
}

declare -a CANDIDATES=()
add_candidate() { CANDIDATES+=("$1|$2|$3"); }

# 1. jars 目录的 .bak：每个服务保留最近 N 个；.bak-pre-* 具名回滚点不参与计数
NOW=$(date +%s)
declare -A BAK_GROUPS=()
while IFS= read -r -d '' f; do
  b=$(basename "$f")
  key=${b%%.jar.bak*}
  BAK_GROUPS["$key"]+="$f"$'\n'
done < <(find "$JARS_DIR" -maxdepth 1 -type f -name '*.jar.bak*' -print0)

for key in "${!BAK_GROUPS[@]}"; do
  plain=()
  while IFS= read -r f; do
    [[ -n "$f" ]] || continue
    b=$(basename "$f")
    if [[ "$b" == *.jar.bak-pre-* ]]; then
      mtime=$(stat -c %Y "$f" 2>/dev/null || echo "$NOW")
      age=$(((NOW - mtime) / 86400))
      if ((age >= NAMED_BACKUP_MAX_AGE_DAYS)); then
        size=$(stat -c %s "$f")
        add_candidate "$f" "$size" "具名回滚点超过 ${NAMED_BACKUP_MAX_AGE_DAYS} 天（已 ${age} 天）"
      fi
      continue
    fi
    plain+=("$f")
  done <<< "${BAK_GROUPS[$key]}"
  mapfile -t files < <(
    printf '%s\n' "${plain[@]}" | while IFS= read -r f; do
      [[ -n "$f" ]] && printf '%s\t%s\n' "$(ts_key "$f")" "$f"
    done | sort -t $'\t' -k1,1r | cut -f2-
  )
  for ((i = KEEP_BACKUPS; i < ${#files[@]}; i++)); do
    f="${files[$i]}"
    if is_active "$f"; then
      log "跳过（运行中）: $f"
      continue
    fi
    size=$(stat -c %s "$f")
    add_candidate "$f" "$size" "同服务备份超过 ${KEEP_BACKUPS} 个"
  done
done

# 2. upload-stage 的暂存 jar：超过 N 天
while IFS= read -r -d '' f; do
  is_active "$f" && continue
  mtime=$(stat -c %Y "$f" 2>/dev/null || echo "$NOW")
  age=$(((NOW - mtime) / 86400))
  ((age >= STAGE_MAX_AGE_DAYS)) || continue
  size=$(stat -c %s "$f")
  add_candidate "$f" "$size" "暂存超过 ${STAGE_MAX_AGE_DAYS} 天（已 ${age} 天）"
done < <(find "$STAGE_DIR" -type f \( -name '*.jar' -o -name '*.jar.bak*' \) -print0)

# 3. 可选的 backups 目录：超过 30 天的 jar（默认关闭，避免误删回滚快照）
if [[ $WITH_BACKUPS -eq 1 && -d "$BACKUPS_DIR" ]]; then
  while IFS= read -r -d '' f; do
    is_active "$f" && continue
    mtime=$(stat -c %Y "$f" 2>/dev/null || echo "$NOW")
    age=$(((NOW - mtime) / 86400))
    ((age >= BACKUP_MAX_AGE_DAYS)) || continue
    size=$(stat -c %s "$f")
    add_candidate "$f" "$size" "备份超过 ${BACKUP_MAX_AGE_DAYS} 天（已 ${age} 天）"
  done < <(find "$BACKUPS_DIR" -type f -name '*.jar' -print0)
fi

log "=== jar 清理检查开始（apply=${APPLY}）==="
log "运行中的 jar: $(echo "$ACTIVE_LIST" | tr '\n' ' ')"
if ((${#CANDIDATES[@]} == 0)); then
  log "没有需要清理的 jar"
  exit 0
fi

total=0
for c in "${CANDIDATES[@]}"; do
  IFS='|' read -r path size reason <<< "$c"
  total=$((total + size))
  if [[ $APPLY -eq 1 ]]; then
    if rm -f -- "$path"; then
      log "已删除 [$reason] $((size / 1024 / 1024))MB $path"
    else
      log "删除失败 $path"
    fi
  else
    log "【演练】将删除 [$reason] $((size / 1024 / 1024))MB $path"
  fi
done
log "合计 ${#CANDIDATES[@]} 个文件 / $((total / 1024 / 1024))MB"
