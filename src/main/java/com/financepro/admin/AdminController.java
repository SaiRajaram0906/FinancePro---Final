package com.financepro.admin;

import com.financepro.common.AuditService;
import com.financepro.model.UserStatus;
import com.financepro.repository.UserRepository;
import com.financepro.security.FpUserDetails;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * /admin/dashboard and /admin/users (was admin/dashboard.php + admin/users.php).
 * Only ROLE_ADMIN gets here (SecurityConfig). Owned by the admin teammate.
 */
@Controller
@RequestMapping("/admin")
@RequiredArgsConstructor
public class AdminController {

    private final UserRepository users;
    private final JdbcTemplate jdbc;
    private final AuditService audit;

    static void page(Model model, String active, String title, String subtitle) {
        model.addAttribute("activePage", active);
        model.addAttribute("pageTitle", title);
        model.addAttribute("pageSubtitle", subtitle);
    }

    @GetMapping({"", "/dashboard"})
    public String dashboard(Model model) {
        model.addAttribute("totalUsers", jdbc.queryForObject("SELECT COUNT(*) FROM users WHERE role='user'", Long.class));
        model.addAttribute("activeUsers", jdbc.queryForObject("SELECT COUNT(*) FROM users WHERE role='user' AND status='active'", Long.class));
        model.addAttribute("blockedUsers", jdbc.queryForObject("SELECT COUNT(*) FROM users WHERE status='blocked'", Long.class));
        model.addAttribute("totalIncome", jdbc.queryForObject("SELECT COALESCE(SUM(amount),0) FROM income", BigDecimal.class));
        model.addAttribute("totalExpense", jdbc.queryForObject("SELECT COALESCE(SUM(amount),0) FROM expenses", BigDecimal.class));
        model.addAttribute("totalInvoices", jdbc.queryForObject("SELECT COUNT(*) FROM invoices", Long.class));
        model.addAttribute("recentUsers", jdbc.queryForList(
                "SELECT user_id, full_name, email, role, status, created_at FROM users ORDER BY created_at DESC, user_id DESC LIMIT 10"));

        // Income and expenses of all users for the last 6 months (chart)
        List<String> labels = new ArrayList<>();
        List<BigDecimal> inc = new ArrayList<>(), exp = new ArrayList<>();
        YearMonth now = YearMonth.now();
        for (int i = 5; i >= 0; i--) {
            YearMonth ym = now.minusMonths(i);
            labels.add(ym.format(DateTimeFormatter.ofPattern("MMM", Locale.ENGLISH)));
            inc.add(jdbc.queryForObject("SELECT COALESCE(SUM(amount),0) FROM income WHERE income_date BETWEEN ? AND ?",
                    BigDecimal.class, ym.atDay(1), ym.atEndOfMonth()));
            exp.add(jdbc.queryForObject("SELECT COALESCE(SUM(amount),0) FROM expenses WHERE expense_date BETWEEN ? AND ?",
                    BigDecimal.class, ym.atDay(1), ym.atEndOfMonth()));
        }
        model.addAttribute("chartLabels", labels);
        model.addAttribute("chartIncome", inc);
        model.addAttribute("chartExpense", exp);
        page(model, "admin", "Admin Dashboard", "System overview");
        return "admin/dashboard";
    }

    @GetMapping("/users")
    public String users(@RequestParam(defaultValue = "") String search, @RequestParam(defaultValue = "") String status, Model model) {
        StringBuilder sql = new StringBuilder("""
                SELECT u.user_id, u.full_name, u.email, u.phone, u.role, u.status, u.created_at,
                       (SELECT COUNT(*) FROM income WHERE user_id = u.user_id) AS inc_cnt,
                       (SELECT COUNT(*) FROM expenses WHERE user_id = u.user_id) AS exp_cnt
                FROM users u WHERE 1=1""");
        List<Object> args = new ArrayList<>();
        String s = search.trim();
        if (!s.isEmpty()) {
            sql.append(" AND (u.full_name LIKE ? OR u.email LIKE ?)");
            args.add("%" + s + "%");
            args.add("%" + s + "%");
        }
        if (status.equals("active") || status.equals("blocked")) {
            sql.append(" AND u.status = ?");
            args.add(status);
        }
        sql.append(" ORDER BY u.created_at DESC, u.user_id DESC");
        model.addAttribute("users", jdbc.queryForList(sql.toString(), args.toArray()));
        model.addAttribute("search", s);
        model.addAttribute("status", status);
        page(model, "admin_users", "Manage Users", "View, block and manage all user accounts");
        return "admin/users";
    }

    /** Block or unblock a user. An admin cannot block themselves. */
    @PostMapping("/users/{id}/toggle")
    public String toggle(@AuthenticationPrincipal FpUserDetails me, @PathVariable int id, RedirectAttributes flash) {
        if (id == me.getUserId()) {
            flash.addFlashAttribute("error", "You cannot block your own account.");
            return "redirect:/admin/users";
        }
        users.findById(id).ifPresent(u -> {
            u.setStatus(u.isBlocked() ? UserStatus.active : UserStatus.blocked);
            users.save(u);
            audit.log(me.getUserId(), u.isBlocked() ? "user_blocked" : "user_unblocked", "users", id, u.getEmail());
            flash.addFlashAttribute("success", u.getFullName() + (u.isBlocked() ? " is now blocked." : " is active again."));
        });
        return "redirect:/admin/users";
    }

    /** Delete a normal user (and, through the database's ON DELETE CASCADE, all their data). Admins cannot be deleted here. */
    @PostMapping("/users/{id}/delete")
    public String delete(@AuthenticationPrincipal FpUserDetails me, @PathVariable int id, RedirectAttributes flash) {
        if (id == me.getUserId()) {
            flash.addFlashAttribute("error", "You cannot delete your own account.");
            return "redirect:/admin/users";
        }
        String email = jdbc.query("SELECT email FROM users WHERE user_id = ? AND role = 'user'",
                rs -> rs.next() ? rs.getString(1) : null, id);
        if (email == null) {
            flash.addFlashAttribute("error", "Only normal user accounts can be deleted.");
            return "redirect:/admin/users";
        }
        jdbc.update("DELETE FROM users WHERE user_id = ? AND role = 'user'", id);
        audit.log(me.getUserId(), "user_deleted", "users", id, email);
        flash.addFlashAttribute("success", "User deleted.");
        return "redirect:/admin/users";
    }
}
