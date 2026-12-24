ALTER TABLE orders ADD COLUMN idempotency_key VARCHAR(64);

-- One key per user; existing rows have NULL, and NULLs never collide in a unique constraint
ALTER TABLE orders
    ADD CONSTRAINT uq_orders_user_idempotency_key UNIQUE (user_id, idempotency_key);