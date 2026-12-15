// ====================================================================================
// 이 파일 한눈에 보기: SettingsApiTests.java
// ====================================================================================
// [한마디로]
// 설정 화면이 쓰는 서버 쪽 약속(닉네임, 비밀번호, 상황, 쓰는 방식, 이메일 알림)을 점검하는 파일이에요.
// 설정을 맡은 SettingsController(주문 받는 직원)와 SettingsService(주방)가 약속대로 일하는지,
// 가짜 손님을 여러 번 보내 보면서 확인해요.
//
// [테스트가 뭐예요]
// 코드가 약속대로 움직이는지 자동으로 확인하는 코드예요. 식당으로 치면, 문을 열기 전에
// 가짜 손님을 보내서 주문이 제대로 처리되는지 미리 점검하는 것과 같아요.
//
// [이 파일이 확인하는 것]
// - 설정 화면이 필요한 값을 한 번에 받아 가고, 팀에 들어가 있으면 팀 이름도 받는다
// - 닉네임은 회원가입 때와 같은 규칙으로 바뀐다
// - 비밀번호를 바꾸려면 지금 비밀번호가 맞아야 한다
// - 상황을 바꿀 때 기본 라벨(이름표)이 겹치지 않게, 한도(20개)를 넘지 않게 더해진다
// - 쓰는 방식과 이메일 알림이 바뀐다
// - 같은 회원의 변경이 동시에 와도 하나씩 차례로 처리되어 값이 사라지지 않는다
// - 지금 비밀번호를 끝없이 넣어 볼 수 없다 (15분에 5번)
// - 로그인하지 않았거나 확인용 머리글이 없으면 막힌다
//
// [돌려 보는 법]
// IntelliJ 에서 이 파일을 열고, 클래스 이름 왼쪽의 초록색 세모를 누르면 돼요.
// 초록색 체크가 뜨면 통과, 빨간색이 뜨면 약속이 깨진 거예요.
//
// [테스트 하나를 읽는 법]
// 준비(필요한 것을 만들어 둠) → 실행(가짜 요청을 보냄) → 확인(결과가 약속과 같은지 봄) 순서예요.
//
// [이 파일에 나오는 낯선 말]
// - MockMvc: 서버를 실제로 켜지 않고 가짜 요청을 보내 보는 도구예요.
// - jsonPath: 응답 JSON 안에서 "$.user.nickname" 처럼 경로로 값을 집어내는 표시예요.
// - 세션(MockHttpSession): 로그인 번호표예요. 이것을 들고 보내면 로그인한 사람의 요청이 돼요.
// - BCrypt: 비밀번호를 해시(원래 값으로 되돌릴 수 없게 바꾼 값)로 바꾸고 비교하는 방법이에요.
// - 429: 너무 자주 시도했다는 뜻의 응답 번호예요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 com/planner/settings 폴더(패키지)에 속해요.
// 설정 화면과 관련된 서버 코드와, 그 코드를 점검하는 테스트를 모아 둔 폴더예요.
package com.planner.settings;

// [가져오기(import)]
// 다른 곳에 만들어져 있는 도구를 이 파일에서 쓰겠다고 알리는 줄들이에요.
// static import 는 클래스 이름을 앞에 붙이지 않고 get(...), status() 처럼 바로 쓰게 해 줘요.
// - HEADER: 이 서버가 요구하는 확인용 머리글의 이름(X-Requested-With)
// - assertThat: "값이 이래야 한다"고 확인하는 AssertJ 의 도구
// - get / post / put: 가짜 요청을 만드는 도구. jsonPath / status: 응답을 확인하는 도구
// - Together: 일을 동시에 시작시키는 테스트용 도구 (support 폴더)
// - TestAccounts: 가입과 로그인을 대신 해 주는 테스트용 도구 (support 폴더)
import static com.planner.support.TestAccounts.settingsHeaders;
import static com.planner.support.TestAccounts.HEADER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;

import com.jayway.jsonpath.JsonPath;
import com.planner.support.TestAccounts;
import com.planner.support.Together;
import com.planner.user.User;
import com.planner.user.UserRepository;

// 클래스 위의 이름표(어노테이션)예요.
// - @SpringBootTest: 테스트할 때 스프링을 통째로 켜 달라는 이름표예요.
// - @AutoConfigureMockMvc: 가짜 요청 도구(MockMvc)를 준비해 달라는 이름표예요.
// - @AutoConfigureTestDatabase: 진짜 DB 대신 임시 DB(H2)를 쓰라는 이름표예요.
@SpringBootTest
@AutoConfigureMockMvc
@AutoConfigureTestDatabase
class SettingsApiTests {

    // 가짜 요청을 보내는 도구예요. 스프링이 만들어서 넣어 줘요(주입).
    @Autowired
    private MockMvc mvc;

    // 설정의 실제 일을 하는 주방(SettingsService)이에요.
    // 동시에 바꾸는 테스트에서 주문 받는 직원을 거치지 않고 주방에 바로 일을 시키려고 가져와요.
    @Autowired
    private SettingsService settingsService;

    // 창고 담당(UserRepository)이에요. 테스트가 끝난 뒤 DB 에 실제로 남은 회원 값을 꺼내 볼 때 써요.
    @Autowired
    private UserRepository userRepository;

    // 비밀번호를 해시와 비교해 주는 도구예요. 저장된 값이 어느 비밀번호의 해시인지 확인할 때 써요.
    @Autowired
    private PasswordEncoder passwordEncoder;

    // 로그인한 세션으로 "내 정보 보기"(/api/auth/me)를 불러서 내 회원 번호(id)를 알아내요.
    // 동시 테스트는 요청이 아니라 주방을 바로 부르기 때문에 회원 번호가 따로 필요해요.
    // (문법) throws Exception 은 "이 메서드 안에서 문제가 생길 수 있다"는 표시예요.
    private long userIdOf(MockHttpSession session) throws Exception {
        // 응답 본문을 글자(JSON)로 받아 와요.
        String body = mvc.perform(get("/api/auth/me").session(session)).andReturn().getResponse().getContentAsString();
        // JsonPath 로 "$.id" 자리의 값을 꺼내 숫자로 바꿔요.
        return ((Number) JsonPath.read(body, "$.id")).longValue();
    }

    // PUT(고쳐 주세요) 요청을 JSON 내용과 함께 보내는 도우미예요. 테스트마다 같은 줄이 되풀이되지 않게 모았어요.
    // 세션(로그인 번호표)과 확인용 머리글(HEADER)을 늘 같이 붙여요. 머리글이 없으면 서버가 막아요.
    // 아래 needsLoginAndHeader 테스트에서 확인해요.
    private org.springframework.test.web.servlet.ResultActions putJson(MockHttpSession session, String path,
            String body) throws Exception {
        return putJson(session, path, body, settingsHeaders(mvc, session));
    }

    private org.springframework.test.web.servlet.ResultActions putJson(MockHttpSession session, String path,
            String body, org.springframework.http.HttpHeaders headers) throws Exception {
        return mvc.perform(put(path).session(session).headers(headers).header(HEADER, "fetch")
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    // ------------------------------------------------------------------------------
    // 테스트: 설정 화면은 필요한 값을 한 번에 받아 간다
    // ------------------------------------------------------------------------------
    // [지키는 약속] GET /api/settings 한 번으로 내 정보, 알림 상태, 고를 수 있는 목록, 라벨, 한도,
    // 팀 이름까지 모두 돌아온다. 팀에 들어가 있을 때만 팀 이름이 채워진다.
    // [왜 이 테스트가 있나요] 값이 하나라도 빠지면 설정 화면이 비어 보이거나 여러 번 요청해야 해요.
    // [따라가 보기] 1) 가입과 설문까지 마친 회원을 만든다 2) 설정을 받아 값을 하나씩 확인한다
    // 3) 팀을 만든 뒤 다시 받으면 teamName 이 "설정 팀"으로 바뀐다
    @Test
    void settingsScreenGetsEverythingAtOnce() throws Exception {
        // 준비. 가입, 로그인, 설문(상황 STUDENT, 혼자 쓰기 SOLO)을 마친 회원과 그 로그인 번호표를 받아요.
        MockHttpSession session = TestAccounts.surveyed(mvc, "set-get@example.com", "설정", "STUDENT", "SOLO");

        // 실행. 번호표를 들고 GET /api/settings 를 보내요. perform 은 가짜 요청을 서버에 보내는 줄이에요.
        // 확인. andExpect 는 "결과가 이래야 한다"는 줄이고, 다르면 테스트가 실패해요.
        // status().isOk() 는 응답 번호가 200(잘 됐어요)인지, jsonPath 는 JSON 속 값이 맞는지 봐요.
        mvc.perform(get("/api/settings").session(session).headers(settingsHeaders(mvc, session)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.nickname").value("설정"))
                .andExpect(jsonPath("$.user.situation").value("STUDENT"))
                // 이메일 알림은 처음에 꺼져 있어요.
                .andExpect(jsonPath("$.emailNotify").value(false))
                // 테스트에는 메일 서버 설정이 없다
                .andExpect(jsonPath("$.mailAvailable").value(false))
                // 고를 수 있는 상황은 4가지, 쓰는 방식은 2가지(혼자 / 팀)예요.
                .andExpect(jsonPath("$.situations.length()").value(4))
                .andExpect(jsonPath("$.useTypes.length()").value(2))
                // 대학생으로 가입하면 기본 라벨 5개가 만들어져 있고, 아직 쓴 날짜는 0이에요.
                .andExpect(jsonPath("$.labels.length()").value(5))
                .andExpect(jsonPath("$.labels[0].name").value("수업"))
                .andExpect(jsonPath("$.labels[0].dayCount").value(0))
                // 한 사람이 가질 수 있는 라벨은 20개까지, 라벨 이름은 10자까지예요.
                .andExpect(jsonPath("$.labelLimit").value(20))
                .andExpect(jsonPath("$.labelNameMax").value(10))
                // 팀에 들어가 있지 않다
                .andExpect(jsonPath("$.teamName").value(org.hamcrest.Matchers.nullValue()));

        // 22번: 팀에 들어가 있으면 설정 화면이 "지금 이 팀과 공유 중"을 보여 줄 수 있게 팀 이름을 같이 보낸다
        // 팀을 만드는 요청(POST /api/teams)이에요. 201 은 새로 만들었다는 뜻이에요.
        mvc.perform(post("/api/teams").session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"설정 팀\"}"))
                .andExpect(status().isCreated());
        // 팀에 들어간 뒤 설정을 다시 받으면 팀 이름이 들어 있어요.
        mvc.perform(get("/api/settings").session(session).headers(settingsHeaders(mvc, session)))
                .andExpect(jsonPath("$.teamName").value("설정 팀"));
    }

    // ------------------------------------------------------------------------------
    // 테스트: 닉네임은 회원가입과 같은 규칙으로 바뀐다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 비었거나 20자를 넘거나 글자·숫자가 없는 닉네임은 400 과 이유 문장으로 거절하고,
    // 괜찮은 닉네임은 앞뒤 빈칸을 지워서 저장한다. 다른 회원의 닉네임은 그대로다.
    // [왜 이 테스트가 있나요] 설정에서 바꿀 때만 규칙이 느슨하면 가입 때 막은 닉네임이 들어올 수 있어요.
    // [따라가 보기] 1) 회원 둘을 만든다 2) 나쁜 닉네임 4가지가 모두 400 이다
    // 3) "  새이름  " 은 "새이름" 으로 저장된다 4) 다른 회원은 "다른사람" 그대로다
    @Test
    void changeNicknameWithSignupRules() throws Exception {
        // 준비. 닉네임을 바꿀 회원(me)과, 영향이 없어야 하는 다른 회원(other)을 만들어요.
        MockHttpSession me = TestAccounts.surveyed(mvc, "set-nick@example.com", "처음", "STUDENT", "SOLO");
        MockHttpSession other = TestAccounts.surveyed(mvc, "set-nick2@example.com", "다른사람", "STUDENT", "SOLO");

        // (문법) String[][] 은 "글자 두 개짜리 묶음들의 목록"이에요.
        // 각 묶음은 { 보낼 JSON, 기대하는 안내 문장 } 이에요. 이어서 for 문으로 하나씩 보내요.
        String[][] bad = {
                { "{\"nickname\":\"   \"}", "닉네임을 입력해 주세요." },
                // 닉네임 칸이 아예 없는 경우예요.
                { "{}", "닉네임을 입력해 주세요." },
                // "가" 를 21번 이어 붙여 20자 제한을 넘겨요.
                { "{\"nickname\":\"" + "가".repeat(21) + "\"}", "닉네임은 1~20자로 입력해 주세요." },
                { "{\"nickname\":\"!!!\"}", "닉네임에는 글자나 숫자가 하나 이상 있어야 합니다." },
        };
        for (String[] c : bad) {
            // 묶음마다 보내 보고, 400(보낸 내용이 잘못됐어요)과 정해진 안내 문장이 오는지 확인해요.
            putJson(me, "/api/settings/nickname", c[0])
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value(c[1]));
        }

        // 앞뒤에 빈칸이 있는 이름을 보내면 빈칸을 지운 "새이름"으로 저장돼요.
        putJson(me, "/api/settings/nickname", "{\"nickname\":\"  새이름  \"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nickname").value("새이름"));
        // 저장이 정말 됐는지 "내 정보 보기"로 다시 확인해요.
        mvc.perform(get("/api/auth/me").session(me))
                .andExpect(jsonPath("$.nickname").value("새이름"));
        // 다른 사람은 그대로
        mvc.perform(get("/api/auth/me").session(other))
                .andExpect(jsonPath("$.nickname").value("다른사람"));
    }

    @Test
    void signupAndRenamePreserveComposedNicknamesAtTwentyCharacters() throws Exception {
        String email = "set-nick-ime@example.com";
        String japanese = "東京さくら".repeat(4);
        mvc.perform(post("/api/auth/signup").header(HEADER, "fetch").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + TestAccounts.PASSWORD
                                + "\",\"nickname\":\"" + japanese + "花\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("닉네임은 1~20자로 입력해 주세요."));

        MockHttpSession me = TestAccounts.signUpAndLogin(mvc, email, japanese);
        assertThat(userRepository.findByEmail(email).orElseThrow().getNickname()).isEqualTo(japanese);

        String mixed = "한글東京駅".repeat(4);
        putJson(me, "/api/settings/nickname", "{\"nickname\":\"" + mixed + "\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nickname").value(mixed));
        putJson(me, "/api/settings/nickname", "{\"nickname\":\"" + mixed + "봄\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("닉네임은 1~20자로 입력해 주세요."));
        assertThat(userRepository.findByEmail(email).orElseThrow().getNickname()).isEqualTo(mixed);
    }

    // ------------------------------------------------------------------------------
    // 테스트: 비밀번호를 바꾸려면 지금 비밀번호가 맞아야 한다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 지금 비밀번호가 틀리거나 비었거나, 새 비밀번호가 8자 미만이면 400 으로 거절한다.
    // 맞게 보내면 204 로 바뀌고, 이 창의 로그인은 유지되며, 예전 비밀번호는 쓸 수 없고 새 비밀번호는 된다.
    // [왜 이 테스트가 있나요] 로그인된 창을 빌린 남이 지금 비밀번호 없이 비밀번호를 바꾸면 안 돼요.
    // [따라가 보기] 1) 틀린 요청 4가지가 모두 400 이다 2) 맞는 요청은 204 다
    // 3) 같은 창은 여전히 로그인 상태다 4) 옛 비밀번호 로그인은 401, 새 비밀번호 로그인은 200 이다
    @Test
    void changePasswordNeedsTheCurrentOne() throws Exception {
        // 준비. 가입할 때 쓰는 테스트용 비밀번호는 "plan-test-77" 이에요.
        MockHttpSession me = TestAccounts.surveyed(mvc, "set-pw@example.com", "비번", "STUDENT", "SOLO");

        // 지금 비밀번호가 틀렸어요.
        putJson(me, "/api/settings/password", "{\"currentPassword\":\"wrong-password\",\"newPassword\":\"new-password-1\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("지금 비밀번호가 맞지 않습니다."));
        // 새 비밀번호가 8자보다 짧아요.
        putJson(me, "/api/settings/password", "{\"currentPassword\":\"plan-test-77\",\"newPassword\":\"short\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("비밀번호는 8자 이상이어야 합니다."));
        // 지금 비밀번호 칸이 아예 없어요.
        putJson(me, "/api/settings/password", "{\"newPassword\":\"new-password-1\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("지금 비밀번호를 입력해 주세요."));
        // 72바이트를 넘는 "지금 비밀번호"도 500 이 아니라 틀린 비밀번호로 답한다
        // (BCrypt 는 72바이트까지만 비교할 수 있어서 서버가 길이를 먼저 보고 틀린 것으로 처리해요.)
        putJson(me, "/api/settings/password",
                "{\"currentPassword\":\"" + "a".repeat(100) + "\",\"newPassword\":\"new-password-1\"}")
                .andExpect(status().isBadRequest());

        // 지금 비밀번호가 맞고 새 비밀번호도 규칙에 맞으면 204(잘 됐고 돌려줄 내용은 없어요)예요.
        putJson(me, "/api/settings/password", "{\"currentPassword\":\"plan-test-77\",\"newPassword\":\"new-password-1\"}")
                .andExpect(status().isNoContent());

        // 바꾼 뒤에도 이 창의 로그인은 그대로
        mvc.perform(get("/api/auth/me").session(me)).andExpect(status().isOk());
        // 예전 비밀번호로는 로그인이 안 되고, 새 비밀번호로는 된다
        mvc.perform(post("/api/auth/login").header(HEADER, "fetch").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"set-pw@example.com\",\"password\":\"plan-test-77\"}"))
                .andExpect(status().isUnauthorized());
        // 새 비밀번호로는 로그인돼요.
        mvc.perform(post("/api/auth/login").header(HEADER, "fetch").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"set-pw@example.com\",\"password\":\"new-password-1\"}"))
                .andExpect(status().isOk());
    }

    // ------------------------------------------------------------------------------
    // 테스트: 상황을 바꾸면 그 상황의 기본 라벨이 겹치지 않게 더해진다
    // ------------------------------------------------------------------------------
    // [지키는 약속] "기본 라벨도 더하기"를 켜면 이미 있는 이름은 건너뛰고 새 이름만 더한다.
    // 같은 상황을 또 골라도 늘지 않는다. 끄면 상황만 바뀐다. 모르는 상황은 400 이다.
    // [왜 이 테스트가 있나요] 같은 이름의 라벨이 두 개 생기거나, 눌러 볼수록 라벨이 불어나면 안 돼요.
    // [따라가 보기] 1) 대학생(라벨 5개)을 취업 준비 중으로 바꾸고 기본 라벨을 더한다
    // 2) 5개 중 겹치는 2개를 빼고 3개만 더해져 8개가 된다 3) 다시 해도 0개 더해진다
    @Test
    void changeSituationAndAddItsPresetLabels() throws Exception {
        // 대학생 기본 라벨: 수업, 과제, 시험, 알바, 휴일
        MockHttpSession me = TestAccounts.surveyed(mvc, "set-sit@example.com", "상황", "STUDENT", "SOLO");

        // 취업 준비 중 기본 라벨: 면접, 서류, 스터디, 시험, 휴일 -> 시험, 휴일은 이미 있어서 건너뛰고 3개만 더한다
        // addedLabels 는 새로 더해진 라벨 수, skippedForLimit 는 한도(20개) 때문에 못 넣은 수예요.
        putJson(me, "/api/settings/situation", "{\"situation\":\"JOB_SEEKER\",\"addPresetLabels\":true}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.situation").value("JOB_SEEKER"))
                .andExpect(jsonPath("$.addedLabels").value(3))
                .andExpect(jsonPath("$.skippedForLimit").value(0));
        // 설정을 다시 받아 보면 라벨이 8개이고, 새 라벨이 기존 5개 뒤에 차례로 붙어 있어요.
        // (labels[5] 는 목록에서 여섯 번째예요. 자바와 JSON 은 0번부터 세요.)
        mvc.perform(get("/api/settings").session(me).headers(settingsHeaders(mvc, me)))
                .andExpect(jsonPath("$.labels.length()").value(8))
                .andExpect(jsonPath("$.labels[5].name").value("면접"))
                .andExpect(jsonPath("$.labels[7].name").value("스터디"));

        // 같은 상황으로 한 번 더 해도 더 늘지 않는다
        putJson(me, "/api/settings/situation", "{\"situation\":\"JOB_SEEKER\",\"addPresetLabels\":true}")
                .andExpect(jsonPath("$.addedLabels").value(0));

        // 라벨을 더하지 않고 상황만 바꾸기
        putJson(me, "/api/settings/situation", "{\"situation\":\"OFFICE_WORKER\",\"addPresetLabels\":false}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.addedLabels").value(0));
        // 상황은 바뀌었지만 라벨은 8개 그대로예요.
        mvc.perform(get("/api/settings").session(me).headers(settingsHeaders(mvc, me)))
                .andExpect(jsonPath("$.user.situation").value("OFFICE_WORKER"))
                .andExpect(jsonPath("$.labels.length()").value(8));

        // 목록에 없는 상황(ASTRONAUT = 우주비행사)을 보내면 400 과 안내 문장이 와요.
        putJson(me, "/api/settings/situation", "{\"situation\":\"ASTRONAUT\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("상황을 골라 주세요."));
    }

    // ------------------------------------------------------------------------------
    // 테스트: 기본 라벨은 라벨 한도(20개)에서 멈춘다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 라벨이 한도 가까이 있으면 들어갈 수 있는 만큼만 더하고, 못 넣은 수를 알려 준다.
    // [왜 이 테스트가 있나요] 한도를 안 지키면 한 사람이 라벨을 끝없이 가질 수 있어요.
    // [따라가 보기] 1) 라벨 19개를 만든다 2) 겹치지 않는 6개짜리 기본 라벨을 더한다
    // 3) 1개만 들어가고 5개는 못 들어가서 addedLabels 1, skippedForLimit 5 가 돌아온다
    @Test
    void presetLabelsStopAtTheLimit() throws Exception {
        MockHttpSession me = TestAccounts.surveyed(mvc, "set-limit@example.com", "제한", "STUDENT", "SOLO");
        // 5개 + 14개 = 19개
        for (int i = 1; i <= 14; i++) {
            // 라벨을 직접 만드는 요청이에요. 이름은 "내 라벨 1", "내 라벨 2" ... 로 겹치지 않게 해요.
            mvc.perform(post("/api/labels").session(me).headers(settingsHeaders(mvc, me)).header(HEADER, "fetch").contentType(MediaType.APPLICATION_JSON)
                            .content("{\"name\":\"내 라벨 " + i + "\",\"color\":\"gray\"}"))
                    .andExpect(status().isCreated());
        }
        // 교대 근무 기본 라벨 6개(겹치는 이름 없음) 중 1개만 들어가고 5개는 못 들어간다
        putJson(me, "/api/settings/situation", "{\"situation\":\"SHIFT_WORKER\",\"addPresetLabels\":true}")
                .andExpect(jsonPath("$.addedLabels").value(1))
                .andExpect(jsonPath("$.skippedForLimit").value(5));
    }

    // ------------------------------------------------------------------------------
    // 테스트: 쓰는 방식과 이메일 알림을 바꿀 수 있다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 쓰는 방식은 정해진 값(혼자 SOLO / 팀 TEAM)으로만 바뀌고, 이메일 알림은 켜기·끄기로
    // 바뀐다. 켜기·끄기를 안 적으면 400 이다.
    // [왜 이 테스트가 있나요] 엉뚱한 값이 저장되거나, 눌러도 알림 상태가 안 바뀌면 설정이 믿을 수 없어요.
    // [따라가 보기] 1) TEAM 으로 바꾼다 2) 없는 값 BOTH 는 400 이다 3) 알림을 켰다 끈다
    @Test
    void changeUseTypeAndEmailNotify() throws Exception {
        MockHttpSession me = TestAccounts.surveyed(mvc, "set-use@example.com", "방식", "STUDENT", "SOLO");

        // 가입 때 SOLO 였던 것을 TEAM 으로 바꿔요.
        putJson(me, "/api/settings/use-type", "{\"useType\":\"TEAM\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.useType").value("TEAM"));
        // 정해진 값이 아닌 BOTH 는 400 이에요.
        putJson(me, "/api/settings/use-type", "{\"useType\":\"BOTH\"}")
                .andExpect(status().isBadRequest());

        // 이메일 알림을 켜요. 응답의 mailAvailable 은 "이 서버가 메일을 보낼 수 있는가"인데, 테스트에는
        // 메일 서버 설정이 없어서 false 예요.
        putJson(me, "/api/settings/email-notify", "{\"on\":true}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.emailNotify").value(true))
                .andExpect(jsonPath("$.mailAvailable").value(false));
        // 설정을 다시 받아 보면 켜진 채로 남아 있어요.
        mvc.perform(get("/api/settings").session(me).headers(settingsHeaders(mvc, me)))
                .andExpect(jsonPath("$.emailNotify").value(true));
        putJson(me, "/api/settings/email-notify", "{\"on\":false}")
                .andExpect(jsonPath("$.emailNotify").value(false));
        // 켜기·끄기 값(on)이 없으면 400 이에요.
        putJson(me, "/api/settings/email-notify", "{}")
                .andExpect(status().isBadRequest());
    }

    // ------------------------------------------------------------------------------
    // 테스트: 같은 비밀번호 바꾸기를 동시에 두 번 보내면 한 번만 성공한다
    // ------------------------------------------------------------------------------
    // Codex 재현 5번: 같은 "지금 비밀번호"로 바꾸기를 동시에 두 번 보내면 둘 다 성공했다.
    // 회원 줄을 잠그고 차례로 처리하므로, 뒤에 처리된 쪽은 이미 바뀐 비밀번호와 비교되어 실패해야 한다
    // [지키는 약속] 두 요청 중 정확히 하나만 true(성공), 하나는 false(실패)이고, 이긴 쪽 비밀번호만 남는다.
    // [왜 이 테스트가 있나요] 잠금이 없으면 두 요청이 모두 "내가 먼저"라고 믿고 성공해 버려요.
    // [따라가 보기] 1) 회원을 만들고 번호를 구한다 2) 서로 다른 새 비밀번호 두 개를 동시에 시도한다
    // 3) 결과가 {true, false} 이고 DB 의 해시가 이긴 쪽 비밀번호와만 맞는지 본다. 이걸 10번 되풀이한다
    @Test
    void samePasswordChangeSentTwiceAtOnceSucceedsOnlyOnce() throws Exception {
        // 운 좋게 한 번 통과하는 것을 막으려고 10번 되풀이해요. 회원은 매번 새로 만들어요.
        for (int round = 0; round < 10; round++) {
            long id = userIdOf(TestAccounts.surveyed(mvc, "set-pw-race" + round + "@example.com", "동시" + round,
                    "STUDENT", "SOLO"));

            // Together.run 은 일 여러 개를 신호 한 번에 동시에 시작시키고 결과를 모아 줘요.
            // (문법) () -> ... 는 람다예요. 이름 없이 짧게 쓴 메서드이고, 여기서는 "할 일 하나"예요.
            // 두 일 모두 같은 지금 비밀번호로 서로 다른 새 비밀번호를 바꾸려 해요.
            List<Object> results = Together.run(List.of(
                    () -> settingsService.changePassword(id, "plan-test-77", "new-pass-a"),
                    () -> settingsService.changePassword(id, "plan-test-77", "new-pass-b")));

            // 순서와 상관없이 결과가 "성공 하나, 실패 하나"인지 확인해요.
            // assertThat 은 AssertJ 의 확인 도구예요. 다르면 테스트가 실패해요.
            assertThat(results).containsExactlyInAnyOrder(true, false);
            // 이긴 쪽의 새 비밀번호만 맞는다
            // DB 에 저장된 해시를 꺼내고, 어느 쪽이 이겼는지(true 를 받은 쪽) 가려요.
            String hash = userRepository.findById(id).orElseThrow().getPasswordHash();
            String winner = Boolean.TRUE.equals(results.get(0)) ? "new-pass-a" : "new-pass-b";
            String loser = winner.equals("new-pass-a") ? "new-pass-b" : "new-pass-a";
            // 이긴 쪽 비밀번호는 저장된 해시와 맞고, 진 쪽은 맞지 않아야 해요.
            assertThat(passwordEncoder.matches(winner, hash)).isTrue();
            assertThat(passwordEncoder.matches(loser, hash)).isFalse();
        }
    }

    // ------------------------------------------------------------------------------
    // 테스트: 비밀번호, 닉네임, 알림을 동시에 바꿔도 모두 남는다
    // ------------------------------------------------------------------------------
    // Codex 재현 4번: 비밀번호 바꾸기(BCrypt 계산 중)와 닉네임 바꾸기가 겹치면 둘 다 성공했다고 답했는데 닉네임이 사라졌다.
    // 차례로 처리되므로 두 가지 바뀐 값이 모두 남아야 한다
    // [지키는 약속] 서로 다른 설정을 동시에 바꿔도 한쪽이 다른 쪽을 덮어써서 지우는 일이 없다.
    // [왜 이 테스트가 있나요] 비밀번호 계산은 일부러 느려서, 그동안 바뀐 닉네임이 옛 값으로 덮일 수 있어요.
    // [따라가 보기] 1) 회원을 만든다 2) 비밀번호, 닉네임, 이메일 알림 바꾸기를 동시에 시작한다
    // 3) DB 에서 꺼내 세 값이 모두 새 값인지 본다
    @Test
    void passwordAndNicknameChangedAtOnceBothStay() throws Exception {
        // 위와 같이 10번 되풀이하고, 매번 새 회원으로 시작해요.
        for (int round = 0; round < 10; round++) {
            long id = userIdOf(TestAccounts.surveyed(mvc, "set-lost" + round + "@example.com", "처음" + round,
                    "STUDENT", "SOLO"));
            String nickname = "바뀐이름" + round;

            // 세 가지 변경을 동시에 시작해요. 결과 목록은 위에서 적은 순서(비밀번호, 닉네임, 알림)와 같아요.
            List<Object> results = Together.run(List.of(
                    () -> settingsService.changePassword(id, "plan-test-77", "new-pass-c"),
                    () -> settingsService.changeNickname(id, nickname),
                    () -> settingsService.changeEmailNotify(id, true)));

            // 비밀번호 바꾸기는 성공(true)이어야 해요.
            assertThat(results.get(0)).isEqualTo(true);
            // DB 에 실제로 남은 회원을 꺼내서, 세 값이 모두 바뀐 채로 있는지 확인해요.
            User user = userRepository.findById(id).orElseThrow();
            // 닉네임이 새 이름이에요.
            assertThat(user.getNickname()).isEqualTo(nickname);
            // 비밀번호도 새 것으로 바뀌어 있어요.
            assertThat(passwordEncoder.matches("new-pass-c", user.getPasswordHash())).isTrue();
            // 이메일 알림도 켜져 있어요.
            assertThat(user.isEmailNotify()).isTrue();
        }
    }

    // ------------------------------------------------------------------------------
    // 테스트: 틀린 지금 비밀번호는 회원마다 횟수가 제한된다
    // ------------------------------------------------------------------------------
    // 독립 리뷰 D11: 지금 비밀번호를 끝없이 넣어 볼 수 있었다. 한 회원당 15분에 5번까지 (맞히면 처음부터)
    // [지키는 약속] 5번 틀리면 6번째부터는 맞는 비밀번호여도 429 와 기다릴 시간(Retry-After)을 돌려준다.
    // 다른 회원은 영향이 없고, 맞히면 틀린 횟수가 0으로 돌아간다.
    // [왜 이 테스트가 있나요] 제한이 없으면 남의 창에서 비밀번호를 무한히 찍어 맞힐 수 있어요.
    // [따라가 보기] 1) 5번 틀린다 2) 6번째는 맞게 보내도 429 3) 로그인해 보면 비밀번호는 그대로다
    // 4) 다른 회원은 4번 틀리고 맞히면 횟수가 지워져 다시 5번 틀릴 수 있고, 그다음 6번째는 429 다
    @Test
    void wrongCurrentPasswordIsLimitedPerAccount() throws Exception {
        MockHttpSession me = TestAccounts.surveyed(mvc, "set-pw-limit@example.com", "제한", "STUDENT", "SOLO");
        MockHttpSession other = TestAccounts.surveyed(mvc, "set-pw-limit2@example.com", "다른사람", "STUDENT", "SOLO");

        // 제한 횟수(SettingsController 의 PASSWORD_CHECK_LIMIT, 5)만큼 일부러 틀려요.
        for (int i = 0; i < SettingsController.PASSWORD_CHECK_LIMIT; i++) {
            putJson(me, "/api/settings/password", "{\"currentPassword\":\"guess" + i + "\",\"newPassword\":\"new-password-1\"}")
                    .andExpect(status().isBadRequest())
                    // 5번째까지는 아직 "틀렸다"는 보통의 400 안내예요.
                    .andExpect(jsonPath("$.message").value("지금 비밀번호가 맞지 않습니다."));
        }
        // 6번째는 맞는 비밀번호여도 비교하지 않고 429
        // 응답 머리글 Retry-After 는 "몇 초 뒤에 다시 하세요"예요. 뒤에서 값을 확인하려고 글자로 받아 둬요.
        String retryAfter = putJson(me, "/api/settings/password",
                        "{\"currentPassword\":\"plan-test-77\",\"newPassword\":\"new-password-1\"}")
                .andExpect(status().isTooManyRequests())
                // 안내 문장에 15분 뒤라고 적혀 있어요.
                .andExpect(jsonPath("$.message").value("지금 비밀번호를 너무 여러 번 틀렸습니다. 15분 뒤에 다시 시도해 주세요."))
                .andReturn().getResponse().getHeader("Retry-After");
        // 첫 시도부터 15분(900초)이고, 다섯 번 BCrypt 로 비교하는 동안 지난 시간만큼 줄어든다 (바쁜 컴퓨터에서는 899 이하)
        assertThat(Integer.parseInt(retryAfter)).isBetween(890, 900);
        // 비밀번호는 그대로다
        // 옛 비밀번호로 로그인이 되는지(200) 보면 6번째 요청이 정말 바꾸지 않았다는 걸 알 수 있어요.
        mvc.perform(post("/api/auth/login").header(HEADER, "fetch").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"set-pw-limit@example.com\",\"password\":\"plan-test-77\"}"))
                .andExpect(status().isOk());

        // 다른 회원은 막히지 않는다. 4번 틀린 뒤 맞히면 횟수가 지워져서 다시 5번까지 틀릴 수 있다
        // 위와 같은 방식으로 이번에는 4번만 틀려요. 한도 직전까지예요.
        for (int i = 0; i < SettingsController.PASSWORD_CHECK_LIMIT - 1; i++) {
            putJson(other, "/api/settings/password", "{\"currentPassword\":\"guess" + i + "\",\"newPassword\":\"new-password-1\"}")
                    .andExpect(status().isBadRequest());
        }
        // 맞는 비밀번호로 바꾸면 틀린 횟수가 지워져요.
        putJson(other, "/api/settings/password", "{\"currentPassword\":\"plan-test-77\",\"newPassword\":\"new-password-1\"}")
                .andExpect(status().isNoContent());
        var renewed = settingsHeaders(mvc, other, java.util.Map.of("password", "new-password-1"));
        // 새로 5번 틀리고, 지금 비밀번호는 이제 new-password-1 이에요.
        for (int i = 0; i < SettingsController.PASSWORD_CHECK_LIMIT; i++) {
            putJson(other, "/api/settings/password", "{\"currentPassword\":\"again" + i + "\",\"newPassword\":\"new-password-2\"}", renewed)
                    .andExpect(status().isBadRequest());
        }
        // 5번을 다시 채웠으니 이번에는 맞게 보내도 429 예요.
        putJson(other, "/api/settings/password", "{\"currentPassword\":\"new-password-1\",\"newPassword\":\"new-password-2\"}", renewed)
                .andExpect(status().isTooManyRequests());
    }

    // ------------------------------------------------------------------------------
    // 테스트: 로그인하지 않았거나 확인용 머리글이 없으면 막힌다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 로그인 없이 설정을 보면 401(로그인이 필요해요)이고, 로그인했어도 고치는 요청에
    // 확인용 머리글(X-Requested-With)이 없으면 403(허용되지 않는 요청이에요)이다.
    // [왜 이 테스트가 있나요] 문지기가 빠지면 로그인 안 한 사람이나 남의 사이트가 설정을 건드릴 수 있어요.
    // [따라가 보기] 1) 번호표 없이 GET 하면 401 2) 번호표는 있지만 머리글 없이 PUT 하면 403
    @Test
    void needsLoginAndHeader() throws Exception {
        // 번호표(session)를 붙이지 않은 요청이에요.
        mvc.perform(get("/api/settings")).andExpect(status().isUnauthorized());

        MockHttpSession me = TestAccounts.surveyed(mvc, "set-guard@example.com", "문지기", "STUDENT", "SOLO");
        // putJson 도우미를 쓰지 않고 직접 보내요. 도우미는 머리글(HEADER)을 늘 붙이기 때문이에요.
        mvc.perform(put("/api/settings/nickname").session(me).headers(settingsHeaders(mvc, me))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nickname\":\"몰래\"}"))
                .andExpect(status().isForbidden());
    }

}
