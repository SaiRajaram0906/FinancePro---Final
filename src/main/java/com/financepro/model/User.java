package com.financepro.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/** Maps the existing `users` table. role is 'admin' or 'user'; status is 'active' or 'blocked'. */
@Entity
@Table(name = "users")
@Getter @Setter @NoArgsConstructor
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "user_id")
    private Integer id;

    @Column(name = "full_name", nullable = false, length = 100)
    private String fullName;

    @Column(nullable = false, unique = true, length = 150)
    private String email;

    @Column(length = 15)
    private String phone;

    /** bcrypt hash. Hashes made by PHP's password_hash() ($2y$...) work as they are. */
    @Column(name = "password_hash", nullable = false)
    private String passwordHash;

    /** Web path like "uploads/profile/user_2_1700000.png", or the PHP default "assets/images/default-avatar.png". */
    @Column(name = "profile_picture")
    private String profilePicture;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Role role = Role.user;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private UserStatus status = UserStatus.active;

    /** SHA-256 of the forgot-password token (the token itself is only shown once, in the reset link). */
    @Column(name = "reset_token")
    private String resetToken;

    @Column(name = "reset_token_expiry")
    private LocalDateTime resetTokenExpiry;

    /** Filled by MySQL; read-only here. */
    @Column(name = "created_at", insertable = false, updatable = false)
    private LocalDateTime createdAt;

    /** True when there is an uploaded picture to show (the PHP default image is not part of this app). */
    public boolean hasPicture() {
        return profilePicture != null && profilePicture.startsWith("uploads/");
    }

    public boolean isAdmin() {
        return role == Role.admin;
    }

    public boolean isBlocked() {
        return status == UserStatus.blocked;
    }
}
