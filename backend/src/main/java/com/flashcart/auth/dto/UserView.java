package com.flashcart.auth.dto;

import com.flashcart.user.entity.*;

public record UserView(Long id, String firstName, String lastName, String email, Role role) {
    public static UserView of(User user) {
        return new UserView(user.getId(), user.getFirstName(), user.getLastName(),
                user.getEmail(), user.getRole());
    }
}