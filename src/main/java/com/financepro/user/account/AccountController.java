package com.financepro.user.account;

import com.financepro.common.AuditService;
import com.financepro.common.NotificationService;
import com.financepro.common.UploadService;
import com.financepro.model.User;
import com.financepro.repository.UserRepository;
import com.financepro.security.FpUserDetails;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * My Profile, Change Password and Notifications (was user/profile.php, change_password.php,
 * notifications.php). Owned by the user teammate.
 */
@Controller
@RequestMapping("/user")
@RequiredArgsConstructor
public class AccountController {

    /** Same rule as the register page: 8+ chars, upper, lower, number, symbol. */
    public static final String STRONG_PASSWORD = "^(?=.*[a-z])(?=.*[A-Z])(?=.*\\d)(?=.*[^A-Za-z0-9]).{8,}$";

    private final UserRepository users;
    private final JdbcTemplate jdbc;
    private final UploadService uploads;
    private final PasswordEncoder encoder;
    private final AuditService audit;
    private final NotificationService notifications;

    // ---------------------------------------------------------------- Profile

    @GetMapping("/profile")
    public String profile(@AuthenticationPrincipal FpUserDetails me, Model model) {
        int uid = me.getUserId();
        model.addAttribute("user", users.findById(uid).orElseThrow());
        model.addAttribute("stats", jdbc.queryForMap("""
                SELECT (SELECT COUNT(*) FROM income WHERE user_id = ?) AS inc_rows,
                       (SELECT COALESCE(SUM(amount),0) FROM income WHERE user_id = ?) AS inc_amt,
                       (SELECT COUNT(*) FROM expenses WHERE user_id = ?) AS exp_rows,
                       (SELECT COALESCE(SUM(amount),0) FROM expenses WHERE user_id = ?) AS exp_amt,
                       (SELECT COUNT(*) FROM invoices WHERE user_id = ?) AS invoices""", uid, uid, uid, uid, uid));
        page(model, "profile", "My Profile", "Manage your account details");
        return "user/profile";
    }

    @PostMapping("/profile")
    public String saveProfile(@AuthenticationPrincipal FpUserDetails me,
                              @RequestParam String fullName, @RequestParam(required = false) String phone,
                              @RequestParam(required = false) MultipartFile picture,
                              RedirectAttributes flash) {
        List<String> errors = new ArrayList<>();
        String name = fullName.trim();
        String ph = phone == null ? "" : phone.trim();
        if (name.length() < 3 || name.length() > 100) errors.add("Full name must be 3 to 100 characters.");
        if (!ph.isEmpty() && !ph.matches("^[0-9]{10}$")) errors.add("Phone must be 10 digits.");

        User u = users.findById(me.getUserId()).orElseThrow();
        if (errors.isEmpty() && picture != null && !picture.isEmpty()) {
            try {
                u.setProfilePicture(uploads.saveImage(picture, "profile", "user_" + u.getId(), 2L * 1024 * 1024));
            } catch (IllegalArgumentException e) {
                errors.add(e.getMessage());
            }
        }
        if (!errors.isEmpty()) {
            flash.addFlashAttribute("error", String.join(" ", errors));
            return "redirect:/user/profile";
        }
        u.setFullName(name);
        u.setPhone(ph.isEmpty() ? null : ph);
        users.save(u);
        audit.log(u.getId(), "update", "users", u.getId(), "Updated profile");
        flash.addFlashAttribute("success", "Profile updated successfully!");
        return "redirect:/user/profile";
    }

    // ---------------------------------------------------------------- Change password

    @GetMapping("/change-password")
    public String passwordForm(Model model) {
        page(model, "password", "Change Password", "Keep your account secure");
        return "user/change-password";
    }

    @PostMapping("/change-password")
    public String changePassword(@AuthenticationPrincipal FpUserDetails me,
                                 @RequestParam String currentPassword, @RequestParam String newPassword,
                                 @RequestParam String confirmPassword, RedirectAttributes flash) {
        User u = users.findById(me.getUserId()).orElseThrow();
        String error = null;
        if (!encoder.matches(currentPassword, u.getPasswordHash())) error = "Current password is incorrect.";
        else if (!newPassword.matches(STRONG_PASSWORD)) error = "New password needs 8+ characters with upper case, lower case, a number and a symbol.";
        else if (!newPassword.equals(confirmPassword)) error = "New password and confirm password do not match.";
        else if (encoder.matches(newPassword, u.getPasswordHash())) error = "New password must be different from your current password.";
        if (error != null) {
            flash.addFlashAttribute("error", error);
            return "redirect:/user/change-password";
        }
        u.setPasswordHash(encoder.encode(newPassword));
        users.save(u);
        audit.log(u.getId(), "password_change", "users", u.getId(), "Changed password");
        notifications.add(u.getId(), "success", "Password Changed", "Your password was changed. If this wasn't you, contact the administrator.");
        flash.addFlashAttribute("success", "Password changed successfully.");
        return "redirect:/user/change-password";
    }

    // ---------------------------------------------------------------- Notifications

    @GetMapping("/notifications")
    public String notificationsPage(@AuthenticationPrincipal FpUserDetails me, Model model) {
        List<Map<String, Object>> list = notifications.latest(me.getUserId());
        model.addAttribute("items", list);
        page(model, "notifications", "Notifications", "System alerts and updates");
        return "user/notifications";
    }

    /** action = read | delete (one), or read-all | delete-all */
    @PostMapping({"/notifications/{id}/{action}", "/notifications/{action}"})
    public String notificationAction(@AuthenticationPrincipal FpUserDetails me,
                                     @PathVariable(required = false) Integer id, @PathVariable String action,
                                     RedirectAttributes flash) {
        int uid = me.getUserId();
        switch (action) {
            case "read" -> { if (id != null) notifications.markRead(uid, id); }
            case "delete" -> { if (id != null) { notifications.delete(uid, id); flash.addFlashAttribute("success", "Notification deleted."); } }
            case "read-all" -> { notifications.markAllRead(uid); flash.addFlashAttribute("success", "All notifications marked as read."); }
            case "delete-all" -> { notifications.deleteAll(uid); flash.addFlashAttribute("success", "All notifications deleted."); }
            default -> { }
        }
        return "redirect:/user/notifications";
    }

    public static void page(Model model, String active, String title, String subtitle) {
        model.addAttribute("activePage", active);
        model.addAttribute("pageTitle", title);
        model.addAttribute("pageSubtitle", subtitle);
    }
}
