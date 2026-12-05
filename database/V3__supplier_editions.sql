CREATE TABLE supplier_edition (
 supplier_id BIGINT NOT NULL REFERENCES supplier,
 edition_id BIGINT NOT NULL REFERENCES edition,
 PRIMARY KEY(supplier_id, edition_id)
);
INSERT INTO supplier_edition(supplier_id,edition_id)
 SELECT DISTINCT supplier_id,edition_id FROM purchase_order;
