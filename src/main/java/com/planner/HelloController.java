package com.planner;

import java.util.Map;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

// 화면이 보낸 요청을 받아서 답을 돌려주는 곳
@RestController
public class HelloController {

    // 주소가 /api/hello 인 GET 요청이 오면 이 메서드가 실행된다
    @GetMapping("/api/hello")
    public Map<String, String> hello() {
        // 이름표 "message" 에 글자를 담아 돌려준다. 화면에는 {"message":"..."} 모양으로 간다
        return Map.of("message", "안녕하세요, 스마트 플래너 서버입니다");
    }

}
