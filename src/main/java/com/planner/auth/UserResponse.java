package com.planner.auth;

import com.planner.user.User;

// 화면에 돌려주는 회원 정보. 비밀번호와 관련된 값은 일부러 넣지 않았다.
// situation 과 useType 이 null 이면 아직 설문을 하지 않은 회원이다
public record UserResponse(Long id, String email, String nickname, String situation, String useType) {

    // User 에서 화면에 보여도 되는 값만 골라 담는다
    public static UserResponse from(User user) {
        return new UserResponse(user.getId(), user.getEmail(), user.getNickname(),
                user.getSituation(), user.getUseType());
    }

}
