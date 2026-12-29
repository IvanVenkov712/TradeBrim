#!/bin/sh
set -eu

deadline=$(($(date +%s) + 120))
for service in order portfolio execution; do
    database="tradebrim_$service"
    until [ "$(psql -XAt -d "$database" -v ON_ERROR_STOP=1 <<'SQL'
SELECT EXISTS (
    SELECT 1 FROM pg_publication_tables
    WHERE pubname = substr(current_database(), length('tradebrim_') + 1) || '_outbox_pub'
      AND schemaname = 'public'
      AND tablename = 'outbox'
) AND has_table_privilege(current_user, to_regclass('public.outbox'), 'SELECT');
SQL
    )" = t ]; do
        if [ "$(date +%s)" -ge "$deadline" ]; then
            echo "Timed out waiting for outbox publication and SELECT access in $database" >&2
            exit 1
        fi
        sleep 2
    done
done
