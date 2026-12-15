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

@RestController
@RequestMapping("/api/survey")
public class SurveyController {

    private final SurveyService surveyService;

    public SurveyController(SurveyService surveyService) {
        this.surveyService = surveyService;
    }

    @GetMapping("/options")
    public SurveyOptionsResponse options() {
        return new SurveyOptionsResponse(surveyService.situationOptions());
    }

    @PostMapping
    public ResponseEntity<?> submit(@RequestBody SurveyRequest request, HttpServletRequest httpRequest) {
        Situation situation = request == null ? null : Situation.find(request.situation());
        UseType useType = request == null ? null : UseType.find(request.useType());
        if (situation == null || useType == null) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(new MessageResponse("상황과 쓰는 방식을 골라 주세요."));
        }

        Long userId = LoginSession.getUserId(httpRequest);
        User user = surveyService.complete(userId, situation, useType);
        if (user == null) {
            return ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(new MessageResponse("이미 설문을 마쳤어요. 상황과 쓰는 방식은 메뉴 > 설정에서 바꿀 수 있어요."));
        }
        return ResponseEntity.ok(UserResponse.from(user));
    }

}
