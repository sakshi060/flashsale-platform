-- No new index needed: uq_orders_user_idempotency_key (user_id, idempotency_key) already starts with user_id
ALTER TABLE orders
    ADD CONSTRAINT fk_orders_user FOREIGN KEY (user_id) REFERENCES users (id);