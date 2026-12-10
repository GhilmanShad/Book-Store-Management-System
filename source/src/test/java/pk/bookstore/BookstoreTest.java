package pk.bookstore;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import java.time.*;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.dao.DuplicateKeyException;

@SpringBootTest(properties={"spring.datasource.url=jdbc:h2:mem:booktest;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
    "BOOKSTORE_OWNER_PASSWORD=test-owner-secret", "bookstore.publisher.auto-sync=false"})
@AutoConfigureMockMvc
class BookstoreTest {
    @Autowired Inventory inventory;
    @Autowired JdbcTemplate db;
    @Autowired MockMvc web;
    @MockitoBean PublisherListings publisherListings;
    long edition;
    @BeforeEach void fixture() {
        String title=UUID.randomUUID().toString();
        db.update("INSERT INTO edition(title,author,publisher,price,stock) VALUES(?,?,?,100,10)",title,"Test","Fixture");
        edition=db.queryForObject("SELECT id FROM edition WHERE title=?",Long.class,title);
    }
    int stock(){return db.queryForObject("SELECT stock FROM edition WHERE id=?",Integer.class,edition);}
    long sale(){return db.queryForObject("SELECT id FROM sale WHERE edition_id=?",Long.class,edition);}
    @Test void saleReturnAndDuplicateProtection() {
        var token=UUID.randomUUID();
        inventory.sell(edition,3,token);
        assertThrows(DuplicateKeyException.class,()->inventory.sell(edition,3,token));
        assertEquals(7,stock());
        inventory.acceptReturn(sale(),2,UUID.randomUUID());
        assertEquals(9,stock());
        assertThrows(IllegalArgumentException.class,()->inventory.acceptReturn(sale(),2,UUID.randomUUID()));
        assertThrows(IllegalArgumentException.class,()->inventory.sell(edition,10,UUID.randomUUID()));
        assertEquals(9,stock());
    }
    @Test void failedSaleInsertRollsBackStockAndToken() {
        UUID token=UUID.randomUUID();
        db.execute("ALTER TABLE sale ADD CONSTRAINT simulate_insert_failure CHECK (edition_id <> " + edition + ")");
        try {
            assertThrows(org.springframework.dao.DataIntegrityViolationException.class,
                () -> inventory.sell(edition,1,token));
            assertEquals(10,stock());
        } finally {
            db.execute("ALTER TABLE sale DROP CONSTRAINT simulate_insert_failure");
        }
        inventory.sell(edition,1,token);
        assertEquals(9,stock());
    }
    @Test void ineligibleReturnDoesNotChangeStock() {
        inventory.sell(edition,1,UUID.randomUUID());
        db.update("UPDATE sale SET sold_on=? WHERE id=?",LocalDate.now(ZoneId.of("Asia/Karachi")).minusDays(8),sale());
        assertThrows(IllegalArgumentException.class,()->inventory.acceptReturn(sale(),1,UUID.randomUUID()));
        assertEquals(9,stock());
    }
    @Test void partialDeliveries() {
        db.update("INSERT INTO supplier(name) VALUES('Integration supplier')");
        long supplier=db.queryForObject("SELECT id FROM supplier WHERE name='Integration supplier'",Long.class);
        inventory.listSupply(supplier,edition);
        inventory.listSupply(supplier,edition);
        assertEquals(10,stock());
        inventory.order(supplier,edition,300,UUID.randomUUID());
        assertEquals(1,db.queryForObject("SELECT COUNT(*) FROM supplier_edition WHERE supplier_id=? AND edition_id=?",Integer.class,supplier,edition));
        long order=db.queryForObject("SELECT id FROM purchase_order WHERE edition_id=?",Long.class,edition);
        assertEquals(10,stock());
        inventory.receive(order,120,UUID.randomUUID());
        assertEquals(130,stock());
        assertThrows(IllegalArgumentException.class,()->inventory.receive(order,181,UUID.randomUUID()));
        inventory.receive(order,180,UUID.randomUUID());
        assertEquals(310,stock());
    }
    @Test void laterPriceChangePreservesAmountPaid() {
        inventory.sell(edition,2,UUID.randomUUID());
        db.update("UPDATE edition SET price=225.50 WHERE id=?",edition);
        var paid=db.queryForObject("SELECT unit_price FROM sale WHERE id=?",java.math.BigDecimal.class,sale());
        assertEquals(0,paid.compareTo(new java.math.BigDecimal("100.00")));
    }
    @Test void deletedLoginCannotRecoverAnOldSession() throws Exception {
        String username="staff-" + UUID.randomUUID();
        String password="employee-test-secret";
        var owner=user("owner").roles("OWNER");
        web.perform(post("/owner/staff").with(owner).with(csrf())
            .param("username",username).param("name","Test reader").param("password",password))
            .andExpect(status().is3xxRedirection());
        var login=web.perform(post("/login").with(csrf()).param("username",username).param("password",password))
            .andExpect(status().is3xxRedirection()).andReturn();
        var session=(org.springframework.mock.web.MockHttpSession)login.getRequest().getSession(false);
        assertNotNull(session);
        var staffCatalogue = web.perform(get("/").session(session)).andExpect(status().isOk()).andReturn();
        var staffNav = org.jsoup.Jsoup.parse(staffCatalogue.getResponse().getContentAsString()).selectFirst(".workspace-nav");
        assertNotNull(staffNav);
        assertNotNull(staffNav.selectFirst("a[href='/'][aria-current='page']"));
        assertNotNull(staffNav.selectFirst("a[href='/sales']"));
        assertNotNull(staffNav.selectFirst("a[href='/owner/publishers']"));
        assertNull(staffNav.selectFirst("a[href^='/owner#']"));
        Long id=db.queryForObject("SELECT id FROM staff WHERE username=?",Long.class,username);
        web.perform(post("/owner/staff/remove").with(owner).with(csrf()).param("id",id.toString()))
            .andExpect(status().is3xxRedirection());
        web.perform(post("/owner/staff").with(owner).with(csrf())
            .param("username",username).param("name","Replacement reader").param("password",password))
            .andExpect(status().is3xxRedirection());
        web.perform(get("/").session(session)).andExpect(redirectedUrl("/login"));
    }
    @Test void accessAndTemplateRendering() throws Exception {
        web.perform(get("/")).andExpect(status().is3xxRedirection());
        web.perform(get("/owner").with(user("reader").roles("EMPLOYEE"))).andExpect(status().isForbidden());
        web.perform(get("/owner").with(user("owner").roles("OWNER"))).andExpect(status().isOk());
        var book = new PublisherCatalogue.Quote("Oxford Handbook of Ophthalmology", "", "", "Fourth Edition",
            "Oxford University Press Pakistan", "https://oup.com.pk/oxford-handbook-of-ophthalmology-fourth-edition.html",
            new BigDecimal("4225.00"), LocalDateTime.of(2026, 12, 6, 10, 30));
        when(publisherListings.find(PublisherListings.Section.ALL, "Ophthalmology"))
            .thenReturn(new PublisherListings.Result(List.of(book), 1));
        var publishers = web.perform(get("/owner/publishers").param("q", "Ophthalmology").param("page", "2")
                .with(user("owner").roles("OWNER")))
            .andExpect(status().isOk())
            .andExpect(content().string(org.hamcrest.Matchers.containsString("Oxford Handbook of Ophthalmology")))
            .andExpect(content().string(org.hamcrest.Matchers.containsString("PKR 4225.00")))
            .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("type=\"url\""))))
            .andReturn();
        var publisherPage = org.jsoup.Jsoup.parse(publishers.getResponse().getContentAsString());
        assertEquals("1 title", publisherPage.selectFirst(".result-count").text());
        assertNull(publisherPage.selectFirst("a[href*='page=']"));
        var catalogue = web.perform(get("/").param("q","Hamida").with(user("owner").roles("OWNER")))
            .andExpect(status().isOk())
            .andExpect(content().string(org.hamcrest.Matchers.containsString("Khyber Pakhtunkhwa"))).andReturn();
        var page = org.jsoup.Jsoup.parse(catalogue.getResponse().getContentAsString());
        assertNotNull(page.selectFirst(".sidebar .workspace-nav a[href='/'][aria-current='page']"));
        assertNotNull(page.selectFirst(".sidebar .workspace-nav a[href='/owner#overview']"));
        assertNotNull(page.selectFirst(".sidebar .workspace-nav a[href='/owner/publishers']"));
        assertNotNull(page.selectFirst(".sidebar form[action='/logout']"));
    }

    @Test void employeeCanSellReturnAndReadPublisherPrices() throws Exception {
        var employee = user("reader").roles("EMPLOYEE");
        web.perform(get("/sales").with(employee)).andExpect(status().isOk());
        when(publisherListings.find(PublisherListings.Section.ALL, ""))
            .thenReturn(new PublisherListings.Result(List.of(), 0));
        var publishers = web.perform(get("/owner/publishers").with(employee)).andExpect(status().isOk()).andReturn();
        var sidebar = org.jsoup.Jsoup.parse(publishers.getResponse().getContentAsString()).selectFirst(".workspace-nav");
        assertNotNull(sidebar);
        assertNull(sidebar.selectFirst("a[href^='/owner#']"));
        web.perform(post("/owner/order").with(employee).with(csrf())).andExpect(status().isForbidden());
        web.perform(post("/owner/book").with(employee).with(csrf())).andExpect(status().isForbidden());
        web.perform(post("/owner/staff").with(employee).with(csrf())).andExpect(status().isForbidden());

        web.perform(post("/owner/sell").with(employee).with(csrf())
            .param("edition", Long.toString(edition)).param("quantity", "3").param("token", UUID.randomUUID().toString()))
            .andExpect(redirectedUrl("/sales"));
        assertEquals(7, stock());
        web.perform(post("/owner/return").with(employee).with(csrf())
            .param("sale", Long.toString(sale())).param("quantity", "1").param("token", UUID.randomUUID().toString()))
            .andExpect(redirectedUrl("/sales"));
        assertEquals(8, stock());
        web.perform(post("/owner/return").with(employee).with(csrf())
            .param("sale", Long.toString(sale())).param("quantity", "3").param("token", UUID.randomUUID().toString()))
            .andExpect(redirectedUrl("/sales")).andExpect(flash().attributeExists("error"));
        assertEquals(8, stock());
    }

    @Test void recoveryPagesAreRemoved() throws Exception {
        var login = web.perform(get("/login")).andExpect(status().isOk()).andReturn();
        var page = org.jsoup.Jsoup.parse(login.getResponse().getContentAsString());
        assertNull(page.selectFirst("a[href='/forgot-password']"));
        var owner = user("owner").roles("OWNER");
        web.perform(get("/account/recovery").with(owner)).andExpect(status().isNotFound());
        web.perform(post("/account/recovery").with(owner).with(csrf())).andExpect(status().isNotFound());
        web.perform(get("/forgot-password").with(owner)).andExpect(status().isNotFound());
        web.perform(post("/forgot-password").with(owner).with(csrf())).andExpect(status().isNotFound());
    }

    @Test void multiBookCheckoutIsAtomicAndKeepsInvoicePrices() throws Exception {
        long other = db.queryForObject("SELECT MIN(id) FROM edition WHERE id<>?", Long.class, edition);
        int available = db.queryForObject("SELECT stock FROM edition WHERE id=?", Integer.class, other);
        var token = UUID.randomUUID();
        assertThrows(IllegalArgumentException.class, () ->
            inventory.checkout(List.of(other, edition), List.of(1, 11), token, "owner"));
        assertEquals(available, db.queryForObject("SELECT stock FROM edition WHERE id=?", Integer.class, other));
        assertEquals(10, stock());
        long invoice = inventory.checkout(List.of(other, edition), List.of(1, 2), token, "owner");
        assertEquals(8, stock());
        assertThrows(DuplicateKeyException.class, () ->
            inventory.checkout(List.of(other, edition), List.of(1, 2), token, "owner"));
        db.update("UPDATE edition SET price=998 WHERE id=?", edition);
        assertEquals(new BigDecimal("100.00"), db.queryForObject(
            "SELECT unit_price FROM sale WHERE edition_id=? AND invoice_id=?", BigDecimal.class, edition, invoice));
        web.perform(get("/sales/invoices/{id}", invoice).with(user("reader").roles("EMPLOYEE")))
            .andExpect(status().isOk())
            .andExpect(content().string(org.hamcrest.Matchers.containsString("INV-" + invoice)));
        db.update("UPDATE edition SET stock=? WHERE id=?", available, other);
    }

    @Test void invoiceReturnsKeepHistoricalRefundsAndRestockOnlyResellableCopies() throws Exception {
        long invoice = inventory.checkout(List.of(edition), List.of(3), UUID.randomUUID(), "reader");
        long line = sale();
        db.update("UPDATE edition SET price=999 WHERE id=?", edition);
        var token = UUID.randomUUID();
        assertThrows(IllegalArgumentException.class,
            () -> inventory.acceptReturn(invoice + 1, line, 1, token, true, "reader"));
        inventory.acceptReturn(invoice, line, 1, token, false, "reader");
        assertEquals(7, stock());
        inventory.acceptReturn(invoice, line, 2, UUID.randomUUID(), true, "reader");
        assertEquals(9, stock());
        assertThrows(IllegalArgumentException.class,
            () -> inventory.acceptReturn(invoice, line, 1, UUID.randomUUID(), true, "reader"));
        assertEquals(new BigDecimal("300.00"), db.queryForObject("""
            SELECT SUM(r.quantity*s.unit_price)
            FROM customer_return r JOIN sale s ON s.id=r.sale_id WHERE s.invoice_id=?
            """, BigDecimal.class, invoice));
    }

    @Test void stockAlertsTrackThresholdBoundariesAndReturns() {
        inventory.sell(edition, 5, UUID.randomUUID());
        assertEquals("Low Stock", stockStatus());
        inventory.acceptReturn(sale(), 1, UUID.randomUUID());
        assertEquals("In Stock", stockStatus());
        inventory.sell(edition, 6, UUID.randomUUID());
        assertEquals("Out of Stock", stockStatus());
    }

    private String stockStatus() {
        return db.queryForObject("SELECT stock_status FROM edition_availability WHERE id=?", String.class, edition);
    }

    @Test void dashboardUsesInvoiceCountsAndHistoricalTotals() throws Exception {
        var dashboard = new DashboardRepository(db);
        var today = LocalDate.now(ZoneId.of("Asia/Karachi"));
        var before = dashboard.totals(today);
        inventory.checkout(List.of(edition), List.of(3), UUID.randomUUID(), "reader");
        inventory.acceptReturn(sale(), 1, UUID.randomUUID());
        db.update("UPDATE edition SET price=999 WHERE id=?", edition);
        var after = dashboard.totals(today);
        assertEquals(1, ((Number) after.get("daily_count")).longValue() - ((Number) before.get("daily_count")).longValue());
        assertEquals(0, new BigDecimal("300").compareTo(((BigDecimal) after.get("daily_gross")).subtract((BigDecimal) before.get("daily_gross"))));
        assertEquals(0, new BigDecimal("100").compareTo(((BigDecimal) after.get("refunds")).subtract((BigDecimal) before.get("refunds"))));
        web.perform(get("/owner").with(user("owner").roles("OWNER")))
            .andExpect(status().isOk())
            .andExpect(content().string(org.hamcrest.Matchers.containsString("<meter")));
    }

    @Test void stockLedgerTracksInventoryAndRestrictsAdjustments() throws Exception {
        inventory.sell(edition, 3, UUID.randomUUID());
        inventory.acceptReturn(sale(), 1, UUID.randomUUID());
        db.update("INSERT INTO supplier(name) VALUES(?)", "Movement-" + edition);
        long supplier = db.queryForObject("SELECT id FROM supplier WHERE name=?", Long.class, "Movement-" + edition);
        inventory.order(supplier, edition, 5, UUID.randomUUID());
        long order = db.queryForObject("SELECT id FROM purchase_order WHERE edition_id=?", Long.class, edition);
        inventory.receive(order, 2, UUID.randomUUID(), "owner");
        inventory.adjust(edition, 4, "Physical count", "owner", UUID.randomUUID());
        assertEquals(List.of("SALE", "RETURN", "DELIVERY", "ADJUSTMENT"), db.queryForList(
            "SELECT kind FROM stock_movement WHERE edition_id=? ORDER BY id", String.class, edition));
        assertEquals(List.of(7, 8, 10, 4), db.queryForList(
            "SELECT updated_stock FROM stock_movement WHERE edition_id=? ORDER BY id", Integer.class, edition));
        assertThrows(IllegalArgumentException.class,
            () -> inventory.adjust(edition, 0, " ", "owner", UUID.randomUUID()));
        assertEquals(4, stock());
        web.perform(get("/owner/stock").with(user("reader").roles("EMPLOYEE"))).andExpect(status().isForbidden());
        web.perform(post("/owner/stock/adjust").with(user("reader").roles("EMPLOYEE")).with(csrf()))
            .andExpect(status().isForbidden());
        String day = LocalDate.now(ZoneId.of("Asia/Karachi")).toString();
        web.perform(get("/owner/stock").with(user("owner").roles("OWNER")).param("edition", Long.toString(edition))
            .param("kind", "ADJUSTMENT").param("from", day).param("to", day))
            .andExpect(status().isOk())
            .andExpect(content().string(org.hamcrest.Matchers.containsString("Physical count")));
    }

    @Test void concurrentSalesCannotOversellOrLeaveAnOrphanMovement() throws Exception {
        var start = new java.util.concurrent.CountDownLatch(1);
        try (var pool = new TestPool()) {
            java.util.concurrent.Callable<Boolean> purchase = () -> {
                start.await();
                try {
                    inventory.checkout(List.of(edition), List.of(7), UUID.randomUUID(), "reader");
                    return true;
                } catch (IllegalArgumentException insufficient) {
                    return false;
                }
            };
            var one = pool.executor.submit(purchase);
            var two = pool.executor.submit(purchase);
            start.countDown();
            assertNotEquals(one.get(10, java.util.concurrent.TimeUnit.SECONDS), two.get(10, java.util.concurrent.TimeUnit.SECONDS));
        }
        assertEquals(3, stock());
        assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM stock_movement WHERE edition_id=?", Integer.class, edition));
    }

    private static class TestPool implements AutoCloseable {
        final java.util.concurrent.ExecutorService executor = java.util.concurrent.Executors.newFixedThreadPool(2);
        public void close() { executor.shutdownNow(); }
    }

    @Test void completeInvoiceReturnIsAtomic() {
        long other = db.queryForObject("SELECT MIN(id) FROM edition WHERE id<>?", Long.class, edition);
        int before = db.queryForObject("SELECT stock FROM edition WHERE id=?", Integer.class, other);
        long invoice = inventory.checkout(List.of(other, edition), List.of(1, 2), UUID.randomUUID(), "reader");
        var today = LocalDate.now(ZoneId.of("Asia/Karachi"));
        db.update("UPDATE sale SET sold_on=? WHERE invoice_id=? AND edition_id=?", today.minusDays(8), invoice, edition);
        var token = UUID.randomUUID();
        assertThrows(IllegalArgumentException.class, () -> inventory.returnRemaining(invoice, token, true, "reader"));
        assertEquals(before - 1, db.queryForObject("SELECT stock FROM edition WHERE id=?", Integer.class, other));
        assertEquals(8, stock());
        db.update("UPDATE sale SET sold_on=? WHERE invoice_id=? AND edition_id=?", today.minusDays(7), invoice, edition);
        inventory.returnRemaining(invoice, token, true, "reader");
        assertEquals(before, db.queryForObject("SELECT stock FROM edition WHERE id=?", Integer.class, other));
        assertEquals(10, stock());
    }
}
