ALTER TABLE edition ADD COLUMN min_stock INT DEFAULT 5 NOT NULL CHECK(min_stock >= 0);
CREATE VIEW edition_availability AS
SELECT edition.*, CASE WHEN stock=0 THEN 'Out of Stock'
                       WHEN stock<=min_stock THEN 'Low Stock'
                       ELSE 'In Stock' END AS stock_status
FROM edition;
