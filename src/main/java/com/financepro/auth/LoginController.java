package com.financepro.auth;

import com.financepro.security.FpUserDetails;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

/** Shows the login page. The POST /login itself is handled by Spring Security (see SecurityConfig). */
@Controller
public class LoginController {

    @GetMapping("/login")
    public String login(@AuthenticationPrincipal FpUserDetails me,
                        @RequestParam(required = false) String error,
                        @RequestParam(required = false) String logout,
                        Model model) {
        if (me != null) return "redirect:/";
        if ("blocked".equals(error)) {
            model.addAttribute("error", "Your account has been blocked. Please contact the administrator.");
        } else if (error != null) {
            model.addAttribute("error", "Invalid email or password.");
        }
        if (logout != null) model.addAttribute("success", "You have been logged out.");
        return "auth/login";
    }
}
