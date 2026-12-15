package com.financepro.user.dashboard;

import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * All the numbers on the user dashboard, ported from user/dashboard.php.
 * Uses plain SQL (JdbcTemplate) because these are sums and reports, not single records.
 *
 * GUESS / CHANGE FROM PHP: the PHP dashboard only counted categories whose accounting_group is
 * 'Direct/Indirect Income/Expense'. That column is added by a patch script that often is not run,
 * so this version counts all income and expenses. Add the filter back once categories.accounting_group exists.
 */
@Service
@RequiredArgsConstructor
public class DashboardService {

    private final JdbcTemplate jdbc;

    public BigDecimal incomeFor(int uid, int month, int year) {
        return sum("SELECT COALESCE(SUM(amount),0) FROM income WHERE user_id=? AND MONTH(income_date)=? AND YEAR(income_date)=?", uid, month, year);
    }

    public BigDecimal expenseFor(int uid, int month, int year) {
        return sum("SELECT COALESCE(SUM(amount),0) FROM expenses WHERE user_id=? AND MONTH(expense_date)=? AND YEAR(expense_date)=?", uid, month, year);
    }

    public BigDecimal incomeYear(int uid, int year) {
        return sum("SELECT COALESCE(SUM(amount),0) FROM income WHERE user_id=? AND YEAR(income_date)=?", uid, year);
    }

    public BigDecimal expenseYear(int uid, int year) {
        return sum("SELECT COALESCE(SUM(amount),0) FROM expenses WHERE user_id=? AND YEAR(expense_date)=?", uid, year);
    }

    public BigDecimal budgetFor(int uid, int month, int year) {
        return sum("SELECT COALESCE(SUM(budget_amount),0) FROM budget WHERE user_id=? AND budget_month=? AND budget_year=?", uid, month, year);
    }

    /** Top 5 expense categories this month: name, icon_class, total */
    public List<Map<String, Object>> topExpenseCategories(int uid, int month, int year) {
        return jdbc.queryForList("""
                SELECT c.category_name, c.icon_class, COALESCE(SUM(e.amount),0) AS total
                FROM expenses e JOIN categories c ON e.category_id = c.category_id
                WHERE e.user_id=? AND MONTH(e.expense_date)=? AND YEAR(e.expense_date)=?
                GROUP BY c.category_id, c.category_name, c.icon_class
                ORDER BY total DESC LIMIT 5""", uid, month, year);
    }

    /** Last 8 income + expense rows together: type, amount, txn_date, description, category_name, icon_class */
    public List<Map<String, Object>> recentTransactions(int uid) {
        return jdbc.queryForList("""
                (SELECT 'income' AS type, i.amount, i.income_date AS txn_date, i.description, c.category_name, c.icon_class
                   FROM income i JOIN categories c ON i.category_id = c.category_id WHERE i.user_id=?)
                UNION ALL
                (SELECT 'expense', e.amount, e.expense_date, e.description, c.category_name, c.icon_class
                   FROM expenses e JOIN categories c ON e.category_id = c.category_id WHERE e.user_id=?)
                ORDER BY txn_date DESC LIMIT 8""", uid, uid);
    }

    /** [count, target, saved] of financial goals. Zeros if the financial_goals table is missing. */
    public BigDecimal[] goalSummary(int uid) {
        try {
            return jdbc.queryForObject(
                    "SELECT COUNT(*), COALESCE(SUM(target_amount),0), COALESCE(SUM(saved_amount),0) FROM financial_goals WHERE user_id=?",
                    (rs, n) -> new BigDecimal[]{rs.getBigDecimal(1), rs.getBigDecimal(2), rs.getBigDecimal(3)}, uid);
        } catch (DataAccessException e) {
            return new BigDecimal[]{BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO};
        }
    }

    /** Last 6 months, oldest first: labels, income totals, expense totals (for the bar chart). */
    public Trend trend(int uid) {
        Trend t = new Trend(new ArrayList<>(), new ArrayList<>(), new ArrayList<>());
        LocalDate now = LocalDate.now().withDayOfMonth(1);
        for (int i = 5; i >= 0; i--) {
            LocalDate d = now.minusMonths(i);
            t.labels().add(d.getMonth().getDisplayName(TextStyle.SHORT, Locale.ENGLISH));
            t.income().add(incomeFor(uid, d.getMonthValue(), d.getYear()));
            t.expense().add(expenseFor(uid, d.getMonthValue(), d.getYear()));
        }
        return t;
    }

    public record Trend(List<String> labels, List<BigDecimal> income, List<BigDecimal> expense) {}

    /** a / b * 100, one decimal place; 0 when b is 0 (same as the PHP round(..., 1)). */
    public static BigDecimal pct(BigDecimal a, BigDecimal b) {
        if (b == null || b.signum() == 0) return BigDecimal.ZERO;
        return a.multiply(BigDecimal.valueOf(100)).divide(b, 1, RoundingMode.HALF_UP);
    }

    private BigDecimal sum(String sql, Object... args) {
        BigDecimal v = jdbc.queryForObject(sql, BigDecimal.class, args);
        return v == null ? BigDecimal.ZERO : v;
    }
}
