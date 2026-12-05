package pk.bookstore;

import java.time.*;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class Inventory {
    private final JdbcTemplate db;
    private final Clock clock;
    public Inventory(JdbcTemplate db, Clock clock) { this.db=db; this.clock=clock; }
    private LocalDate today() { return LocalDate.now(clock); }
    private void begin(UUID token, int quantity) {
        Rules.quantity(quantity);
        db.update("INSERT INTO posted_action(token) VALUES(?)", token);
    }
    public void sell(long edition, int quantity, UUID token) {
        begin(token,quantity);
        if (db.update("UPDATE edition SET stock=stock-? WHERE id=? AND stock>=?",quantity,edition,quantity)!=1)
            throw new IllegalArgumentException("Insufficient stock or unknown edition.");
        db.update("INSERT INTO sale(edition_id,sold_on,quantity,unit_price) SELECT id,?,?,price FROM edition WHERE id=?",
            today(),quantity,edition);
    }
    public void acceptReturn(long sale, int quantity, UUID token) {
        begin(token,quantity);
        var record=db.queryForMap("SELECT edition_id,sold_on FROM sale WHERE id=? FOR UPDATE",sale);
        LocalDate returnDay = today();
        Rules.returnDate(((java.sql.Date)record.get("sold_on")).toLocalDate(),returnDay);
        if (db.update("UPDATE sale SET returned=returned+? WHERE id=? AND quantity-returned>=?",quantity,sale,quantity)!=1)
            throw new IllegalArgumentException("Return exceeds the copies remaining on this sale.");
        db.update("INSERT INTO customer_return(sale_id,returned_on,quantity) VALUES(?,?,?)",sale,returnDay,quantity);
        db.update("UPDATE edition SET stock=stock+? WHERE id=?",quantity,record.get("edition_id"));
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
