package com.financepro.user.smart;

import com.financepro.common.Fmt;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * Step 2 of Ask FinancePro (was fp_ask_answer in includes/ask_engine.php): runs an {@link AskPlan}
 * against the database for ONE user.
 *
 * Security rules: every query has "user_id = ?" bound to the logged-in user's id, and every value
 * from the question (dates, category ids, search word) is a bound parameter, never pasted into SQL.
 * Only table and column names chosen by this class (not by the question) are put in the SQL text.
 */
@Service
@RequiredArgsConstructor
public class AskService {

    private final JdbcTemplate jdbc;
    private final Fmt fmt;

    public record Table(List<String> cols, List<List<String>> rows) { }
    public record Chart(String type, List<String> labels, List<Double> values) { }
    public record Answer(String headline, String detail, Table table, Chart chart) {
        static Answer of(String h) { return new Answer(h, null, null, null); }
        static Answer of(String h, String d) { return new Answer(h, d, null, null); }
    }

    public List<AskParser.Cat> categories() {
        return jdbc.query("SELECT category_id, category_name, category_type FROM categories ORDER BY category_name",
                (rs, i) -> new AskParser.Cat(rs.getInt(1), rs.getString(2), rs.getString(3)));
    }

    /** WHERE part for income or expenses, plus its parameters. */
    private String where(AskPlan p, int uid, String alias, LocalDate from, LocalDate to, List<Object> args) {
        String dateCol = alias + ("income".equals(p.type) ? ".income_date" : ".expense_date");
        StringBuilder sql = new StringBuilder(alias + ".user_id = ?");
        args.add(uid);
        if (from != null && to != null) {
            sql.append(" AND ").append(dateCol).append(" BETWEEN ? AND ?");
            args.add(from);
            args.add(to);
        }
        if (!p.categoryIds.isEmpty()) {
            sql.append(" AND ").append(alias).append(".category_id IN (")
               .append(String.join(",", Collections.nCopies(p.categoryIds.size(), "?"))).append(')');
            args.addAll(p.categoryIds);
        }
        if (p.search != null) {
            sql.append(" AND ").append(alias).append(".description LIKE ?");
            args.add("%" + p.search.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%");
        }
        return sql.toString();
    }

    private static double num(Object o) { return o == null ? 0 : new BigDecimal(o.toString()).doubleValue(); }
    private static long count(Object o) { return o == null ? 0 : ((Number) o).longValue(); }
    private static String s(Object o) { return o == null ? "" : o.toString(); }
    private static String pctOf(double part, double whole) { return Math.round(part / whole * 100) + "%"; }

    private static String periodPhrase(String label) {
        return label.matches("^(today|yesterday|this |last |since ).*") ? label : "in " + label;
    }

    public Answer answer(int uid, AskPlan p) {
        boolean isInc = "income".equals(p.type);
        String tbl = isInc ? "income" : "expenses";
        String dateCol = isInc ? "income_date" : "expense_date";
        String verb = isInc ? "earned" : "spent";
        String what = p.categoryLabel != null ? " on " + p.categoryLabel : (p.search != null ? " on \"" + p.search + "\"" : "");
        if (isInc && p.categoryLabel != null) what = " from " + p.categoryLabel;
        String when = "all time".equals(p.periodLabel) ? " in total (all time)" : " " + periodPhrase(p.periodLabel);
        String noun = isInc ? "income" : "expenses";

        switch (p.intent) {
            case "total", "average", "count" -> {
                List<Object> a = new ArrayList<>();
                String w = where(p, uid, "x", p.from, p.to, a);
                Map<String, Object> r = jdbc.queryForMap("SELECT COALESCE(SUM(x.amount),0) AS total, COUNT(*) AS n, MIN(x." + dateCol
                        + ") AS first_d, MAX(x." + dateCol + ") AS last_d FROM " + tbl + " x WHERE " + w, a.toArray());
                double total = num(r.get("total"));
                long n = count(r.get("n"));
                String entries = n == 1 ? "entry" : "entries";
                if ("count".equals(p.intent)) {
                    return Answer.of("You have " + n + " " + (isInc ? "income" : "expense") + " " + entries + what + when + ".",
                            n > 0 ? "Together they add up to " + fmt.money(total) + "." : null);
                }
                if ("average".equals(p.intent)) {
                    LocalDate from = p.from != null ? p.from : toDate(r.get("first_d"));
                    LocalDate to = p.to != null ? p.to : toDate(r.get("last_d"));
                    if (from == null || n == 0) return Answer.of("I found nothing you " + verb + what + when + ", so there is no average to show.");
                    LocalDate cap = to.isAfter(LocalDate.now()) ? LocalDate.now() : to;   // don't count future months
                    int months = Math.max(1, (cap.getYear() - from.getYear()) * 12 + cap.getMonthValue() - from.getMonthValue() + 1);
                    return Answer.of("On average you " + verb + " " + fmt.money(total / months) + " a month" + what + when + ".",
                            "That is " + fmt.money(total) + " over " + months + " month" + (months > 1 ? "s" : "") + ".");
                }
                if (n == 0) return Answer.of("I found nothing you " + verb + what + when + ".", "Check the spelling, or try a wider period such as \"this year\".");
                return Answer.of("You " + verb + " " + fmt.money(total) + what + when + ".", "That is from " + n + " " + entries + ".");
            }
            case "list", "biggest" -> {
                boolean list = "list".equals(p.intent);
                List<Object> a = new ArrayList<>();
                String w = where(p, uid, "x", p.from, p.to, a);
                List<Map<String, Object>> rows = jdbc.queryForList("SELECT x." + dateCol + " AS d, c.category_name, x.description, x.amount FROM "
                        + tbl + " x JOIN categories c ON c.category_id = x.category_id WHERE " + w
                        + (list ? " ORDER BY x." + dateCol + " DESC, x.amount DESC LIMIT 15" : " ORDER BY x.amount DESC LIMIT 5"), a.toArray());
                if (rows.isEmpty()) return Answer.of("I found no " + noun + what + when + ".");
                List<List<String>> out = new ArrayList<>();
                for (Map<String, Object> r : rows)
                    out.add(List.of(fmt.date(r.get("d")), s(r.get("category_name")), s(r.get("description")), fmt.money(num(r.get("amount")))));
                Table t = new Table(List.of("Date", "Category", "Description", "Amount"), out);
                if (list) {
                    return new Answer("Here are your " + (isInc ? "income entries" : "expenses") + what + when + (rows.size() == 15 ? " (latest 15)." : "."), null, t, null);
                }
                Map<String, Object> top = rows.getFirst();
                String desc = s(top.get("description")).isEmpty() ? "an entry" : "\"" + top.get("description") + "\"";
                return new Answer("Your biggest " + (isInc ? "income" : "expense") + what + when + " was " + fmt.money(num(top.get("amount")))
                        + " for " + desc + " (" + top.get("category_name") + ") on " + fmt.date(top.get("d")) + ".", null, t, null);
            }
            case "top_categories" -> {
                List<Object> a = new ArrayList<>();
                String w = where(p, uid, "x", p.from, p.to, a);
                List<Map<String, Object>> rows = jdbc.queryForList("SELECT c.category_name, SUM(x.amount) AS total, COUNT(*) AS n FROM " + tbl
                        + " x JOIN categories c ON c.category_id = x.category_id WHERE " + w
                        + " GROUP BY c.category_id, c.category_name ORDER BY total DESC", a.toArray());
                if (rows.isEmpty()) return Answer.of("I found no " + noun + when + ".");
                double sum = rows.stream().mapToDouble(r -> num(r.get("total"))).sum();
                List<List<String>> out = new ArrayList<>();
                List<String> labels = new ArrayList<>();
                List<Double> values = new ArrayList<>();
                for (Map<String, Object> r : rows) {
                    double v = num(r.get("total"));
                    out.add(List.of(s(r.get("category_name")), fmt.money(v), pctOf(v, sum), String.valueOf(count(r.get("n")))));
                    labels.add(s(r.get("category_name")));
                    values.add(v);
                }
                double first = values.getFirst();
                return new Answer((isInc ? "Most of your income came from " : "You spent the most on ") + labels.getFirst() + when + ": "
                        + fmt.money(first) + " (" + pctOf(first, sum) + " of the total).", null,
                        new Table(List.of("Category", "Amount", "Share", "Entries"), out), new Chart("doughnut", labels, values));
            }
            case "compare" -> {
                if (p.periods.size() < 2) return Answer.of("I need two periods to compare, for example \"compare May and June\".");
                AskPlan.Range ra = p.periods.get(0), rb = p.periods.get(1);
                double[] vals = new double[2];
                int i = 0;
                for (AskPlan.Range per : List.of(ra, rb)) {
                    List<Object> a = new ArrayList<>();
                    String w = where(p, uid, "x", per.from(), per.to(), a);
                    vals[i++] = num(jdbc.queryForObject("SELECT COALESCE(SUM(x.amount),0) FROM " + tbl + " x WHERE " + w, BigDecimal.class, a.toArray()));
                }
                double diff = vals[1] - vals[0];
                String dir = diff > 0 ? "more" : "less";
                String pct = vals[0] > 0 ? Math.round(Math.abs(diff) / vals[0] * 100) + "%" : null;
                String head = Math.abs(diff) < 0.01
                        ? "You " + verb + " the same" + what + " in " + ra.label() + " and " + rb.label() + ": " + fmt.money(vals[0]) + "."
                        : "You " + verb + " " + fmt.money(Math.abs(diff)) + " " + dir + what + " in " + rb.label() + " than in " + ra.label()
                          + (pct != null ? " (" + pct + " " + dir + ")." : ".");
                return new Answer(head, null,
                        new Table(List.of("Period", "Amount"), List.of(List.of(ra.label(), fmt.money(vals[0])), List.of(rb.label(), fmt.money(vals[1])))),
                        new Chart("bar", List.of(ra.label(), rb.label()), List.of(vals[0], vals[1])));
            }
            case "savings" -> {
                double inc = sumAll(uid, "income", "income_date", p);
                double exp = sumAll(uid, "expenses", "expense_date", p);
                double saved = inc - exp;
                String head = saved >= 0
                        ? "You saved " + fmt.money(saved) + when + (inc > 0 ? ", which is " + Math.round(saved / inc * 100) + "% of your income." : ".")
                        : "You spent " + fmt.money(-saved) + " more than you earned" + when + ".";
                return new Answer(head, null, new Table(List.of("", "Amount"), List.of(
                        List.of("Income", fmt.money(inc)), List.of("Expenses", fmt.money(exp)), List.of("Saved", fmt.money(saved)))), null);
            }
            case "budget" -> {
                LocalDate from = p.from, to = p.to;
                List<Map<String, Object>> rows = jdbc.queryForList("""
                        SELECT c.category_name, b.budget_amount,
                               (SELECT COALESCE(SUM(e.amount),0) FROM expenses e
                                 WHERE e.user_id = b.user_id AND e.category_id = b.category_id AND e.expense_date BETWEEN ? AND ?) AS spent
                        FROM budget b JOIN categories c ON c.category_id = b.category_id
                        WHERE b.user_id = ? AND b.budget_month = ? AND b.budget_year = ?
                        ORDER BY c.category_name""", from, to, uid, from.getMonthValue(), from.getYear());
                String label = from.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH));
                if (rows.isEmpty()) return Answer.of("You have not set a budget for " + label + ".", "Add one on the Budget Planner page.");
                List<String> over = new ArrayList<>();
                List<List<String>> out = new ArrayList<>();
                for (Map<String, Object> r : rows) {
                    double b = num(r.get("budget_amount")), sp = num(r.get("spent"));
                    if (sp > b) over.add(s(r.get("category_name")));
                    out.add(List.of(s(r.get("category_name")), fmt.money(b), fmt.money(sp),
                            sp > b ? "Over by " + fmt.money(sp - b) : fmt.money(b - sp) + " left"));
                }
                String head = over.isEmpty() ? "You are within budget in every category for " + label + "."
                        : "You are over budget in " + over.size() + " categor" + (over.size() == 1 ? "y" : "ies") + " for " + label + ": " + String.join(", ", over) + ".";
                return new Answer(head, null, new Table(List.of("Category", "Budget", "Spent", "Status"), out), null);
            }
            case "goals" -> {
                List<Map<String, Object>> rows = jdbc.queryForList(
                        "SELECT goal_name, target_amount, saved_amount, deadline FROM financial_goals WHERE user_id = ? ORDER BY deadline", uid);
                if (rows.isEmpty()) return Answer.of("You have no financial goals yet.", "Add one on the Financial Goals page.");
                int done = 0;
                List<List<String>> out = new ArrayList<>();
                for (Map<String, Object> g : rows) {
                    double t = num(g.get("target_amount")), sv = num(g.get("saved_amount"));
                    if (sv >= t) done++;
                    long pct = t > 0 ? Math.min(100, Math.round(sv / t * 100)) : 0;
                    out.add(List.of(s(g.get("goal_name")), fmt.money(sv) + " of " + fmt.money(t), pct + "%", fmt.date(g.get("deadline"))));
                }
                return new Answer("You have " + rows.size() + " goal" + (rows.size() > 1 ? "s" : "") + ", and " + done + " " + (done == 1 ? "is" : "are") + " fully funded.",
                        "Try the What-if Simulator to see how cutting a category gets you there sooner.",
                        new Table(List.of("Goal", "Saved", "Progress", "Deadline"), out), null);
            }
            default -> { return Answer.of("Sorry, I couldn't work that out."); }
        }
    }

    private double sumAll(int uid, String tbl, String dateCol, AskPlan p) {
        if (p.from != null) {
            return num(jdbc.queryForObject("SELECT COALESCE(SUM(amount),0) FROM " + tbl + " WHERE user_id = ? AND " + dateCol + " BETWEEN ? AND ?",
                    BigDecimal.class, uid, p.from, p.to));
        }
        return num(jdbc.queryForObject("SELECT COALESCE(SUM(amount),0) FROM " + tbl + " WHERE user_id = ?", BigDecimal.class, uid));
    }

    private static LocalDate toDate(Object o) {
        if (o == null) return null;
        if (o instanceof LocalDate d) return d;
        if (o instanceof java.sql.Date d) return d.toLocalDate();
        return LocalDate.parse(o.toString().substring(0, 10));
    }
}
