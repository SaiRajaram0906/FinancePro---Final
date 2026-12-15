package com.financepro.user.account;

import com.financepro.common.AuditService;
import com.financepro.common.UploadService;
import com.financepro.security.FpUserDetails;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.math.BigDecimal;

/** /user/settings (was user/settings.php). Saved in the user_settings table. Owned by the user teammate. */
@Controller
@RequestMapping("/user/settings")
@RequiredArgsConstructor
public class SettingsController {

    private final UserSettingsService settings;
    private final UploadService uploads;
    private final AuditService audit;

    @GetMapping
    public String page(@AuthenticationPrincipal FpUserDetails me, Model model) {
        model.addAttribute("s", settings.get(me.getUserId()));
        AccountController.page(model, "settings", "Settings", "Currency, theme, GST defaults and company details");
        return "user/settings";
    }

    @PostMapping
    public String save(@AuthenticationPrincipal FpUserDetails me, @ModelAttribute UserSettings form,
                       @RequestParam(required = false) MultipartFile logo, RedirectAttributes flash) {
        UserSettings s = settings.get(me.getUserId());
        form.setInvoiceLogo(s.getInvoiceLogo());
        if (logo != null && !logo.isEmpty()) {
            try {
                form.setInvoiceLogo(uploads.saveImage(logo, "logos", "logo_" + me.getUserId(), 1024L * 1024));
            } catch (IllegalArgumentException e) {
                flash.addFlashAttribute("error", e.getMessage());
                return "redirect:/user/settings";
            }
        }
        for (BigDecimal pct : new BigDecimal[]{form.getDefaultCgst(), form.getDefaultSgst(), form.getDefaultUtgst(), form.getDefaultIgst()}) {
            if (pct == null || pct.signum() < 0 || pct.compareTo(BigDecimal.valueOf(50)) > 0) {
                flash.addFlashAttribute("error", "GST rates must be between 0 and 50.");
                return "redirect:/user/settings";
            }
        }
        settings.save(me.getUserId(), form);
        audit.log(me.getUserId(), "update", "user_settings", me.getUserId(), "Updated settings");
        flash.addFlashAttribute("success", "Settings saved successfully!");
        flash.addFlashAttribute("applyTheme", form.getTheme());
        return "redirect:/user/settings";
    }
}
