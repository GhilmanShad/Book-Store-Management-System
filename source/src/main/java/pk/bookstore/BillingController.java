package pk.bookstore;

import java.math.BigDecimal;
import java.security.Principal;
import java.util.List;
import java.util.UUID;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.http.HttpStatus;

@Controller
class BillingController {
    private final Inventory inventory;
    private final BillingRepository billing;

    BillingController(Inventory inventory, BillingRepository billing) {
        this.inventory = inventory;
        this.billing = billing;
    }

    @PostMapping("/sales/checkout")
    String checkout(@RequestParam(name="edition", defaultValue="") List<Long> editions,
                    @RequestParam(name="quantity", defaultValue="") List<Integer> quantities,
                    @RequestParam UUID token, Principal user, RedirectAttributes flash) {
        try {
            long invoice = inventory.checkout(editions, quantities, token, user.getName());
            return "redirect:/sales/invoices/" + invoice;
        } catch (IllegalArgumentException invalid) {
            flash.addFlashAttribute("error", invalid.getMessage());
        } catch (DataIntegrityViolationException conflict) {
            flash.addFlashAttribute("error", "The sale could not be recorded. Check sales history before trying again.");
        }
        return "redirect:/sales";
    }

    @PostMapping("/sales/invoices/{id}/return")
    String acceptReturn(@PathVariable long id, @RequestParam(required=false) Long sale, @RequestParam(required=false) Integer quantity,
                        @RequestParam UUID token, @RequestParam(defaultValue="false") boolean resellable,
                        @RequestParam(defaultValue="false") boolean all,
                        Principal user, RedirectAttributes flash) {
        try {
            if (all && sale == null && quantity == null) {
                inventory.returnRemaining(id, token, resellable, user.getName());
            } else {
                if (sale == null || quantity == null) throw new IllegalArgumentException("Select a sale line and quantity.");
                inventory.acceptReturn(id, sale, quantity, token, resellable, user.getName());
            }
            flash.addFlashAttribute("message", "Return recorded. See the refund amount below.");
        } catch (IllegalArgumentException invalid) {
            flash.addFlashAttribute("error", invalid.getMessage());
        } catch (DataIntegrityViolationException | EmptyResultDataAccessException conflict) {
            flash.addFlashAttribute("error", "The return could not be recorded. Check the invoice history.");
        }
        return "redirect:/sales/invoices/" + id;
    }

    @GetMapping("/sales/availability")
    @ResponseBody
    List<BillingRepository.Availability> availability() {
        return billing.availability();
    }

    @GetMapping("/sales/invoices/{id}")
    String invoice(@PathVariable long id, Model model, HttpServletRequest request) {
        try {
            model.addAttribute("invoice", billing.invoice(id));
        } catch (EmptyResultDataAccessException missing) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        var lines = billing.lines(id);
        model.addAttribute("lines", lines);
        model.addAttribute("returns", billing.returns(id));
        model.addAttribute("total", lines.stream().map(row -> (BigDecimal) row.get("line_total"))
            .reduce(BigDecimal.ZERO, BigDecimal::add));
        model.addAttribute("canManage", request.isUserInRole("OWNER"));
        return "invoice";
    }
}
