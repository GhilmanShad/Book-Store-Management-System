package pk.bookstore;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.security.Principal;
import java.util.UUID;
import java.util.List;
import java.util.Map;
import org.springframework.dao.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.HandlerMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import jakarta.servlet.http.HttpServletRequest;

@Controller
public class ShopController {
    private static final org.slf4j.Logger log=org.slf4j.LoggerFactory.getLogger(ShopController.class);
    private final JdbcTemplate db;
    private final Inventory inventory;
    private final BillingRepository billing;
    private final DashboardRepository dashboard;
    private final Clock clock;
    private final BCryptPasswordEncoder passwords;
    public ShopController(JdbcTemplate db, Inventory inventory, BCryptPasswordEncoder passwords, BillingRepository billing, DashboardRepository dashboard, Clock clock) {
        this.db=db; this.inventory=inventory; this.passwords=passwords; this.billing=billing; this.dashboard=dashboard; this.clock=clock;
    }
    @GetMapping("/login")
    String login() {
        return "login";
    }
    @GetMapping("/")
    String catalogue(@RequestParam(defaultValue="") String q, Model model, Principal principal) {
        String query=q.strip();
        model.addAttribute("books",db.queryForList("SELECT * FROM edition_availability WHERE LOCATE(LOWER(?),LOWER(title))>0 OR LOCATE(LOWER(?),LOWER(author))>0 OR ?='' ORDER BY title,edition_label",query,query,query));
        model.addAttribute("owner",db.queryForObject("SELECT role FROM staff WHERE username=?",String.class,principal.getName()).equals("OWNER"));
        model.addAttribute("q",query);
        return "catalogue";
    }
    @GetMapping("/owner")
    String desk(Model m) {
        var books = editionList();
        var orders = db.queryForList("SELECT p.*,e.title,e.edition_label,s.name FROM purchase_order p JOIN edition e ON e.id=p.edition_id JOIN supplier s ON s.id=p.supplier_id ORDER BY p.id DESC");
        var sales = saleList();
        long copiesInStock = books.stream().mapToLong(book -> ((Number) book.get("stock")).longValue()).sum();
        long openOrders = orders.stream().filter(order ->
            ((Number) order.get("ordered")).intValue() > ((Number) order.get("received")).intValue()).count();
        var today = LocalDate.now(clock);
        m.addAttribute("metrics", dashboard.totals(today));
        m.addAttribute("bestSellers", dashboard.bestSellers());
        m.addAttribute("dailyTrend", dashboard.dailySales(today));
        m.addAttribute("monthlyTrend", dashboard.monthlySales(today));
        m.addAttribute("distribution", dashboard.stockDistribution());
        m.addAttribute("books", books);
        m.addAttribute("orders", orders);
        m.addAttribute("sales", sales);
        m.addAttribute("invoices", billing.history());
        m.addAttribute("copiesInStock", copiesInStock);
        m.addAttribute("openOrders", openOrders);
        m.addAttribute("lowStock", books.stream().filter(book -> "Low Stock".equals(book.get("stock_status"))).toList());
        m.addAttribute("outOfStock", books.stream().filter(book -> "Out of Stock".equals(book.get("stock_status"))).toList());
        m.addAttribute("staff",db.queryForList("SELECT id,username,full_name FROM staff WHERE role='EMPLOYEE' ORDER BY full_name"));
        m.addAttribute("suppliers",db.queryForList("SELECT * FROM supplier ORDER BY name"));
        m.addAttribute("offers",db.queryForList("SELECT s.name,e.title,e.edition_label FROM supplier_edition x JOIN supplier s ON s.id=x.supplier_id JOIN edition e ON e.id=x.edition_id ORDER BY s.name,e.title,e.edition_label"));
        m.addAttribute("returns",returnList());
        m.addAttribute("receipts",db.queryForList("SELECT * FROM receipt ORDER BY id DESC"));
        return "owner";
    }
    @GetMapping("/sales")
    String salesDesk(Model model, HttpServletRequest request) {
        model.addAttribute("canManage", request.isUserInRole("OWNER"));
        model.addAttribute("books", editionList());
        model.addAttribute("sales", saleList());
        model.addAttribute("invoices", billing.history());
        model.addAttribute("returns", returnList());
        return "sales";
    }

    private List<Map<String, Object>> editionList() {
        return db.queryForList("SELECT * FROM edition_availability ORDER BY title,edition_label");
    }

    private List<Map<String, Object>> saleList() {
        return db.queryForList("SELECT s.*,e.title,e.edition_label FROM sale s JOIN edition e ON e.id=s.edition_id ORDER BY s.id DESC");
    }

    private List<Map<String, Object>> returnList() {
        return db.queryForList("SELECT r.*,e.title FROM customer_return r JOIN sale s ON s.id=r.sale_id JOIN edition e ON e.id=s.edition_id ORDER BY r.id DESC");
    }

    private String salesRedirect(HttpServletRequest request) {
        return request.isUserInRole("OWNER") ? "redirect:/owner#sales" : "redirect:/sales";
    }

    @PostMapping("/owner/book")
    String book(@RequestParam String title,@RequestParam String author,@RequestParam String publisher,
                @RequestParam(defaultValue="") String edition,@RequestParam BigDecimal price,@RequestParam int opening, @RequestParam(defaultValue="5") int minimum) {
        if(opening<0 || minimum<0 || edition.length()>80) throw new IllegalArgumentException("Check opening stock and edition label.");
        db.update("INSERT INTO edition(title,author,publisher,edition_label,price,stock,min_stock) VALUES(?,?,?,?,?,?,?)",
            Rules.text(title,200),Rules.text(author,160),Rules.text(publisher,160),edition.strip(),Rules.price(price),opening,minimum);
        return "redirect:/owner#catalogue";
    }
    @PostMapping("/owner/edit")
    String edit(@RequestParam long id,@RequestParam String title,@RequestParam String author,@RequestParam String publisher,
                @RequestParam(defaultValue="") String edition,@RequestParam BigDecimal price, @RequestParam(required=false) Integer minimum) {
        if(edition.length()>80 || minimum != null && minimum < 0) throw new IllegalArgumentException("Check the edition label and minimum stock.");
        if(db.update("UPDATE edition SET title=?,author=?,publisher=?,edition_label=?,price=?,min_stock=COALESCE(?,min_stock) WHERE id=?",
            Rules.text(title,200),Rules.text(author,160),Rules.text(publisher,160),edition.strip(),Rules.price(price),minimum,id)!=1)
            throw new IllegalArgumentException("Edition no longer exists.");
        return "redirect:/owner#catalogue";
    }
    @PostMapping("/owner/staff")
    String staff(@RequestParam String username,@RequestParam String name,@RequestParam String password) {
        if(!username.matches("[a-z0-9._-]{2,60}") || !Rules.validPassword(password))
            throw new IllegalArgumentException("Use a 2–60 character lowercase login and a password of 12 or more characters (maximum 72 bytes).");
        db.update("INSERT INTO staff(username,full_name,password_hash,role) VALUES(?,?,?,'EMPLOYEE')",
            username,Rules.text(name,120),passwords.encode(password));
        return "redirect:/owner#staff";
    }
    @PostMapping("/owner/staff/update")
    String rename(@RequestParam long id,@RequestParam String name) {
        db.update("UPDATE staff SET full_name=? WHERE id=? AND role='EMPLOYEE'",Rules.text(name,120),id);
        return "redirect:/owner#staff";
    }
    @PostMapping("/owner/staff/remove")
    String remove(@RequestParam long id) {
        db.update("DELETE FROM staff WHERE id=? AND role='EMPLOYEE'",id);
        return "redirect:/owner#staff";
    }
    @PostMapping("/owner/supplier")
    String supplier(@RequestParam String name) {
        db.update("INSERT INTO supplier(name) VALUES(?)",Rules.text(name,160));
        return "redirect:/owner#purchasing";
    }
    @PostMapping("/owner/supply")
    String listSupply(@RequestParam long supplier,@RequestParam long edition) {
        inventory.listSupply(supplier,edition);
        return "redirect:/owner#purchasing";
    }
    @PostMapping("/owner/sell")
    String sell(@RequestParam long edition,@RequestParam int quantity,@RequestParam UUID token, HttpServletRequest request) {
        inventory.checkout(List.of(edition), List.of(quantity), token, request.getRemoteUser()); return salesRedirect(request);
    }
    @PostMapping("/owner/return")
    String giveBack(@RequestParam long sale,@RequestParam int quantity,@RequestParam UUID token, HttpServletRequest request) {
        inventory.acceptReturn(null,sale,quantity,token,true,request.getRemoteUser()); return salesRedirect(request);
    }
    @PostMapping("/owner/order")
    String order(@RequestParam long supplier,@RequestParam long edition,@RequestParam int quantity,@RequestParam UUID token) {
        inventory.order(supplier,edition,quantity,token); return "redirect:/owner#purchasing";
    }
    @PostMapping("/owner/receive")
    String receive(@RequestParam long order,@RequestParam int quantity,@RequestParam UUID token) {
        inventory.receive(order,quantity,token); return "redirect:/owner#purchasing";
    }
    @ExceptionHandler({IllegalArgumentException.class,DataIntegrityViolationException.class,EmptyResultDataAccessException.class})
    String error(RuntimeException exception, RedirectAttributes flash, HttpServletRequest request) {
        log.warn("Bookstore operation rejected ({})", exception.getClass().getSimpleName());
        flash.addFlashAttribute("error",exception instanceof IllegalArgumentException ? exception.getMessage()
            : "That entry already exists, was already submitted, or refers to an unavailable record.");
        var route = request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE);
        var section = switch (String.valueOf(route)) {
            case "/owner/sell", "/owner/return" -> "#sales";
            case "/owner/supplier", "/owner/supply", "/owner/order", "/owner/receive" -> "#purchasing";
            case "/owner/book", "/owner/edit" -> "#catalogue";
            case "/owner/staff", "/owner/staff/update", "/owner/staff/remove" -> "#staff";
            default -> "";
        };
        return section.equals("#sales") ? salesRedirect(request) : "redirect:/owner" + section;
    }
}
