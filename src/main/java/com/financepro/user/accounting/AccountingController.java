package com.financepro.user.accounting;

import com.financepro.common.AccountingGroups;
import com.financepro.security.FpUserDetails;
import com.financepro.user.reports.FinanceQueries;
import com.financepro.user.reports.Periods;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

/**
 * The accounting books (was user/journal.php, ledger.php, trial_balance.php, trading_account.php,
 * profit_loss.php, balance_sheet.php, fund_flow.php). Owned by the user teammate.
 */
@Controller
@RequestMapping("/user")
@RequiredArgsConstructor
public class AccountingController {

    private final JournalService journal;
    private final FinanceQueries q;
    private final JdbcTemplate jdbc;

    /** A labelled amount on a statement. */
    public record Item(String name, BigDecimal amount) {}

    // ------------------------------------------------------------ Journal

    @GetMapping("/journal")
    public String journal(@AuthenticationPrincipal FpUserDetails me,
                          @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                          @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to, Model model) {
        LocalDate f = from == null ? LocalDate.now().withDayOfMonth(1) : from, t = to == null ? LocalDate.now() : to;
        var entries = journal.entries(me.getUserId(), f, t);
        BigDecimal total = entries.stream().flatMap(e -> e.lines().stream()).map(JournalService.Line::debit).reduce(BigDecimal.ZERO, BigDecimal::add);
        model.addAttribute("entries", entries);
        model.addAttribute("total", total);
        model.addAttribute("from", f);
        model.addAttribute("to", t);
        page(model, "journal", "Journal Book", "Double-entry records made from your income and expenses");
        return "user/journal";
    }

    // ------------------------------------------------------------ Ledger

    @GetMapping("/ledger")
    public String ledger(@AuthenticationPrincipal FpUserDetails me,
                         @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                         @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                         @RequestParam(required = false) String account, Model model) {
        LocalDate f = from == null ? LocalDate.now().withDayOfYear(1) : from, t = to == null ? LocalDate.now() : to;
        model.addAttribute("ledgers", journal.ledgers(me.getUserId(), f, t, account));
        model.addAttribute("accounts", journal.accountNames(me.getUserId()));
        model.addAttribute("account", account == null ? "" : account);
        model.addAttribute("from", f);
        model.addAttribute("to", t);
        page(model, "ledger", "General Ledger", "Account-wise debits, credits and running balance");
        return "user/ledger";
    }

    // ------------------------------------------------------------ Trial balance

    @GetMapping("/trial-balance")
    public String trialBalance(@AuthenticationPrincipal FpUserDetails me,
                               @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate asOf, Model model) {
        LocalDate d = asOf == null ? LocalDate.now() : asOf;
        var rows = journal.trialBalance(me.getUserId(), d);
        BigDecimal dr = rows.stream().map(JournalService.TbRow::debit).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal cr = rows.stream().map(JournalService.TbRow::credit).reduce(BigDecimal.ZERO, BigDecimal::add);
        model.addAttribute("rows", rows);
        model.addAttribute("totalDr", dr);
        model.addAttribute("totalCr", cr);
        model.addAttribute("balanced", dr.compareTo(cr) == 0);
        model.addAttribute("asOf", d);
        page(model, "trial_balance", "Trial Balance", "Total debits must equal total credits");
        return "user/trial-balance";
    }

    // ------------------------------------------------------------ Trading account and P&L

    @GetMapping("/trading-account")
    public String trading(@AuthenticationPrincipal FpUserDetails me, @RequestParam(required = false) Integer year,
                          @RequestParam(defaultValue = "0") int month, Model model) {
        LocalDate[] p = period(year, month, model);
        int uid = me.getUserId();
        var sales = items(q.incomeByCategory(uid, p[0], p[1], AccountingGroups.DIRECT_INCOME));
        var direct = items(q.expenseByCategory(uid, p[0], p[1], AccountingGroups.DIRECT_EXPENSE));
        BigDecimal totalSales = sum(sales), totalDirect = sum(direct), gross = totalSales.subtract(totalDirect);
        model.addAttribute("sales", sales);
        model.addAttribute("direct", direct);
        model.addAttribute("gross", gross);
        // Both sides of the T-account add up to the same figure once gross profit/loss is added to the smaller side
        model.addAttribute("sideTotal", totalSales.max(totalDirect));
        page(model, "trading", "Trading Account", "Direct income vs direct expenses = gross profit");
        return "user/trading-account";
    }

    @GetMapping("/profit-loss")
    public String profitLoss(@AuthenticationPrincipal FpUserDetails me, @RequestParam(required = false) Integer year,
                             @RequestParam(defaultValue = "0") int month, Model model) {
        LocalDate[] p = period(year, month, model);
        int uid = me.getUserId();
        BigDecimal gross = q.incomeInGroup(uid, p[0], p[1], AccountingGroups.DIRECT_INCOME)
                .subtract(q.expenseInGroup(uid, p[0], p[1], AccountingGroups.DIRECT_EXPENSE));
        var indInc = items(q.incomeByCategory(uid, p[0], p[1], AccountingGroups.INDIRECT_INCOME));
        var indExp = items(q.expenseByCategory(uid, p[0], p[1], AccountingGroups.INDIRECT_EXPENSE));
        BigDecimal net = gross.add(sum(indInc)).subtract(sum(indExp));
        BigDecimal credit = gross.max(BigDecimal.ZERO).add(sum(indInc));       // gross profit + indirect income
        BigDecimal debit = gross.min(BigDecimal.ZERO).negate().add(sum(indExp)); // gross loss + indirect expenses
        model.addAttribute("gross", gross);
        model.addAttribute("indInc", indInc);
        model.addAttribute("indExp", indExp);
        model.addAttribute("net", net);
        model.addAttribute("sideTotal", credit.max(debit));
        page(model, "pl", "Profit & Loss Account", "Gross profit plus indirect income, less indirect expenses");
        return "user/profit-loss";
    }

    // ------------------------------------------------------------ Balance sheet

    /**
     * Built so it always balances, without the PHP version's made-up "Opening Capital 50,000" plug:
     *   Assets      = Cash + Bank + Debtors (unpaid / part-paid invoices)
     *   Liabilities = Card dues + Capital, where Capital = profit to date + invoice sales on credit
     * A negative Cash or Bank balance is shown as an overdraft on the liabilities side.
     */
    @GetMapping("/balance-sheet")
    public String balanceSheet(@AuthenticationPrincipal FpUserDetails me,
                               @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate asOf, Model model) {
        LocalDate d = asOf == null ? LocalDate.now() : asOf;
        int uid = me.getUserId();
        Map<String, BigDecimal> money = journal.moneyBalances(uid, d);
        BigDecimal debtors = jdbc.queryForObject(
                "SELECT COALESCE(SUM(grand_total),0) FROM invoices WHERE user_id=? AND status IN ('unpaid','partial') AND invoice_date <= ?",
                BigDecimal.class, uid, d);
        BigDecimal profit = q.income(uid, LocalDate.of(1900, 1, 1), d).subtract(q.expense(uid, LocalDate.of(1900, 1, 1), d));

        List<Item> assets = new ArrayList<>(), liabilities = new ArrayList<>(), capital = new ArrayList<>();
        for (String acc : List.of("Cash", "Bank")) {
            BigDecimal v = money.get(acc);
            if (v.signum() > 0) assets.add(new Item(acc.equals("Cash") ? "Cash in hand" : "Bank balance", v));
            if (v.signum() < 0) liabilities.add(new Item(acc.equals("Cash") ? "Cash shortfall" : "Bank overdraft", v.negate()));
        }
        if (debtors.signum() > 0) assets.add(new Item("Sundry debtors (unpaid invoices)", debtors));
        BigDecimal card = money.get("Card").negate();   // credit balance = amount owed
        if (card.signum() > 0) liabilities.add(new Item("Card outstanding", card));
        if (card.signum() < 0) assets.add(new Item("Card credit balance", card.negate()));
        capital.add(new Item(profit.signum() >= 0 ? "Add: Net profit to date" : "Less: Net loss to date", profit));
        if (debtors.signum() > 0) capital.add(new Item("Add: Sales on credit (invoices not yet received)", debtors));

        model.addAttribute("assets", assets);
        model.addAttribute("liabilities", liabilities);
        model.addAttribute("capital", capital);
        model.addAttribute("capitalTotal", sum(capital));
        model.addAttribute("totalAssets", sum(assets));
        model.addAttribute("totalLiabilities", sum(liabilities).add(sum(capital)));
        model.addAttribute("asOf", d);
        page(model, "balance_sheet", "Balance Sheet", "What you own vs what you owe");
        return "user/balance-sheet";
    }

    // ------------------------------------------------------------ Fund flow

    @GetMapping("/fund-flow")
    public String fundFlow(@AuthenticationPrincipal FpUserDetails me, @RequestParam(required = false) Integer year,
                           @RequestParam(defaultValue = "0") int month, Model model) {
        LocalDate[] p = period(year, month, model);
        int uid = me.getUserId();
        var sources = items(q.incomeByCategory(uid, p[0], p[1], null));
        var uses = items(q.expenseByCategory(uid, p[0], p[1], null));
        model.addAttribute("sources", sources);
        model.addAttribute("uses", uses);
        model.addAttribute("totalSources", sum(sources));
        model.addAttribute("totalUses", sum(uses));
        model.addAttribute("net", sum(sources).subtract(sum(uses)));
        page(model, "fund_flow", "Fund Flow Statement", "Where money came from and where it went");
        return "user/fund-flow";
    }

    // ------------------------------------------------------------ helpers

    /** month = 0 means the whole year. Also puts the picker values in the model. */
    private LocalDate[] period(Integer year, int month, Model model) {
        int y = year == null ? LocalDate.now().getYear() : year;
        int m = Math.max(0, Math.min(12, month));
        model.addAttribute("selYear", y);
        model.addAttribute("selMonth", m);
        model.addAttribute("years", Periods.recentYears());
        model.addAttribute("monthNames", Periods.monthNames());
        model.addAttribute("periodLabel", m == 0 ? "Year ended 31 Dec " + y : "Month of " + Periods.monthName(m) + " " + y);
        return m == 0 ? new LocalDate[]{LocalDate.of(y, 1, 1), LocalDate.of(y, 12, 31)}
                      : new LocalDate[]{Periods.monthStart(y, m), Periods.monthEnd(y, m)};
    }

    private static List<Item> items(List<Map<String, Object>> rows) {
        return rows.stream().map(r -> new Item((String) r.get("category_name"), (BigDecimal) r.get("total"))).toList();
    }

    private static BigDecimal sum(List<Item> items) {
        return items.stream().map(Item::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static void page(Model model, String active, String title, String subtitle) {
        model.addAttribute("activePage", active);
        model.addAttribute("pageTitle", title);
        model.addAttribute("pageSubtitle", subtitle);
    }
}
