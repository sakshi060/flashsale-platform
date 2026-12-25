package com.sakshi.flashsale.user;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.ToString;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class SignupRequest {

    @NotBlank(message = "Email cannot be blank")
    @Email(message = "Email must be valid")
    private String email;

    // BCrypt only uses the first 72 bytes, so longer passwords give no extra safety
    @NotBlank(message = "Password cannot be blank")
    @Size(min = 8, max = 72, message = "Password must be 8 to 72 characters")
    @ToString.Exclude                      // never print the password, e.g. in our AOP logs
    private String password;

    @NotBlank(message = "Name cannot be blank")
    @Size(max = 100, message = "Name must be at most 100 characters")
    private String name;
}