package com.financepro.common;

import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * Writes one row to audit_log (was audit_log() in includes/functions.php).
 * Never throws: a failed log line must not break the page the user is using.
 * Usage: audit.log(userId, "create", "income", newId, "Added income Rs. 500");
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AuditService {

    private final JdbcTemplate jdbc;
    private final DbInfo db;

    public void log(Integer userId, String action, String table, Integer recordId, String description) {
        try {
            String ip = null;
            if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes a) {
                HttpServletRequest req = a.getRequest();
                ip = req.getRemoteAddr();
            }
            boolean hasAction = db.hasColumn("audit_log", "action");
            boolean hasActionType = db.hasColumn("audit_log", "action_type");
            String cols = (hasAction ? "action, " : "") + (hasActionType ? "action_type, " : "");
            String marks = (hasAction ? "?, " : "") + (hasActionType ? "?, " : "");
            Object[] args = hasAction && hasActionType
                    ? new Object[]{userId, action, action, table, recordId, description, ip}
                    : new Object[]{userId, action, table, recordId, description, ip};
            jdbc.update("INSERT INTO audit_log (user_id, " + cols + "table_name, record_id, description, ip_address) VALUES (?, "
                    + marks + "?, ?, ?, ?)", args);
        } catch (Exception e) {
            log.warn("Could not write audit log: {}", e.getMessage());
        }
    }

    /** The action name, whichever column this database uses. */
    public String actionColumn() {
        return db.hasColumn("audit_log", "action") ? "action" : "action_type";
    }
}
