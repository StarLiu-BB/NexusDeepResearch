package com.nexus.auth;

import com.nexus.entity.UserRole;

public record AuthenticatedUser(String userId, String username, String displayName, UserRole role) {

    public boolean isAdmin() {
        return role == UserRole.ADMIN;
    }
}
