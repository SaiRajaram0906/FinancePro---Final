package com.financepro.user.smart;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Step 1 of Ask FinancePro (was includes/ask_engine.php fp_ask_parse): turns a question into an {@link AskPlan}.
 * No database access here, so it is easy to test. Rule / keyword based, no API key needed.
 * Upgrade path: an LLM could fill the same AskPlan instead; {@link AskService} would stay the same.
 */
public final class AskParser {

    public static final int MAX_LEN = 200;
    private static final DateTimeFormatter MONTH_YEAR = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH);

    /** A category the user can pick: id, name, "income" or "expense". */
    public record Cat(int id, String name, String type) { }

    private AskParser() { }

    /** Words people use that are not category names, mapped to likely categories (first that exists wins). */
    static final Map<String, List<String>> SYNONYMS = new LinkedHashMap<>();
    static {
        String[][] s = {
            {"dining", "Dining", "Food"}, {"dine", "Dining", "Food"}, {"eating out", "Dining", "Food"},
            {"restaurant", "Dining", "Food"}, {"restaurants", "Dining", "Food"}, {"food", "Food"},
            {"groceries", "Groceries", "Food"}, {"grocery", "Groceries", "Food"}, {"swiggy", "Dining", "Food"},
            {"zomato", "Dining", "Food"}, {"travel", "Travel", "Transport", "Fuel"}, {"travelling", "Travel", "Transport", "Fuel"},
            {"traveling", "Travel", "Transport", "Fuel"}, {"transport", "Transport", "Travel", "Fuel"},
            {"trip", "Travel", "Transport"}, {"trips", "Travel", "Transport"}, {"petrol", "Fuel"}, {"diesel", "Fuel"},
            {"cab", "Transport", "Travel", "Fuel"}, {"uber", "Transport", "Travel", "Fuel"}, {"ola", "Transport", "Travel", "Fuel"},
            {"house rent", "Rent"}, {"bills", "Electricity", "Utilities"}, {"electricity", "Electricity"}, {"power", "Electricity"},
            {"utilities", "Utilities", "Electricity"}, {"movies", "Entertainment"}, {"movie", "Entertainment"},
            {"fun", "Entertainment"}, {"netflix", "Entertainment"}, {"clothes", "Shopping"}, {"clothing", "Shopping"},
            {"amazon", "Shopping"}, {"fees", "Education"}, {"college", "Education"}, {"school", "Education"},
            {"books", "Education"}, {"doctor", "Medical"}, {"hospital", "Medical"}, {"medicine", "Medical"},
            {"medicines", "Medical"}, {"health", "Medical"}, {"freelance", "Freelancing"}, {"dividend", "Investment"},
            {"dividends", "Investment"}, {"investments", "Investment"},
        };
        for (String[] r : s) SYNONYMS.put(r[0], List.of(Arrays.copyOfRange(r, 1, r.length)));
    }

    /** Example questions shown as clickable chips on the page. */
    public static final List<String> EXAMPLES = List.of(
            "How much did I spend on food in June?",
            "How much did I spend on travel last month?",
            "What did I spend the most on this year?",
            "What was my biggest expense in 2026?",
            "How much did I earn this financial year?",
            "How much did I save last month?",
            "Compare my spending in May and June",
            "Average monthly spending on rent this year",
            "How many times did I pay for fuel?",
            "Show my expenses last week",
            "Am I over budget this month?",
            "How close am I to my goals?");

    static final Map<String, Integer> MONTHS = new LinkedHashMap<>();
    static {
        String[] full = {"january", "february", "march", "april", "may", "june", "july", "august", "september", "october", "november", "december"};
        for (int i = 0; i < 12; i++) MONTHS.put(full[i], i + 1);
        String[][] shortNames = {{"jan", "1"}, {"feb", "2"}, {"mar", "3"}, {"apr", "4"}, {"jun", "6"}, {"jul", "7"}, {"aug", "8"},
                {"sep", "9"}, {"sept", "9"}, {"oct", "10"}, {"nov", "11"}, {"dec", "12"}};
        for (String[] r : shortNames) MONTHS.put(r[0], Integer.parseInt(r[1]));
    }
    private static final String MONTH_ALT = String.join("|", MONTHS.keySet());

    private static boolean has(String q, String regex) { return Pattern.compile(regex).matcher(q).find(); }

    public static AskPlan parse(String question, List<Cat> categories, LocalDate today) {
        String raw = question == null ? "" : question.trim();
        if (raw.length() > MAX_LEN) raw = raw.substring(0, MAX_LEN);
        String q = raw.toLowerCase(Locale.ROOT);
        q = q.replaceAll("[^\\p{L}\\p{N}\\s\\-/&']", " ").replaceAll("\\s+", " ").trim();
        List<String> notes = new ArrayList<>();

        AskPlan plan = new AskPlan();
        plan.question = raw;

        // 1. Income or expense?
        if (has(q, "\\b(earn|earned|earning|earnings|income|received|receive|got paid|make)\\b")) plan.type = "income";

        // 2. What kind of question? (most specific first)
        if (has(q, "\\b(budget|over budget|under budget|overspen\\w*)\\b")) plan.intent = "budget";
        else if (has(q, "\\b(goal|goals|target|targets)\\b")) plan.intent = "goals";
        else if (has(q, "\\b(save|saved|saving|savings|net|left over|leftover)\\b") && !"income".equals(plan.type)) plan.intent = "savings";
        else if (has(q, "\\b(compare|versus|vs|more than|less than|than)\\b")) plan.intent = "compare";
        else if (has(q, "\\bcategor(y|ies)\\b")) plan.intent = "top_categories";
        else if (has(q, "\\b(biggest|largest|highest|most expensive|costliest|single)\\b.*\\b(expense|expenses|purchase|payment|transaction|spend|bill|income|entry)\\b")
                || has(q, "\\b(biggest|largest|highest) (expense|purchase|payment|transaction|bill)\\b")) plan.intent = "biggest";
        else if (has(q, "\\b(most|top|biggest|largest|highest|mostly|where did|where does|where do|breakdown|split|by category|categories)\\b")) plan.intent = "top_categories";
        else if (has(q, "\\b(how many|number of|count)\\b")) plan.intent = "count";
        else if (has(q, "\\b(average|avg|per month|monthly average|typically|usually)\\b")) plan.intent = "average";
        else if (has(q, "\\b(show|list|see|display|what were|which)\\b")) plan.intent = "list";
        else if (has(q, "\\b(how much|total|spent|spend|spending|cost|paid|pay|earn|earned|income|expense|expenses)\\b")) plan.intent = "total";
        else { plan.intent = "total"; plan.understood = false; }

        // 3. Category (only for intents that use one)
        if (List.of("total", "count", "average", "list", "biggest", "compare").contains(plan.intent)) {
            Object[] m = matchCategory(q, categories, plan.type);
            if (m != null) {
                Cat c = (Cat) m[0];
                plan.categoryIds = List.of(c.id());
                plan.categoryLabel = c.name();
                plan.type = c.type();
                if (m[1] != null) notes.add((String) m[1]);
            } else {
                Matcher sm = Pattern.compile("\\b(?:on|for|at)\\s+([a-z0-9][a-z0-9 &\\-]{1,30}?)(?=\\s+(?:in|during|this|last|since|from|between|on|for|over|the|today|yesterday)\\b|$)").matcher(q);
                if (sm.find()) {
                    String word = sm.group(1).trim();
                    Set<String> skip = Set.of("me", "my", "it", "that", "this", "average", "month", "year", "the month", "the year", "everything", "all", "things", "stuff");
                    if (!word.isEmpty() && !skip.contains(word) && !isPeriodWord(word)) {
                        plan.search = word;
                        notes.add("No category is called \"" + word + "\", so I searched your entry descriptions for that word.");
                    }
                }
            }
        }

        // 4. Dates
        if ("compare".equals(plan.intent)) {
            plan.periods = findMonths(q, today, notes);
            if (plan.periods.size() < 2) {
                if (has(q, "\\b(this month)\\b") || has(q, "\\blast month\\b")) {
                    YearMonth now = YearMonth.from(today);
                    plan.periods = new ArrayList<>(List.of(monthRange(now.minusMonths(1)), monthRange(now)));
                } else if (has(q, "\\b(this year)\\b") || has(q, "\\blast year\\b")) {
                    plan.periods = new ArrayList<>(List.of(yearRange(today.getYear() - 1), yearRange(today.getYear())));
                } else {
                    plan.understood = false;
                    notes.add("To compare, name two months (for example \"compare May and June\") or say \"this month vs last month\".");
                }
            }
            plan.notes = notes;
            return plan;
        }

        AskPlan.Range r = findPeriod(q, today, notes);
        if (r == null && "budget".equals(plan.intent)) r = monthRange(YearMonth.from(today));
        if (r != null) { plan.from = r.from(); plan.to = r.to(); plan.periodLabel = r.label(); }
        plan.notes = notes;
        return plan;
    }

    static boolean isPeriodWord(String w) {
        return w.matches("^(jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec|today|yesterday|this|last|week|month|year|\\d{4}).*");
    }

    /** Returns {Cat, note-or-null} or null when nothing matched. */
    static Object[] matchCategory(String q, List<Cat> categories, String type) {
        // 1. A real category name appears in the question (longest names first, so "House Rent" beats "Rent").
        List<Cat> sorted = new ArrayList<>(categories);
        sorted.sort((a, b) -> b.name().length() - a.name().length());
        for (String want : Arrays.asList(type, null)) {
            for (Cat c : sorted) {
                if (want != null && !c.type().equals(want)) continue;
                String name = c.name().toLowerCase(Locale.ROOT);
                if (name.equals("others")) continue;   // too vague
                if (has(q, "\\b" + Pattern.quote(name) + "(s|es)?\\b")) return new Object[]{c, null};
            }
        }
        // 2. A synonym that maps to a category the app has.
        Map<String, Cat> byName = new HashMap<>();
        for (Cat c : categories) byName.put(c.name().toLowerCase(Locale.ROOT) + "|" + c.type(), c);
        List<String> words = new ArrayList<>(SYNONYMS.keySet());
        words.sort((a, b) -> b.length() - a.length());
        for (String word : words) {
            if (!has(q, "\\b" + Pattern.quote(word) + "\\b")) continue;
            for (String t : SYNONYMS.get(word)) {
                for (String ct : List.of("expense", "income")) {
                    Cat c = byName.get(t.toLowerCase(Locale.ROOT) + "|" + ct);
                    if (c != null) {
                        String note = t.toLowerCase(Locale.ROOT).equals(word) ? null
                                : "I took \"" + word + "\" to mean your \"" + c.name() + "\" category.";
                        return new Object[]{c, note};
                    }
                }
            }
        }
        return null;
    }

    static AskPlan.Range monthRange(YearMonth ym) {
        return new AskPlan.Range(ym.atDay(1), ym.atEndOfMonth(), ym.format(MONTH_YEAR));
    }

    static AskPlan.Range yearRange(int y) {
        return new AskPlan.Range(LocalDate.of(y, 1, 1), LocalDate.of(y, 12, 31), String.valueOf(y));
    }

    /** Indian financial year that starts in April of startYear. */
    static AskPlan.Range fyRange(int startYear) {
        return new AskPlan.Range(LocalDate.of(startYear, 4, 1), LocalDate.of(startYear + 1, 3, 31),
                "FY " + startYear + "-" + String.valueOf(startYear + 1).substring(2));
    }

    /** All month mentions in order. A month with no year = its latest past occurrence. */
    static List<AskPlan.Range> findMonths(String q, LocalDate today, List<String> notes) {
        Matcher m = Pattern.compile("\\b(" + MONTH_ALT + ")\\b(?:\\s+(\\d{4}))?").matcher(q);
        List<String[]> found = new ArrayList<>();
        Integer sharedYear = null;
        while (m.find()) {
            found.add(new String[]{m.group(1), m.group(2)});
            if (m.group(2) != null) sharedYear = Integer.parseInt(m.group(2));
        }
        List<AskPlan.Range> out = new ArrayList<>();
        boolean guessed = false;
        for (String[] f : found) {
            if (f[0].equals("may") && !has(q + " ", "\\bmay\\s+(\\d{4}|and|or|vs|versus|to|\\?|$)|\\bin may\\b|\\bof may\\b|\\band may\\b|\\bvs may\\b|\\bcompare may\\b")) {
                continue;   // "may" as in "may I ..." is not a month
            }
            int month = MONTHS.get(f[0]);
            int year;
            if (f[1] != null) year = Integer.parseInt(f[1]);
            else if (sharedYear != null) year = sharedYear;
            else {
                year = today.getYear();
                if (month > today.getMonthValue()) year--;
                guessed = true;
            }
            out.add(monthRange(YearMonth.of(year, month)));
        }
        if (guessed) notes.add("You did not give a year, so I used the most recent month with that name.");
        return out;
    }

    /** One date range from the question, or null for "all time". */
    static AskPlan.Range findPeriod(String q, LocalDate today, List<String> notes) {
        int y = today.getYear(), mo = today.getMonthValue();
        int fyStart = mo >= 4 ? y : y - 1;
        Matcher r;

        if (has(q, "\\btoday\\b")) return new AskPlan.Range(today, today, "today");
        if (has(q, "\\byesterday\\b")) { LocalDate d = today.minusDays(1); return new AskPlan.Range(d, d, "yesterday"); }
        if (has(q, "\\bthis week\\b")) return new AskPlan.Range(today.with(DayOfWeek.MONDAY), today, "this week");
        if (has(q, "\\blast week\\b")) {
            LocalDate mon = today.with(DayOfWeek.MONDAY).minusWeeks(1);
            return new AskPlan.Range(mon, mon.plusDays(6), "last week");
        }
        r = Pattern.compile("\\b(?:last|past|previous)\\s+(\\d{1,3})\\s+(day|days|week|weeks|month|months)\\b").matcher(q);
        if (r.find()) {
            int n = Math.max(1, Integer.parseInt(r.group(1)));
            String unit = r.group(2).replaceAll("s$", "");
            LocalDate from = switch (unit) {
                case "day" -> today.minusDays(n);
                case "week" -> today.minusWeeks(n);
                default -> today.minusMonths(n);
            };
            return new AskPlan.Range(from.plusDays(1), today, "the last " + n + " " + unit + (n > 1 ? "s" : ""));
        }
        if (has(q, "\\b(this|current) (financial year|fy)\\b")) return fyRange(fyStart);
        if (has(q, "\\b(last|previous) (financial year|fy)\\b")) return fyRange(fyStart - 1);
        r = Pattern.compile("\\bfy\\s*(\\d{4})\\s*-\\s*(\\d{2,4})\\b").matcher(q);
        if (r.find()) return fyRange(Integer.parseInt(r.group(1)));
        if (has(q, "\\b(this|current) month\\b")) return monthRange(YearMonth.from(today));
        if (has(q, "\\b(last|previous) month\\b")) return monthRange(YearMonth.from(today).minusMonths(1));
        if (has(q, "\\b(this|current) year\\b")) return yearRange(y);
        if (has(q, "\\b(last|previous) year\\b")) return yearRange(y - 1);

        // "since March" -> from March 1 to today
        r = Pattern.compile("\\bsince (" + MONTH_ALT + ")\\b(?:\\s+(\\d{4}))?").matcher(q);
        if (r.find()) {
            int month = MONTHS.get(r.group(1));
            int year = r.group(2) != null ? Integer.parseInt(r.group(2)) : (month > mo ? y - 1 : y);
            YearMonth ym = YearMonth.of(year, month);
            return new AskPlan.Range(ym.atDay(1), today, "since " + ym.format(MONTH_YEAR));
        }

        // Month names: one month, or "from March to May"
        List<AskPlan.Range> months = findMonths(q, today, notes);
        if (months.size() >= 2 && has(q, "\\b(to|till|until|through|-)\\b")) {
            AskPlan.Range a = months.getFirst(), b = months.getLast();
            return new AskPlan.Range(a.from(), b.to(), a.label() + " to " + b.label());
        }
        if (!months.isEmpty()) return months.getFirst();

        // Bare year: "in 2025"
        r = Pattern.compile("\\b(20\\d{2})\\b").matcher(q);
        if (r.find()) return yearRange(Integer.parseInt(r.group(1)));
        return null;
    }
}
