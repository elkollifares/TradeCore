-- Reproducible PostgreSQL-only performance fixture; run against a disposable database.
SELECT setseed(0.4242);
INSERT INTO instruments(id,symbol,name,active,created_at,updated_at)
SELECT gen_random_uuid(),'SYN'||g,'Synthetic '||g,true,now(),now() FROM generate_series(1,100) g ON CONFLICT DO NOTHING;
-- Application-owned account/order rows require valid user/account foreign keys. The benchmark script
-- duplicates existing demo trades with deterministic timestamps after the demo scenario has produced one trade.
INSERT INTO trades(id,buy_order_id,sell_order_id,buyer_account_id,seller_account_id,instrument_id,quantity,price,sequence_number,created_at,updated_at)
SELECT gen_random_uuid(),t.buy_order_id,t.sell_order_id,t.buyer_account_id,t.seller_account_id,t.instrument_id,
       1+(g%100),round((50+(g%500)/10.0)::numeric,4),1000000+g,now()-(g%365)*interval '1 day',now()
FROM trades t CROSS JOIN generate_series(1,100000) g WHERE t.sequence_number=(SELECT MIN(sequence_number) FROM trades) ON CONFLICT DO NOTHING;
