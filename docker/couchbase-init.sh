#!/usr/bin/env bash
# Idempotent first-run setup for the shared local Couchbase (run by the couchbase-init service).
set -euo pipefail
host=couchbase
: "${COUCHBASE_ADMIN_PASSWORD:?COUCHBASE_ADMIN_PASSWORD is empty}" "${COUCHBASE_DEV_PASSWORD:?}" "${COUCHBASE_STABLE_PASSWORD:?}"
cli="/opt/couchbase/bin/couchbase-cli"
admin_user=Administrator

if ! $cli server-list -c "$host" -u "$admin_user" -p "$COUCHBASE_ADMIN_PASSWORD" >/dev/null 2>&1; then
  echo "Initialising cluster pt-local"
  $cli cluster-init -c "$host" --cluster-name pt-local \
    --cluster-username "$admin_user" --cluster-password "$COUCHBASE_ADMIN_PASSWORD" \
    --services data,index,query --cluster-ramsize 512 --cluster-index-ramsize 256
fi

make_bucket() { # name flush-enabled
  if ! $cli bucket-list -c "$host" -u "$admin_user" -p "$COUCHBASE_ADMIN_PASSWORD" | grep -qx "$1"; then
    echo "Creating bucket $1"
    $cli bucket-create -c "$host" -u "$admin_user" -p "$COUCHBASE_ADMIN_PASSWORD" \
      --bucket "$1" --bucket-type couchbase --bucket-ramsize 256 --bucket-replica 0 \
      --enable-flush "$2"
  fi
}

make_user() { # name password bucket
  echo "Creating or updating user $1"
  $cli user-manage -c "$host" -u "$admin_user" -p "$COUCHBASE_ADMIN_PASSWORD" --set \
    --rbac-username "$1" --rbac-password "$2" --auth-domain local \
    --roles "data_reader[$3],data_writer[$3],query_select[$3],query_insert[$3],query_update[$3],query_delete[$3]"
}

make_bucket pt_dev 1       # flush allowed so the dev reset can wipe it
make_bucket pt_stable 0    # stable can never be flushed
make_user pt_dev "$COUCHBASE_DEV_PASSWORD" pt_dev
make_user pt_stable "$COUCHBASE_STABLE_PASSWORD" pt_stable
echo "Couchbase ready."
