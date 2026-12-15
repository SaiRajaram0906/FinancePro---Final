package com.financepro.auth;

import com.financepro.common.AuditService;
import com.financepro.model.User;
import com.financepro.repository.UserRepository;
import com.financepro.user.account.AccountController;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.Optional;

/**
 * Forgot / reset password (was forgot_password.php + reset_password.php).
 * Like the PHP version, XAMPP has no mail server, so the reset link is SHOWN ON THE PAGE
 * instead of being emailed. Replace that with Spring Mail (JavaMailSender) for real use.
 * Only a SHA-256 hash of the token is stored in users.reset_token; the link is valid for 30 minutes.
 */
@Controller
@RequiredArgsConstructor
public class PasswordResetController {

    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final AuditService audit;
    private final SecureRandom random = new SecureRandom();

    @GetMapping("/forgot-password")
    public String forgotForm() {
        return "auth/forgot-password";
    }

    @PostMapping("/forgot-password")
    public String forgot(@RequestParam String email, HttpServletRequest req, Model model) {
        Optional<User> found = users.findByEmail(email.trim().toLowerCase());
        if (found.isPresent()) {
            byte[] raw = new byte[32];
            random.nextBytes(raw);
            String token = HexFormat.of().formatHex(raw);
            User u = found.get();
            u.setResetToken(sha256(token));
            u.setResetTokenExpiry(LocalDateTime.now().plusMinutes(30));
            users.save(u);
            audit.log(u.getId(), "password_reset_request", "users", u.getId(), "Requested a password reset link");
            String base = req.getRequestURL().toString().replace(req.getRequestURI(), req.getContextPath());
            model.addAttribute("resetLink", base + "/reset-password?token=" + token);
        }
        // Same message either way, so nobody can test which emails have accounts.
        model.addAttribute("success", "If that email has an account, a reset link has been created.");
        return "auth/forgot-password";
    }

    @GetMapping("/reset-password")
    public String resetForm(@RequestParam(required = false) String token, Model model) {
        if (findByToken(token).isEmpty()) model.addAttribute("error", "This reset link is invalid or has expired. Ask for a new one.");
        model.addAttribute("token", token);
        return "auth/reset-password";
    }

    @PostMapping("/reset-password")
    public String reset(@RequestParam String token, @RequestParam String password, @RequestParam String confirmPassword,
                        Model model, RedirectAttributes flash) {
        Optional<User> found = findByToken(token);
        model.addAttribute("token", token);
        if (found.isEmpty()) {
            model.addAttribute("error", "This reset link is invalid or has expired. Ask for a new one.");
            return "auth/reset-password";
        }
        if (!password.matches(AccountController.STRONG_PASSWORD)) {
            model.addAttribute("error", "Password needs 8+ characters with upper case, lower case, a number and a symbol.");
            return "auth/reset-password";
        }
        if (!password.equals(confirmPassword)) {
            model.addAttribute("error", "Passwords do not match.");
            return "auth/reset-password";
        }
        User u = found.get();
        u.setPasswordHash(encoder.encode(password));
        u.setResetToken(null);
        u.setResetTokenExpiry(null);
        users.save(u);
        audit.log(u.getId(), "password_reset", "users", u.getId(), "Reset password with link");
        flash.addFlashAttribute("success", "Password reset. Please sign in with your new password.");
        return "redirect:/login";
    }

    private Optional<User> findByToken(String token) {
        if (token == null || !token.matches("[0-9a-f]{64}")) return Optional.empty();
        return users.findByResetToken(sha256(token))
                .filter(u -> u.getResetTokenExpiry() != null && u.getResetTokenExpiry().isAfter(LocalDateTime.now()));
    }

    private static String sha256(String s) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
