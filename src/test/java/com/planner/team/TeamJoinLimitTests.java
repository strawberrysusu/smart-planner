// ====================================================================================
// 이 파일 한눈에 보기: TeamJoinLimitTests.java
// ====================================================================================
// [한마디로]
// 팀 초대 코드를 "너무 여러 번 틀리면 막는" 규칙과, 팀 들어가기·나가기가 겹쳤을 때의 답을 점검하는
// 테스트예요. 식당으로 치면, 가짜 손님이 비밀 암호를 계속 찍어 보는데 직원이 어디서 막는지,
// 그리고 두 손님이 같은 장부 줄을 동시에 건드릴 때 어떻게 답하는지 미리 점검하는 거예요.
//
// [왜 필요한가요]
// 초대 코드는 6자리라서, 막지 않으면 끝없이 넣어 보다가 남의 팀에 들어갈 수 있어요(독립 리뷰 A9·D3).
// 또 이미 팀에 있는 사람에게 "있는 코드는 409, 없는 코드는 404"로 다르게 답하면 코드가 맞는지
// 몰래 알아낼 수 있어요. 들어가기와 나가기가 DB 잠금에서 엇갈리면 500 이 났던 적도 있어요(B3).
//
// [테스트가 뭐예요]
// 코드가 약속대로 움직이는지 자동으로 확인하는 코드예요. 식당으로 치면, 문을 열기 전에
// 가짜 손님을 보내서 주문이 제대로 처리되는지 미리 점검하는 것과 같아요.
//
// [이 파일이 확인하는 것]
// - 한 회원이 틀린 코드를 10번 넣으면 11번째부터 429 로 막힌다
// - 한 IP 에서 여러 계정으로 돌려 가며 넣어도 50번이면 막힌다
// - 맞는 코드로 들어간 것은 틀린 시도로 세지 않는다
// - 팀에 있는 사람이 보내면 코드가 있든 없든 같은 409 라서 코드가 맞는지 알 수 없다
// - 잠금이 겹쳐 DB 가 요청을 실패시키면 500 이 아니라 409 "잠시 후 다시"로 답한다
//
// [돌려 보는 법]
// IntelliJ 에서 이 파일을 열고, 클래스 이름 왼쪽의 초록색 세모를 누르면 돼요.
// 초록색 체크가 뜨면 통과, 빨간색이 뜨면 약속이 깨진 거예요.
//
// [테스트 하나를 읽는 법]
// 준비(필요한 것을 만들어 둠) → 실행(가짜 요청을 보냄) → 확인(결과가 약속과 같은지 봄) 순서예요.
//
// [앞뒤로 이어지는 파일]
// 이 파일 → 서버의 TeamController(create, join, leave 메서드) → TeamService → TeamRepository.
// 로그인한 가짜 회원은 support 폴더의 TestAccounts 가 만들어 줘요.
//
// [이 파일에 나오는 낯선 말]
// - 429: 너무 자주 시도했다는 뜻의 응답 번호예요. 409 는 이미 있는 것과 부딪힌다는 뜻이에요.
// - IP: 인터넷에서 접속한 곳을 나타내는 번호예요.
// - 잠금: DB 의 한 줄을 "내가 쓰는 중이니 기다려"라고 붙잡아 두는 거예요. 겹치면 한쪽이 기다려요.
// - MockMvc: 서버를 실제로 켜지 않고 가짜 요청을 보내 보는 도구예요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 com.planner.team 폴더(패키지)에 있어요. 팀 기능의 코드와 그 테스트를 모아 둔 곳이에요.
package com.planner.team;

// [가져오기(import)]
// 다른 곳에 만들어져 있는 도구를 이 파일에서 쓰겠다고 알리는 줄들이에요. 낯선 것만 풀어요.
// - HEADER: 문지기를 통과하려고 요청에 붙이는 표시의 이름 (TestAccounts 에 있어요)
// - get, post, status, header, jsonPath: 가짜 요청을 만들고 응답을 확인하는 도구들
// - CountDownLatch, ExecutorService: 다른 일꾼(스레드)을 하나 띄우고 신호를 주고받는 자바 기본 도구
// - TransactionTemplate: DB 작업을 한 묶음(트랜잭션)으로 실행해 주는 스프링 도구
// - JsonPath: JSON 글자에서 원하는 값을 꺼내는 도구
import static com.planner.support.TestAccounts.HEADER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.support.TransactionTemplate;

import com.jayway.jsonpath.JsonPath;
import com.planner.support.TestAccounts;

// [이 클래스]
// 독립 리뷰 A9·D3: 초대 코드(6자리)를 끝없이 넣어 볼 수 있었고, 팀에 있는 사람은 "있는 코드 409,
// 없는 코드 404"로 코드가 맞는지 몰래 알아볼 수 있었다. B3: 들어가기·나가기가 잠금에서 엇갈리면
// 500 이 났다.
// 틀린 시도 기록은 서버 메모리에 있고 테스트끼리 같이 쓰므로, 테스트마다 다른 IP 로 보낸다.
// 그래야 한 테스트가 센 횟수가 다른 테스트에 영향을 주지 않아요.
//
// @SpringBootTest: 테스트할 때 스프링을 통째로 켜 달라는 이름표예요.
// @AutoConfigureMockMvc: 가짜 요청 도구(MockMvc)를 준비해 달라는 이름표예요.
// @AutoConfigureTestDatabase: 진짜 DB 대신 임시 DB(H2)를 쓰라는 이름표예요. 테스트가 끝나면 사라져요.
@SpringBootTest
@AutoConfigureMockMvc
@AutoConfigureTestDatabase
class TeamJoinLimitTests {

    // 가짜 요청을 보내는 도구예요. 스프링이 알아서 넣어 줘요(@Autowired = "필요한 것을 넣어 달라").
    @Autowired
    private MockMvc mvc;

    // 팀을 DB 에서 직접 찾아볼 때 쓰는 창고 담당이에요.
    @Autowired
    private TeamRepository teamRepository;

    // DB 작업을 한 묶음으로 실행하는 도구예요. 마지막 테스트에서 팀 줄을 일부러 잠가 둘 때 써요.
    @Autowired
    private TransactionTemplate transactionTemplate;

    // 도우미: 팀을 만들고 그 팀의 초대 코드를 돌려줘요. 테스트 준비 단계에서 불러요.
    // 팀 만들기가 201(새로 만들었어요)로 끝나지 않으면 여기서 테스트가 실패해요.
    // (문법) throws Exception 은 "문제가 생기면 예외를 밖으로 던진다"는 뜻이에요.
    private String createTeam(MockHttpSession session, String name) throws Exception {
        // 로그인한 사람(session)이 POST /api/teams 로 {"name":"..."} 를 보내요.
        // .session(session)은 "이 번호표를 든 사람이 보낸다", .header(...)는 문지기를 통과하는 표시,
        // .contentType 은 "보내는 내용은 JSON", .content 는 요청에 실을 JSON 글자예요.
        String body = mvc.perform(post("/api/teams").session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"" + name + "\"}"))
                // andExpect 는 "결과가 이래야 한다"고 확인하는 줄이에요. isCreated 는 201 이에요.
                .andExpect(status().isCreated())
                // andReturn 으로 응답을 받아 글자(JSON)로 꺼내 둬요.
                .andReturn().getResponse().getContentAsString();
        // 응답 JSON 에서 team 안의 inviteCode(초대 코드)만 꺼내 돌려줘요.
        return JsonPath.read(body, "$.team.inviteCode");
    }

    // 도우미: 초대 코드로 팀 들어가기 요청을 보내요. 응답은 확인하지 않고 그대로 돌려줘서,
    // 부르는 쪽이 상태 코드를 직접 확인해요. ip 는 "이 요청은 이 IP 에서 왔다"고 속이는 값이에요.
    private ResultActions join(MockHttpSession session, String code, String ip) throws Exception {
        return mvc.perform(post("/api/teams/join").session(session).header(HEADER, "fetch")
                // 가짜 요청에 보낸 곳의 IP 를 직접 적어 넣어요. 테스트마다 다른 IP 를 쓰려는 거예요.
                .with(request -> {
                    request.setRemoteAddr(ip);
                    return request;
                })
                .contentType(MediaType.APPLICATION_JSON).content("{\"inviteCode\":\"" + code + "\"}"));
    }

    // 도우미: i 번째 "틀린 코드"를 만들어요. 6자리이고 W 로 시작해서 실제 코드와 겹칠 일이 거의 없어요.
    // %05d 는 숫자를 5자리로 채우고, 0 과 1 은 Q 와 R 로 바꿔서 글자만 남겨요.
    private static String wrongCode(int i) {
        return "W" + String.format("%05d", i).replace('0', 'Q').replace('1', 'R');
    }

    // ------------------------------------------------------------------------------
    // 테스트: 틀린 코드는 회원 한 명당 10번까지만 넣을 수 있다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 한 회원이 틀린 코드를 10번 넣으면 11번째는 맞는 코드여도 찾아보지 않고 429 로
    //   막아요. 막힌 것은 그 회원뿐이고, 다른 사람은 같은 코드로 들어갈 수 있어요.
    // [왜 이 테스트가 있나요] 이 약속이 없으면 6자리 코드를 끝없이 찍어 남의 팀에 들어갈 수 있어요.
    // [따라가 보기] 1) 주인이 팀을 만들어 코드를 받아요. 2) 추측하는 사람이 틀린 코드를 10번 넣어
    //   모두 404 를 받아요. 3) 11번째는 맞는 코드를 넣어도 429 예요. 4) 친구는 그 코드로 들어가요.
    @Test
    void wrongCodesAreLimitedPerUser() throws Exception {
        // 준비. 주인과 추측하는 사람을 가입·로그인·설문까지 마친 상태로 만들고, 주인이 팀을 만들어요.
        // 맨 뒤 "STUDENT", "TEAM" 은 설문에서 고른 상황과 쓰는 방식이에요.
        MockHttpSession owner = TestAccounts.surveyed(mvc, "join-lim-owner@example.com", "주인", "STUDENT", "TEAM");
        String code = createTeam(owner, "막힘 팀");
        MockHttpSession guesser = TestAccounts.surveyed(mvc, "join-lim-guess@example.com", "추측", "STUDENT", "TEAM");

        // 실행과 확인 1. 틀린 코드를 한도(CODE_TRIES_PER_USER, 10번)만큼 넣어요.
        // 없는 코드이므로 매번 404(그런 것이 없어요)가 와야 해요. isNotFound 가 404 예요.
        for (int i = 0; i < TeamController.CODE_TRIES_PER_USER; i++) {
            join(guesser, wrongCode(i), "10.60.0.1").andExpect(status().isNotFound());
        }
        // 11번째는 맞는 코드여도 찾아보지 않고 429 가 와야 해요.
        // Retry-After 는 "몇 초 뒤에 다시 하라"를 알리는 응답 머리글이고, 900초는 15분이에요.
        // jsonPath("$.message") 는 응답 JSON 의 message 칸을 가리켜요. 그 문장이 약속과 같은지 봐요.
        join(guesser, code, "10.60.0.2")
                .andExpect(status().isTooManyRequests())
                .andExpect(header().string("Retry-After", "900"))
                .andExpect(jsonPath("$.message").value("초대 코드를 너무 여러 번 틀렸습니다. 15분 뒤에 다시 시도해 주세요."));
        // 막혔으니 이 사람은 팀에 들어가지 못했어요. 내 팀을 물어보면 team 이 null(비어 있음)이에요.
        mvc.perform(get("/api/teams/me").session(guesser)).andExpect(jsonPath("$.team").value(org.hamcrest.Matchers.nullValue()));

        // 다른 사람은 그 코드로 들어갈 수 있다. 막힘은 회원마다 따로 세기 때문이에요.
        MockHttpSession friend = TestAccounts.surveyed(mvc, "join-lim-friend@example.com", "친구", "STUDENT", "TEAM");
        join(friend, code, "10.60.0.3").andExpect(status().isOk());
    }

    // ------------------------------------------------------------------------------
    // 테스트: 틀린 코드는 한 IP 당 50번까지만 넣을 수 있다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 계정을 여러 개 만들어 돌려 가며 넣어도, 같은 IP 에서 오면 합쳐서 세어 50번에서
    //   막혀요. 다른 IP 에서 오면 다시 들어갈 수 있어요.
    // [왜 이 테스트가 있나요] 회원별 한도만 있으면 계정을 새로 만들어 가며 계속 찍어 볼 수 있어요.
    // [따라가 보기] 1) 한 IP 에서 5명(50÷10)이 각자 틀린 코드를 10번씩 넣어요. 2) 새 사람이 같은
    //   IP 로 맞는 코드를 넣으면 429 예요. 3) 다른 IP 로 넣으면 200 이에요.
    @Test
    void wrongCodesAreLimitedPerIp() throws Exception {
        MockHttpSession owner = TestAccounts.surveyed(mvc, "join-ip-owner@example.com", "주인", "STUDENT", "TEAM");
        // 준비. 팀을 만들고, 한 IP 의 한도를 회원 한도로 나눠 "몇 명이 돌려야 한도가 차는지"(5명)를 구해요.
        String code = createTeam(owner, "IP 팀");
        int users = TeamController.CODE_TRIES_PER_IP / TeamController.CODE_TRIES_PER_USER;
        // 5명이 차례로 계정을 만들고, 모두 같은 IP(10.61.0.1)로 틀린 코드를 10번씩 넣어요.
        // wrongCode 에 u * 100 + i 를 넣어서 사람마다 다른 틀린 코드가 되게 해요.
        for (int u = 0; u < users; u++) {
            MockHttpSession guesser = TestAccounts.surveyed(mvc, "join-ip-g" + u + "@example.com", "추측" + u, "STUDENT",
                    "TEAM");
            for (int i = 0; i < TeamController.CODE_TRIES_PER_USER; i++) {
                join(guesser, wrongCode(u * 100 + i), "10.61.0.1").andExpect(status().isNotFound());
            }
        }
        // 같은 IP 의 새 사람도 막힌다 (계정을 새로 만들어 가며 넣어 보는 경우)
        MockHttpSession fresh = TestAccounts.surveyed(mvc, "join-ip-fresh@example.com", "새사람", "STUDENT", "TEAM");
        join(fresh, code, "10.61.0.1").andExpect(status().isTooManyRequests());
        // 다른 IP 에서는 된다. IP 에 막혀서 센 것을 되돌렸으므로 이 사람의 횟수도 그대로다
        // 막힌 요청은 코드를 찾아보지도 못했으니, 이 사람이 센 한 번을 서버가 되돌려 줘요.
        join(fresh, code, "10.61.0.2").andExpect(status().isOk());
    }

    // ------------------------------------------------------------------------------
    // 테스트: 맞는 코드는 틀린 시도로 세지 않는다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 팀에 들어간 요청은 횟수에서 빼 줘요. 틀린 9번만 남아서, 한 번 더 틀릴 수 있고
    //   그다음부터 막혀요.
    // [왜 이 테스트가 있나요] 맞힌 것까지 세면 정직하게 들어간 사람이 한도에 걸려 억울하게 막혀요.
    // [따라가 보기] 1) 틀린 코드 9번 → 맞는 코드로 들어감 → 나가기. 2) 틀린 코드 1번은 404.
    //   3) 한 번 더 틀리면 429 (틀린 10번이 찼기 때문이에요).
    @Test
    void aRightCodeIsNotCountedAsAWrongTry() throws Exception {
        MockHttpSession owner = TestAccounts.surveyed(mvc, "join-ok-owner@example.com", "주인", "STUDENT", "TEAM");
        String code = createTeam(owner, "맞힘 팀");
        // 팀 번호를 DB 에서 찾아 둬요. 아래에서 나가기 요청에 실어 보내려는 거예요.
        // findByInviteCode 는 초대 코드로 팀을 찾는 리포지토리 메서드이고, Optional 은 "없을 수도 있는 상자"예요.
        long teamId = teamRepository.findByInviteCode(code).orElseThrow().getId();
        MockHttpSession me = TestAccounts.surveyed(mvc, "join-ok-me@example.com", "나", "STUDENT", "TEAM");

        // 틀린 코드를 한도보다 하나 적은 9번 넣어요. 모두 404 예요.
        for (int i = 0; i < TeamController.CODE_TRIES_PER_USER - 1; i++) {
            join(me, wrongCode(i), "10.62.0.1").andExpect(status().isNotFound());
        }
        // 맞는 코드로 들어가요. 이 한 번은 틀린 시도로 세지 않아요.
        join(me, code, "10.62.0.1").andExpect(status().isOk());
        // 팀에서 나가요. 팀에 있는 채로는 틀린 코드를 넣어도 409 가 먼저 오기 때문이에요.
        // 나가기는 POST /api/teams/leave 에 {"teamId":번호} 를 보내고, 204(잘 됐고 돌려줄 내용은 없어요)가 와요.
        mvc.perform(post("/api/teams/leave").session(me).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"teamId\":" + teamId + "}"))
                .andExpect(status().isNoContent());
        // 틀린 것 9번 + 맞힌 것(세지 않음) → 한 번 더 틀릴 수 있고, 그다음은 막힌다
        join(me, wrongCode(50), "10.62.0.1").andExpect(status().isNotFound());
        join(me, wrongCode(51), "10.62.0.1").andExpect(status().isTooManyRequests());
    }

    // ------------------------------------------------------------------------------
    // 테스트: 팀에 있는 사람은 코드가 있든 없든 같은 409 를 받는다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 이미 팀에 있는 사람이 보내면, 진짜 코드와 가짜 코드에 똑같은 409 와 같은 문장으로
    //   답해요. 이미 팀에 있다는 409 는 틀린 코드로 세지 않아서 한도에도 걸리지 않아요.
    // [왜 이 테스트가 있나요] 답이 다르면 "이 코드는 진짜구나"를 몰래 알아낼 수 있어요.
    // [따라가 보기] 1) 다른 팀의 진짜 코드와 가짜 코드(QQQQQQ)를 각각 넣어요. 2) 두 응답 글자가 같아요.
    //   3) 가짜 코드를 한도 + 2번 넣어도 계속 409 예요.
    @Test
    void aMemberGetsTheSameAnswerForRealAndFakeCodes() throws Exception {
        // 준비. 다른 팀을 만들어 진짜 코드를 받고, 또 한 사람이 자기 팀을 만들어 팀원이 돼요.
        MockHttpSession other = TestAccounts.surveyed(mvc, "join-oracle-o@example.com", "다른팀", "STUDENT", "TEAM");
        String realCode = createTeam(other, "진짜 코드 팀");
        MockHttpSession member = TestAccounts.surveyed(mvc, "join-oracle-m@example.com", "팀원", "STUDENT", "TEAM");
        createTeam(member, "내 팀");

        // 팀원이 진짜 코드와 가짜 코드를 보내고, 둘 다 409(이미 있는 것과 부딪혀요)로 오는지 봐요.
        // 응답 내용을 글자로 받아 둬요.
        String real = join(member, realCode, "10.63.0.1").andExpect(status().isConflict())
                .andReturn().getResponse().getContentAsString();
        String fake = join(member, "QQQQQQ", "10.63.0.1").andExpect(status().isConflict())
                .andReturn().getResponse().getContentAsString();
        var fakeBody = JsonPath.parse(fake);
        var realBody = JsonPath.parse(real);
        assertThat(fakeBody.<String>read("$.requestId")).isNotBlank().isNotEqualTo(realBody.<String>read("$.requestId"));
        assertThat(fakeBody.delete("$.requestId").jsonString()).isEqualTo(realBody.delete("$.requestId").jsonString());
        // 이미 팀에 있음(409)은 틀린 코드로 세지 않는다. 그래서 한도를 넘겨 넣어도 429 가 아니라 409 예요.
        for (int i = 0; i < TeamController.CODE_TRIES_PER_USER + 2; i++) {
            join(member, "QQQQQQ", "10.63.0.1").andExpect(status().isConflict());
        }
    }

    // ------------------------------------------------------------------------------
    // 테스트: 잠금이 겹쳐 실패해도 500 이 아니라 409 로 답한다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 잠금이 겹쳐서 DB 가 요청 하나를 실패시키면(교착, 잠금 대기 시간 초과) 500 이 아니라
    //   409 와 "다른 요청과 겹쳐서 처리하지 못했습니다. 잠시 후 다시 해 주세요."로 답해요.
    //   그리고 아무것도 바뀌지 않아요. 이 답은 서버의 LockConflictAdvice 가 만들어요.
    // [왜 이 테스트가 있나요] 이 약속이 없으면 사용자는 이유 모를 고장(500)을 만나요(독립 리뷰 B3).
    // [따라가 보기] 1) 다른 일꾼이 팀 줄을 6초 동안 잠가 둬요. 2) 나가기가 잠금을 기다리다 시간
    //   초과로 실패해요. 3) 409 와 안내 문장이 오고, 팀은 그대로예요.
    // 테스트용 H2 에서 다른 일이 팀 줄을 오래 잠가 두게 해서, 나가기가 잠금을 기다리다 시간 초과로 실패하게 만든다
    @Test
    void aLockFailureIsAnsweredWith409() throws Exception {
        // 준비. 한 사람이 팀을 만들고 팀 번호를 찾아 둬요.
        MockHttpSession member = TestAccounts.surveyed(mvc, "join-lock@example.com", "잠금", "STUDENT", "TEAM");
        String code = createTeam(member, "잠긴 팀");
        long teamId = teamRepository.findByInviteCode(code).orElseThrow().getId();

        // 신호기예요. 다른 일꾼이 잠금을 잡았을 때 알려 주는 용도예요. 1 은 "신호를 한 번 기다린다".
        // 아래 pool 은 일꾼 하나짜리 작업장이에요. 잠금을 잡고 있는 일을 여기서 따로 시켜요.
        CountDownLatch locked = new CountDownLatch(1);
        ExecutorService pool = Executors.newSingleThreadExecutor();
        // try ~ finally: 중간에 실패해도 마지막에 일꾼을 꼭 정리해요.
        try {
            // 다른 일꾼에게 시켜요. 이 일꾼은 한 묶음(트랜잭션) 안에서 팀 줄을 잠그고 6초 동안 그대로 있어요.
            // 잠금이 풀리는 것은 묶음이 끝날 때예요.
            Future<?> holder = pool.submit(() -> transactionTemplate.executeWithoutResult(status -> {
                // findByIdForUpdate 는 팀 줄을 읽으면서 잠그는 메서드예요(TeamService 의 leave 도 같은 것을 써요).
                teamRepository.findByIdForUpdate(teamId).orElseThrow();
                // "잠갔어요" 신호를 보내요.
                locked.countDown();
                // Thread.sleep(6000) 은 6초 동안 아무것도 하지 않고 기다려요. 그동안 잠금이 유지돼요.
                try {
                    Thread.sleep(6000);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }));
            // 잠금이 잡혔다는 신호를 최대 5초 기다려요. 신호가 오면 true 예요.
            assertThat(locked.await(5, TimeUnit.SECONDS)).isTrue();

            // 실행. 잠금이 걸린 동안 나가기를 보내요. 나가기도 같은 팀 줄을 잠가야 해서 기다리다가
            // 대기 시간이 지나면 실패해요.
            mvc.perform(post("/api/teams/leave").session(member).header(HEADER, "fetch")
                            .contentType(MediaType.APPLICATION_JSON).content("{\"teamId\":" + teamId + "}"))
                    // 확인. 500 이 아니라 409 와 약속한 안내 문장이 와야 해요.
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.message").value("다른 요청과 겹쳐서 처리하지 못했습니다. 잠시 후 다시 해 주세요."));
            // 잠가 둔 일꾼이 끝날 때까지 최대 10초 기다려요.
            holder.get(10, TimeUnit.SECONDS);
        } finally {
            // 일꾼을 정리해요.
            pool.shutdownNow();
        }
        // 아무것도 바뀌지 않았다 (팀과 팀원 그대로). 내 팀을 물어보면 이름이 그대로여야 해요.
        mvc.perform(get("/api/teams/me").session(member)).andExpect(jsonPath("$.team.name").value("잠긴 팀"));
    }

}
