package com.financepro.user.account;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.BeanPropertyRowMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.List;

/** Reads and writes user_settings (was get_user_settings() in functions.php). Defaults when no row yet. */
@Service
@RequiredArgsConstructor
public class UserSettingsService {

    private final JdbcTemplate jdbc;

    public UserSettings get(int userId) {
        List<UserSettings> rows = jdbc.query("SELECT * FROM user_settings WHERE user_id = ?",
                new BeanPropertyRowMapper<>(UserSettings.class), userId);
        return rows.isEmpty() ? new UserSettings() : rows.get(0);
    }

    public void save(int userId, UserSettings s) {
        String theme = "dark".equals(s.getTheme()) ? "dark" : "light";
        String pos = "suffix".equals(s.getCurrencyPosition()) ? "suffix" : "prefix";
        String symbol = s.getCurrencySymbol() == null || s.getCurrencySymbol().isBlank() ? "Rs." : s.getCurrencySymbol().trim();
        jdbc.update("""
                INSERT INTO user_settings (user_id, currency_symbol, currency_position, theme, large_expense_threshold,
                    default_cgst, default_sgst, default_utgst, default_igst,
                    company_name, company_address, company_gstin, company_phone, company_email, invoice_logo)
                VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)
                ON DUPLICATE KEY UPDATE currency_symbol=VALUES(currency_symbol), currency_position=VALUES(currency_position),
                    theme=VALUES(theme), large_expense_threshold=VALUES(large_expense_threshold),
                    default_cgst=VALUES(default_cgst), default_sgst=VALUES(default_sgst), default_utgst=VALUES(default_utgst),
                    default_igst=VALUES(default_igst), company_name=VALUES(company_name), company_address=VALUES(company_address),
                    company_gstin=VALUES(company_gstin), company_phone=VALUES(company_phone), company_email=VALUES(company_email),
                    invoice_logo=VALUES(invoice_logo)""",
                userId, symbol.length() > 10 ? symbol.substring(0, 10) : symbol, pos, theme, s.getLargeExpenseThreshold(),
                s.getDefaultCgst(), s.getDefaultSgst(), s.getDefaultUtgst(), s.getDefaultIgst(),
                trim(s.getCompanyName()), trim(s.getCompanyAddress()), trim(s.getCompanyGstin()),
                trim(s.getCompanyPhone()), trim(s.getCompanyEmail()), s.getInvoiceLogo());
    }

    private static String trim(String v) { return v == null ? "" : v.trim(); }
}
