ALTER TABLE customer_return ADD COLUMN handled_at TIMESTAMP;
ALTER TABLE customer_return ADD COLUMN handled_by VARCHAR(60);
ALTER TABLE customer_return ADD COLUMN resellable BOOLEAN DEFAULT TRUE NOT NULL;
CREATE INDEX return_sale_idx ON customer_return(sale_id);
