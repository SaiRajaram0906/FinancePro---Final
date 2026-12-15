package com.financepro.user.dashboard;

import com.financepro.common.Fmt;
import com.financepro.security.FpUserDetails;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static com.financepro.user.dashboard.DashboardService.pct;

/** GET /user/dashboard  (was user/dashboard.php). Owned by the user teammate. */
@Controller
@RequiredArgsConstructor
public class DashboardController {

    private final DashboardService svc;
    private final Fmt fmt;

    /** One stat card on the page. tone = a Bootstrap colour name: success, danger, primary, warning... */
    public record Card(String label, String value, String sub, String icon, String tone) {}

    /** One line in "Finance Insights". type = Bootstrap alert colour. */
    public record Insight(String type, String icon, String msg) {}

    @GetMapping("/user/dashboard")
    public String dashboard(@AuthenticationPrincipal FpUserDetails me, Model model) {
        int uid = me.getUserId();
        LocalDate today = LocalDate.now();
        int month = today.getMonthValue(), year = today.getYear();
        LocalDate prev = today.minusMonths(1);
        String monthLabel = today.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH));

        BigDecimal income = svc.incomeFor(uid, month, year);
        BigDecimal expense = svc.expenseFor(uid, month, year);
        BigDecimal balance = income.subtract(expense);
        BigDecimal savingsPct = pct(balance, income);

        BigDecimal ytdIncome = svc.incomeYear(uid, year);
        BigDecimal ytdExpense = svc.expenseYear(uid, year);
        BigDecimal netProfit = ytdIncome.subtract(ytdExpense);
        BigDecimal expenseRatio = pct(ytdExpense, ytdIncome);

        BigDecimal totalBudget = svc.budgetFor(uid, month, year);
        BigDecimal budgetUtil = pct(expense, totalBudget);

        BigDecimal[] goals = svc.goalSummary(uid);
        BigDecimal goalPct = pct(goals[2], goals[1]);

        BigDecimal prevIncome = svc.incomeFor(uid, prev.getMonthValue(), prev.getYear());
        BigDecimal prevExpense = svc.expenseFor(uid, prev.getMonthValue(), prev.getYear());
        BigDecimal incomeGrowth = pct(income.subtract(prevIncome), prevIncome);
        BigDecimal expenseGrowth = pct(expense.subtract(prevExpense), prevExpense);
        BigDecimal prevSavings = prevIncome.subtract(prevExpense);
        BigDecimal savingsGrowth = prevSavings.signum() > 0 ? pct(balance.subtract(prevSavings), prevSavings.abs()) : BigDecimal.ZERO;

        List<Map<String, Object>> topCats = svc.topExpenseCategories(uid, month, year);
        String topName = topCats.isEmpty() ? "N/A" : (String) topCats.get(0).get("category_name");
        BigDecimal topTotal = topCats.isEmpty() ? BigDecimal.ZERO : (BigDecimal) topCats.get(0).get("total");

        // Financial health score, same rules as the PHP version
        int health = 50;
        if (gte(savingsPct, 20)) health += 20; else if (gte(savingsPct, 10)) health += 10;
        if (totalBudget.signum() > 0 && !gt(budgetUtil, 80)) health += 10;
        if (!gt(expenseRatio, 70)) health += 10; else if (gt(expenseRatio, 100)) health -= 20;
        if (incomeGrowth.signum() > 0) health += 5;
        if (expenseGrowth.signum() < 0) health += 5;
        health = Math.max(0, Math.min(100, health));

        String toneRatio = gt(expenseRatio, 90) ? "danger" : gt(expenseRatio, 70) ? "warning" : "success";
        String toneBudget = gte(budgetUtil, 100) ? "danger" : gte(budgetUtil, 80) ? "warning" : "success";
        String toneHealth = health >= 70 ? "success" : health >= 50 ? "warning" : "danger";

        model.addAttribute("summaryCards", List.of(
                new Card("Total Income", fmt.money(income), monthLabel, "fa-arrow-trend-up", "success"),
                new Card("Total Expenses", fmt.money(expense), monthLabel, "fa-arrow-trend-down", "danger"),
                new Card("Net Balance", fmt.money(balance), balance.signum() >= 0 ? "Surplus" : "Deficit", "fa-scale-balanced", "primary"),
                new Card("Savings Rate", savingsPct + "%", "of income saved", "fa-piggy-bank", "warning")));
        model.addAttribute("kpiCards", List.of(
                new Card("Net Profit (YTD)", fmt.money(netProfit), null, "fa-arrow-trend-up", netProfit.signum() >= 0 ? "success" : "danger"),
                new Card("Expense Ratio", expenseRatio + "%", null, "fa-chart-pie", toneRatio),
                new Card("Budget Usage", totalBudget.signum() > 0 ? budgetUtil + "%" : "N/A", null, "fa-bullseye", toneBudget),
                new Card("Goal Progress", goals[0].signum() > 0 ? goalPct + "%" : "No Goals", null, "fa-star", "primary"),
                new Card("Financial Health", health + "/100", null, "fa-heart-pulse", toneHealth),
                new Card("Top Expense", topName, fmt.money(topTotal), "fa-receipt", "danger")));

        // Rule-based insights (the PHP page called these "AI Finance Insights")
        List<Insight> insights = new ArrayList<>();
        if (gt(expenseGrowth, 15)) insights.add(new Insight("warning", "fa-triangle-exclamation",
                "Your expenses went up by " + expenseGrowth + "% compared to last month. Consider reviewing your spending."));
        if (incomeGrowth.signum() > 0) insights.add(new Insight("success", "fa-chart-line",
                "Great! Your income grew by " + incomeGrowth + "% compared to last month."));
        if (gt(savingsGrowth, 10)) insights.add(new Insight("success", "fa-piggy-bank",
                "Excellent! Your savings improved by " + savingsGrowth + "% compared to last month."));
        if (totalBudget.signum() > 0 && gte(budgetUtil, 100)) insights.add(new Insight("danger", "fa-exclamation-circle",
                "Budget exceeded! You have spent " + budgetUtil + "% of your monthly budget."));
        else if (totalBudget.signum() > 0 && gte(budgetUtil, 80)) insights.add(new Insight("warning", "fa-bullseye",
                "Budget usage is at " + budgetUtil + "%. You are close to your limit."));
        if (topTotal.signum() > 0) insights.add(new Insight("info", "fa-receipt",
                topName + " is your highest expense this month at " + fmt.money(topTotal) + "."));
        if (income.signum() > 0 && savingsPct.compareTo(BigDecimal.TEN) < 0) insights.add(new Insight("warning", "fa-piggy-bank",
                "Your savings rate is only " + savingsPct + "%. Try to save at least 20% of income."));
        if (gt(expenseRatio, 90)) insights.add(new Insight("danger", "fa-chart-pie",
                "Expense ratio is " + expenseRatio + "%. Your expenses are using almost all your income."));
        if (insights.isEmpty()) insights.add(new Insight("success", "fa-circle-check",
                "Your finances look healthy this month. Keep it up!"));

        model.addAttribute("insights", insights);
        model.addAttribute("monthLabel", monthLabel);
        model.addAttribute("totalIncome", income);
        model.addAttribute("totalExpense", expense);
        for (Map<String, Object> c : topCats) {   // bar width for "Top Expenses"
            c.put("pct", pct((BigDecimal) c.get("total"), expense).min(BigDecimal.valueOf(100)));
        }
        model.addAttribute("topCats", topCats);
        model.addAttribute("recent", svc.recentTransactions(uid));
        model.addAttribute("trend", svc.trend(uid));

        model.addAttribute("activePage", "dashboard");
        model.addAttribute("pageTitle", "Dashboard");
        model.addAttribute("pageSubtitle", "Welcome back, " + me.getFullName() + "!");
        return "user/dashboard";
    }

    private static boolean gt(BigDecimal v, int n) { return v.compareTo(BigDecimal.valueOf(n)) > 0; }
    private static boolean gte(BigDecimal v, int n) { return v.compareTo(BigDecimal.valueOf(n)) >= 0; }
}
