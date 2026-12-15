package com.financepro.user.goal;

import com.financepro.model.FinancialGoal;
import com.financepro.model.GoalPriority;
import com.financepro.repository.FinancialGoalRepository;
import com.financepro.security.FpUserDetails;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.math.BigDecimal;

/** /user/goals  (was user/goals.php). Needs the financial_goals table from erp_upgrade.sql. Owned by the user teammate. */
@Controller
@RequestMapping("/user/goals")
@RequiredArgsConstructor
public class GoalController {

    private final FinancialGoalRepository goals;

    @GetMapping
    public String page(@AuthenticationPrincipal FpUserDetails me, Model model) {
        if (!model.containsAttribute("form")) model.addAttribute("form", new GoalForm());
        fill(me, model);
        return "user/goals";
    }

    @PostMapping
    public String add(@AuthenticationPrincipal FpUserDetails me,
                      @Valid @ModelAttribute("form") GoalForm form, BindingResult errors,
                      Model model, RedirectAttributes flash) {
        if (errors.hasErrors()) {
            fill(me, model);
            model.addAttribute("reopenAddModal", true);
            return "user/goals";
        }
        FinancialGoal g = new FinancialGoal();
        g.setUserId(me.getUserId());
        g.setName(form.getName().trim());
        g.setTargetAmount(form.getTargetAmount());
        g.setSavedAmount(form.getSavedAmount() == null ? BigDecimal.ZERO : form.getSavedAmount());
        g.setDeadline(form.getDeadline());
        g.setPriority(form.getPriority() == null ? GoalPriority.Medium : form.getPriority());
        goals.save(g);
        flash.addFlashAttribute("success", "Goal '" + g.getName() + "' created successfully!");
        return "redirect:/user/goals";
    }

    @PostMapping("/{id}/saved")
    public String updateSaved(@AuthenticationPrincipal FpUserDetails me, @PathVariable int id,
                              @RequestParam(required = false) BigDecimal savedAmount, RedirectAttributes flash) {
        if (savedAmount == null) {
            flash.addFlashAttribute("error", "Please enter the amount saved so far.");
            return "redirect:/user/goals";
        }
        goals.findByIdAndUserId(id, me.getUserId()).ifPresent(g -> {
            g.setSavedAmount(savedAmount.max(BigDecimal.ZERO));
            goals.save(g);
            flash.addFlashAttribute("success", "Goal progress updated!");
        });
        return "redirect:/user/goals";
    }

    @PostMapping("/{id}/delete")
    public String delete(@AuthenticationPrincipal FpUserDetails me, @PathVariable int id, RedirectAttributes flash) {
        if (goals.deleteOwned(id, me.getUserId()) > 0) flash.addFlashAttribute("success", "Goal removed.");
        return "redirect:/user/goals";
    }

    private void fill(FpUserDetails me, Model model) {
        model.addAttribute("goals", goals.findByUserIdOrderByPriorityDescDeadlineAsc(me.getUserId()));
        model.addAttribute("priorities", GoalPriority.values());
        model.addAttribute("activePage", "goals");
        model.addAttribute("pageTitle", "Financial Goals");
        model.addAttribute("pageSubtitle", "Track your savings goals and milestones");
    }
}
