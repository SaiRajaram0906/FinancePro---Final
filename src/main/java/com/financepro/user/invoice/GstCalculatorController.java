package com.financepro.user.invoice;

import com.financepro.security.FpUserDetails;
import com.financepro.user.account.UserSettingsService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

/** /user/gst-calculator (was user/gst_calculator.php). All maths runs in the browser. */
@Controller
@RequiredArgsConstructor
public class GstCalculatorController {

    private final UserSettingsService settings;

    @GetMapping("/user/gst-calculator")
    public String page(@AuthenticationPrincipal FpUserDetails me, Model model) {
        model.addAttribute("s", settings.get(me.getUserId()));
        model.addAttribute("activePage", "gst");
        model.addAttribute("pageTitle", "GST Calculator");
        model.addAttribute("pageSubtitle", "Calculate CGST, SGST / UTGST and IGST instantly");
        return "user/gst-calculator";
    }
}
