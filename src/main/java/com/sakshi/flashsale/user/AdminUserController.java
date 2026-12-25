package com.sakshi.flashsale.user;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

@RestController
@RequestMapping(path = "/api/v1/admin/users")
@Tag(name = "Admin: users", description = "Role management")
public class AdminUserController {

    private final UserService userService;

    public AdminUserController(UserService userService) {
        this.userService = userService;
    }

    @PutMapping(path = "/{userId}/role")
    @PreAuthorize("hasAuthority('USER_MANAGE')")
    public ResponseEntity<UserDTO> changeRole(@PathVariable Long userId,
                                              @RequestBody @Valid ChangeRoleRequest request,
                                              @AuthenticationPrincipal UserEntity currentUser) {
        return ResponseEntity.ok(userService.changeRole(userId, request.getRole(), currentUser));
    }
}