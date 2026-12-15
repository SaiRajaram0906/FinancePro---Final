package com.financepro.security;

import com.financepro.model.User;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.Collection;
import java.util.List;

/**
 * The logged-in user, kept in the session by Spring Security.
 * Replaces the PHP $_SESSION['user_id'], ['full_name'], ['role'].
 * Get it in a controller with: @AuthenticationPrincipal FpUserDetails me
 */
public class FpUserDetails implements UserDetails {

    private final Integer userId;
    private final String fullName;
    private final String email;
    private final String passwordHash;
    private final String role;      // "admin" or "user"
    private final boolean blocked;

    public FpUserDetails(User u) {
        this.userId = u.getId();
        this.fullName = u.getFullName();
        this.email = u.getEmail();
        this.passwordHash = u.getPasswordHash();
        this.role = u.getRole().name();
        this.blocked = u.isBlocked();
    }

    public Integer getUserId() { return userId; }
    public String getFullName() { return fullName; }
    public String getEmail() { return email; }
    public String getRole() { return role; }
    public boolean isAdmin() { return "admin".equals(role); }

    public String getInitial() {
        return fullName == null || fullName.isBlank() ? "U" : fullName.substring(0, 1).toUpperCase();
    }

    /** users.role 'admin' -> ROLE_ADMIN, 'user' -> ROLE_USER */
    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return List.of(new SimpleGrantedAuthority("ROLE_" + role.toUpperCase()));
    }

    @Override public String getPassword() { return passwordHash; }
    @Override public String getUsername() { return email; }

    /** status = 'blocked' -> login refused with a "blocked" message (see LoginController). */
    @Override public boolean isAccountNonLocked() { return !blocked; }
}
