package com.financepro.auth;

import com.financepro.model.Role;
import com.financepro.model.User;
import com.financepro.model.UserStatus;
import com.financepro.repository.UserRepository;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** New accounts always get role 'user'. Admins are made from the database or the admin panel. */
@Controller
@RequiredArgsConstructor
public class RegisterController {

    private final UserRepository users;
    private final PasswordEncoder encoder;

    @GetMapping("/register")
    public String form(Model model) {
        model.addAttribute("form", new RegisterForm());
        return "auth/register";
    }

    @PostMapping("/register")
    public String register(@Valid @ModelAttribute("form") RegisterForm form, BindingResult errors,
                           RedirectAttributes flash) {
        String email = form.getEmail() == null ? "" : form.getEmail().trim().toLowerCase();
        if (!errors.hasFieldErrors("password") && !form.getPassword().equals(form.getConfirmPassword())) {
            errors.rejectValue("confirmPassword", "mismatch", "Passwords do not match.");
        }
        if (!errors.hasFieldErrors("email") && users.existsByEmail(email)) {
            errors.rejectValue("email", "taken", "An account with this email already exists.");
        }
        if (errors.hasErrors()) return "auth/register";

        User u = new User();
        u.setFullName(form.getFullName().trim());
        u.setEmail(email);
        u.setPhone(form.getPhone() == null || form.getPhone().isBlank() ? null : form.getPhone().trim());
        u.setPasswordHash(encoder.encode(form.getPassword()));
        u.setRole(Role.user);
        u.setStatus(UserStatus.active);
        users.save(u);

        flash.addFlashAttribute("success", "Account created. Please sign in.");
        return "redirect:/login";
    }
}
