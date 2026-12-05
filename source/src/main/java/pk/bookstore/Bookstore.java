package pk.bookstore;

import java.time.Clock;
import java.time.ZoneId;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

@SpringBootApplication
public class Bookstore {
    public static void main(String[] args) { SpringApplication.run(Bookstore.class, args); }
    @Bean Clock shopClock() { return Clock.system(ZoneId.of("Asia/Karachi")); }
}
