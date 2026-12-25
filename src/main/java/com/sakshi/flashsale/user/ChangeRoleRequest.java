package com.sakshi.flashsale.user;

import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class ChangeRoleRequest {

    @NotNull(message = "Role cannot be null")
    private Role role;      // an unknown value like "BOSS" fails JSON parsing -> 400
}