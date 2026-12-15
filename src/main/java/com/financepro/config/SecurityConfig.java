package com.financepro.config;

import com.financepro.common.AuditService;
import com.financepro.common.NotificationService;
import com.financepro.repository.UserRepository;
import com.financepro.security.FpUserDetails;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;

/**
 * Who can open which URL. Owned by the admin teammate.
 *  - /login, /register, /forgot-password, /reset-password, /assets/** : everyone
 *  - /admin/**                      : ROLE_ADMIN only (users.role = 'admin')
 *  - everything else                : any logged-in user
 */
@Configuration
public class SecurityConfig {

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http, AuditService audit,
                                           NotificationService notifications, UserRepository users) throws Exception {
        http
            .authorizeHttpRequests(auth -> auth
                .requestMatchers("/login", "/register", "/forgot-password", "/reset-password",
                                 "/assets/**", "/error", "/favicon.ico").permitAll()
                .requestMatchers("/admin/**").hasRole("ADMIN")
                .anyRequest().authenticated())
            .formLogin(form -> form
                .loginPage("/login")
                .usernameParameter("email")
                .passwordParameter("password")
                // admins land on the admin panel, everyone else on their dashboard (same as login.php)
                .successHandler((req, res, auth) -> {
                    FpUserDetails me = (FpUserDetails) auth.getPrincipal();
                    audit.log(me.getUserId(), "login_success", "users", me.getUserId(), "Successful login");
                    notifications.add(me.getUserId(), "info", "Login Successful", "You signed in to FinancePro.");
                    res.sendRedirect(req.getContextPath() + (me.isAdmin() ? "/admin/dashboard" : "/user/dashboard"));
                })
                .failureHandler((req, res, ex) -> {
                    String email = req.getParameter("email");
                    if (email != null) {
                        users.findByEmail(email.trim()).ifPresent(u -> audit.log(u.getId(), "login_failed", "users", u.getId(),
                                ex instanceof LockedException ? "Login attempt on blocked account" : "Invalid password attempt"));
                    }
                    String reason = ex instanceof LockedException ? "blocked" : "bad";
                    res.sendRedirect(req.getContextPath() + "/login?error=" + reason);
                })
                .permitAll())
            .logout(logout -> logout
                .logoutUrl("/logout")
                .logoutSuccessUrl("/login?logout")
                .permitAll());
        // CSRF protection stays ON. Thymeleaf adds the hidden token to every th:action form automatically.
        return http.build();
    }

    /**
     * bcrypt, same as PHP password_hash(). $2y$ hashes from the PHP app verify fine,
     * and new hashes are written as $2y$ so the PHP version can still read them.
     */
    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(BCryptPasswordEncoder.BCryptVersion.$2Y, 12);
    }
}
