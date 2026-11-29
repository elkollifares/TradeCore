#!/usr/bin/env bash
set -euo pipefail
: "${DB_URL:=postgresql://tradecore:tradecore_dev_only@localhost:5432/tradecore}"
psql "$DB_URL" -v ON_ERROR_STOP=1 -c "EXPLAIN (ANALYZE, BUFFERS) SELECT instrument_id,created_at::date,SUM(quantity) FROM trades GROUP BY instrument_id,created_at::date ORDER BY 2 DESC;"
psql "$DB_URL" -v ON_ERROR_STOP=1 -c "EXPLAIN (ANALYZE, BUFFERS) SELECT * FROM orders WHERE account_id=(SELECT id FROM accounts LIMIT 1) AND status='FILLED' ORDER BY created_at DESC LIMIT 50;"
