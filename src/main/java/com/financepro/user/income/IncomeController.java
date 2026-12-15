package com.financepro.user.income;

import com.financepro.model.CategoryType;
import com.financepro.model.Income;
import com.financepro.model.PaymentMode;
import com.financepro.repository.CategoryRepository;
import com.financepro.repository.IncomeRepository;
import com.financepro.security.FpUserDetails;
import com.financepro.user.EntryForm;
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

/** /user/income  (was user/income.php). Owned by the user teammate. */
@Controller
@RequestMapping("/user/income")
@RequiredArgsConstructor
public class IncomeController {

    private static final int PER_PAGE = 10;

    private final IncomeRepository incomeRepo;
    private final CategoryRepository categories;
    private final AuditService audit;
    private final NotificationService notifications;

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
        return "user/income";
    }

    @PostMapping
    public String add(@AuthenticationPrincipal FpUserDetails me,
                      @Valid @ModelAttribute("form") EntryForm form, BindingResult errors,
                      Model model, RedirectAttributes flash) {
        var category = form.getCategoryId() == null ? null
                : categories.findById(form.getCategoryId()).filter(c -> c.getType() == CategoryType.income).orElse(null);
        if (form.getCategoryId() != null && category == null) {
            errors.rejectValue("categoryId", "bad", "Please select a category.");
        }
        if (errors.hasErrors()) {
            fillListModel(me, null, null, null, null, 1, model);
            return "user/income";
        }
        Income i = new Income();
        i.setUserId(me.getUserId());
        i.setCategory(category);
        i.setAmount(form.getAmount());
        i.setDate(form.getDate());
        i.setPaymentMode(form.getPaymentMode() == null ? PaymentMode.cash : form.getPaymentMode());
        i.setDescription(form.getDescription() == null ? null : form.getDescription().trim());
        incomeRepo.save(i);
        audit.log(me.getUserId(), "create", "income", i.getId(), "Added income " + i.getAmount() + " (" + category.getName() + ")");
        flash.addFlashAttribute("success", "Income added successfully!");
        return "redirect:/user/income";
    }

    /** POST (not GET like the PHP ?delete=) so the CSRF token protects it. */
    @PostMapping("/{id}/delete")
    public String delete(@AuthenticationPrincipal FpUserDetails me, @PathVariable int id, RedirectAttributes flash) {
        if (incomeRepo.deleteOwned(id, me.getUserId()) > 0) {
            audit.log(me.getUserId(), "delete", "income", id, "Deleted income #" + id);
            flash.addFlashAttribute("success", "Income deleted.");
        }
        return "redirect:/user/income";
    }

    private void fillListModel(FpUserDetails me, Integer month, Integer year, Integer cat, String search, int page, Model model) {
        LocalDate today = LocalDate.now();
        boolean firstVisit = month == null && year == null;
        Integer m = firstVisit ? Integer.valueOf(today.getMonthValue()) : (month == null || month == 0 ? null : month);
        Integer y = firstVisit ? Integer.valueOf(today.getYear()) : year;
        Integer c = cat == null || cat == 0 ? null : cat;
        String s = search == null || search.isBlank() ? null : search.trim();

        Page<Income> rows = incomeRepo.search(me.getUserId(), m, y, c, s, PageRequest.of(Math.max(page, 1) - 1, PER_PAGE));
        model.addAttribute("rows", rows);
        model.addAttribute("filteredTotal", incomeRepo.searchTotal(me.getUserId(), m, y, c, s));
        model.addAttribute("fMonth", m == null ? 0 : m);
        model.addAttribute("fYear", y == null ? today.getYear() : y);
        model.addAttribute("fCat", c == null ? 0 : c);
        model.addAttribute("fSearch", s == null ? "" : s);
        model.addAttribute("years", java.util.stream.IntStream.rangeClosed(0, 3).map(n -> today.getYear() - n).boxed().toList());
        model.addAttribute("cats", categories.findByTypeOrderByNameAsc(CategoryType.income));
        model.addAttribute("modes", PaymentMode.values());
        model.addAttribute("activePage", "income");
        model.addAttribute("pageTitle", "Income");
        model.addAttribute("pageSubtitle", "Track your earnings");
    }
}
