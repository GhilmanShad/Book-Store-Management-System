package pk.bookstore;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.Locale;
import java.util.regex.Pattern;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;

@Service
class PasswordRecovery {
    private static final Pattern CODE = Pattern.compile("[0-9a-f]{32}");
    private static final HexFormat HEX = HexFormat.of();
    private final SecureRandom random = new SecureRandom();
    private final JdbcTemplate db;
    private final BCryptPasswordEncoder passwords;

    PasswordRecovery(JdbcTemplate db, BCryptPasswordEncoder passwords) {
        this.db = db;
        this.passwords = passwords;
    }

    boolean isEnrolled(long accountId) {
        return db.queryForObject("SELECT COUNT(*) FROM staff WHERE id=? AND recovery_code_hash IS NOT NULL",
            Integer.class, accountId) == 1;
    }

    String generate(Access.Account account, String currentPassword) {
        var hashes = db.queryForList("SELECT password_hash FROM staff WHERE id=? AND credential_version=?",
            String.class, account.id, account.credentialVersion);
        if (!Rules.validPassword(currentPassword) || hashes.isEmpty()
            || !passwords.matches(currentPassword, hashes.get(0))) {
            throw new IllegalArgumentException("The current password did not match.");
        }

        byte[] bytes = new byte[16];
        random.nextBytes(bytes);
        String code = HEX.formatHex(bytes);
        int updated = db.update("UPDATE staff SET recovery_code_hash=? WHERE id=? AND credential_version=?",
            digest(code), account.id, account.credentialVersion);
        if (updated != 1) throw new IllegalArgumentException("Sign in again before setting up recovery.");
        return String.join("-", code.substring(0, 8), code.substring(8, 16),
            code.substring(16, 24), code.substring(24)).toUpperCase(Locale.ROOT);
    }

    boolean reset(String username, String enteredCode, String newPassword) {
        if (username.isBlank() || username.length() > 60 || enteredCode.length() > 80
            || !Rules.validPassword(newPassword)) return false;
        String code = enteredCode.replaceAll("[\\s-]+", "").toLowerCase(Locale.ROOT);
        if (!CODE.matcher(code).matches()) return false;

        String hash = digest(code);
        var ids = db.queryForList("SELECT id FROM staff WHERE username=? AND recovery_code_hash=?",
            Long.class, username, hash);
        if (ids.isEmpty()) return false;
        return db.update("""
            UPDATE staff SET password_hash=?, recovery_code_hash=NULL, credential_version=credential_version+1
            WHERE id=? AND recovery_code_hash=?
            """, passwords.encode(newPassword), ids.get(0), hash) == 1;
    }

    private static String digest(String code) {
        try {
            return HEX.formatHex(MessageDigest.getInstance("SHA-256")
                .digest(code.getBytes(StandardCharsets.US_ASCII)));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("SHA-256 is unavailable", impossible);
        }
    }
}
