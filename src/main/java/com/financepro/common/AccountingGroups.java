package com.financepro.common;

/**
 * The accounting_group values on categories (filled in by db/patch.sql).
 * Direct items go to the Trading Account; indirect items go to Profit & Loss.
 */
public final class AccountingGroups {
    public static final String DIRECT_INCOME = "Direct Income";
    public static final String INDIRECT_INCOME = "Indirect Income";
    public static final String DIRECT_EXPENSE = "Direct Expense";
    public static final String INDIRECT_EXPENSE = "Indirect Expense";

    private AccountingGroups() {}
}
