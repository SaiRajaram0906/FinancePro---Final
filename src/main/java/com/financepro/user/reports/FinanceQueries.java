package com.financepro.user.reports;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * Sums and breakdowns over a date range (from and to are both included).
 * Shared by Reports, Savings Analytics, Comparisons and the accounting statements.
 * Every query is limited to one user_id.
 */
@Service
@RequiredArgsConstructor
public class FinanceQueries {

    private final JdbcTemplate jdbc;

    public BigDecimal income(int uid, LocalDate from, LocalDate to) {
        return sum("SELECT COALESCE(SUM(amount),0) FROM income WHERE user_id=? AND income_date BETWEEN ? AND ?", uid, from, to);
    }

    public BigDecimal expense(int uid, LocalDate from, LocalDate to) {
        return sum("SELECT COALESCE(SUM(amount),0) FROM expenses WHERE user_id=? AND expense_date BETWEEN ? AND ?", uid, from, to);
    }

    /** Income for one accounting group, e.g. "Direct Income". */
    public BigDecimal incomeInGroup(int uid, LocalDate from, LocalDate to, String group) {
        return sum("""
                SELECT COALESCE(SUM(i.amount),0) FROM income i JOIN categories c ON c.category_id = i.category_id
                WHERE i.user_id=? AND i.income_date BETWEEN ? AND ? AND c.accounting_group = ?""", uid, from, to, group);
    }

    public BigDecimal expenseInGroup(int uid, LocalDate from, LocalDate to, String group) {
        return sum("""
                SELECT COALESCE(SUM(e.amount),0) FROM expenses e JOIN categories c ON c.category_id = e.category_id
                WHERE e.user_id=? AND e.expense_date BETWEEN ? AND ? AND c.accounting_group = ?""", uid, from, to, group);
    }

    /** Rows: category_name, icon_class, accounting_group, total, n.  group = null means all groups. */
    public List<Map<String, Object>> incomeByCategory(int uid, LocalDate from, LocalDate to, String group) {
        return byCategory("income", "income_date", uid, from, to, group);
    }

    public List<Map<String, Object>> expenseByCategory(int uid, LocalDate from, LocalDate to, String group) {
        return byCategory("expenses", "expense_date", uid, from, to, group);
    }

    /** Total budget for all months touched by the range. */
    public BigDecimal budget(int uid, LocalDate from, LocalDate to) {
        return sum("SELECT COALESCE(SUM(budget_amount),0) FROM budget WHERE user_id=? AND (budget_year*100 + budget_month) BETWEEN ? AND ?",
                uid, from.getYear() * 100 + from.getMonthValue(), to.getYear() * 100 + to.getMonthValue());
    }

    /** Adds a "pct" (share of total, one decimal) to each row. */
    public static List<Map<String, Object>> withShare(List<Map<String, Object>> rows) {
        BigDecimal total = rows.stream().map(r -> (BigDecimal) r.get("total")).reduce(BigDecimal.ZERO, BigDecimal::add);
        rows.forEach(r -> r.put("pct", pct((BigDecimal) r.get("total"), total)));
        return rows;
    }

    /** a / b * 100 with one decimal; 0 when b is 0. */
    public static BigDecimal pct(BigDecimal a, BigDecimal b) {
        if (b == null || b.signum() == 0) return BigDecimal.ZERO;
        return a.multiply(BigDecimal.valueOf(100)).divide(b, 1, RoundingMode.HALF_UP);
    }

    private List<Map<String, Object>> byCategory(String table, String dateCol, int uid, LocalDate from, LocalDate to, String group) {
        String sql = "SELECT c.category_name, c.icon_class, c.accounting_group, SUM(t.amount) AS total, COUNT(*) AS n "
                + "FROM " + table + " t JOIN categories c ON c.category_id = t.category_id "
                + "WHERE t.user_id=? AND t." + dateCol + " BETWEEN ? AND ?"
                + (group == null ? "" : " AND c.accounting_group = ?")
                + " GROUP BY c.category_id, c.category_name, c.icon_class, c.accounting_group ORDER BY total DESC";
        return group == null ? jdbc.queryForList(sql, uid, from, to) : jdbc.queryForList(sql, uid, from, to, group);
    }

    private BigDecimal sum(String sql, Object... args) {
        BigDecimal v = jdbc.queryForObject(sql, BigDecimal.class, args);
        return v == null ? BigDecimal.ZERO : v;
    }
}
