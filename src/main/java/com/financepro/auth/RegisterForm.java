package com.financepro.auth;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** What the register form sends. Rules match register.php / is_strong_password(). */
@Data
public class RegisterForm {

    @NotBlank(message = "Full name is required.")
    @Size(max = 100, message = "Name is too long.")
    private String fullName;

    @NotBlank(message = "Email is required.")
    @Email(message = "Please enter a valid email.")
    private String email;

    @Pattern(regexp = "^$|^[0-9+\\- ]{7,15}$", message = "Phone number looks wrong.")
    private String phone;

    @Pattern(regexp = "^(?=.*[a-z])(?=.*[A-Z])(?=.*\\d)(?=.*[^A-Za-z0-9]).{8,}$",
             message = "Password needs 8+ characters with upper case, lower case, a number and a symbol.")
    private String password;

    private String confirmPassword;
}
