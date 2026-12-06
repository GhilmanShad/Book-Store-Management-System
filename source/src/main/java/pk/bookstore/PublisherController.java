package pk.bookstore;

import java.io.IOException;
import java.time.format.DateTimeFormatter;
import java.util.List;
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
    private final PublisherListings listings;

    PublisherController(PublisherCatalogue publishers, PublisherListings listings) {
        this.publishers = publishers;
        this.listings = listings;
    }

    @GetMapping("/owner/publishers")
    String browse(@RequestParam(defaultValue = "") String q,
                  @RequestParam(defaultValue = "ALL") PublisherListings.Section section,
                  @RequestParam(defaultValue = "1") int page,
                  @RequestParam(defaultValue = "") String product, Model model, HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
        String query = q.strip();
        String link = product.strip();
        int currentPage = Math.max(1, Math.min(PublisherListings.MAX_PAGE, page));
        model.addAttribute("q", query);
        model.addAttribute("sections", PublisherListings.Section.values());
        model.addAttribute("section", section);
        model.addAttribute("page", currentPage);
        if (query.length() > 100) {
            model.addAttribute("searchError", "Search using 100 characters or fewer.");
            model.addAttribute("results", new PublisherListings.Result(List.of(), false, false));
        } else {
            model.addAttribute("results", listings.find(section, query, currentPage));
        }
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
