package pk.bookstore;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Path;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

class PasswordRecoveryMigrationTest {
    @Test void upgradesExistingStockAndCredentials(@TempDir Path directory) {
        var dataSource = new DriverManagerDataSource(
            "jdbc:h2:file:" + directory.resolve("bookstore") + ";DATABASE_TO_LOWER=TRUE", "sa", "");
        Flyway.configure().dataSource(dataSource).target("3").load().migrate();
        var db = new JdbcTemplate(dataSource);
        db.update("INSERT INTO staff(username,full_name,password_hash,role) VALUES(?,?,?,'OWNER')",
            "owner", "Existing owner", "existing-test-hash");
        db.update("UPDATE edition SET stock=17 WHERE title LIKE 'Paramount Computer%'");

        Flyway.configure().dataSource(dataSource).load().migrate();

        assertEquals("existing-test-hash",
            db.queryForObject("SELECT password_hash FROM staff WHERE username='owner'", String.class));
        assertEquals(0L, db.queryForObject("SELECT credential_version FROM staff WHERE username='owner'", Long.class));
        assertNull(db.queryForObject("SELECT recovery_code_hash FROM staff WHERE username='owner'", String.class));
        assertEquals(17, db.queryForObject("SELECT stock FROM edition WHERE title LIKE 'Paramount Computer%'", Integer.class));
    }
}
