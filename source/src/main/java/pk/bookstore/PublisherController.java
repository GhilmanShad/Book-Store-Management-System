package pk.bookstore;

import java.io.IOException;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import jakarta.servlet.http.HttpServletResponse;

@Controller
class PublisherController {
    private static final DateTimeFormatter CHECKED_AT =
        DateTimeFormatter.ofPattern("d MMM uuuu, HH:mm 'PKT'", Locale.ENGLISH);
    private final PublisherCatalogue publishers;

    PublisherController(PublisherCatalogue publishers) {
        this.publishers = publishers;
    }

    @GetMapping("/owner/publishers")
    String browse(@RequestParam(defaultValue = "") String q,
                  @RequestParam(defaultValue = "") String product, Model model, HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
        String query = q.strip();
        String link = product.strip();
        model.addAttribute("q", query);
        model.addAttribute("product", link);
        model.addAttribute("references", publishers.search(query));
        if (!link.isEmpty()) {
            try {
                if (link.length() > 500) throw new IllegalArgumentException("The publisher link is too long.");
                String source = publishers.productUrl(link);
                model.addAttribute("source", source);
                var quote = publishers.fetch(source);
                model.addAttribute("quote", quote);
                model.addAttribute("checkedAt", quote.checkedAt().format(CHECKED_AT));
            } catch (IllegalArgumentException | IOException problem) {
                model.addAttribute("lookupError", problem.getMessage());
            }
        }
        return "publishers";
    }
}
