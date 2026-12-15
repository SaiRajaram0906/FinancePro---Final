package com.financepro.user.budget;

import com.financepro.model.Budget;
import com.financepro.model.CategoryType;
import com.financepro.repository.BudgetRepository;
import com.financepro.repository.CategoryRepository;
import com.financepro.security.FpUserDetails;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.Month;
import java.time.format.TextStyle;
import java.util.List;
import java.util.Locale;
import java.util.stream.IntStream;

/** /user/budget  (was user/budget.php). Owned by the user teammate. */
@Controller
@RequestMapping("/user/budget")
@RequiredArgsConstructor
public class BudgetController {

    private final BudgetRepository budgets;
    private final CategoryRepository categories;
    private final JdbcTemplate jdbc;

    /** One budget line with how much was spent against it. */
    public record BudgetRow(Budget budget, BigDecimal spent, int pct, BigDecimal remaining) {}

    @GetMapping
    public String page(@AuthenticationPrincipal FpUserDetails me,
                       @RequestParam(required = false) Integer month,
                       @RequestParam(required = false) Integer year,
                       Model model) {
        LocalDate today = LocalDate.now();
        int m = month == null ? today.getMonthValue() : month;
        int y = year == null ? today.getYear() : year;
        if (!model.containsAttribute("form")) {
            BudgetForm f = new BudgetForm();
            f.setMonth(m);
            f.setYear(y);
            model.addAttribute("form", f);
        }
        fill(me, m, y, model);
        return "user/budget";
    }

    /** Save = insert, or update the amount if that category/month already has a budget. */
    @PostMapping
    public String save(@AuthenticationPrincipal FpUserDetails me,
                       @Valid @ModelAttribute("form") BudgetForm form, BindingResult errors,
                       Model model, RedirectAttributes flash) {
        var cat = form.getCategoryId() == null ? null
                : categories.findById(form.getCategoryId()).filter(c -> c.getType() == CategoryType.expense).orElse(null);
        if (form.getCategoryId() != null && cat == null) errors.rejectValue("categoryId", "bad", "Please select a category.");
        if (errors.hasErrors()) {
            LocalDate t = LocalDate.now();
            fill(me, form.getMonth() == null ? t.getMonthValue() : form.getMonth(), form.getYear() == null ? t.getYear() : form.getYear(), model);
            return "user/budget";
        }
        Budget b = budgets.findOne(me.getUserId(), cat.getId(), form.getMonth(), form.getYear()).orElseGet(Budget::new);
        b.setUserId(me.getUserId());
        b.setCategory(cat);
        b.setMonth(form.getMonth());
        b.setYear(form.getYear());
        b.setAmount(form.getAmount());
        budgets.save(b);
        flash.addFlashAttribute("success", "Budget saved!");
        return "redirect:/user/budget?month=" + form.getMonth() + "&year=" + form.getYear();
    }

    @PostMapping("/{id}/delete")
    public String delete(@AuthenticationPrincipal FpUserDetails me, @PathVariable int id,
                         @RequestParam int month, @RequestParam int year, RedirectAttributes flash) {
        if (budgets.deleteOwned(id, me.getUserId()) > 0) flash.addFlashAttribute("success", "Budget removed.");
        return "redirect:/user/budget?month=" + month + "&year=" + year;
    }

    private void fill(FpUserDetails me, int m, int y, Model model) {
        List<BudgetRow> rows = budgets.findForMonth(me.getUserId(), m, y).stream().map(b -> {
            BigDecimal spent = jdbc.queryForObject(
                    "SELECT COALESCE(SUM(amount),0) FROM expenses WHERE user_id=? AND category_id=? AND MONTH(expense_date)=? AND YEAR(expense_date)=?",
                    BigDecimal.class, me.getUserId(), b.getCategory().getId(), m, y);
            return new BudgetRow(b, spent, percent(spent, b.getAmount()), b.getAmount().subtract(spent));
        }).toList();

        BigDecimal totalBudget = rows.stream().map(r -> r.budget().getAmount()).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal totalSpent = rows.stream().map(BudgetRow::spent).reduce(BigDecimal.ZERO, BigDecimal::add);

        model.addAttribute("rows", rows);
        model.addAttribute("totalBudget", totalBudget);
        model.addAttribute("totalSpent", totalSpent);
        model.addAttribute("overallPct", percent(totalSpent, totalBudget));
        model.addAttribute("selMonth", m);
        model.addAttribute("selYear", y);
        model.addAttribute("monthName", Month.of(m).getDisplayName(TextStyle.FULL, Locale.ENGLISH));
        model.addAttribute("monthNames", IntStream.rangeClosed(1, 12)
                .mapToObj(i -> Month.of(i).getDisplayName(TextStyle.FULL, Locale.ENGLISH)).toList());
        int thisYear = LocalDate.now().getYear();
        model.addAttribute("years", IntStream.rangeClosed(0, 3).map(n -> thisYear - n).boxed().toList());
        model.addAttribute("cats", categories.findByTypeOrderByNameAsc(CategoryType.expense));
        model.addAttribute("activePage", "budget");
        model.addAttribute("pageTitle", "Budget Planner");
        model.addAttribute("pageSubtitle", "Set and track monthly spending limits");
    }

    /** spent / budget as a whole percent, capped at 100 for the progress bar. */
    private static int percent(BigDecimal spent, BigDecimal budget) {
        if (budget == null || budget.signum() <= 0) return 0;
        return Math.min(100, spent.multiply(BigDecimal.valueOf(100)).divide(budget, 0, RoundingMode.HALF_UP).intValue());
    }
}
