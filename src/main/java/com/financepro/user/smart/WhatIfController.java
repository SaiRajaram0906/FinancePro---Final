package com.financepro.user.smart;

import com.financepro.security.FpUserDetails;
import com.financepro.user.account.AccountController;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * What-if Simulator (was user/what_if.php). Move sliders ("cut Food by 20%") and see how much sooner a
 * savings goal is reached. The server only reads averages; all the "what if" maths runs in the browser,
 * so nothing is saved. Owned by the user teammate.
 */
@Controller
@RequiredArgsConstructor
public class WhatIfController {

    private final JdbcTemplate jdbc;

    @GetMapping("/user/what-if")
    public String whatIf(@AuthenticationPrincipal FpUserDetails me,
                         @RequestParam(defaultValue = "3") int months, Model model) {
        int uid = me.getUserId();
        int n = List.of(3, 6, 12).contains(months) ? months : 3;

        // 1. The latest N months in which this user has any income or expense entry.
        List<String> active = jdbc.queryForList("""
                SELECT ym FROM (
                    SELECT DATE_FORMAT(expense_date, '%Y-%m') AS ym FROM expenses WHERE user_id = ?
                    UNION
                    SELECT DATE_FORMAT(income_date, '%Y-%m') FROM income WHERE user_id = ?
                ) t ORDER BY ym DESC LIMIT ?""", String.class, uid, uid, n);

        double avgIncome = 0;
        List<Map<String, Object>> cats = new ArrayList<>();
        String periodText = "";
        if (!active.isEmpty()) {
            String ph = String.join(",", Collections.nCopies(active.size(), "?"));
            List<Object> args = new ArrayList<>();
            args.add(uid);
            args.addAll(active);
            BigDecimal inc = jdbc.queryForObject("SELECT COALESCE(SUM(amount),0) FROM income WHERE user_id = ? AND DATE_FORMAT(income_date, '%Y-%m') IN (" + ph + ")",
                    BigDecimal.class, args.toArray());
            avgIncome = inc.doubleValue() / active.size();

            for (Map<String, Object> r : jdbc.queryForList("""
                    SELECT c.category_id, c.category_name, c.icon_class, SUM(e.amount) AS total
                    FROM expenses e JOIN categories c ON c.category_id = e.category_id
                    WHERE e.user_id = ? AND DATE_FORMAT(e.expense_date, '%Y-%m') IN (""" + ph + """
                    )
                    GROUP BY c.category_id, c.category_name, c.icon_class ORDER BY total DESC""", args.toArray())) {
                Map<String, Object> c = new LinkedHashMap<>();
                c.put("id", ((Number) r.get("category_id")).intValue());
                c.put("name", r.get("category_name"));
                Object icon = r.get("icon_class");
                c.put("icon", icon == null || icon.toString().isBlank() ? "fa-solid fa-tag" : icon);
                c.put("avg", new BigDecimal(r.get("total").toString()).divide(BigDecimal.valueOf(active.size()), 2, RoundingMode.HALF_UP).doubleValue());
                cats.add(c);
            }
            DateTimeFormatter f = DateTimeFormatter.ofPattern("MMM yyyy", Locale.ENGLISH);
            String first = YearMonth.parse(active.getLast()).format(f);
            String last = YearMonth.parse(active.getFirst()).format(f);
            periodText = active.size() == 1 ? last : active.size() + " months with entries, " + first + " to " + last;
        }

        // 2. Goals that are not finished yet.
        List<Map<String, Object>> goals = new ArrayList<>();
        for (Map<String, Object> g : jdbc.queryForList("""
                SELECT goal_id, goal_name, target_amount, saved_amount, deadline
                FROM financial_goals WHERE user_id = ? AND saved_amount < target_amount ORDER BY deadline""", uid)) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", ((Number) g.get("goal_id")).intValue());
            m.put("name", g.get("goal_name"));
            m.put("target", ((Number) g.get("target_amount")).doubleValue());
            m.put("saved", ((Number) g.get("saved_amount")).doubleValue());
            m.put("deadline", g.get("deadline") == null ? null : g.get("deadline").toString());
            goals.add(m);
        }

        model.addAttribute("months", n);
        model.addAttribute("nMonths", active.size());
        model.addAttribute("periodText", periodText);
        model.addAttribute("avgIncome", Math.round(avgIncome));
        model.addAttribute("cats", cats);
        model.addAttribute("goals", goals);
        AccountController.page(model, "what_if", "What-if Simulator", "See how small cuts bring your goals closer");
        return "user/what-if";
    }
}
