package com.sakshi.flashsale;

import java.util.UUID;

import com.sakshi.flashsale.user.Role;
import com.sakshi.flashsale.user.UserEntity;
import com.sakshi.flashsale.user.UserRepository;

// Orders must point at real users now (orders.user_id is a foreign key), so tests create them
public final class TestUsers {

    private TestUsers() {
    }

    public static Long create(UserRepository userRepository) {
        UserEntity user = new UserEntity();
        user.setEmail("buyer-" + UUID.randomUUID() + "@test.com");   // unique per call
        user.setPasswordHash("not-used-in-this-test");
        user.setName("Test Buyer");
        user.setRole(Role.USER);
        return userRepository.save(user).getId();
    }
}