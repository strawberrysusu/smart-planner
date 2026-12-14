// ====================================================================================
// 이 파일 한눈에 보기: UserResponse.java
// ====================================================================================
// [한마디로]
// 서버가 화면에 회원 정보를 돌려줄 때 쓰는 영수증 양식이에요. 번호, 이메일, 닉네임, 상황, 사용 종류가
// 한 장에 적혀요. 비밀번호와 관련된 값은 일부러 칸을 만들지 않았어요.
//
// [왜 필요한가요]
// DB 의 회원 카드(User)를 그대로 화면에 보내면 비밀번호 해시까지 같이 나갈 수 있어요.
// 이 양식에 있는 칸만 보내기 때문에 새어 나갈 일이 없어요.
//
// [사이트에서 언제 실행되나요]
// 가입 성공, 로그인 성공, 로그인 상태 확인(모두 AuthController)과 설정 화면(SettingsController)에서
// 회원 정보를 돌려줄 때 써요.
//
// [앞뒤로 이어지는 파일]
// AuthController, SettingsController → 이 파일 ← User (회원 한 줄을 옮겨 적은 카드)
//
// [이 파일에 나오는 낯선 말]
// - record: 데이터를 담기만 하는 간단한 클래스예요. 칸 이름만 적으면 나머지는 자바가 만들어 줘요.
// - null: "비어 있음"이에요.
// - 해시(hash): 원래 값으로 되돌릴 수 없게 바꾼 값이에요. 비밀번호를 이렇게 바꿔서 저장해요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 com.planner.auth 폴더(패키지)에 있어요. 가입, 로그인처럼 회원 확인과 관련된 코드를 모아 둔 곳이에요.
package com.planner.auth;

// [가져오기(import)]
// - User: DB 의 회원 한 줄을 자바로 옮겨 적은 카드 (user 폴더)
import com.planner.user.User;

// 화면에 돌려주는 회원 정보예요. 비밀번호와 관련된 값은 일부러 넣지 않았어요.
// situation 과 useType 이 null 이면 아직 설문을 하지 않은 회원이에요.
//
// (문법) 괄호 안의 Long id, String email ... 이 이 영수증의 칸이에요. 칸 이름만 적으면
// 자바가 칸 채우기, 값 꺼내기(id() 같은 메서드)를 만들어 줘요. Long 은 큰 숫자, String 은 글자예요.
public record UserResponse(Long id, String email, String nickname, String situation, String useType) {

    // User 카드에서 화면에 보여도 되는 값만 골라 담아서 영수증 한 장을 만들어요.
    // 쓰는 쪽은 UserResponse.from(user) 처럼 객체 없이 바로 불러요. (static 이라서 그래요)
    public static UserResponse from(User user) {
        // new 는 새 영수증을 만드는 줄이에요. 칸 순서대로 번호, 이메일, 닉네임, 상황, 사용 종류를 넣어요.
        return new UserResponse(user.getId(), user.getEmail(), user.getNickname(),
                user.getSituation(), user.getUseType());
    }

}
