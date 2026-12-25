package com.sakshi.flashsale.user;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.security.core.GrantedAuthority;

class RoleTest {

    @Test
    void eachRole_hasExactlyItsPermissions() {
        assertThat(Role.USER.getPermissions()).isEmpty();
        assertThat(Role.SALES_MANAGER.getPermissions()).containsExactly(Permission.SALE_WRITE);
        assertThat(Role.ADMIN.getPermissions()).containsExactlyInAnyOrder(Permission.values());
    }

    @Test
    void authorities_containTheRoleAndEveryPermission() {
        UserEntity manager = new UserEntity(1L, "m@test.com", "hash", "Manager", Role.SALES_MANAGER);

        assertThat(manager.getAuthorities()).extracting(GrantedAuthority::getAuthority)
                .containsExactlyInAnyOrder("ROLE_SALES_MANAGER", "SALE_WRITE");
        assertThat(manager.hasPermission(Permission.SALE_WRITE)).isTrue();
        assertThat(manager.hasPermission(Permission.ORDER_READ_ANY)).isFalse();
    }

    @Test
    void permissions_cannotBeChangedAtRuntime() {
        assertThat(Role.USER.getPermissions()).isUnmodifiable();
    }
}