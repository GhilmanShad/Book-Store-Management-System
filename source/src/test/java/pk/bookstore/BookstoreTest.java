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
    "BOOKSTORE_OWNER_PASSWORD=test-owner-secret"})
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
        assertNotNull(staffNav.selectFirst("a[href='/account/recovery']"));
        assertNull(staffNav.selectFirst("a[href^='/owner']"));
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
        web.perform(get("/owner/publishers").with(user("reader").roles("EMPLOYEE"))).andExpect(status().isForbidden());
        web.perform(post("/owner/sell").with(user("reader").roles("EMPLOYEE")).with(csrf())).andExpect(status().isForbidden());
        web.perform(get("/owner").with(user("owner").roles("OWNER"))).andExpect(status().isOk());
        var book = new PublisherCatalogue.Quote("Oxford Handbook of Ophthalmology", "", "", "Fourth Edition",
            "Oxford University Press Pakistan", "https://oup.com.pk/oxford-handbook-of-ophthalmology-fourth-edition.html",
            new BigDecimal("4225.00"), LocalDateTime.of(2026, 12, 6, 10, 30));
        when(publisherListings.find(PublisherListings.Section.ALL, "Ophthalmology", 1))
            .thenReturn(new PublisherListings.Result(List.of(book), false, true));
        web.perform(get("/owner/publishers").param("q", "Ophthalmology").with(user("owner").roles("OWNER")))
            .andExpect(status().isOk())
            .andExpect(content().string(org.hamcrest.Matchers.containsString("Oxford Handbook of Ophthalmology")))
            .andExpect(content().string(org.hamcrest.Matchers.containsString("PKR 4225.00")))
            .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("type=\"url\""))));
        var catalogue = web.perform(get("/").param("q","Hamida").with(user("owner").roles("OWNER")))
            .andExpect(status().isOk())
            .andExpect(content().string(org.hamcrest.Matchers.containsString("Khyber Pakhtunkhwa"))).andReturn();
        var page = org.jsoup.Jsoup.parse(catalogue.getResponse().getContentAsString());
        assertNotNull(page.selectFirst(".sidebar .workspace-nav a[href='/'][aria-current='page']"));
        assertNotNull(page.selectFirst(".sidebar .workspace-nav a[href='/owner#overview']"));
        assertNotNull(page.selectFirst(".sidebar .workspace-nav a[href='/owner/publishers']"));
        assertNotNull(page.selectFirst(".sidebar form[action='/logout']"));
    }

    @Test void recoveryCodeResetsPasswordOnceAndRevokesExistingSessions() throws Exception {
        String username = "recovery-" + UUID.randomUUID();
        String oldPassword = "employee-original-secret";
        String newPassword = "employee-recovered-secret";
        web.perform(post("/owner/staff").with(user("owner").roles("OWNER")).with(csrf())
            .param("username", username).param("name", "Recovery fixture").param("password", oldPassword))
            .andExpect(status().is3xxRedirection());
        var initialLogin = web.perform(post("/login").with(csrf())
            .param("username", username).param("password", oldPassword)).andExpect(redirectedUrl("/")).andReturn();
        var oldSession = (org.springframework.mock.web.MockHttpSession) initialLogin.getRequest().getSession(false);
        assertNotNull(oldSession);

        web.perform(get("/account/recovery")).andExpect(redirectedUrl("http://localhost/login"));
        web.perform(get("/forgot-password")).andExpect(status().isOk());
        web.perform(post("/account/recovery").session(oldSession).with(csrf()).param("currentPassword", "incorrect"))
            .andExpect(content().string(org.hamcrest.Matchers.containsString("The current password did not match.")));
        var enrollment = web.perform(post("/account/recovery").session(oldSession).with(csrf())
            .param("currentPassword", oldPassword)).andExpect(status().isOk()).andReturn();
        var displayed = org.jsoup.Jsoup.parse(enrollment.getResponse().getContentAsString()).selectFirst(".recovery-code code");
        assertNotNull(displayed);
        String code = displayed.text();
        String stored = db.queryForObject("SELECT recovery_code_hash FROM staff WHERE username=?", String.class, username);
        assertNotNull(stored);
        assertTrue(stored.matches("[0-9a-f]{64}"));
        assertFalse(stored.contains(code.replace("-", "").toLowerCase(java.util.Locale.ROOT)));
        web.perform(get("/account/recovery").session(oldSession))
            .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString(code))));

        web.perform(post("/forgot-password").param("username", username).param("code", code)
            .param("newPassword", newPassword).param("confirmPassword", newPassword))
            .andExpect(status().isForbidden());
        web.perform(post("/forgot-password").with(csrf()).param("username", username).param("code", code)
            .param("newPassword", newPassword).param("confirmPassword", "different-password"))
            .andExpect(content().string(org.hamcrest.Matchers.containsString("The new passwords do not match.")));
        web.perform(post("/forgot-password").with(csrf()).param("username", username).param("code", code)
            .param("newPassword", newPassword).param("confirmPassword", newPassword))
            .andExpect(redirectedUrl("/login?passwordReset"));
        web.perform(get("/").session(oldSession)).andExpect(redirectedUrl("/login"));

        web.perform(post("/forgot-password").with(csrf()).param("username", username).param("code", code)
            .param("newPassword", oldPassword).param("confirmPassword", oldPassword))
            .andExpect(content().string(org.hamcrest.Matchers.containsString("The username or recovery code did not match.")));
        web.perform(post("/login").with(csrf()).param("username", username).param("password", oldPassword))
            .andExpect(redirectedUrl("/login?error"));
        web.perform(post("/login").with(csrf()).param("username", username).param("password", newPassword))
            .andExpect(redirectedUrl("/"));
    }
}
