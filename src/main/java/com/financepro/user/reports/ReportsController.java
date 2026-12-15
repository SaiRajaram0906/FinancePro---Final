package com.financepro.user.reports;

import com.financepro.security.FpUserDetails;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.io.IOException;
import java.io.PrintWriter;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Reports, CSV export and Savings Analytics (was user/reports.php, export.php, savings_analytics.php). */
@Controller
@RequestMapping("/user")
@RequiredArgsConstructor
public class ReportsController {

    private final FinanceQueries q;
    private final JdbcTemplate jdbc;

    @GetMapping("/reports")
    public String reports(@AuthenticationPrincipal FpUserDetails me,
                          @RequestParam(defaultValue = "financial") String module,
                          @RequestParam(defaultValue = "monthly") String type,
                          @RequestParam(required = false) Integer month,
                          @RequestParam(required = false) Integer year, Model model) {
        int uid = me.getUserId();
        LocalDate today = LocalDate.now();
        int y = year == null ? today.getYear() : year;
        int m = month == null ? today.getMonthValue() : Math.max(1, Math.min(12, month));
        boolean monthly = !"yearly".equals(type);
        LocalDate from = monthly ? Periods.monthStart(y, m) : LocalDate.of(y, 1, 1);
        LocalDate to = monthly ? Periods.monthEnd(y, m) : LocalDate.of(y, 12, 31);
        String label = monthly ? Periods.monthName(m) + " " + y : "Year " + y;

        if ("gst".equals(module)) {
            model.addAttribute("gst", jdbc.queryForMap("""
                    SELECT COALESCE(SUM(cgst_amount),0) AS cgst, COALESCE(SUM(sgst_amount),0) AS sgst,
                           COALESCE(SUM(utgst_amount),0) AS utgst, COALESCE(SUM(igst_amount),0) AS igst,
                           COALESCE(SUM(tax_amount),0) AS total, COUNT(*) AS n
                    FROM invoices WHERE user_id=? AND invoice_date BETWEEN ? AND ?""", uid, from, to));
        } else {
            BigDecimal inc = q.income(uid, from, to), exp = q.expense(uid, from, to);
            model.addAttribute("totalIncome", inc);
            model.addAttribute("totalExpense", exp);
            model.addAttribute("netSavings", inc.subtract(exp));
            model.addAttribute("savingsPct", FinanceQueries.pct(inc.subtract(exp), inc));
            model.addAttribute("incomeByCat", FinanceQueries.withShare(q.incomeByCategory(uid, from, to, null)));
            model.addAttribute("expenseByCat", FinanceQueries.withShare(q.expenseByCategory(uid, from, to, null)));
        }
        model.addAttribute("module", module);
        model.addAttribute("type", monthly ? "monthly" : "yearly");
        model.addAttribute("selMonth", m);
        model.addAttribute("selYear", y);
        model.addAttribute("periodLabel", label);
        model.addAttribute("monthNames", Periods.monthNames());
        model.addAttribute("years", Periods.recentYears());
        page(model, "reports", "Financial Reports", "Analyse your financial performance");
        return "user/reports";
    }

    /** CSV download. type = income | expenses | gst. Opens in Excel. */
    @GetMapping("/export")
    public void export(@AuthenticationPrincipal FpUserDetails me, @RequestParam String type,
                       @RequestParam(defaultValue = "yearly") String period,
                       @RequestParam(required = false) Integer month, @RequestParam(required = false) Integer year,
                       HttpServletResponse res) throws IOException {
        int uid = me.getUserId();
        List<Map<String, Object>> rows;
        List<String> header;
        if ("gst".equals(type)) {
            LocalDate today = LocalDate.now();
            int y = year == null ? today.getYear() : year;
            int m = month == null ? today.getMonthValue() : month;
            boolean monthly = "monthly".equals(period);
            rows = jdbc.queryForList("""
                    SELECT invoice_number, invoice_date, customer_name, subtotal, cgst_amount, sgst_amount, utgst_amount,
                           igst_amount, tax_amount, grand_total, status
                    FROM invoices WHERE user_id=? AND invoice_date BETWEEN ? AND ? ORDER BY invoice_date DESC""",
                    uid, monthly ? Periods.monthStart(y, m) : LocalDate.of(y, 1, 1), monthly ? Periods.monthEnd(y, m) : LocalDate.of(y, 12, 31));
            header = List.of("Invoice Number", "Date", "Customer Name", "Subtotal (Rs)", "CGST (Rs)", "SGST (Rs)", "UTGST (Rs)",
                    "IGST (Rs)", "Total Tax (Rs)", "Grand Total (Rs)", "Status");
        } else if ("income".equals(type) || "expenses".equals(type)) {
            String dateCol = "income".equals(type) ? "income_date" : "expense_date";
            rows = jdbc.queryForList("SELECT t." + dateCol + " AS d, c.category_name, t.amount, t.payment_mode, t.description FROM "
                    + type + " t JOIN categories c ON c.category_id = t.category_id WHERE t.user_id = ? ORDER BY t." + dateCol + " DESC", uid);
            header = List.of("Date", "Category", "Amount (Rs)", "Payment Mode", "Description");
        } else {
            res.sendError(400, "Unknown export type");
            return;
        }
        res.setContentType("text/csv; charset=UTF-8");
        res.setHeader("Content-Disposition", "attachment; filename=\"FinancePro_" + type + "_export_" + LocalDate.now() + ".csv\"");
        res.setCharacterEncoding(StandardCharsets.UTF_8.name());
        PrintWriter out = res.getWriter();
        out.write('﻿');   // lets Excel read UTF-8 correctly
        out.println(csvLine(new ArrayList<>(header)));
        for (Map<String, Object> r : rows) out.println(csvLine(new ArrayList<>(r.values())));
        out.flush();
    }

    @GetMapping("/savings")
    public String savings(@AuthenticationPrincipal FpUserDetails me, @RequestParam(required = false) Integer year, Model model) {
        int uid = me.getUserId();
        int y = year == null ? LocalDate.now().getYear() : year;
        List<String> labels = new ArrayList<>();
        List<BigDecimal> inc = new ArrayList<>(), exp = new ArrayList<>(), sav = new ArrayList<>();
        BigDecimal totalInc = BigDecimal.ZERO, totalSav = BigDecimal.ZERO, best = null, worst = null;
        int activeMonths = 0, bestMonth = 0, worstMonth = 0;
        for (int m = 1; m <= 12; m++) {
            BigDecimal i = q.income(uid, Periods.monthStart(y, m), Periods.monthEnd(y, m));
            BigDecimal e = q.expense(uid, Periods.monthStart(y, m), Periods.monthEnd(y, m));
            BigDecimal s = i.subtract(e);
            labels.add(Periods.shortMonth(m));
            inc.add(i); exp.add(e); sav.add(s);
            totalInc = totalInc.add(i);
            totalSav = totalSav.add(s);
            if (i.signum() > 0 || e.signum() > 0) {
                activeMonths++;
                if (best == null || s.compareTo(best) > 0) { best = s; bestMonth = m; }
                if (worst == null || s.compareTo(worst) < 0) { worst = s; worstMonth = m; }
            }
        }
        model.addAttribute("labels", labels);
        model.addAttribute("inc", inc);
        model.addAttribute("exp", exp);
        model.addAttribute("sav", sav);
        model.addAttribute("totalSavings", totalSav);
        model.addAttribute("avgSavings", activeMonths == 0 ? BigDecimal.ZERO
                : totalSav.divide(BigDecimal.valueOf(activeMonths), 2, java.math.RoundingMode.HALF_UP));
        model.addAttribute("savingsRate", FinanceQueries.pct(totalSav, totalInc));
        model.addAttribute("best", best);
        model.addAttribute("bestMonth", bestMonth == 0 ? "-" : Periods.monthName(bestMonth));
        model.addAttribute("worst", worst);
        model.addAttribute("worstMonth", worstMonth == 0 ? "-" : Periods.monthName(worstMonth));
        model.addAttribute("activeMonths", activeMonths);
        model.addAttribute("selYear", y);
        model.addAttribute("years", Periods.recentYears());
        page(model, "savings", "Savings Analytics", "Month-by-month savings for " + y);
        return "user/savings";
    }

    /** One CSV line; quotes values that need it. A leading = + - @ is prefixed with ' so Excel does not run it as a formula. */
    static String csvLine(List<Object> values) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < values.size(); i++) {
            if (i > 0) sb.append(',');
            String v = values.get(i) == null ? "" : values.get(i).toString();
            if (!v.isEmpty() && "=+-@".indexOf(v.charAt(0)) >= 0 && !v.matches("-?[0-9.]+")) v = "'" + v;
            if (v.contains(",") || v.contains("\"") || v.contains("\n")) v = "\"" + v.replace("\"", "\"\"") + "\"";
            sb.append(v);
        }
        return sb.toString();
    }

    static void page(Model model, String active, String title, String subtitle) {
        model.addAttribute("activePage", active);
        model.addAttribute("pageTitle", title);
        model.addAttribute("pageSubtitle", subtitle);
    }
}
