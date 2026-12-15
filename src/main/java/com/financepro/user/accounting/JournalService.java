package com.financepro.user.accounting;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

/**
 * Double-entry journal built FROM the income and expense records, every time a page is opened.
 *
 *   Income  of 500 by UPI  ->  Dr Bank 500        Cr Salary A/c 500
 *   Expense of 200 in cash ->  Dr Food A/c 200    Cr Cash 200
 *
 * Payment mode decides the money account: cash -> Cash, card -> Card (a liability), anything else -> Bank.
 *
 * CHANGE FROM PHP: the PHP version stored journal rows in journal_entries / journal_items, but only a
 * one-off backfill script ever wrote them, so new entries never appeared. Building the journal on the fly
 * means it is always complete and always balances. The journal tables are left untouched.
 */
@Service
@RequiredArgsConstructor
public class JournalService {

    public static final String ASSET = "Asset", LIABILITY = "Liability", REVENUE = "Revenue", EXPENSE = "Expense";

    private final JdbcTemplate jdbc;

    /** One debit or credit line. */
    public record Line(String account, String type, BigDecimal debit, BigDecimal credit) {}

    /** One journal entry (always exactly 2 lines here). */
    public record Entry(LocalDate date, String kind, int refId, String narration, List<Line> lines) {}

    /** Running-balance row in a ledger. */
    public record LedgerRow(LocalDate date, String narration, BigDecimal debit, BigDecimal credit, BigDecimal balance) {}

    public record Ledger(String account, String type, List<LedgerRow> rows, BigDecimal totalDebit, BigDecimal totalCredit) {
        public BigDecimal balance() { return totalDebit.subtract(totalCredit); }
    }

    /** Trial balance row: the account's net balance on the Dr or Cr side. */
    public record TbRow(String account, String type, BigDecimal debit, BigDecimal credit) {}

    /** All entries between two dates (either may be null = no limit), oldest first. */
    public List<Entry> entries(int uid, LocalDate from, LocalDate to) {
        LocalDate f = from == null ? LocalDate.of(1900, 1, 1) : from, t = to == null ? LocalDate.of(2999, 12, 31) : to;
        List<Entry> out = new ArrayList<>();
        jdbc.query("""
                SELECT 'income' AS kind, i.income_id AS id, i.income_date AS d, i.amount, i.payment_mode, i.description, c.category_name
                  FROM income i JOIN categories c ON c.category_id = i.category_id WHERE i.user_id = ? AND i.income_date BETWEEN ? AND ?
                UNION ALL
                SELECT 'expense', e.expense_id, e.expense_date, e.amount, e.payment_mode, e.description, c.category_name
                  FROM expenses e JOIN categories c ON c.category_id = e.category_id WHERE e.user_id = ? AND e.expense_date BETWEEN ? AND ?
                ORDER BY d, kind DESC, id""", rs -> {
            String kind = rs.getString("kind");
            BigDecimal amt = rs.getBigDecimal("amount");
            String money = moneyAccount(rs.getString("payment_mode"));
            String moneyType = "Card".equals(money) ? LIABILITY : ASSET;
            String cat = rs.getString("category_name") + " A/c";
            String desc = rs.getString("description");
            List<Line> lines = kind.equals("income")
                    ? List.of(new Line(money, moneyType, amt, BigDecimal.ZERO), new Line(cat, REVENUE, BigDecimal.ZERO, amt))
                    : List.of(new Line(cat, EXPENSE, amt, BigDecimal.ZERO), new Line(money, moneyType, BigDecimal.ZERO, amt));
            String narration = (kind.equals("income") ? "Being income received" : "Being expense paid")
                    + (desc == null || desc.isBlank() ? "" : ": " + desc);
            out.add(new Entry(rs.getDate("d").toLocalDate(), kind, rs.getInt("id"), narration, lines));
        }, uid, f, t, uid, f, t);
        return out;
    }

    /** One ledger per account (or only the named account), with running balance (Dr positive). */
    public List<Ledger> ledgers(int uid, LocalDate from, LocalDate to, String onlyAccount) {
        Map<String, List<LedgerRow>> rows = new TreeMap<>();
        Map<String, String> types = new HashMap<>();
        Map<String, BigDecimal[]> totals = new HashMap<>();
        for (Entry e : entries(uid, from, to)) {
            for (Line l : e.lines()) {
                if (onlyAccount != null && !onlyAccount.isBlank() && !onlyAccount.equals(l.account())) continue;
                BigDecimal[] t = totals.computeIfAbsent(l.account(), k -> new BigDecimal[]{BigDecimal.ZERO, BigDecimal.ZERO});
                t[0] = t[0].add(l.debit());
                t[1] = t[1].add(l.credit());
                types.put(l.account(), l.type());
                rows.computeIfAbsent(l.account(), k -> new ArrayList<>())
                        .add(new LedgerRow(e.date(), e.narration(), l.debit(), l.credit(), t[0].subtract(t[1])));
            }
        }
        List<Ledger> out = new ArrayList<>();
        rows.forEach((acc, list) -> out.add(new Ledger(acc, types.get(acc), list, totals.get(acc)[0], totals.get(acc)[1])));
        out.sort(Comparator.comparing((Ledger l) -> order(l.type())).thenComparing(Ledger::account));
        return out;
    }

    /** Net balance of every account up to a date. Total Dr always equals total Cr. */
    public List<TbRow> trialBalance(int uid, LocalDate asOf) {
        List<TbRow> out = new ArrayList<>();
        for (Ledger l : ledgers(uid, null, asOf, null)) {
            BigDecimal bal = l.balance();
            if (bal.signum() == 0) continue;
            out.add(new TbRow(l.account(), l.type(), bal.signum() > 0 ? bal : BigDecimal.ZERO, bal.signum() < 0 ? bal.negate() : BigDecimal.ZERO));
        }
        return out;
    }

    /** Names of all accounts used so far, for the ledger's account picker. */
    public List<String> accountNames(int uid) {
        return ledgers(uid, null, null, null).stream().map(Ledger::account).toList();
    }

    /** Money account balances up to a date: Cash, Bank (Dr positive) and Card (Cr positive = owed). */
    public Map<String, BigDecimal> moneyBalances(int uid, LocalDate asOf) {
        Map<String, BigDecimal> m = new HashMap<>(Map.of("Cash", BigDecimal.ZERO, "Bank", BigDecimal.ZERO, "Card", BigDecimal.ZERO));
        for (Ledger l : ledgers(uid, null, asOf, null)) {
            if (m.containsKey(l.account())) m.put(l.account(), l.balance());
        }
        return m;
    }

    static String moneyAccount(String paymentMode) {
        if ("cash".equals(paymentMode)) return "Cash";
        if ("card".equals(paymentMode)) return "Card";
        return "Bank";   // bank_transfer, upi, other
    }

    private static int order(String type) {
        return switch (type) { case ASSET -> 0; case LIABILITY -> 1; case REVENUE -> 2; default -> 3; };
    }
}
