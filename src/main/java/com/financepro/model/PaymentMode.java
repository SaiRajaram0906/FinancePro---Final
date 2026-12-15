package com.financepro.model;

/** Values match the MySQL ENUM used by income.payment_mode and expenses.payment_mode. */
public enum PaymentMode {
    cash("Cash"), bank_transfer("Bank Transfer"), upi("UPI"), card("Card"), other("Other");

    private final String label;

    PaymentMode(String label) { this.label = label; }

    public String getLabel() { return label; }
}
