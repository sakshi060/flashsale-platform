-- Postgres can't edit a CHECK in place; drop and re-add inside the same migration transaction,
-- so there is never a moment without the rule
ALTER TABLE users DROP CONSTRAINT chk_users_role;
ALTER TABLE users ADD CONSTRAINT chk_users_role CHECK (role IN ('USER', 'SALES_MANAGER', 'ADMIN'));