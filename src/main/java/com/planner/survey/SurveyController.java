package com.planner.survey;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.planner.auth.LoginSession;
import com.planner.auth.MessageResponse;
import com.planner.auth.UserResponse;
import com.planner.user.Situation;
import com.planner.user.UseType;
import com.planner.user.User;

import jakarta.servlet.http.HttpServletRequest;

// 설문 요청을 받는 곳. 로그인한 사람만 들어온다 (문지기가 먼저 확인한다)
@RestController
@RequestMapping("/api/survey")
public class SurveyController {

    private final SurveyService surveyService;

    public SurveyController(SurveyService surveyService) {
        this.surveyService = surveyService;
    }

    // 설문 화면에 보여 줄 상황 목록
    @GetMapping("/options")
    public SurveyOptionsResponse options() {
        return new SurveyOptionsResponse(surveyService.situationOptions());
    }

    // 설문 결과 저장
    @PostMapping
    public ResponseEntity<?> submit(@RequestBody SurveyRequest request, HttpServletRequest httpRequest) {
        // 목록에 없는 값이면 null 이 된다
        Situation situation = request == null ? null : Situation.find(request.situation());
        UseType useType = request == null ? null : UseType.find(request.useType());
        if (situation == null || useType == null) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(new MessageResponse("상황과 쓰는 방식을 골라 주세요."));
        }

        // 회원 번호는 화면이 보낸 값이 아니라 세션에서 꺼낸다
        Long userId = LoginSession.getUserId(httpRequest);
        User user = surveyService.complete(userId, situation, useType);
        if (user == null) {
            // 이미 설문을 마쳤다 (다른 탭에서). 화면은 이 답을 받으면 지금 회원 정보를 다시 받아 와서 설문 화면을 닫는다
            return ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(new MessageResponse("이미 설문을 마쳤어요. 상황과 쓰는 방식은 메뉴 > 설정에서 바꿀 수 있어요."));
        }
        return ResponseEntity.ok(UserResponse.from(user));
    }

}
