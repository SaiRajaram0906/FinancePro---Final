package com.financepro.user.smart;

import com.financepro.security.FpUserDetails;
import com.financepro.user.account.AccountController;
import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.time.LocalDate;
import java.util.*;

/**
 * Ask FinancePro (was user/ask.php): type a question like "How much did I spend on food in June?"
 * and get an answer from your own entries. Rule-based, no API key needed. Owned by the user teammate.
 */
@Controller
@RequiredArgsConstructor
public class AskController {

    private static final String HISTORY = "fpAskHistory";
    public static final Map<String, String> INTENT_NAMES = Map.of(
            "total", "Total", "average", "Monthly average", "count", "Number of entries", "list", "List entries",
            "biggest", "Biggest entries", "top_categories", "Spending by category", "compare", "Compare periods",
            "savings", "Savings", "budget", "Budget check", "goals", "Goal progress");

    private final AskService ask;

    @GetMapping("/user/ask")
    @SuppressWarnings("unchecked")
    public String ask(@AuthenticationPrincipal FpUserDetails me, @RequestParam(defaultValue = "") String q,
                      HttpSession session, Model model) {
        String question = q.trim();
        if (question.length() > AskParser.MAX_LEN) question = question.substring(0, AskParser.MAX_LEN);
        List<String> history = (List<String>) session.getAttribute(HISTORY);
        if (history == null) history = new ArrayList<>();

        if (!question.isEmpty()) {
            AskPlan plan = AskParser.parse(question, ask.categories(), LocalDate.now());
            model.addAttribute("plan", plan);
            if (plan.understood) model.addAttribute("answer", ask.answer(me.getUserId(), plan));   // the ONLY user id answers can use
            model.addAttribute("intentName", INTENT_NAMES.getOrDefault(plan.intent, plan.intent));

            // Keep the last 8 questions so they can be asked again with one click.
            final String lower = question.toLowerCase(Locale.ROOT);
            history = new ArrayList<>(history.stream().filter(h -> !h.toLowerCase(Locale.ROOT).equals(lower)).toList());
            history.addFirst(question);
            if (history.size() > 8) history = new ArrayList<>(history.subList(0, 8));
            session.setAttribute(HISTORY, history);
        }
        model.addAttribute("question", question);
        model.addAttribute("history", history);
        model.addAttribute("examples", AskParser.EXAMPLES.subList(0, 6));
        model.addAttribute("maxLen", AskParser.MAX_LEN);
        AccountController.page(model, "ask", "Ask FinancePro", "Ask about your money in plain English");
        return "user/ask";
    }
}
