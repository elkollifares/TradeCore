-- Trading volume and VWAP by instrument (JOIN, aggregation, HAVING).
SELECT i.symbol, SUM(t.quantity) AS volume,
       ROUND(SUM(t.quantity*t.price)/NULLIF(SUM(t.quantity),0),4) AS vwap
FROM trades t INNER JOIN instruments i ON i.id=t.instrument_id
GROUP BY i.symbol HAVING SUM(t.quantity)>0 ORDER BY volume DESC;

-- Daily activity with a windowed running notional.
WITH daily AS (
  SELECT instrument_id, created_at::date AS trade_date,
         SUM(quantity) AS volume, SUM(quantity*price) AS notional
  FROM trades GROUP BY instrument_id, created_at::date
)
SELECT i.symbol,d.trade_date,d.volume,d.notional,
       SUM(d.notional) OVER(PARTITION BY d.instrument_id ORDER BY d.trade_date) AS running_notional
FROM daily d JOIN instruments i ON i.id=d.instrument_id ORDER BY i.symbol,d.trade_date;

-- Account exposure including accounts without positions (LEFT JOIN and subquery).
SELECT a.account_number,COALESCE(SUM(p.quantity*last_trade.price),0) AS exposure
FROM accounts a LEFT JOIN positions p ON p.account_id=a.id
LEFT JOIN LATERAL (SELECT t.price FROM trades t WHERE t.instrument_id=p.instrument_id ORDER BY t.created_at DESC LIMIT 1) last_trade ON TRUE
GROUP BY a.id,a.account_number ORDER BY exposure DESC;

-- Executed/rejected order summary and pending settlements.
SELECT status,COUNT(*) FROM orders WHERE status IN ('FILLED','REJECTED') GROUP BY status;
SELECT s.*,t.instrument_id,t.quantity,t.price FROM settlements s JOIN trades t ON t.id=s.trade_id WHERE s.status='PENDING';

-- Position reconciliation: bought - sold should equal stored quantity for a closed initial balance dataset.
WITH ledger AS (
 SELECT buyer_account_id account_id,instrument_id,SUM(quantity) delta FROM trades GROUP BY buyer_account_id,instrument_id
 UNION ALL SELECT seller_account_id,instrument_id,-SUM(quantity) FROM trades GROUP BY seller_account_id,instrument_id
), net AS (SELECT account_id,instrument_id,SUM(delta) delta FROM ledger GROUP BY account_id,instrument_id)
SELECT p.account_id,p.instrument_id,p.quantity,n.delta FROM positions p LEFT JOIN net n USING(account_id,instrument_id) WHERE n.delta IS NOT NULL;
