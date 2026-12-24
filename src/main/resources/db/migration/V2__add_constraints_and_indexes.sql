ALTER TABLE products
    ADD CONSTRAINT chk_products_price_positive CHECK (price > 0),
    ADD CONSTRAINT chk_products_stock_non_negative CHECK (stock >= 0);

ALTER TABLE flash_sales
    ADD CONSTRAINT chk_flash_sales_price_positive CHECK (sale_price > 0),
    ADD CONSTRAINT chk_flash_sales_window CHECK (end_time > start_time),
    ADD CONSTRAINT chk_flash_sales_limit_positive CHECK (per_user_limit > 0);

ALTER TABLE inventory
    ADD CONSTRAINT chk_inventory_quantities
        CHECK (available_quantity >= 0 AND available_quantity <= total_quantity);

CREATE INDEX idx_flash_sales_product_id ON flash_sales (product_id);
CREATE INDEX idx_flash_sales_time_window ON flash_sales (start_time, end_time);