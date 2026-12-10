package pk.bookstore;

import java.security.Principal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/owner/stock")
class StockController {
    private final Inventory inventory;
    private final StockLedger ledger;
    private final JdbcTemplate db;
    private final Clock clock;

    StockController(Inventory inventory, StockLedger ledger, JdbcTemplate db, Clock clock) {
        this.inventory = inventory;
        this.ledger = ledger;
        this.db = db;
        this.clock = clock;
    }

    @GetMapping
    String list(@RequestParam(required=false) Long edition, @RequestParam(required=false) StockLedger.Kind kind,
                @RequestParam(required=false) @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate from,
                @RequestParam(required=false) @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate to, Model model) {
        model.addAttribute("books", db.queryForList("SELECT * FROM edition ORDER BY title,edition_label,id"));
        model.addAttribute("kinds", StockLedger.Kind.values());
        model.addAttribute("edition", edition);
        model.addAttribute("kind", kind);
        model.addAttribute("from", from);
        model.addAttribute("to", to);
        if (from != null && to != null && from.isAfter(to)) {
            model.addAttribute("error", "Start date must be on or before the end date.");
            model.addAttribute("movements", java.util.List.of());
        } else {
            model.addAttribute("movements", ledger.history(edition, kind,
                from == null ? null : from.atStartOfDay(clock.getZone()).toOffsetDateTime(),
                to == null ? null : to.plusDays(1).atStartOfDay(clock.getZone()).toOffsetDateTime()));
        }
        return "stock-history";
    }

    @PostMapping("/adjust")
    String adjust(@RequestParam long edition, @RequestParam int counted, @RequestParam String reason,
                  @RequestParam UUID token, Principal user, RedirectAttributes flash) {
        try {
            inventory.adjust(edition, counted, reason, user.getName(), token);
            flash.addFlashAttribute("message", "Stock adjustment saved.");
        } catch (IllegalArgumentException invalid) {
            flash.addFlashAttribute("error", invalid.getMessage());
        } catch (DataIntegrityViolationException conflict) {
            flash.addFlashAttribute("error", "The adjustment could not be saved. Review the stock history.");
        }
        return "redirect:/owner/stock";
    }
}
