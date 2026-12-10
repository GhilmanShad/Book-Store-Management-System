package pk.bookstore;

import java.time.*;
import java.util.UUID;
import java.util.List;
import java.util.TreeMap;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class Inventory {
    private final JdbcTemplate db;
    private final Clock clock;
    private final BillingRepository billing;
    private final StockLedger ledger;
    public Inventory(JdbcTemplate db, Clock clock, BillingRepository billing, StockLedger ledger) {
        this.db=db; this.clock=clock; this.billing=billing; this.ledger=ledger;
    }
    private LocalDate today() { return LocalDate.now(clock); }
    private void begin(UUID token, int quantity) {
        Rules.quantity(quantity);
        db.update("INSERT INTO posted_action(token) VALUES(?)", token);
    }
    public void sell(long edition, int quantity, UUID token) {
        checkout(List.of(edition), List.of(quantity), token, null);
    }

    public long checkout(List<Long> editions, List<Integer> quantities, UUID token, String staff) {
        if (editions.isEmpty() || editions.size() != quantities.size() || editions.size() > 100)
            throw new IllegalArgumentException("Enter between 1 and 100 cart lines.");
        var cart = new TreeMap<Long, Integer>();
        for (int i = 0; i < editions.size(); i++) {
            int quantity = quantities.get(i);
            Rules.quantity(quantity);
            if (cart.putIfAbsent(editions.get(i), quantity) != null)
                throw new IllegalArgumentException("Combine quantities for the same edition.");
        }
        begin(token, 1);
        var at = LocalDateTime.now(clock);
        long invoice = billing.openInvoice(at, staff);
        for (var item : cart.entrySet()) {
            ledger.change(item.getKey(), -item.getValue(), StockLedger.Kind.SALE, staff, invoice);
            billing.addLine(invoice, item.getKey(), item.getValue(), at.toLocalDate());
        }
        return invoice;
    }
    public void acceptReturn(long sale, int quantity, UUID token) {
        acceptReturn(null, sale, quantity, token, true, null);
    }

    public void acceptReturn(Long invoice, long sale, int quantity, UUID token, boolean resellable, String staff) {
        begin(token,quantity);
        returnLine(invoice, sale, quantity, resellable, staff, LocalDateTime.now(clock));
    }

    public void returnRemaining(long invoice, UUID token, boolean resellable, String staff) {
        begin(token, 1);
        var pending = db.queryForList("""
            SELECT id,quantity-returned AS remaining FROM sale
            WHERE invoice_id=? AND quantity>returned ORDER BY edition_id,id FOR UPDATE
            """, invoice);
        if (pending.isEmpty()) throw new IllegalArgumentException("This invoice has no copies left to return.");
        var at = LocalDateTime.now(clock);
        for (var line : pending) {
            returnLine(invoice, ((Number) line.get("id")).longValue(),
                ((Number) line.get("remaining")).intValue(), resellable, staff, at);
        }
    }

    private void returnLine(Long invoice, long sale, int quantity, boolean resellable, String staff, LocalDateTime at) {
        var record=db.queryForMap("SELECT edition_id,sold_on,invoice_id FROM sale WHERE id=? FOR UPDATE",sale);
        if (invoice != null && ((Number) record.get("invoice_id")).longValue() != invoice)
            throw new IllegalArgumentException("That line does not belong to this invoice.");
        LocalDate returnDay = at.toLocalDate();
        Rules.returnDate(((java.sql.Date)record.get("sold_on")).toLocalDate(),returnDay);
        if (db.update("UPDATE sale SET returned=returned+? WHERE id=? AND quantity-returned>=?",quantity,sale,quantity)!=1)
            throw new IllegalArgumentException("Return exceeds the copies remaining on this sale.");
        db.update("""
            INSERT INTO customer_return(sale_id,returned_on,quantity,handled_at,handled_by,resellable)
            VALUES(?,?,?,?,?,?)
            """, sale, returnDay, quantity, at, staff, resellable);
        if (resellable) ledger.change(((Number) record.get("edition_id")).longValue(), quantity,
            StockLedger.Kind.RETURN, staff, sale);
    }
    public void listSupply(long supplier, long edition) {
        db.update("MERGE INTO supplier_edition(supplier_id,edition_id) KEY(supplier_id,edition_id) VALUES(?,?)",supplier,edition);
    }
    public void order(long supplier,long edition,int quantity,UUID token) {
        begin(token,quantity);
        listSupply(supplier,edition);
        db.update("INSERT INTO purchase_order(supplier_id,edition_id,ordered,placed_on) VALUES(?,?,?,?)",
            supplier,edition,quantity,today());
    }
    public void receive(long order,int quantity,UUID token) {
        receive(order, quantity, token, null);
    }

    public void receive(long order,int quantity,UUID token,String staff) {
        begin(token,quantity);
        if(db.update("UPDATE purchase_order SET received=received+? WHERE id=? AND ordered-received>=?",quantity,order,quantity)!=1)
            throw new IllegalArgumentException("Quantity exceeds the copies pending on this order.");
        db.update("INSERT INTO receipt(order_id,received_on,quantity) VALUES(?,?,?)",order,today(),quantity);
        long edition = db.queryForObject("SELECT edition_id FROM purchase_order WHERE id=?", Long.class, order);
        ledger.change(edition, quantity, StockLedger.Kind.DELIVERY, staff, order);
    }

    public void adjust(long edition, int counted, String reason, String staff, UUID token) {
        begin(token, 1);
        ledger.adjust(edition, counted, staff, Rules.text(reason, 240));
    }

    public void addEdition(String title, String author, String publisher, String label, java.math.BigDecimal price,
                           int opening, int minimum, String staff) {
        if (opening < 0 || minimum < 0 || label.length() > 80)
            throw new IllegalArgumentException("Check opening stock, minimum stock and edition label.");
        var key = new org.springframework.jdbc.support.GeneratedKeyHolder();
        String safeTitle = Rules.text(title, 200);
        String safeAuthor = Rules.text(author, 160);
        String safePublisher = Rules.text(publisher, 160);
        var safePrice = Rules.price(price);
        db.update(connection -> {
            var statement = connection.prepareStatement("""
                INSERT INTO edition(title,author,publisher,edition_label,price,stock,min_stock) VALUES(?,?,?,?,?,?,?)
                """, new String[]{"id"});
            statement.setString(1, safeTitle);
            statement.setString(2, safeAuthor);
            statement.setString(3, safePublisher);
            statement.setString(4, label.strip());
            statement.setBigDecimal(5, safePrice);
            statement.setInt(6, opening);
            statement.setInt(7, minimum);
            return statement;
        }, key);
        ledger.opening(key.getKey().longValue(), opening, staff);
    }
}
