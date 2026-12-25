package com.sakshi.flashsale.user;

import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;

// Each role carries its permissions; adding a role never touches controllers
public enum Role {
    USER(EnumSet.noneOf(Permission.class)),
    SALES_MANAGER(EnumSet.of(Permission.SALE_WRITE)),
    ADMIN(EnumSet.allOf(Permission.class));

    private final Set<Permission> permissions;

    Role(Set<Permission> permissions) {
        this.permissions = Collections.unmodifiableSet(permissions);   // nobody can add to it at runtime
    }

    public Set<Permission> getPermissions() {
        return permissions;
    }
}