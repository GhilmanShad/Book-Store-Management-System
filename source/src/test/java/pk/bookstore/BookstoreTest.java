package pk.bookstore;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import java.time.*;
import java.util.UUID;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.dao.DuplicateKeyException;

@SpringBootTest(properties={"spring.datasource.url=jdbc:h2:mem:booktest;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
    "BOOKSTORE_OWNER_PASSWORD=test-owner-secret"})
@AutoConfigureMockMvc
class BookstoreTest {
    @Autowired Inventory inventory;
    @Autowired JdbcTemplate db;
    @Autowired MockMvc web;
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
        inventory.order(supplier,edition,300,UUID.randomUUID());
        long order=db.queryForObject("SELECT id FROM purchase_order WHERE edition_id=?",Long.class,edition);
        assertEquals(10,stock());
        inventory.receive(order,120,UUID.randomUUID());
        assertEquals(130,stock());
        assertThrows(IllegalArgumentException.class,()->inventory.receive(order,181,UUID.randomUUID()));
        inventory.receive(order,180,UUID.randomUUID());
        assertEquals(310,stock());
    }
    @Test void accessAndTemplateRendering() throws Exception {
        web.perform(get("/")).andExpect(status().is3xxRedirection());
        web.perform(get("/owner").with(user("reader").roles("EMPLOYEE"))).andExpect(status().isForbidden());
        web.perform(post("/owner/sell").with(user("reader").roles("EMPLOYEE")).with(csrf())).andExpect(status().isForbidden());
        web.perform(get("/owner").with(user("owner").roles("OWNER"))).andExpect(status().isOk());
        web.perform(get("/").param("q","Hamida").with(user("owner").roles("OWNER"))).andExpect(status().isOk())
            .andExpect(content().string(org.hamcrest.Matchers.containsString("Khyber Pakhtunkhwa")));
    }
}
