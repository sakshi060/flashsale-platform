package com.sakshi.flashsale.user;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class UserDTO {

    private Long id;
    private String email;
    private String name;
    private Role role;

    public static UserDTO from(UserEntity user) {
        return new UserDTO(user.getId(), user.getEmail(), user.getName(), user.getRole());
    }
}