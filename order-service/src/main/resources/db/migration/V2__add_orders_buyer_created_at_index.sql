-- For the list of the orders of a buyer, newest first. The id breaks the tie between orders of the same instant.
CREATE INDEX ix_orders_buyer_created_at ON orders (buyer_id, created_at, id);
