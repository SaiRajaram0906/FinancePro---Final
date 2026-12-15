package com.financepro.common;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;

/**
 * The bell in the topbar and the Notifications page (was add_notification() etc. in functions.php).
 * type is a Bootstrap colour: success, info, warning, danger.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class NotificationService {

    private final JdbcTemplate jdbc;
    private final DbInfo db;

    public void add(int userId, String type, String title, String message) {
        try {
            jdbc.update("INSERT INTO notifications (user_id, type, title, message) VALUES (?, ?, ?, ?)", userId, type, title, message);
        } catch (Exception e) {
            log.warn("Could not add notification: {}", e.getMessage());
        }
    }

    public int unreadCount(int userId) {
        try {
            Integer n = jdbc.queryForObject("SELECT COUNT(*) FROM notifications WHERE user_id = ? AND is_read = 0", Integer.class, userId);
            return n == null ? 0 : n;
        } catch (Exception e) {
            return 0;
        }
    }

    /** Latest 50: id, type, title, message, is_read, created_at */
    public List<Map<String, Object>> latest(int userId) {
        return jdbc.queryForList("SELECT " + db.notificationId() + " AS id, type, title, message, is_read, created_at "
                + "FROM notifications WHERE user_id = ? ORDER BY created_at DESC LIMIT 50", userId);
    }

    public void markRead(int userId, int id) {
        jdbc.update("UPDATE notifications SET is_read = 1 WHERE " + db.notificationId() + " = ? AND user_id = ?", id, userId);
    }

    public void markAllRead(int userId) {
        jdbc.update("UPDATE notifications SET is_read = 1 WHERE user_id = ?", userId);
    }

    public void delete(int userId, int id) {
        jdbc.update("DELETE FROM notifications WHERE " + db.notificationId() + " = ? AND user_id = ?", id, userId);
    }

    public void deleteAll(int userId) {
        jdbc.update("DELETE FROM notifications WHERE user_id = ?", userId);
    }
}
