package com.financepro.common;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Answers "does this table have this column?" (cached).
 * Needed because the PHP project's two migration files created notifications and audit_log
 * with different column names (notif_id vs notification_id, action vs action_type).
 */
@Component
@RequiredArgsConstructor
public class DbInfo {

    private final JdbcTemplate jdbc;
    private final Map<String, Boolean> cache = new ConcurrentHashMap<>();

    public boolean hasColumn(String table, String column) {
        return cache.computeIfAbsent(table + "." + column, k -> {
            Integer n = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = ? AND COLUMN_NAME = ?",
                    Integer.class, table, column);
            return n != null && n > 0;
        });
    }

    /** Primary key column of notifications: notif_id (erp_upgrade.sql) or notification_id (v2_optimize.sql). */
    public String notificationId() {
        return hasColumn("notifications", "notif_id") ? "notif_id" : "notification_id";
    }
}
