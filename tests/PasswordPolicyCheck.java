package pk.bookstore;
import java.util.List;
import java.util.function.Predicate;
public class PasswordPolicyCheck {
    record Case(String label, String value, boolean expected) {}
    public static void main(String[] args) {
        Predicate<String> policy;
        if (args.length > 0 && args[0].equals("baseline")) {
            // Predicate frozen from the v0.1.0 bootstrap owner configuration.
            policy = p -> !(p.length()<12 || p.getBytes(java.nio.charset.StandardCharsets.UTF_8).length>72);
        } else {
            policy = Rules::validPassword;
        }
        var cases=List.of(new Case("empty","",false), new Case("eleven ASCII","a".repeat(11),false),
            new Case("twelve ASCII","a".repeat(12),true),new Case("72 ASCII bytes","a".repeat(72),true),
            new Case("73 ASCII bytes","a".repeat(73),false),new Case("72 UTF-8 bytes","ب".repeat(36),true),
            new Case("74 UTF-8 bytes","ب".repeat(37),false));
        for (var c: cases) {
            if (policy.test(c.value()) != c.expected()) throw new AssertionError(c.label());
            System.out.println("PASS " + c.label());
        }
    }
}
