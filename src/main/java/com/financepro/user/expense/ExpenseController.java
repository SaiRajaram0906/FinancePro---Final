package com.financepro.user.expense;

import com.financepro.user.EntryForm;

import com.financepro.model.CategoryType;
import com.financepro.model.Expense;
import com.financepro.model.PaymentMode;
import com.financepro.repository.CategoryRepository;
import com.financepro.repository.ExpenseRepository;
import com.financepro.security.FpUserDetails;
import jakarta.validation.Valid;
import com.financepro.common.AuditService;
import com.financepro.common.NotificationService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.time.LocalDate;

/** /user/expenses  (was user/expenses.php). Owned by the user teammate. */
@Controller
@RequestMapping("/user/expenses")
@RequiredArgsConstructor
public class ExpenseController {

    private static final int PER_PAGE = 10;

    private final ExpenseRepository expenseRepo;
    private final CategoryRepository categories;
    private final AuditService audit;
    private final NotificationService notifications;
    private final com.financepro.user.account.UserSettingsService settings;
    private final org.springframework.jdbc.core.JdbcTemplate jdbc;

    /** List with filters. month=0 means "All Months". With no month/year given, shows the current month. */
    @GetMapping
    public String list(@AuthenticationPrincipal FpUserDetails me,
                       @RequestParam(required = false) Integer month,
                       @RequestParam(required = false) Integer year,
                       @RequestParam(required = false) Integer cat,
                       @RequestParam(required = false) String search,
                       @RequestParam(defaultValue = "1") int page,
                       Model model) {
        if (!model.containsAttribute("form")) model.addAttribute("form", new EntryForm());
        fillListModel(me, month, year, cat, search, page, model);
        return "user/expenses";
    }

    @PostMapping
    public String add(@AuthenticationPrincipal FpUserDetails me,
                      @Valid @ModelAttribute("form") EntryForm form, BindingResult errors,
                      Model model, RedirectAttributes flash) {
        var category = form.getCategoryId() == null ? null
                : categories.findById(form.getCategoryId()).filter(c -> c.getType() == CategoryType.expense).orElse(null);
        if (form.getCategoryId() != null && category == null) {
            errors.rejectValue("categoryId", "bad", "Please select a category.");
        }
        if (errors.hasErrors()) {
            fillListModel(me, null, null, null, null, 1, model);
            return "user/expenses";
        }
        Expense i = new Expense();
        i.setUserId(me.getUserId());
        i.setCategory(category);
        i.setAmount(form.getAmount());
        i.setDate(form.getDate());
        i.setPaymentMode(form.getPaymentMode() == null ? PaymentMode.cash : form.getPaymentMode());
        i.setDescription(form.getDescription() == null ? null : form.getDescription().trim());
        expenseRepo.save(i);
        audit.log(me.getUserId(), "create", "expenses", i.getId(), "Added expense " + i.getAmount() + " (" + category.getName() + ")");
        warnIfNeeded(me.getUserId(), i);
        flash.addFlashAttribute("success", "Expense added successfully!");
        return "redirect:/user/expenses";
    }

    /** POST (not GET like the PHP ?delete=) so the CSRF token protects it. */
    @PostMapping("/{id}/delete")
    public String delete(@AuthenticationPrincipal FpUserDetails me, @PathVariable int id, RedirectAttributes flash) {
        if (expenseRepo.deleteOwned(id, me.getUserId()) > 0) {
            audit.log(me.getUserId(), "delete", "expenses", id, "Deleted expense #" + id);
            flash.addFlashAttribute("success", "Expense deleted.");
        }
        return "redirect:/user/expenses";
    }

    private void fillListModel(FpUserDetails me, Integer month, Integer year, Integer cat, String search, int page, Model model) {
        LocalDate today = LocalDate.now();
        boolean firstVisit = month == null && year == null;
        Integer m = firstVisit ? Integer.valueOf(today.getMonthValue()) : (month == null || month == 0 ? null : month);
        Integer y = firstVisit ? Integer.valueOf(today.getYear()) : year;
        Integer c = cat == null || cat == 0 ? null : cat;
        String s = search == null || search.isBlank() ? null : search.trim();

        Page<Expense> rows = expenseRepo.search(me.getUserId(), m, y, c, s, PageRequest.of(Math.max(page, 1) - 1, PER_PAGE));
        model.addAttribute("rows", rows);
        model.addAttribute("filteredTotal", expenseRepo.searchTotal(me.getUserId(), m, y, c, s));
        model.addAttribute("fMonth", m == null ? 0 : m);
        model.addAttribute("fYear", y == null ? today.getYear() : y);
        model.addAttribute("fCat", c == null ? 0 : c);
        model.addAttribute("fSearch", s == null ? "" : s);
        model.addAttribute("years", java.util.stream.IntStream.rangeClosed(0, 3).map(n -> today.getYear() - n).boxed().toList());
        model.addAttribute("cats", categories.findByTypeOrderByNameAsc(CategoryType.expense));
        model.addAttribute("modes", PaymentMode.values());
        model.addAttribute("activePage", "expenses");
        model.addAttribute("pageTitle", "Expenses");
        model.addAttribute("pageSubtitle", "Track your spending");
    }

    /** Notifications like the PHP v2: a large single expense, or the category budget for that month going over. */
    private void warnIfNeeded(int uid, Expense e) {
        var limit = settings.get(uid).getLargeExpenseThreshold();
        if (limit != null && limit.signum() > 0 && e.getAmount().compareTo(limit) >= 0) {
            notifications.add(uid, "warning", "Large Expense", "You recorded a large expense of Rs. " + e.getAmount()
                    + " in " + e.getCategory().getName() + ".");
        }
        var row = jdbc.queryForList("""
                SELECT b.budget_amount,
                       (SELECT COALESCE(SUM(amount),0) FROM expenses x WHERE x.user_id = b.user_id AND x.category_id = b.category_id
                          AND MONTH(x.expense_date) = b.budget_month AND YEAR(x.expense_date) = b.budget_year) AS spent
                FROM budget b WHERE b.user_id = ? AND b.category_id = ? AND b.budget_month = ? AND b.budget_year = ?""",
                uid, e.getCategory().getId(), e.getDate().getMonthValue(), e.getDate().getYear());
        if (!row.isEmpty()) {
            var budget = (java.math.BigDecimal) row.get(0).get("budget_amount");
            var spent = (java.math.BigDecimal) row.get(0).get("spent");
            if (spent.compareTo(budget) > 0 && spent.subtract(e.getAmount()).compareTo(budget) <= 0) {
                notifications.add(uid, "danger", "Budget Exceeded", e.getCategory().getName() + " is over budget: spent Rs. "
                        + spent + " of Rs. " + budget + ".");
            }
        }
    }
}
