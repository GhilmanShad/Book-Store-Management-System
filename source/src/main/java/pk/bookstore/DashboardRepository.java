package pk.bookstore;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
class DashboardRepository {
    private final JdbcTemplate db;

    DashboardRepository(JdbcTemplate db) { this.db = db; }

    Map<String,Object> totals(LocalDate today) {
        return db.queryForMap("""
            SELECT
             (SELECT COUNT(*) FROM (SELECT DISTINCT title,author FROM edition)) AS titles,
             (SELECT COUNT(*) FROM invoice WHERE sold_on=?) AS daily_count,
             (SELECT COALESCE(SUM(unit_price*quantity),0) FROM sale WHERE sold_on=?) AS daily_gross,
             (SELECT COALESCE(SUM(unit_price*quantity),0) FROM sale WHERE sold_on BETWEEN ? AND ?) AS monthly_gross,
             COALESCE((SELECT SUM(unit_price*quantity) FROM sale),0) AS gross,
             COALESCE((SELECT SUM(r.quantity*s.unit_price) FROM customer_return r
                JOIN sale s ON s.id=r.sale_id),0) AS refunds
            """, today, today, today.withDayOfMonth(1), today);
    }

    List<Map<String,Object>> bestSellers() {
        return db.queryForList("""
            SELECT e.title,e.author,SUM(s.quantity) AS copies FROM sale s JOIN edition e ON e.id=s.edition_id
            GROUP BY e.title,e.author ORDER BY copies DESC,e.title LIMIT 8
            """);
    }

    List<Map<String,Object>> dailySales(LocalDate today) {
        return db.queryForList("""
            SELECT sold_on AS period,SUM(unit_price*quantity) AS revenue FROM sale
            WHERE sold_on BETWEEN ? AND ? GROUP BY sold_on ORDER BY sold_on
            """, today.minusDays(13), today);
    }

    List<Map<String,Object>> monthlySales(LocalDate today) {
        return db.queryForList("""
            SELECT FORMATDATETIME(sold_on,'yyyy-MM') AS period,SUM(unit_price*quantity) AS revenue FROM sale
            WHERE sold_on BETWEEN ? AND ? GROUP BY FORMATDATETIME(sold_on,'yyyy-MM') ORDER BY period
            """, today.withDayOfMonth(1).minusMonths(11), today);
    }

    List<Map<String,Object>> stockDistribution() {
        return db.queryForList("""
            SELECT stock_status,COUNT(*) AS editions FROM edition_availability GROUP BY stock_status ORDER BY stock_status
            """);
    }
}
