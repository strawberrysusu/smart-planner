// ====================================================================================
// 이 파일 한눈에 보기: PlannerPageController.java
// ====================================================================================
// [한마디로]
// 브라우저 주소창에 /calendar 나 /task/ 를 직접 적고 들어와도 화면 파일(index.html)을 돌려줘요.
// React 화면은 한 파일 안에서 주소를 보고 달력·할 일 화면을 고르므로, 서버는 같은 index.html만 주면 돼요.
//
// [왜 필요한가요]
// 스프링은 기본적으로 "/" 와 "/index.html" 만 화면 파일로 연결해요. 그래서 /calendar 로 새로고침하면
// 404 가 났어요. 아래 메서드가 그 주소들을 index.html 로 넘겨(forward) 새로고침과 링크 공유를 되게 해요.
// ?month=, ?week=, ?search= 같은 조건은 forward 할 때 그대로 유지돼요.
//
// [사이드 메뉴는 왜 없나요]
// 팀·설정·목표·면접·추천 같은 사이드 메뉴는 화면 안에서만 열어요. 주소를 만들지 않아요.
// 주소에 들어가는 것은 위쪽 주 메뉴인 달력(보기 방식·날짜), 할 일, 검색뿐이에요.
//
// [앞뒤로 이어지는 파일]
// 브라우저 → 이 파일 → src/main/resources/static/index.html (배포용 jar 안의 화면)
// 화면 파일을 실제로 고르는 일은 스프링의 정적 파일 처리(ResourceHttpRequestHandler)가 맡아요.
// ====================================================================================

package com.planner;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

// @Controller: "이 클래스는 브라우저 요청을 받아 화면 이름을 돌려주는 창구"라는 이름표예요.
// @RestController 와 달리 돌려준 글자를 JSON 으로 바꾸지 않고, 화면 파일을 찾는 데 써요.
@Controller
public class PlannerPageController {

    // /calendar, /calendar/, /task, /task/ 로 온 GET 요청을 화면 파일로 넘겨요.
    // "forward:/index.html" 은 브라우저 주소를 바꾸지 않고 서버 안에서 처리할 파일만 바꾸는 뜻이에요.
    @GetMapping({ "/calendar", "/calendar/", "/task", "/task/" })
    public String plannerPage() {
        return "forward:/index.html";
    }
}
