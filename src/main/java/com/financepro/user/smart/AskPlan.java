package com.financepro.user.smart;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** What a plain-English question asks for (step 1 of Ask FinancePro). Filled by {@link AskParser}. */
public class AskPlan {
    /** One date range with a label such as "June 2026". */
    public record Range(LocalDate from, LocalDate to, String label) { }

    public String question;
    public String intent;                 // total, average, count, list, biggest, top_categories, compare, savings, budget, goals
    public String type = "expense";       // expense or income
    public List<Integer> categoryIds = new ArrayList<>();
    public String categoryLabel;
    public String search;                 // word to look for in descriptions when no category matched
    public LocalDate from, to;            // null = all time
    public String periodLabel = "all time";
    public List<Range> periods = new ArrayList<>();   // for compare
    public List<String> notes = new ArrayList<>();    // assumptions shown to the user
    public boolean understood = true;

    // Getters so Thymeleaf can read the plan
    public String getQuestion() { return question; }
    public String getIntent() { return intent; }
    public String getType() { return type; }
    public String getCategoryLabel() { return categoryLabel; }
    public String getSearch() { return search; }
    public LocalDate getFrom() { return from; }
    public LocalDate getTo() { return to; }
    public String getPeriodLabel() { return periodLabel; }
    public List<Range> getPeriods() { return periods; }
    public List<String> getNotes() { return notes; }
    public boolean isUnderstood() { return understood; }
}
