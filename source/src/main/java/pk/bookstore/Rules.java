package pk.bookstore;

import java.math.BigDecimal;
import java.time.LocalDate;

public final class Rules {
    private Rules() {}
    public static boolean validPassword(String password) {
        return password != null && password.length() >= 12
            && password.getBytes(java.nio.charset.StandardCharsets.UTF_8).length <= 72;
    }
    public static void quantity(int amount) {
        if (amount < 1) throw new IllegalArgumentException("Enter a positive quantity.");
    }
    public static void returnDate(LocalDate sale, LocalDate date) {
        if (date.isBefore(sale) || date.isAfter(sale.plusDays(7)))
            throw new IllegalArgumentException("This sale is outside the seven-day return window.");
    }
    public static String text(String value, int max) {
        if (value == null || value.isBlank() || value.strip().length() > max)
            throw new IllegalArgumentException("Enter a value of up to " + max + " characters.");
        return value.strip();
    }
    public static BigDecimal price(BigDecimal value) {
        if (value == null || value.signum() < 0 || value.scale() > 2 || value.compareTo(new BigDecimal("10000000000")) >= 0)
            throw new IllegalArgumentException("Enter a valid PKR price with up to two decimal places.");
        return value;
    }
}
