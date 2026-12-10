package pk.bookstore;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
class StockLedger {
    enum Kind { BASELINE, OPENING, SALE, RETURN, DELIVERY, ADJUSTMENT }

    private final JdbcTemplate db;
    private final Clock clock;

    StockLedger(JdbcTemplate db, Clock clock) { this.db = db; this.clock = clock; }

    void change(long edition, int delta, Kind kind, String actor, Long reference) {
        int before = balanceForUpdate(edition);
        long after = (long) before + delta;
        if (after < 0 || after > Integer.MAX_VALUE)
            throw new IllegalArgumentException("The requested quantity exceeds available stock or the stock limit.");
        writeBalance(edition, before, (int) after, kind, actor, reference, null);
    }

    void adjust(long edition, int counted, String actor, String reason) {
        int before = balanceForUpdate(edition);
        if (counted < 0) throw new IllegalArgumentException("Counted stock cannot be negative.");
        if (counted == before) throw new IllegalArgumentException("Counted stock already matches the system.");
        writeBalance(edition, before, counted, Kind.ADJUSTMENT, actor, null, reason);
    }

    void opening(long edition, int stock, String actor) {
        record(edition, 0, stock, Kind.OPENING, actor, null, null);
    }

    private int balanceForUpdate(long edition) {
        var rows = db.queryForList("SELECT stock FROM edition WHERE id=? FOR UPDATE", Integer.class, edition);
        if (rows.isEmpty()) throw new IllegalArgumentException("Book edition not found.");
        return rows.get(0);
    }

    private void writeBalance(long edition, int before, int after, Kind kind, String actor, Long reference, String reason) {
        db.update("UPDATE edition SET stock=? WHERE id=?", after, edition);
        record(edition, before, after, kind, actor, reference, reason);
    }

    private void record(long edition, int before, int after, Kind kind, String actor, Long reference, String reason) {
        db.update("""
            INSERT INTO stock_movement(edition_id,kind,quantity_change,previous_stock,updated_stock,
                recorded_at,handled_by,source_id,reason) VALUES(?,?,?,?,?,?,?,?,?)
            """, edition, kind.name(), after-before, before, after, OffsetDateTime.now(clock), actor, reference, reason);
    }

    List<Map<String, Object>> history(Long edition, Kind kind, OffsetDateTime from, OffsetDateTime until) {
        var sql = new StringBuilder("""
            SELECT m.*,e.title,e.edition_label FROM stock_movement m JOIN edition e ON e.id=m.edition_id WHERE 1=1
            """);
        var parameters = new ArrayList<Object>();
        filter(sql, parameters, " AND m.edition_id=?", edition);
        filter(sql, parameters, " AND m.kind=?", kind == null ? null : kind.name());
        filter(sql, parameters, " AND m.recorded_at>=?", from);
        filter(sql, parameters, " AND m.recorded_at<?", until);
        sql.append(" ORDER BY m.recorded_at DESC,m.id DESC LIMIT 250");
        return db.queryForList(sql.toString(), parameters.toArray());
    }

    private static void filter(StringBuilder sql, List<Object> parameters, String fragment, Object value) {
        if (value != null) {
            sql.append(fragment);
            parameters.add(value);
        }
    }
}
