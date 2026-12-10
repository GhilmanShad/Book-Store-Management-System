package pk.bookstore;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Repository;

@Repository
class BillingRepository {
    private final JdbcTemplate db;

    BillingRepository(JdbcTemplate db) { this.db = db; }

    long openInvoice(LocalDateTime at, String staff) {
        var key = new GeneratedKeyHolder();
        db.update(connection -> {
            var statement = connection.prepareStatement(
                "INSERT INTO invoice(sold_on,sold_at,handled_by) VALUES(?,?,?)", new String[]{"id"});
            statement.setObject(1, at.toLocalDate());
            statement.setObject(2, at);
            statement.setString(3, staff);
            return statement;
        }, key);
        return key.getKey().longValue();
    }

    void addLine(long invoice, long edition, int quantity, java.time.LocalDate date) {
        db.update("INSERT INTO sale(invoice_id,edition_id,sold_on,quantity,unit_price) SELECT ?,id,?,?,price FROM edition WHERE id=?",
            invoice, date, quantity, edition);
    }

    record Availability(long id, int stock, java.math.BigDecimal price) {}

    List<Availability> availability() {
        return db.query("SELECT id,stock,price FROM edition",
            (row, index) -> new Availability(row.getLong("id"), row.getInt("stock"), row.getBigDecimal("price")));
    }

    List<Map<String,Object>> history() {
        return db.queryForList("""
            SELECT i.id,i.sold_on,i.sold_at,i.handled_by,SUM(s.quantity*s.unit_price) AS total,
            SUM(s.quantity) AS copies FROM invoice i JOIN sale s ON i.id=s.invoice_id
            GROUP BY i.id,i.sold_on,i.sold_at,i.handled_by ORDER BY i.id DESC LIMIT 100
            """);
    }

    List<Map<String,Object>> lines(long invoice) {
        return db.queryForList("""
            SELECT s.*,e.title,e.edition_label,s.quantity*s.unit_price AS line_total
            FROM sale s JOIN edition e ON e.id=s.edition_id WHERE s.invoice_id=? ORDER BY s.id
            """, invoice);
    }

    List<Map<String,Object>> returns(long invoice) {
        return db.queryForList("""
            SELECT r.*,e.title,r.quantity*s.unit_price AS refund
            FROM customer_return r JOIN sale s ON s.id=r.sale_id
            JOIN edition e ON e.id=s.edition_id WHERE s.invoice_id=? ORDER BY r.id DESC
            """, invoice);
    }

    Map<String,Object> invoice(long id) {
        return db.queryForMap("SELECT * FROM invoice WHERE id=?", id);
    }
}
