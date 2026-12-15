package com.financepro.common;

import com.financepro.model.User;
import com.financepro.repository.UserRepository;
import com.financepro.security.FpUserDetails;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

/**
 * Adds to every page's model:
 *   ${me}          the logged-in user from the session (id, role)
 *   ${meUser}      the same user fresh from the database (name and picture can change on the Profile page)
 *   ${unreadCount} number for the bell in the topbar
 */
@ControllerAdvice
@RequiredArgsConstructor
public class CurrentUserAdvice {

    private final UserRepository users;
    private final NotificationService notifications;

    @ModelAttribute
    public void addCurrentUser(@AuthenticationPrincipal FpUserDetails me, Model model) {
        model.addAttribute("me", me);
        if (me == null) return;
        User u = users.findById(me.getUserId()).orElse(null);
        model.addAttribute("meUser", u);
        model.addAttribute("unreadCount", notifications.unreadCount(me.getUserId()));
    }
}
