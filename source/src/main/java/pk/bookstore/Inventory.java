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
    public Inventory(JdbcTemplate db, Clock clock, BillingRepository billing) {
        this.db=db; this.clock=clock; this.billing=billing;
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
            if (db.update("UPDATE edition SET stock=stock-? WHERE id=? AND stock>=?",
                item.getValue(), item.getKey(), item.getValue()) != 1)
                throw new IllegalArgumentException("Insufficient stock or unknown edition. No books were sold.");
            billing.addLine(invoice, item.getKey(), item.getValue(), at.toLocalDate());
        }
        return invoice;
    }
    public void acceptReturn(long sale, int quantity, UUID token) {
        acceptReturn(null, sale, quantity, token, true, null);
    }

    public void acceptReturn(Long invoice, long sale, int quantity, UUID token, boolean resellable, String staff) {
        begin(token,quantity);
        var record=db.queryForMap("SELECT edition_id,sold_on,invoice_id FROM sale WHERE id=? FOR UPDATE",sale);
        if (invoice != null && ((Number) record.get("invoice_id")).longValue() != invoice)
            throw new IllegalArgumentException("That line does not belong to this invoice.");
        var at = LocalDateTime.now(clock);
        LocalDate returnDay = at.toLocalDate();
        Rules.returnDate(((java.sql.Date)record.get("sold_on")).toLocalDate(),returnDay);
        if (db.update("UPDATE sale SET returned=returned+? WHERE id=? AND quantity-returned>=?",quantity,sale,quantity)!=1)
            throw new IllegalArgumentException("Return exceeds the copies remaining on this sale.");
        db.update("""
            INSERT INTO customer_return(sale_id,returned_on,quantity,handled_at,handled_by,resellable)
            VALUES(?,?,?,?,?,?)
            """, sale, returnDay, quantity, at, staff, resellable);
        if (resellable) db.update("UPDATE edition SET stock=stock+? WHERE id=?",quantity,record.get("edition_id"));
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
        begin(token,quantity);
        if(db.update("UPDATE purchase_order SET received=received+? WHERE id=? AND ordered-received>=?",quantity,order,quantity)!=1)
            throw new IllegalArgumentException("Quantity exceeds the copies pending on this order.");
        db.update("INSERT INTO receipt(order_id,received_on,quantity) VALUES(?,?,?)",order,today(),quantity);
        db.update("UPDATE edition SET stock=stock+? WHERE id=(SELECT edition_id FROM purchase_order WHERE id=?)",quantity,order);
    }
}
