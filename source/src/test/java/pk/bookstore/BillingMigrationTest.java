package pk.bookstore;

import static org.junit.jupiter.api.Assertions.*;

import java.math.BigDecimal;
import java.nio.file.Path;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

class BillingMigrationTest {
    @Test void retainsLegacySalesReturnsAndStock(@TempDir Path directory) {
        var source = new DriverManagerDataSource(
            "jdbc:h2:file:" + directory.resolve("store") + ";DATABASE_TO_LOWER=TRUE", "sa", "");
        Flyway.configure().dataSource(source).target("5").load().migrate();
        var db = new JdbcTemplate(source);
        long edition = db.queryForObject("SELECT MIN(id) FROM edition", Long.class);
        db.update("UPDATE edition SET stock=18, price=300 WHERE id=?", edition);
        db.update("""
            INSERT INTO sale(id, edition_id, sold_on, quantity, unit_price, returned)
            VALUES (77, ?, DATE '2026-12-05', 3, 225.00, 1)
            """, edition);
        db.update("""
            INSERT INTO customer_return(id, sale_id, returned_on, quantity)
            VALUES (85, 77, DATE '2026-12-06', 1)
            """);

        Flyway.configure().dataSource(source).load().migrate();

        assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM invoice", Integer.class));
        assertEquals(1, db.queryForObject("""
            SELECT COUNT(*) FROM invoice i JOIN sale s ON i.id=s.invoice_id
            WHERE i.legacy_sale_id=77 AND i.sold_on=DATE '2026-12-05'
              AND i.sold_at IS NULL AND i.handled_by IS NULL AND s.returned=1
            """, Integer.class));
        assertEquals(new BigDecimal("225.00"),
            db.queryForObject("SELECT unit_price FROM sale WHERE id=77", BigDecimal.class));
        assertEquals(77L, db.queryForObject("SELECT sale_id FROM customer_return WHERE id=85", Long.class));
        assertEquals(18, db.queryForObject("SELECT stock FROM edition WHERE id=?", Integer.class, edition));
        assertEquals(1, db.queryForObject("""
            SELECT COUNT(*) FROM stock_movement
            WHERE edition_id=? AND kind='BASELINE' AND updated_stock=18
              AND previous_stock IS NULL AND quantity_change IS NULL
            """, Integer.class, edition));
    }
}
