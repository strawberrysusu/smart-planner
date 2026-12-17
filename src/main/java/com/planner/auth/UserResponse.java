package com.planner.auth;

import com.planner.user.User;

public record UserResponse(Long id, String email, String nickname, String situation, String useType, String timezone) {

    public static UserResponse from(User user) {
        return new UserResponse(user.getId(), user.getEmail(), user.getNickname(),
                user.getSituation(), user.getUseType(), user.zone().getId());
    }

}
