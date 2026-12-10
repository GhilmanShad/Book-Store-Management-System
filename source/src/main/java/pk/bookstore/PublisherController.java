package pk.bookstore;

import java.io.IOException;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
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
                  @RequestParam(defaultValue = "") String product, Model model, HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
        String query = q.strip();
        String link = product.strip();
        model.addAttribute("q", query);
        model.addAttribute("sections", PublisherListings.Section.values());
        model.addAttribute("section", section);
        model.addAttribute("importComplete", listings.isComplete(section));
        if (query.length() > 100) {
            model.addAttribute("searchError", "Search using 100 characters or fewer.");
            model.addAttribute("results", new PublisherListings.Result(List.of(), 0));
        } else {
            model.addAttribute("results", listings.find(section, query));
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
    @PostMapping("/owner/publishers/sync")
    String sync(@RequestParam(defaultValue = "ALL") PublisherListings.Section section,
                @RequestParam(defaultValue = "") String q,
                @RequestParam(defaultValue = "false") boolean restart, RedirectAttributes redirect) {
        redirect.addAttribute("section", section.name());
        redirect.addAttribute("q", q.length() <= 100 ? q : "");
        redirect.addFlashAttribute("sync", listings.sync(section, restart));
        return "redirect:/owner/publishers";
    }
}
