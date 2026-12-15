package com.financepro.admin;

import com.financepro.common.AccountingGroups;
import com.financepro.common.AuditService;
import com.financepro.security.FpUserDetails;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.List;
import java.util.Map;

/**
 * /admin/categories: add, edit and delete the income / expense categories, and choose each one's
 * accounting group (direct items go to the Trading Account, indirect ones to Profit &amp; Loss).
 * New in the Spring Boot version (the PHP app had patch_accounting_groups.php instead). Owned by the admin teammate.
 */
@Controller
@RequestMapping("/admin/categories")
@RequiredArgsConstructor
public class CategoryAdminController {

    public static final List<String> GROUPS = List.of(AccountingGroups.DIRECT_INCOME, AccountingGroups.INDIRECT_INCOME,
            AccountingGroups.DIRECT_EXPENSE, AccountingGroups.INDIRECT_EXPENSE);

    private final JdbcTemplate jdbc;
    private final AuditService audit;

    @GetMapping
    public String list(@RequestParam(required = false) Integer edit, Model model) {
        List<Map<String, Object>> cats = jdbc.queryForList("""
                SELECT c.category_id, c.category_name, c.category_type, c.icon_class, c.accounting_group, c.is_default,
                       (SELECT COUNT(*) FROM income i WHERE i.category_id = c.category_id)
                     + (SELECT COUNT(*) FROM expenses e WHERE e.category_id = c.category_id) AS used
                FROM categories c ORDER BY c.category_type, c.category_name""");
        model.addAttribute("cats", cats);
        model.addAttribute("groups", GROUPS);
        model.addAttribute("editing", edit == null ? null
                : cats.stream().filter(c -> ((Number) c.get("category_id")).intValue() == edit).findFirst().orElse(null));
        AdminController.page(model, "admin_categories", "Categories", "Income and expense categories, and their accounting group");
        return "admin/categories";
    }

    @PostMapping
    public String save(@AuthenticationPrincipal FpUserDetails me,
                       @RequestParam(required = false) Integer id,
                       @RequestParam String name, @RequestParam(defaultValue = "expense") String type,
                       @RequestParam(defaultValue = "") String icon, @RequestParam(defaultValue = "") String group,
                       RedirectAttributes flash) {
        String n = name.trim();
        String t = type.equals("income") ? "income" : "expense";
        String ic = icon.trim().matches("[a-z0-9 \\-]{3,50}") ? icon.trim() : "fa-solid fa-tag";
        String g = GROUPS.contains(group) ? group
                : (t.equals("income") ? AccountingGroups.INDIRECT_INCOME : AccountingGroups.INDIRECT_EXPENSE);
        if (n.isEmpty() || n.length() > 50) {
            flash.addFlashAttribute("error", "Give the category a name of up to 50 characters.");
            return "redirect:/admin/categories" + (id != null ? "?edit=" + id : "");
        }
        Integer clash = jdbc.query("SELECT category_id FROM categories WHERE LOWER(category_name) = LOWER(?) AND category_type = ?",
                rs -> rs.next() ? rs.getInt(1) : null, n, t);
        if (clash != null && !clash.equals(id)) {
            flash.addFlashAttribute("error", "There is already an " + t + " category called \"" + n + "\".");
            return "redirect:/admin/categories" + (id != null ? "?edit=" + id : "");
        }
        if (id == null) {
            jdbc.update("INSERT INTO categories (category_name, category_type, icon_class, accounting_group, is_default, created_by) VALUES (?,?,?,?,1,?)",
                    n, t, ic, g, me.getUserId());
            audit.log(me.getUserId(), "category_added", "categories", null, t + ": " + n);
            flash.addFlashAttribute("success", "Category \"" + n + "\" added.");
        } else {
            // The type (income / expense) is fixed once created, because entries already point at it.
            jdbc.update("UPDATE categories SET category_name = ?, icon_class = ?, accounting_group = ? WHERE category_id = ?", n, ic, g, id);
            audit.log(me.getUserId(), "category_updated", "categories", id, n + " (" + g + ")");
            flash.addFlashAttribute("success", "Category \"" + n + "\" saved.");
        }
        return "redirect:/admin/categories";
    }

    @PostMapping("/{id}/delete")
    public String delete(@AuthenticationPrincipal FpUserDetails me, @PathVariable int id, RedirectAttributes flash) {
        Long used = jdbc.queryForObject("""
                SELECT (SELECT COUNT(*) FROM income WHERE category_id = ?) + (SELECT COUNT(*) FROM expenses WHERE category_id = ?)
                     + (SELECT COUNT(*) FROM budget WHERE category_id = ?)""", Long.class, id, id, id);
        if (used != null && used > 0) {
            flash.addFlashAttribute("error", "This category is used by " + used + " entries or budgets, so it cannot be deleted. Rename it instead.");
            return "redirect:/admin/categories";
        }
        try {
            if (jdbc.update("DELETE FROM categories WHERE category_id = ?", id) > 0) {
                audit.log(me.getUserId(), "category_deleted", "categories", id, null);
                flash.addFlashAttribute("success", "Category deleted.");
            }
        } catch (DataIntegrityViolationException e) {
            flash.addFlashAttribute("error", "This category is still in use, so it cannot be deleted.");
        }
        return "redirect:/admin/categories";
    }
}
