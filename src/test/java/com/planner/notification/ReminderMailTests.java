// ====================================================================================
// 이 파일 한눈에 보기: ReminderMailTests.java
// ====================================================================================
// [한마디로]
// 일정 알림 메일이 약속대로 나가는지 확인하는 테스트 파일이에요.
// 식당으로 치면, 문을 열기 전에 가짜 손님을 보내서 "예약 시간 10분 전 안내 문자가
// 신청한 손님에게만 가는지"를 미리 점검하는 것과 같아요.
// 진짜 메일은 한 통도 보내지 않아요. 보낸 메일을 목록에 모아 두기만 하는
// 가짜 메일 발송기를 대신 끼워 넣고, 그 목록을 들여다봐요.
//
// [테스트가 뭐예요]
// 코드가 약속대로 움직이는지 자동으로 확인하는 코드예요. 식당으로 치면, 문을 열기 전에
// 가짜 손님을 보내서 주문이 제대로 처리되는지 미리 점검하는 것과 같아요.
//
// [왜 필요한가요]
// 메일은 한번 나가면 되돌릴 수 없어요. 신청하지 않은 사람에게 가거나, 이미 시작한
// 일정을 뒤늦게 알리거나, 같은 메일이 두 번 가면 곧바로 사용자가 불편해져요.
// 이 파일이 없으면 ReminderService 나 ReminderMailer 를 고치다가 그런 실수를 해도
// 실제 메일이 나간 뒤에야 알게 돼요.
//
// [이 파일이 확인하는 것]
// - 메일을 켠 서버에서는 ReminderMailer 가 "보낼 수 있음" 상태예요.
// - 알림 메일은 설정에서 이메일 알림을 켠 사람에게만 가요. 화면 안 알림은 모두에게 생겨요.
// - 메일의 받는 사람, 제목, 본문 첫 줄이 정해 둔 글자와 같아요.
// - 메일을 보낼 차례가 됐을 때 일정이 이미 시작했으면 그 메일은 보내지 않아요.
// - 메일 서버가 거절해도 화면 안 알림은 남고, 그 메일을 나중에 다시 보내지 않아요.
//
// [사이트에서 언제 실행되나요]
// 이 파일은 사이트에서 실행되지 않아요. 개발자가 테스트를 돌릴 때만 실행돼요.
// 이 파일이 점검하는 진짜 코드는 이럴 때 돌아요.
// - 실제 서버에서는 ReminderJob 이 1분마다 ReminderService 의 sendDueReminders 를 불러요.
// - 사용자가 설정 화면(SettingsPage.tsx)에서 이메일 알림을 켜면
//   PUT /api/settings/email-notify 요청이 가고, 그 뒤부터 메일을 받을 사람이 돼요.
//
// [앞뒤로 이어지는 파일]
// 이 파일(가짜 손님) → TestAccounts(가입, 로그인, 설문을 대신 해 주는 도우미)
// 이 파일 → ReminderService(알릴 일정을 찾아 알림을 만들고 메일을 맡김)
//         → ReminderMailer(메일 한 통을 만들어 발송기에 넘김)
//         → 이 파일 안의 FakeMailSender(진짜 발송기 대신 목록에 모음)
// 이 파일 → NotificationRepository, UserRepository, ScheduleRepository(DB 에서 꺼내고 넣기)
//
// [돌려 보는 법]
// IntelliJ 에서 이 파일을 열고, 클래스 이름 왼쪽의 초록색 세모를 누르면 돼요.
// 초록색 체크가 뜨면 통과, 빨간색이 뜨면 약속이 깨진 거예요.
//
// [테스트 하나를 읽는 법]
// 준비(필요한 것을 만들어 둠) → 실행(가짜 요청을 보냄) → 확인(결과가 약속과 같은지 봄) 순서예요.
// 이 파일에서 "실행"은 주로 reminderService.sendDueReminders(시각) 한 줄이에요.
// 실제 서버에서는 1분마다 저절로 불리는 것을, 테스트에서는 원하는 시각을 넣어 직접 불러요.
//
// [이 파일에 나오는 낯선 말]
// - 테스트: 코드가 약속대로 움직이는지 자동으로 확인하는 코드예요. 사람이 매번 눌러 보지 않아도 돼요.
// - JUnit: 테스트를 실행해 주는 도구예요. `@Test`: "이 메서드는 테스트"라는 이름표예요.
// - MockMvc: 서버를 실제로 켜지 않고 가짜 요청을 보내 보는 도구예요.
// - `andExpect(...)`, `assertThat(...)`: "결과가 이래야 한다"고 확인하는 줄이에요.
//   다르면 테스트가 실패(빨간색)해요.
// - `@SpringBootTest`: 테스트할 때 스프링을 통째로 켜 달라는 이름표예요.
// - `@AutoConfigureMockMvc`: 가짜 요청 도구(MockMvc)를 준비해 달라는 이름표예요.
// - `@AutoConfigureTestDatabase`: 진짜 DB 대신 임시 DB(H2)를 쓰라는 이름표예요.
// - H2: 테스트할 때만 잠깐 쓰는 가벼운 DB 예요. 테스트가 끝나면 사라져요.
// - 빈(bean): 스프링이 프로그램을 켤 때 미리 만들어서 보관해 두는 객체예요.
// - 세션(HttpSession): 서버가 "이 번호표를 든 사람은 누구"라고 기억해 두는 보관함이에요.
// - JSON: 데이터를 글자로 적는 양식이에요. `{"email":"a@example.com"}` 처럼
//   이름과 값을 짝지어 적어요.
// - 리포지토리(JpaRepository): DB 에서 꺼내고 넣는 일을 맡는 인터페이스예요.
// - 예외(exception): "문제가 생겼다"는 신호예요. `throw` 로 보내고 `try` ~ `catch` 로 받아요.
// - 가짜 메일 발송기: 메일을 진짜로 보내지 않고, 보내 달라고 받은 메일을 목록에 적어 두기만
//   하는 테스트용 객체예요. 이 파일 안의 FakeMailSender 가 그것이에요.
// - 화면 안 알림: 사이트의 종 버튼 목록에 뜨는 알림이에요. DB 의 알림 표에 한 줄로 저장돼요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 com/planner/notification 폴더에 속해요. 알림(화면 안 알림, 알림 메일)에 관한
// 코드를 모아 둔 곳이에요. 테스트 파일은 src/test 아래에, 같은 이름의 폴더에 둬요.
package com.planner.notification;

// [가져오기(import) 1: static import]
// 다른 곳에 만들어져 있는 도구를 이 파일에서 쓰겠다고 알리는 줄들이에요.
// (문법) import static 은 다른 클래스의 static 메서드나 값을, 앞에 클래스 이름을 붙이지 않고
// 이름만으로 쓰겠다는 뜻이에요. 그래서 아래에서 Assertions.assertThat(...) 대신
// assertThat(...) 이라고만 써요.
// - HEADER: TestAccounts 에 적어 둔 글자 "X-Requested-With" 예요.
//   "우리 화면이 보낸 요청"이라는 표시의 이름이에요.
// - assertThat: "이 값이 이래야 한다"고 확인할 때 쓰는 도구예요.
// - get, post: "보여 주세요(GET)", "새로 만들어 주세요(POST)" 가짜 요청을 만드는 도구예요.
// - status: 응답의 상태 코드(세 자리 번호)를 확인하는 도구예요.
import static com.planner.support.TestAccounts.HEADER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// [가져오기(import) 2: 자바 기본 도구]
// - LocalDate: "2032년 1월 10일" 같은 날짜를 담는 도구
// - LocalDateTime: "2032년 1월 10일 8시 50분" 같은 날짜와 시각을 함께 담는 도구
// - LocalTime: "10시 0분" 같은 시각만 담는 도구
// - List: 여러 개를 순서대로 담는 목록
// - CopyOnWriteArrayList: 여러 작업이 동시에 넣고 읽어도 깨지지 않는 목록
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

// [가져오기(import) 3: 테스트 도구와 스프링 도구]
// - AfterEach: "테스트 하나가 끝날 때마다 이 메서드를 실행해 달라"는 이름표
// - Test: "이 메서드는 테스트"라는 이름표
// - Autowired: "이 칸에 맞는 객체를 스프링이 넣어 달라"는 이름표
// - AutoConfigureTestDatabase: 진짜 DB 대신 임시 DB(H2)를 쓰라는 이름표
// - SpringBootTest: 테스트할 때 스프링을 통째로 켜 달라는 이름표
// - TestConfiguration: "테스트할 때만 쓰는 설정이 들어 있다"는 이름표
// - AutoConfigureMockMvc: 가짜 요청 도구(MockMvc)를 준비해 달라는 이름표
// - Bean: "이 메서드가 돌려주는 객체를 스프링이 보관해 달라"는 이름표
// - Import: "이 설정 클래스도 함께 읽어 달라"는 이름표
// - MediaType: "보내는 내용이 JSON 이다" 같은 내용의 종류에 이름을 붙여 둔 목록
// - MailSendException: "메일을 보내지 못했다"는 예외(문제가 생겼다는 신호)
// - SimpleMailMessage: 받는 사람, 제목, 본문을 담는 글자만 있는 메일 한 통
// - JavaMailSenderImpl: 스프링이 제공하는 진짜 메일 발송기. 가짜 발송기가 이것을 물려받아요
// - MockHttpSession: 테스트용 가짜 세션(로그인 번호표)
// - MockMvc: 서버를 실제로 켜지 않고 가짜 요청을 보내 보는 도구
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;

// [가져오기(import) 4: JSON 도구와 우리 프로젝트의 클래스]
// - JsonPath: JSON 글자에서 원하는 칸의 값만 꺼내는 도구
// - Schedule: 일정 한 줄을 자바로 옮겨 적은 카드(엔티티)
// - ScheduleRepository: 일정 표에서 꺼내고 넣는 창고 담당
// - TestAccounts: 테스트에서 가입하고 로그인한 사람을 빠르게 만드는 도우미
// - User: 회원 한 줄을 자바로 옮겨 적은 카드(엔티티)
// - UserRepository: 회원 표에서 꺼내고 넣는 창고 담당
import com.jayway.jsonpath.JsonPath;
import com.planner.calendar.Schedule;
import com.planner.calendar.ScheduleRepository;
import com.planner.support.TestAccounts;
import com.planner.task.Task;
import com.planner.task.TaskRepository;
import com.planner.user.User;
import com.planner.user.UserRepository;

// ====================================================================================
// ReminderMailTests: 알림 메일 테스트 묶음
// ====================================================================================
// 메일을 켠 서버(planner.mail.enabled=true)에서 알림 메일이 나가는 길을 확인해요.
// 진짜 메일 서버 대신, 보낸 메일을 목록에 모아 두기만 하는 가짜 메일 발송기를 써요.
//
// 클래스 위의 이름표(어노테이션) 네 개를 하나씩 풀면 이래요.
// - @SpringBootTest(properties = "planner.mail.enabled=true")
//   테스트할 때 스프링을 통째로 켜 달라는 이름표예요. 괄호 안은 "이 테스트에서만 설정
//   planner.mail.enabled 를 true 로 바꿔서 켜 달라"는 뜻이에요. 이 설정의 기본값은
//   false(메일 끔)라서, 이렇게 켜지 않으면 ReminderMailer 가 아무 메일도 보내지 않아요.
// - @AutoConfigureMockMvc
//   가짜 요청 도구(MockMvc)를 준비해 달라는 이름표예요.
// - @AutoConfigureTestDatabase
//   진짜 DB 대신 임시 DB(H2)를 쓰라는 이름표예요. 실제 회원 장부는 건드리지 않아요.
// - @Import(ReminderMailTests.FakeMailConfig.class)
//   바로 아래의 FakeMailConfig 설정도 함께 읽어 달라는 이름표예요.
//   이 줄 덕분에 가짜 메일 발송기가 스프링에 등록돼요.
// (문법) class 앞에 public 이 없어도 돼요. JUnit 은 public 이 아닌 테스트 클래스도 실행해요.
@SpringBootTest(properties = "planner.mail.enabled=true")
@AutoConfigureMockMvc
@AutoConfigureTestDatabase
@Import(ReminderMailTests.FakeMailConfig.class)
class ReminderMailTests {

    // ------------------------------------------------------------------------------
    // FakeMailConfig: 가짜 메일 발송기를 스프링에 등록하는 설정
    // ------------------------------------------------------------------------------
    // 가짜 메일 발송기를 스프링에 등록해요. 진짜 발송기 대신 이것이 ReminderMailer 에 들어가요.
    // ReminderMailer 는 "메일 보내는 객체(JavaMailSender)가 있으면 꺼내 쓰는" 방식이라서,
    // 여기서 등록한 가짜 발송기를 그대로 꺼내 써요.
    // - @TestConfiguration: "테스트할 때만 쓰는 설정이 들어 있다"는 이름표예요.
    // (문법) 클래스 안에 또 클래스를 적을 수 있어요. static 을 붙이면 바깥 클래스의 객체가
    // 없어도 혼자 만들 수 있는 클래스가 돼요.
    @TestConfiguration
    static class FakeMailConfig {

        // @Bean 은 "이 메서드가 돌려주는 객체를 스프링이 보관해 달라"는 이름표예요.
        // 스프링이 켜질 때 이 메서드를 한 번 불러서, 가짜 발송기 하나를 만들어 보관해요.
        // 그 뒤로 메일 발송기가 필요한 곳에는 모두 이 하나가 들어가요.
        @Bean
        FakeMailSender fakeMailSender() {
            return new FakeMailSender();
        }
    }

    // ------------------------------------------------------------------------------
    // FakeMailSender: 가짜 메일 발송기
    // ------------------------------------------------------------------------------
    // 보내는 대신 목록에 모아요. fail 을 true 로 바꾸면 메일 서버가 거절한 것처럼 오류를 내요.
    // 식당으로 치면, 진짜 우체국 대신 "보낼 편지를 받아서 서랍에 넣어 두기만 하는" 직원이에요.
    // 테스트는 나중에 그 서랍을 열어서 무슨 편지가 몇 통 들어 있는지 확인해요.
    // (문법) extends JavaMailSenderImpl 은 "스프링의 진짜 메일 발송기를 물려받는다"는 뜻이에요.
    // 물려받으면 스프링은 이것을 메일 발송기로 받아들여요. 우리는 보내는 부분만 바꿔 써요.
    static class FakeMailSender extends JavaMailSenderImpl {

        // sent = 보내 달라고 받은 메일을 모아 두는 목록이에요. 처음에는 비어 있어요.
        // (문법) List<SimpleMailMessage> 의 < > 는 상자에 무엇을 담는지 적는 표시예요.
        // 이것은 "메일들의 목록"이에요. final 은 한 번 정하면 바꿀 수 없다는 표시예요.
        // CopyOnWriteArrayList 는 여러 작업이 동시에 넣고 읽어도 깨지지 않는 목록이에요.
        final List<SimpleMailMessage> sent = new CopyOnWriteArrayList<>();
        // fail = "일부러 실패할지"를 정하는 스위치예요. 처음 값은 false(실패하지 않음)예요.
        // (문법) volatile 은 "다른 작업이 바꾼 값을 곧바로 볼 수 있게 해 달라"는 표시예요.
        // 지금은 "여러 곳에서 함께 쓰는 값에 붙이는 안전 표시"라고만 알아 두면 돼요.
        volatile boolean fail;

        // send: 메일을 보내 달라는 부탁을 받는 메서드예요. ReminderMailer 의 send 가 이것을 불러요.
        // @Override 는 물려받은 메서드를 우리 것으로 바꿔 쓴다는 표시예요.
        // (문법) SimpleMailMessage... 의 점 세 개는 "메일을 한 통이든 여러 통이든 받는다"는
        // 뜻이에요. 메서드 안에서는 messages 를 여러 개가 든 묶음으로 다뤄요.
        @Override
        public void send(SimpleMailMessage... messages) {
            // 스위치가 켜져 있으면 "메일을 보내지 못했다"는 예외를 던져요.
            // 진짜 메일 서버가 거절했을 때와 같은 상황을 흉내 내는 거예요.
            // (문법) throw 는 "문제가 생겼다"는 신호를 보내는 낱말이에요. 여기서 메서드가 끝나요.
            if (fail) {
                throw new MailSendException("일부러 낸 오류");
            }
            // 스위치가 꺼져 있으면 받은 메일을 모두 sent 목록 뒤에 붙여요. 진짜로 보내지는 않아요.
            // List.of(messages) 는 묶음을 목록으로 바꾸고, addAll 은 그것을 한꺼번에 넣어요.
            sent.addAll(List.of(messages));
        }

        // 가입·이메일 로그인 인증번호는 HTML 메일(MimeMessage)로 보내므로, 보낸 것으로 처리해요.
        @Override
        public void send(jakarta.mail.internet.MimeMessage message) {
            if (fail) {
                throw new MailSendException("일부러 낸 오류");
            }
        }

        @Override
        public void send(jakarta.mail.internet.MimeMessage... messages) {
            for (jakarta.mail.internet.MimeMessage message : messages) send(message);
        }
    }

    // ------------------------------------------------------------------------------
    // 필드: 테스트가 쓰는 도구들
    // ------------------------------------------------------------------------------
    // @Autowired 는 "이 칸에 맞는 객체를 스프링이 넣어 달라"는 이름표예요.
    // 우리가 new 로 만들지 않아도, 스프링이 보관해 둔 객체(빈)를 꺼내서 채워 줘요.
    // private 은 이 클래스 안에서만 쓸 수 있다는 표시예요.

    // mvc = 가짜 요청을 보내는 도구(MockMvc)예요. 가짜 손님 역할을 해요.
    @Autowired
    private MockMvc mvc;

    // reminderService = 알릴 때가 된 일정을 찾아 알림을 만드는 주방(서비스)이에요.
    // 테스트는 이것의 sendDueReminders 를 직접 불러서 "알림 작업 한 차례"를 일으켜요.
    @Autowired
    private ReminderService reminderService;

    // reminderMailer = 메일 한 통을 만들어 발송기에 넘기는 객체예요.
    // 여기서는 "지금 메일을 보낼 수 있는 상태인지" 물어볼 때 써요.
    @Autowired
    private ReminderMailer reminderMailer;

    // notificationRepository = 알림 표의 창고 담당이에요. 화면 안 알림이 생겼는지 볼 때 써요.
    @Autowired
    private NotificationRepository notificationRepository;

    // userRepository = 회원 표의 창고 담당이에요. 회원의 이메일 알림을 켤 때 써요.
    @Autowired
    private UserRepository userRepository;

    // fakeMailSender = 위에서 등록한 가짜 메일 발송기예요. ReminderMailer 가 쓰는 것과
    // 똑같은 하나라서, 여기의 sent 목록을 보면 무슨 메일이 나가려 했는지 알 수 있어요.
    @Autowired
    private FakeMailSender fakeMailSender;

    // scheduleRepository = 일정 표의 창고 담당이에요. 일정을 DB 에 바로 넣을 때 써요.
    @Autowired
    private ScheduleRepository scheduleRepository;

    // ------------------------------------------------------------------------------
    // reset: 테스트 하나가 끝날 때마다 뒷정리
    // ------------------------------------------------------------------------------
    // [하는 일] 다음 테스트가 깨끗한 상태에서 시작하도록 남은 것을 치워요.
    // [언제 불리나요] @AfterEach 가 붙어 있어서, JUnit 이 테스트 메서드 하나가 끝날 때마다
    //   저절로 불러요. 테스트가 실패해도 불려요.
    // [왜 필요한가요] 이 파일의 테스트들은 스프링과 임시 DB 를 함께 써요. 앞 테스트가 만든
    //   일정이 남아 있으면 뒤 테스트의 알림 작업이 그것까지 처리해서, 메일 수가 달라질 수 있어요.
    @AfterEach
    void reset() {
        // 1단계. "지금"을 2999년 12월 31일 23시 59분으로 놓고 알림 작업을 한 번 돌려요.
        // 그러면 남아 있던 일정은 모두 "이미 시작한 일정"이 돼요. ReminderService 는 이미 시작한
        // 일정을 알리지 않고 "처리했다"는 표시만 남기므로, 다음 테스트에서 다시 잡히지 않아요.
        reminderService.sendDueReminders(LocalDateTime.of(2999, 12, 31, 23, 59));
        // 2단계. 가짜 발송기에 모인 메일을 모두 비워요.
        fakeMailSender.sent.clear();
        // 3단계. "일부러 실패" 스위치를 다시 꺼요.
        fakeMailSender.fail = false;
    }

    // ------------------------------------------------------------------------------
    // userIdOf: 세션의 주인이 몇 번 회원인지 알아내기
    // ------------------------------------------------------------------------------
    // [하는 일] 로그인된 세션으로 "내 정보 보여 주세요" 요청을 보내고, 응답에서 회원 번호를 꺼내요.
    // [언제 불리나요] 아래 테스트들이 "이 사람에게 알림이 몇 개 생겼나"를 볼 때 불러요.
    //   알림 표는 회원 번호로 찾기 때문에 번호가 필요해요.
    // [받는 것] session = 로그인된 가짜 세션(번호표)
    // [돌려주는 것] 그 세션 주인의 회원 번호 (예: 1)
    // (문법) throws Exception 은 "이 메서드 안에서 문제가 생기면 부른 쪽으로 넘긴다"는 표시예요.
    // 테스트에서는 문제가 생기면 그대로 실패로 처리되므로 이렇게 넘겨요.
    private long userIdOf(MockHttpSession session) throws Exception {
        // mvc.perform(...) 은 가짜 요청을 한 번 보내는 줄이에요.
        // get("/api/auth/me") 는 "내 정보 보여 주세요" 요청이고, .session(session) 은 그 요청에
        // 로그인 번호표를 들려 보낸다는 뜻이에요.
        // .andReturn().getResponse().getContentAsString() 은 돌아온 응답의 내용을 글자로 꺼내요.
        // 그 글자는 회원 정보가 적힌 JSON 이에요.
        String body = mvc.perform(get("/api/auth/me").session(session)).andReturn().getResponse().getContentAsString();
        // JsonPath.read(body, "$.id") 는 JSON 글자에서 id 칸의 값만 꺼내요.
        // "$" 는 JSON 전체를, ".id" 는 그 안의 id 칸을 뜻해요.
        // (문법) 앞의 (Number) 는 "꺼낸 값을 숫자로 다루겠다"는 표시예요.
        // .longValue() 는 그 숫자를 long(큰 정수) 모양으로 바꿔요.
        return ((Number) JsonPath.read(body, "$.id")).longValue();
    }

    // ------------------------------------------------------------------------------
    // createSchedule: 10분 전 알림이 붙은 일정 하나 만들기
    // ------------------------------------------------------------------------------
    // [하는 일] 화면에서 일정을 저장할 때와 같은 요청(POST /api/schedules)을 가짜로 보내요.
    // [언제 불리나요] 아래 테스트들이 준비 단계에서 불러요.
    // [받는 것] session = 로그인된 가짜 세션 / date = 날짜 (예: "2032-01-10")
    //   start = 시작 시각 (예: "09:00") / title = 제목 (예: "아침 회의")
    // [돌려주는 것] 없어요. 일정이 만들어지지 않으면 여기서 테스트가 실패해요.
    // [예로 따라가 보기]
    //   date "2032-01-10", start "09:00", title "아침 회의" 를 넣으면
    //   날짜 2032-01-10, 시작 09:00, 끝 시각 없음, 제목 "아침 회의", 알림 10분 전인 JSON 이 가요.
    //   그래서 이 일정은 08:50 에 알릴 일정이 돼요.
    private void createSchedule(MockHttpSession session, String date, String start, String title) throws Exception {
        // post("/api/schedules") 는 "일정을 새로 만들어 주세요" 요청이에요.
        // .header(HEADER, "fetch") 는 "우리 화면이 보낸 요청"이라는 표시(X-Requested-With)를 붙여요.
        // 이 표시가 없으면 문지기(CsrfHeaderInterceptor)가 403(허용되지 않는 요청)으로 막아요.
        mvc.perform(post("/api/schedules").session(session).header(HEADER, "fetch")
                        // "보내는 내용은 JSON 이에요"라고 알려요.
                        .contentType(MediaType.APPLICATION_JSON)
                        // 보낼 JSON 글자를 이어 붙여서 만들어요. 받은 date, start, title 을 끼워 넣고,
                        // endTime(끝 시각)은 빈 글자로, remindMinutes(몇 분 전에 알릴지)는 10 으로 넣어요.
                        .content("{\"date\":\"" + date + "\",\"startTime\":\"" + start + "\",\"endTime\":\"\",\"title\":\""
                                + title + "\",\"remindMinutes\":10}"))
                // andExpect 는 "결과가 이래야 한다"고 확인하는 줄이에요.
                // status().isCreated() 는 상태 코드가 201(새로 만들었어요)인지 봐요.
                .andExpect(status().isCreated());
    }

    // ------------------------------------------------------------------------------
    // turnOnEmail: 한 회원의 이메일 알림 켜기
    // ------------------------------------------------------------------------------
    // [하는 일] 이메일 주소로 회원을 찾아서 "이메일 알림 받음"으로 바꾸고 DB 에 저장해요.
    //   사이트에서는 설정 화면에서 이메일 알림을 켜는 것과 같은 결과예요.
    //   여기서는 요청을 보내지 않고 DB 를 바로 고쳐서 준비를 짧게 끝내요.
    // [받는 것] email = 켤 회원의 이메일 (예: "mail-on@example.com")
    // [돌려주는 것] 없어요.
    private void turnOnEmail(String email) {
        // 이메일로 회원을 찾아요. findByEmail 은 Optional(값이 있을 수도 없을 수도 있는 상자)을
        // 돌려줘요. orElseThrow() 는 상자가 비어 있으면 예외를 던지고, 있으면 꺼내 줘요.
        User user = userRepository.findByEmail(email).orElseThrow();
        // 이 회원 카드의 "이메일 알림" 칸을 true(받음)로 바꿔요.
        user.changeEmailNotify(true);
        // 바꾼 카드를 DB 에 저장해요.
        userRepository.save(user);
    }

    // ------------------------------------------------------------------------------
    // 테스트: 메일은 이메일 알림을 켠 사람에게만 간다
    // ------------------------------------------------------------------------------
    // [지키는 약속]
    //   - 메일을 켠 서버에서는 ReminderMailer 가 "보낼 수 있음"이라고 답해요.
    //   - 화면 안 알림은 이메일 알림을 켰든 껐든 모두에게 생겨요.
    //   - 메일은 켠 사람에게만 한 통 가요. 제목과 본문 첫 줄은 정해 둔 글자와 같아요.
    // [왜 이 테스트가 있나요]
    //   ReminderService 의 sendMail 에는 "회원이 이메일 알림을 켰는지" 보는 줄이 있어요.
    //   누군가 그 줄을 지우거나 조건을 거꾸로 쓰면, 신청하지 않은 사람에게 메일이 가요.
    //   이 테스트가 없으면 그 실수를 실제 메일이 나간 뒤에야 알게 돼요.
    //   메일 제목이나 알림 문장의 모양을 실수로 바꿨을 때도 여기서 걸려요.
    // [따라가 보기]
    //   1) 두 사람(켬, 끔)이 가입해요. 한 사람만 이메일 알림을 켜요.
    //   2) 두 사람 모두 2032년 1월 10일 09:00 일정을 10분 전 알림과 함께 만들어요.
    //   3) "지금은 08:50"이라고 하고 알림 작업을 돌려요.
    //   4) 화면 안 알림은 한 사람에 하나씩, 메일은 켠 사람에게만 한 통인지 확인해요.
    @Test
    void mailGoesOnlyToPeopleWhoTurnedItOn() throws Exception {
        // 먼저 이 테스트 서버가 메일을 보낼 수 있는 상태인지 확인해요.
        // ReminderMailer 의 isAvailable 은 설정 planner.mail.enabled 가 true 이고 메일 발송기가
        // 있을 때만 true 를 돌려줘요. 여기서 false 면 아래 확인은 뜻이 없어서 맨 앞에서 봐요.
        // (문법) assertThat(값).isTrue() 는 "값이 true 여야 한다"는 확인이에요.
        assertThat(reminderMailer.isAvailable()).isTrue();

        // 준비 1. 두 사람을 만들어요. TestAccounts.surveyed 는 가입, 로그인, 설문까지 마친 뒤
        // 로그인된 세션을 돌려줘요. 뒤의 글자들은 순서대로 이메일, 닉네임, 상황(학생), 쓰는 방식
        // (혼자 쓰기)이에요. on 은 메일을 켤 사람, off 는 켜지 않을 사람이에요.
        MockHttpSession on = TestAccounts.surveyed(mvc, "mail-on@example.com", "켬", "STUDENT", "SOLO");
        MockHttpSession off = TestAccounts.surveyed(mvc, "mail-off@example.com", "끔", "STUDENT", "SOLO");
        // 준비 2. 한 사람만 이메일 알림을 켜요. 가입만 한 사람은 꺼진 상태예요.
        turnOnEmail("mail-on@example.com");
        // 준비 3. 두 사람이 같은 날 같은 시각에 일정을 하나씩 만들어요. 둘 다 10분 전 알림이에요.
        createSchedule(on, "2032-01-10", "09:00", "아침 회의");
        createSchedule(off, "2032-01-10", "09:00", "아침 수업");

        // 실행. "지금은 2032년 1월 10일 08시 50분"이라고 하고 알림 작업을 한 번 돌려요.
        // 09:00 일정의 10분 전이므로 두 일정 모두 알릴 때가 됐어요.
        reminderService.sendDueReminders(LocalDateTime.of(2032, 1, 10, 8, 50));

        // 확인 1. 두 사람 모두 화면 안 알림은 생겨요.
        // findTop30ByUserIdOrderByIdDesc 는 한 회원의 알림을 최근 30개까지 꺼내요.
        // hasSize(1) 은 "목록에 정확히 1개 들어 있어야 한다"는 확인이에요.
        assertThat(notificationRepository.findTop30ByUserIdOrderByIdDesc(userIdOf(on))).hasSize(1);
        assertThat(notificationRepository.findTop30ByUserIdOrderByIdDesc(userIdOf(off))).hasSize(1);

        // 확인 2. 메일은 켠 사람에게만 가요.
        // 가짜 발송기에 모인 메일이 정확히 1통이어야 해요. 2통이면 끈 사람에게도 간 거예요.
        assertThat(fakeMailSender.sent).hasSize(1);
        // 그 한 통을 꺼내요. get(0) 은 목록의 첫 번째예요. 자바는 순서를 0부터 세요.
        SimpleMailMessage mail = fakeMailSender.sent.get(0);
        // 받는 사람이 켠 사람의 주소 하나뿐이어야 해요.
        assertThat(mail.getTo()).containsExactly("mail-on@example.com");
        // 제목은 ReminderMailer 의 send 가 붙이는 글자와 똑같아야 해요.
        assertThat(mail.getSubject()).isEqualTo("[스마트 플래너] 일정 알림");
        // 본문은 화면 안 알림과 같은 문장으로 시작해야 해요. 이 문장은 ReminderService 의
        // messageOf 가 만들어요. 뒤에는 "이메일 알림을 켠 분께 보내는 메일" 안내가 붙기 때문에
        // 전체가 같은지(isEqualTo)가 아니라 이렇게 시작하는지(startsWith)를 봐요.
        assertThat(mail.getText()).startsWith("일정 알림 · 1월 10일 09:00 아침 회의");
    }

    // ------------------------------------------------------------------------------
    // 테스트: 메일을 보낼 차례가 됐을 때 일정이 이미 시작했으면 메일은 건너뛴다
    // ------------------------------------------------------------------------------
    // [지키는 약속]
    //   메일마다 보내기 직전에 시계를 다시 봐요. 그때 일정이 이미 시작했으면 그 메일은 보내지
    //   않아요. 화면 안 알림은 그대로 남아요.
    // [왜 이 테스트가 있나요]
    //   Codex 18번: 알림 작업은 한 차례를 시작한 시각(now) 하나로 "늦었는지"를 판단했어요.
    //   앞의 메일들이 오래 걸려서(한 통에 최대 5초) 이 일정의 메일을 보낼 차례가 됐을 때
    //   이미 일정이 시작했어도 메일이 갔어요. 사용자는 "10분 뒤 일정" 메일을 일정이 시작한
    //   뒤에 받게 돼요.
    //   이제는 메일마다 보내기 직전에 시계를 다시 봐요. 이 테스트가 없으면 누군가
    //   ReminderService 의 sendMail 에서 그 확인을 지워도 아무도 모르고 지나가요.
    // [어떻게 그 순간을 흉내 내나요]
    //   실제 시계(지금)보다 과거의 일정으로 흉내 내요. 일정은 2020년 1월 10일 10:00 이에요.
    //   작업이 시작한 09:55 에는 아직 시작 전이라 화면 알림은 생겨요.
    //   하지만 메일을 보내려고 진짜 시계를 다시 보면 지금은 2020년보다 한참 뒤예요.
    //   그래서 메일을 보내려는 지금은 이미 지난 일정이 돼요.
    // [따라가 보기]
    //   1) 한 사람이 가입하고 이메일 알림을 켜요.
    //   2) 2020년 1월 10일 10:00 일정을 DB 에 바로 넣어요.
    //   3) "지금은 2020년 1월 10일 09:55"라고 하고 알림 작업을 돌려요.
    //   4) 화면 안 알림은 1개, 메일은 0통인지 확인해요.
    @Test
    void mailIsSkippedWhenTheScheduleStartedBeforeItsTurn() throws Exception {
        // 준비 1. 사람을 한 명 만들고 이메일 알림을 켜요. 켜 두어야 "켰는데도 안 간다"를 볼 수 있어요.
        MockHttpSession on = TestAccounts.surveyed(mvc, "mail-late@example.com", "늦은메일", "STUDENT", "SOLO");
        turnOnEmail("mail-late@example.com");
        // 준비 2. 일정을 요청으로 만들지 않고 DB 에 바로 넣어요.
        // 알릴 시각이 이미 지난 알림은 API 가 받지 않으므로(독립 리뷰 E3), 그 전에 만들어 둔
        // 일정처럼 DB 에 바로 넣는 거예요. createSchedule 로 2020년 일정을 보내면 거절당해요.
        // new Schedule(...) 의 괄호 안은 순서대로 주인 회원 번호, 날짜(2020년 1월 10일),
        // 시작 시각(10:00), 끝 시각(null = 비어 있음), 제목, 몇 분 전에 알릴지(10),
        // 나만 보기 여부(false = 아님)예요.
        scheduleRepository.save(new Schedule(userIdOf(on), LocalDate.of(2020, 1, 10), LocalTime.of(10, 0), null,
                "이미 시작한 일정", 10, false));

        // 실행. "지금은 2020년 1월 10일 09시 55분"이라고 하고 알림 작업을 돌려요.
        // 알릴 시각(09:50)은 지났고 시작 시각(10:00)은 아직이라, 늦게라도 알릴 일정이에요.
        reminderService.sendDueReminders(LocalDateTime.of(2020, 1, 10, 9, 55));

        // 확인 1. 화면 안 알림은 생겼어요. 작업이 시작한 시각(09:55)에는 아직 시작 전이었으니까요.
        assertThat(notificationRepository.findTop30ByUserIdOrderByIdDesc(userIdOf(on))).hasSize(1);
        // 확인 2. 메일은 한 통도 없어요. 보내기 직전에 진짜 시계를 다시 봤더니 2020년 1월 10일
        // 10:00 은 이미 지났기 때문이에요. isEmpty() 는 "목록이 비어 있어야 한다"는 확인이에요.
        assertThat(fakeMailSender.sent).isEmpty();
    }

    @Test
    void failedMailRetriesWithoutDuplicatingTheNotification() throws Exception {
        // 준비 1. 사람을 한 명 만들고 이메일 알림을 켜요.
        MockHttpSession on = TestAccounts.surveyed(mvc, "mail-fail@example.com", "실패", "STUDENT", "SOLO");
        turnOnEmail("mail-fail@example.com");
        // 준비 2. 2032년 2월 10일 09:00 일정을 10분 전 알림과 함께 만들어요.
        createSchedule(on, "2032-02-10", "09:00", "병원");
        // 준비 3. 가짜 발송기가 메일을 받으면 예외를 던지게 스위치를 켜요.
        // 메일 서버가 거절하거나 연결이 안 되는 상황을 흉내 내는 거예요.
        fakeMailSender.fail = true;

        // 실행 1. "지금은 08시 50분"이라고 하고 알림 작업을 돌려요. 메일 보내기는 실패해요.
        // 이 줄에서 테스트가 멈추지 않는 것 자체가 "예외를 받아서 넘어간다"는 확인이에요.
        reminderService.sendDueReminders(LocalDateTime.of(2032, 2, 10, 8, 50));
        // 확인 1. 메일은 실패했지만 화면 안 알림은 1개 남아 있어요.
        assertThat(notificationRepository.findTop30ByUserIdOrderByIdDesc(userIdOf(on))).hasSize(1);

        // 실행 2. 메일 서버가 돌아와도 같은 알림 메일을 다시 보내지 않아요.
        // 스위치를 꺼서 메일 서버가 돌아온 것처럼 만들고, 1분 뒤(08:51)라고 하고 다시 돌려요.
        // 이 일정에는 첫 차례에 이미 "처리했다"는 표시가 남아서 알릴 일정으로 다시 잡히지 않아요.
        fakeMailSender.fail = false;
        LocalDateTime retry = LocalDateTime.of(2032, 2, 10, 8, 51);
        reminderService.sendDueReminders(retry.minusSeconds(1));
        assertThat(fakeMailSender.sent).isEmpty();
        reminderService.sendDueReminders(retry);
        reminderService.sendDueReminders(retry.plusMinutes(1));
        assertThat(fakeMailSender.sent).hasSize(1);
        assertThat(notificationRepository.findTop30ByUserIdOrderByIdDesc(userIdOf(on))).singleElement()
                .satisfies(n -> {
                    assertThat(n.mailState()).isEqualTo(Notification.MailState.SENT);
                    assertThat(n.mailAttempts()).isEqualTo(2);
                });
    }

    @Autowired
    private TaskReminderService taskReminders;

    @Autowired
    private TaskRepository tasks;

    @Test
    void taskRetriesStopAfterFiveAttempts() throws Exception {
        String email = "mail-task@example.com";
        long id = userIdOf(TestAccounts.surveyed(mvc, email, "마감", "STUDENT", "SOLO"));
        turnOnEmail(email);
        LocalDateTime now = LocalDateTime.of(2032, 3, 10, 9, 0);
        tasks.save(new Task(id, "task-mail", "list-mail", "제안서", "", now.toLocalDate(),
                "focus", 1.0, false, false, 1700000000L, "[]"));
        fakeMailSender.fail = true;
        for (int minute : new int[]{0, 1, 3, 7, 15}) {
            taskReminders.sendDueTaskReminders(now.plusMinutes(minute));
        }
        fakeMailSender.fail = false;
        taskReminders.sendDueTaskReminders(now.plusHours(1));
        assertThat(fakeMailSender.sent).isEmpty();
        assertThat(notificationRepository.findTop30ByUserIdOrderByIdDesc(id)).singleElement()
                .satisfies(n -> {
                    assertThat(n.mailState()).isEqualTo(Notification.MailState.FAILED);
                    assertThat(n.mailAttempts()).isEqualTo(5);
                });
    }

    @Test
    void optingOutCancelsRetry() throws Exception {
        String email = "mail-cancel@example.com";
        var session = TestAccounts.surveyed(mvc, email, "취소", "STUDENT", "SOLO");
        turnOnEmail(email);
        createSchedule(session, "2032-02-11", "09:00", "회의");
        LocalDateTime now = LocalDateTime.of(2032, 2, 11, 8, 50);
        fakeMailSender.fail = true;
        reminderService.sendDueReminders(now);
        fakeMailSender.fail = false;
        User user = userRepository.findByEmail(email).orElseThrow();
        user.changeEmailNotify(false);
        userRepository.save(user);
        reminderService.sendDueReminders(now.plusMinutes(1));
        assertThat(fakeMailSender.sent).isEmpty();
        assertThat(notificationRepository.findTop30ByUserIdOrderByIdDesc(user.getId()))
                .extracting(Notification::mailState).containsExactly(Notification.MailState.CANCELLED);
    }

    @Test
    void interruptedAttemptCanBeReclaimedOnlyAfterLeaseExpires() {
        LocalDateTime now = LocalDateTime.of(2032, 2, 11, 8, 50);
        Notification item = new Notification(1L, 1L, "회의", now);
        item.queueMail(null);
        assertThat(item.claim(now)).isTrue();
        assertThat(item.claim(now.plusMinutes(4))).isFalse();
        assertThat(item.claim(now.plusMinutes(5))).isTrue();
        item.finish(1, Notification.MailState.RETRY, now.plusMinutes(5));
        assertThat(item.mailState()).isEqualTo(Notification.MailState.SENDING);
    }
}
