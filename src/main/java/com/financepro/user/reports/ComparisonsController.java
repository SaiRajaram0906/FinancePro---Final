package com.financepro.user.reports;

import com.financepro.common.AccountingGroups;
import com.financepro.common.Fmt;
import com.financepro.security.FpUserDetails;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.*;

/**
 * /user/comparisons (was user/comparisons.php): compare any two periods.
 * mode = month (two months), year (two calendar or financial years), custom (two date ranges).
 */
@Controller
@RequiredArgsConstructor
public class ComparisonsController {

    private final FinanceQueries q;
    private final Fmt fmt;

    /** All numbers for one period. */
    public record PeriodData(String label, LocalDate from, LocalDate to, BigDecimal income, BigDecimal expense,
                             BigDecimal grossProfit, BigDecimal netProfit, BigDecimal budget, BigDecimal budgetUtil,
                             List<Map<String, Object>> catIncome, List<Map<String, Object>> catExpense) {}

    /** One row of the KPI table. goodUp = is a rise good news? */
    public record Kpi(String label, String icon, BigDecimal a, BigDecimal b, boolean goodUp, boolean isPct) {
        public BigDecimal diff() { return a.subtract(b); }
        public BigDecimal change() {
            if (b.signum() == 0) return a.signum() > 0 ? BigDecimal.valueOf(100) : BigDecimal.ZERO;
            return a.subtract(b).multiply(BigDecimal.valueOf(100)).divide(b.abs(), 1, RoundingMode.HALF_UP);
        }
        /** success / danger / secondary for colouring the change */
        public String tone() {
            int s = diff().signum();
            if (s == 0) return "secondary";
            return (s > 0) == goodUp ? "success" : "danger";
        }
    }

    public record CatRow(String name, String icon, BigDecimal a, BigDecimal b) {
        public BigDecimal diff() { return a.subtract(b); }
    }

    public record Insight(String type, String icon, String msg) {}

    @GetMapping("/user/comparisons")
    public String compare(@AuthenticationPrincipal FpUserDetails me,
                          @RequestParam(defaultValue = "month") String mode,
                          @RequestParam(required = false) Integer aMonth, @RequestParam(required = false) Integer aYear,
                          @RequestParam(required = false) Integer bMonth, @RequestParam(required = false) Integer bYear,
                          @RequestParam(defaultValue = "calendar") String fy,
                          @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate aFrom,
                          @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate aTo,
                          @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate bFrom,
                          @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate bTo,
                          Model model) {
        int uid = me.getUserId();
        LocalDate today = LocalDate.now();
        LocalDate[] a, b;
        String la, lb;
        switch (mode) {
            case "year" -> {
                int ay = aYear == null ? today.getYear() : aYear, by = bYear == null ? ay - 1 : bYear;
                boolean isFy = "fy".equals(fy);
                a = isFy ? new LocalDate[]{LocalDate.of(ay, 4, 1), LocalDate.of(ay + 1, 3, 31)} : new LocalDate[]{LocalDate.of(ay, 1, 1), LocalDate.of(ay, 12, 31)};
                b = isFy ? new LocalDate[]{LocalDate.of(by, 4, 1), LocalDate.of(by + 1, 3, 31)} : new LocalDate[]{LocalDate.of(by, 1, 1), LocalDate.of(by, 12, 31)};
                la = isFy ? "FY " + ay + "-" + (ay + 1) % 100 : "CY " + ay;
                lb = isFy ? "FY " + by + "-" + (by + 1) % 100 : "CY " + by;
                model.addAttribute("aYear", ay); model.addAttribute("bYear", by);
            }
            case "custom" -> {
                a = new LocalDate[]{aFrom == null ? today.withDayOfYear(1) : aFrom, aTo == null ? today : aTo};
                b = new LocalDate[]{bFrom == null ? today.minusYears(1).withDayOfYear(1) : bFrom,
                        bTo == null ? today.minusYears(1).withMonth(12).withDayOfMonth(31) : bTo};
                if (a[1].isBefore(a[0])) a = new LocalDate[]{a[1], a[0]};
                if (b[1].isBefore(b[0])) b = new LocalDate[]{b[1], b[0]};
                la = fmt.date(a[0]) + " - " + fmt.date(a[1]);
                lb = fmt.date(b[0]) + " - " + fmt.date(b[1]);
            }
            default -> {
                mode = "month";
                int am = aMonth == null ? today.getMonthValue() : aMonth, ay = aYear == null ? today.getYear() : aYear;
                LocalDate prev = LocalDate.of(ay, am, 1).minusMonths(1);
                int bm = bMonth == null ? prev.getMonthValue() : bMonth, by = bYear == null ? prev.getYear() : bYear;
                a = new LocalDate[]{Periods.monthStart(ay, am), Periods.monthEnd(ay, am)};
                b = new LocalDate[]{Periods.monthStart(by, bm), Periods.monthEnd(by, bm)};
                la = Periods.monthName(am) + " " + ay;
                lb = Periods.monthName(bm) + " " + by;
                model.addAttribute("aMonth", am); model.addAttribute("aYear", ay);
                model.addAttribute("bMonth", bm); model.addAttribute("bYear", by);
            }
        }
        PeriodData pa = load(uid, la, a[0], a[1]), pb = load(uid, lb, b[0], b[1]);

        List<Kpi> kpis = List.of(
                new Kpi("Income", "fa-money-bill-trend-up", pa.income(), pb.income(), true, false),
                new Kpi("Expenses", "fa-receipt", pa.expense(), pb.expense(), false, false),
                new Kpi("Gross Profit", "fa-store", pa.grossProfit(), pb.grossProfit(), true, false),
                new Kpi("Net Profit / Savings", "fa-piggy-bank", pa.netProfit(), pb.netProfit(), true, false),
                new Kpi("Budget", "fa-bullseye", pa.budget(), pb.budget(), true, false),
                new Kpi("Budget Used %", "fa-percent", pa.budgetUtil(), pb.budgetUtil(), false, true));

        model.addAttribute("mode", mode);
        model.addAttribute("fy", fy);
        model.addAttribute("aFrom", a[0]); model.addAttribute("aTo", a[1]);
        model.addAttribute("bFrom", b[0]); model.addAttribute("bTo", b[1]);
        model.addAttribute("pa", pa);
        model.addAttribute("pb", pb);
        model.addAttribute("kpis", kpis);
        model.addAttribute("catExpense", merge(pa.catExpense(), pb.catExpense()));
        model.addAttribute("catIncome", merge(pa.catIncome(), pb.catIncome()));
        model.addAttribute("insights", insights(pa, pb, kpis));
        model.addAttribute("monthNames", Periods.monthNames());
        model.addAttribute("years", Periods.recentYears());
        ReportsController.page(model, "comparisons", "Comparisons", "Compare any two periods side by side");
        return "user/comparisons";
    }

    private PeriodData load(int uid, String label, LocalDate from, LocalDate to) {
        BigDecimal inc = q.income(uid, from, to), exp = q.expense(uid, from, to);
        BigDecimal gross = q.incomeInGroup(uid, from, to, AccountingGroups.DIRECT_INCOME)
                .subtract(q.expenseInGroup(uid, from, to, AccountingGroups.DIRECT_EXPENSE));
        BigDecimal budget = q.budget(uid, from, to);
        return new PeriodData(label, from, to, inc, exp, gross, inc.subtract(exp), budget, FinanceQueries.pct(exp, budget),
                q.incomeByCategory(uid, from, to, null), q.expenseByCategory(uid, from, to, null));
    }

    /** One row per category that appears in either period. */
    private static List<CatRow> merge(List<Map<String, Object>> a, List<Map<String, Object>> b) {
        Map<String, CatRow> rows = new LinkedHashMap<>();
        for (var r : a) rows.put((String) r.get("category_name"), new CatRow((String) r.get("category_name"), (String) r.get("icon_class"), (BigDecimal) r.get("total"), BigDecimal.ZERO));
        for (var r : b) {
            String n = (String) r.get("category_name");
            CatRow old = rows.get(n);
            rows.put(n, new CatRow(n, (String) r.get("icon_class"), old == null ? BigDecimal.ZERO : old.a(), (BigDecimal) r.get("total")));
        }
        List<CatRow> list = new ArrayList<>(rows.values());
        list.sort(Comparator.comparing((CatRow r) -> r.a().max(r.b())).reversed());
        return list;
    }

    private List<Insight> insights(PeriodData a, PeriodData b, List<Kpi> kpis) {
        List<Insight> out = new ArrayList<>();
        BigDecimal inc = kpis.get(0).change(), exp = kpis.get(1).change();
        String A = a.label(), B = b.label();
        if (inc.compareTo(BigDecimal.TEN) > 0) out.add(new Insight("success", "fa-chart-line", "Income is up " + inc + "% in " + A + " compared with " + B + " (" + fmt.money(kpis.get(0).diff().abs()) + " more)."));
        else if (inc.compareTo(BigDecimal.valueOf(-10)) < 0) out.add(new Insight("danger", "fa-chart-line", "Income dropped " + inc.abs() + "% in " + A + " compared with " + B + " (" + fmt.money(kpis.get(0).diff().abs()) + " less)."));
        if (exp.compareTo(BigDecimal.valueOf(15)) > 0) out.add(new Insight("warning", "fa-triangle-exclamation", "Expenses rose " + exp + "% in " + A + ". You spent " + fmt.money(kpis.get(1).diff().abs()) + " more."));
        else if (exp.compareTo(BigDecimal.valueOf(-10)) < 0) out.add(new Insight("success", "fa-circle-check", "Expenses fell " + exp.abs() + "% in " + A + ". You saved " + fmt.money(kpis.get(1).diff().abs()) + " on spending."));
        if (a.netProfit().signum() > 0 && b.netProfit().signum() <= 0) out.add(new Insight("success", "fa-trophy", A + " is in profit (" + fmt.money(a.netProfit()) + ") while " + B + " was not."));
        else if (a.netProfit().signum() < 0 && b.netProfit().signum() >= 0) out.add(new Insight("danger", "fa-exclamation-circle", A + " shows a loss of " + fmt.money(a.netProfit().abs()) + " while " + B + " did not."));
        // Biggest category change
        merge(a.catExpense(), b.catExpense()).stream().max(Comparator.comparing(r -> r.diff().abs())).filter(r -> r.diff().signum() != 0)
                .ifPresent(r -> out.add(new Insight(r.diff().signum() > 0 ? "warning" : "info", "fa-tags",
                        "Biggest change in spending: " + r.name() + " (" + (r.diff().signum() > 0 ? "+" : "-") + fmt.money(r.diff().abs()) + ").")));
        if (out.isEmpty()) out.add(new Insight("info", "fa-circle-info", "The two periods look similar. No big changes."));
        return out;
    }
}
