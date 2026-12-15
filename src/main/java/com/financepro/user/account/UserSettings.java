package com.financepro.user.account;

import lombok.Data;

import java.math.BigDecimal;

/** One row of user_settings. Also used as the settings form. */
@Data
public class UserSettings {
    private String currencySymbol = "Rs.";
    private String currencyPosition = "prefix";
    private String theme = "light";
    private BigDecimal largeExpenseThreshold = new BigDecimal("5000.00");
    private BigDecimal defaultCgst = new BigDecimal("9.00");
    private BigDecimal defaultSgst = new BigDecimal("9.00");
    private BigDecimal defaultUtgst = new BigDecimal("9.00");
    private BigDecimal defaultIgst = new BigDecimal("18.00");
    private String companyName = "";
    private String companyAddress = "";
    private String companyGstin = "";
    private String companyPhone = "";
    private String companyEmail = "";
    private String invoiceLogo;
}
