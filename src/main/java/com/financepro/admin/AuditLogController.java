package com.financepro.admin;

import com.financepro.common.AuditService;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.ArrayList;
import java.util.List;

/** /admin/audit-log (was admin/audit_log.php): who did what, 20 rows a page, with search. Owned by the admin teammate. */
@Controller
@RequiredArgsConstructor
public class AuditLogController {

    private static final int PER_PAGE = 20;
    private final JdbcTemplate jdbc;
    private final AuditService audit;

    @GetMapping("/admin/audit-log")
    public String auditLog(@RequestParam(defaultValue = "1") int page, @RequestParam(defaultValue = "") String search, Model model) {
        String action = audit.actionColumn();   // "action" or "action_type", depending on which SQL migration made the table
        String where = " WHERE 1=1";
        List<Object> args = new ArrayList<>();
        String s = search.trim();
        if (!s.isEmpty()) {
            where += " AND (u.full_name LIKE ? OR u.email LIKE ? OR a." + action + " LIKE ? OR a.table_name LIKE ? OR a.description LIKE ?)";
            for (int i = 0; i < 5; i++) args.add("%" + s + "%");
        }
        long total = jdbc.queryForObject("SELECT COUNT(*) FROM audit_log a LEFT JOIN users u ON a.user_id = u.user_id" + where, Long.class, args.toArray());
        int pages = (int) Math.max(1, (total + PER_PAGE - 1) / PER_PAGE);
        int p = Math.min(Math.max(1, page), pages);
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(PER_PAGE);
        pageArgs.add((p - 1) * PER_PAGE);
        model.addAttribute("logs", jdbc.queryForList("SELECT a.log_id, a." + action + " AS action, a.table_name, a.record_id, a.description, "
                + "a.ip_address, a.created_at, u.full_name, u.email FROM audit_log a LEFT JOIN users u ON a.user_id = u.user_id"
                + where + " ORDER BY a.created_at DESC, a.log_id DESC LIMIT ? OFFSET ?", pageArgs.toArray()));
        model.addAttribute("total", total);
        model.addAttribute("page", p);
        model.addAttribute("pages", pages);
        model.addAttribute("pageFrom", Math.max(1, p - 3));
        model.addAttribute("pageTo", Math.min(pages, p + 3));
        model.addAttribute("search", s);
        AdminController.page(model, "audit_log", "Audit Log", "Every login, change and delete, newest first");
        return "admin/audit-log";
    }
}
