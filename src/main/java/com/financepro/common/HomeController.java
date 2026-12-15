package com.financepro.common;

import com.financepro.security.FpUserDetails;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/** "/" sends people to the right dashboard (like index.php). */
@Controller
public class HomeController {

    @GetMapping("/")
    public String home(@AuthenticationPrincipal FpUserDetails me) {
        return me != null && me.isAdmin() ? "redirect:/admin/dashboard" : "redirect:/user/dashboard";
    }
}
