package pk.bookstore;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

@Controller
class PasswordRecoveryController {
    private final PasswordRecovery recovery;

    PasswordRecoveryController(PasswordRecovery recovery) {
        this.recovery = recovery;
    }

    @GetMapping("/account/recovery")
    String settings(@AuthenticationPrincipal Access.Account account, Model model) {
        model.addAttribute("enrolled", recovery.isEnrolled(account.id));
        return "recovery-settings";
    }

    @PostMapping("/account/recovery")
    String generate(@AuthenticationPrincipal Access.Account account, @RequestParam String currentPassword, Model model) {
        try {
            model.addAttribute("recoveryCode", recovery.generate(account, currentPassword));
        } catch (IllegalArgumentException invalid) {
            model.addAttribute("recoveryError", invalid.getMessage());
        }
        return settings(account, model);
    }

    @GetMapping("/forgot-password")
    String forgot() {
        return "forgot-password";
    }

    @PostMapping("/forgot-password")
    String reset(@RequestParam String username, @RequestParam String code, @RequestParam String newPassword,
                 @RequestParam String confirmPassword, Model model) {
        if (!Rules.validPassword(newPassword)) {
            model.addAttribute("recoveryError", "Use at least 12 characters and no more than 72 UTF-8 bytes.");
        } else if (!newPassword.equals(confirmPassword)) {
            model.addAttribute("recoveryError", "The new passwords do not match.");
        } else if (recovery.reset(username.strip(), code, newPassword)) {
            return "redirect:/login?passwordReset";
        } else {
            model.addAttribute("recoveryError", "The username or recovery code did not match.");
        }
        model.addAttribute("username", username);
        return "forgot-password";
    }
}
