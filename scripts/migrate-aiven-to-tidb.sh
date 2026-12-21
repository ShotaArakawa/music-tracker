#!/usr/bin/env bash
# Aiven(MySQL) のデータを TiDB Cloud Starter にコピーする。
# 必要なもの: mysql クライアントと mysqldump（MySQL 8 系）
# 使い方: SRC_* と DST_* を環境変数で渡して実行（README の「Aiven → TiDB Cloud への移行手順」を参照）
set -euo pipefail

: "${SRC_HOST:?}" "${SRC_PORT:?}" "${SRC_USER:?}" "${SRC_PASS:?}" "${SRC_DB:?}"
: "${DST_HOST:?}" "${DST_USER:?}" "${DST_PASS:?}" "${DST_DB:?}"
DST_PORT="${DST_PORT:-4000}"

DUMP="aiven-dump-$(date +%Y%m%d-%H%M%S).sql"

echo "[1/3] Aiven からダンプ中 → $DUMP"
MYSQL_PWD="$SRC_PASS" mysqldump \
  -h "$SRC_HOST" -P "$SRC_PORT" -u "$SRC_USER" --ssl-mode=REQUIRED \
  --single-transaction --no-tablespaces --set-gtid-purged=OFF \
  --skip-triggers --default-character-set=utf8mb4 \
  "$SRC_DB" > "$DUMP"

# TiDB が受け付けない/不要な記述を取り除く（DEFINER など）
sed -i -E 's/ DEFINER=`[^`]+`@`[^`]+`//g' "$DUMP"

echo "[2/3] TiDB に取り込み中 → $DST_DB"
MYSQL_PWD="$DST_PASS" mysql \
  -h "$DST_HOST" -P "$DST_PORT" -u "$DST_USER" --ssl-mode=VERIFY_IDENTITY \
  --default-character-set=utf8mb4 "$DST_DB" < "$DUMP"

echo "[3/3] 件数チェック"
for t in users songs tags song_tags lyric_sections custom_statuses chord_charts; do
  src=$(MYSQL_PWD="$SRC_PASS" mysql -N -h "$SRC_HOST" -P "$SRC_PORT" -u "$SRC_USER" --ssl-mode=REQUIRED "$SRC_DB" -e "SELECT COUNT(*) FROM $t" 2>/dev/null || echo "-")
  dst=$(MYSQL_PWD="$DST_PASS" mysql -N -h "$DST_HOST" -P "$DST_PORT" -u "$DST_USER" --ssl-mode=VERIFY_IDENTITY "$DST_DB" -e "SELECT COUNT(*) FROM $t" 2>/dev/null || echo "-")
  printf '  %-14s Aiven=%s  TiDB=%s\n' "$t" "$src" "$dst"
done
echo "完了。ダンプファイル $DUMP は確認後に削除してください（中身は本番データです）。"
