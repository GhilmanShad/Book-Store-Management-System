package pk.bookstore;

import java.math.BigDecimal;
import java.time.LocalDate;

public class RulesCheck {
    static int checks;
    static void check(boolean valid, Runnable operation) {
        try {
            operation.run();
            if (!valid) throw new AssertionError("Expected rejection");
        } catch (IllegalArgumentException e) { if(valid) throw e; }
        checks++;
    }
    public static void main(String[] args) {
        LocalDate day=LocalDate.of(2026,12,28);
        for(int i : new int[]{-1,0,1,7,8}) {
            check(i>=0 && i<=7, () -> Rules.returnDate(day,day.plusDays(i)));
        }
        for(int q : new int[]{-1,0,1,3,400}) check(q>0,() -> Rules.quantity(q));
        for(String price : new String[]{"0","1.50","-1","0.001","10000000000"})
            check(price.equals("0") || price.equals("1.50"),() -> Rules.price(new BigDecimal(price)));
        System.out.println(checks+" rule checks passed");
    }
}
