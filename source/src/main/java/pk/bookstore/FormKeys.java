package pk.bookstore;
import java.util.UUID;
import org.springframework.stereotype.Component;

@Component
public class FormKeys {
    public String next() { return UUID.randomUUID().toString(); }
}
