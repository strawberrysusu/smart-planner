// ====================================================================================
// 이 파일 한눈에 보기: PresetLabelSeeder.java
// ====================================================================================
// [한마디로]
// 서버가 켜질 때 "기본 라벨" 목록을 DB 에 한 번 채워 넣는 파일이에요.
// 식당으로 치면, 문을 열기 전에 창고 장부(preset_labels 표)에 기본 메뉴판을 적어 두는 일이에요.
//
// [왜 필요한가요]
// 사용자가 설문에서 "나는 대학생이에요" 같은 상황을 고르면, 그 상황에 맞는 라벨(달력 칸에
// 붙이는 색깔 이름표)을 미리 보여 줘야 해요. 그 재료가 이 표예요.
// 이 파일이 없으면 표가 비어 있어서 설문 화면에 고를 라벨이 하나도 나오지 않아요.
//
// [사이트에서 언제 실행되나요]
// 사용자가 무엇을 눌러서 도는 코드가 아니에요. 서버를 켤 때 한 번만 자동으로 돌아요.
//
// [앞뒤로 이어지는 파일]
// 스프링(서버가 켜질 때) → 이 파일의 run 메서드 → PresetLabelRepository(창고 담당) → DB
// 채워진 표는 survey 폴더의 SurveyService 와 settings 폴더의 SettingsService 가
// PresetLabelRepository 로 읽어서 써요. 한 줄의 모양은 PresetLabel.java 에 있어요.
//
// [이 파일에 나오는 낯선 말]
// - DB(데이터베이스): 데이터를 오래 보관하는 프로그램이에요. 서버를 껐다 켜도 내용이 남아요.
// - 표(table): DB 안의 엑셀 시트 한 장 같은 거예요. preset_labels 표에는 기본 라벨이 한 줄씩 있어요.
// - 리포지토리(Repository): DB 에서 꺼내고 넣는 일을 맡는 창고 담당이에요.
// - 주입(생성자 주입): 필요한 객체를 우리가 new 로 만들지 않고, 스프링이 생성자에 넣어 주는 것이에요.
// - @Component: "이 클래스의 객체를 스프링이 하나 만들어서 보관해 달라"는 이름표예요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 com.planner.label 폴더(패키지)에 있어요. 라벨에 관한 파일을 모아 둔 곳이에요.
package com.planner.label;

// [가져오기(import)]
// 다른 곳에 만들어져 있는 도구를 이 파일에서 쓰겠다고 알리는 줄들이에요.
// - List: 여러 개를 순서대로 담는 목록 (자바 기본 도구)
// - ApplicationArguments: 서버를 켤 때 함께 넘어온 값들을 담은 상자 (여기서는 쓰지 않아요)
// - ApplicationRunner: "서버가 다 켜지면 run 메서드를 한 번 실행해 달라"는 약속 목록
// - Component: 위에서 설명한 @Component 이름표
import java.util.List;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

// 서버가 켜질 때 한 번 실행되어, preset_labels 표가 비어 있으면 기본 라벨을 채워 넣는다.
// 표에 이미 줄이 있으면 아무것도 하지 않는다.
// 그래서 아래 목록을 고친 뒤 반영하려면 Workbench 에서 preset_labels 표를 비우고 서버를 다시 켜야 한다
//
// 쉽게 풀어 쓰면 이래요.
// - 켤 때마다 채우면 같은 라벨이 계속 겹쳐 쌓여요. 그래서 "표가 비어 있을 때만" 채워요.
// - 그 때문에 아래 목록의 글자를 고쳐도 이미 채워진 표는 바뀌지 않아요.
//   고친 내용을 반영하려면 Workbench(DB 를 눈으로 보고 만지는 프로그램)에서
//   preset_labels 표의 줄을 모두 지우고, 서버를 다시 켜면 돼요.
//
// @Component 는 스프링이 이 클래스의 객체를 하나 만들어 보관하게 하는 이름표예요.
// 이 이름표가 있어야 스프링이 이 파일을 알아보고, 서버를 켤 때 run 을 불러 줘요.
//
// (문법) implements ApplicationRunner 는 "서버가 다 켜진 뒤에 할 일(run)을 이 클래스가 맡겠다"는
// 약속이에요. 약속한 이상 run 메서드를 꼭 만들어야 해요.
@Component
public class PresetLabelSeeder implements ApplicationRunner {

    // 기본 라벨 표(preset_labels)를 맡는 창고 담당이에요.
    // 표에 줄이 몇 개 있는지 세고, 새 줄을 적어 넣을 때 써요.
    // (문법) private 은 이 클래스 안에서만 쓸 수 있다는 뜻, final 은 한 번 정하면 바꿀 수 없다는 뜻이에요.
    private final PresetLabelRepository presetLabelRepository;

    // 생성자예요. 이 객체를 만들 때 스프링이 창고 담당을 찾아서 여기에 넣어 줘요(주입).
    // 받은 것을 위의 칸에 보관해 두고, 아래 run 에서 꺼내 써요.
    public PresetLabelSeeder(PresetLabelRepository presetLabelRepository) {
        this.presetLabelRepository = presetLabelRepository;
    }

    // ------------------------------------------------------------------------------
    // run: 기본 라벨 채워 넣기
    // ------------------------------------------------------------------------------
    // [하는 일] preset_labels 표가 비어 있으면 상황 네 가지의 기본 라벨 21개를 넣어요.
    // [언제 불리나요] 서버가 켜질 때 스프링이 한 번 불러요. 우리 코드가 직접 부르지 않아요.
    // [받는 것] args = 서버를 켤 때 넘어온 값들. 이 파일에서는 쓰지 않아요.
    // [돌려주는 것] 없어요. 표에 줄을 적어 넣는 것이 이 메서드의 결과예요.
    //
    // @Override 는 "약속(ApplicationRunner)에 적힌 메서드를 내가 채운다"는 표시예요.
    @Override
    public void run(ApplicationArguments args) {
        // 1단계. 표에 이미 줄이 있는지 세어 봐요.
        // 한 줄이라도 있으면 이전에 채운 것이니, 아무것도 하지 않고 여기서 끝내요(return).
        // (문법) if (조건) { ... } 는 조건이 맞을 때만 안의 코드를 실행해요.
        // return 은 "이 메서드를 여기서 끝낸다"예요.
        if (presetLabelRepository.count() > 0) {
            return;
        }

        // 2단계. 표가 비어 있으니 아래 목록을 한꺼번에 적어 넣어요(saveAll).
        // List.of(...) 는 안에 적은 것들을 목록 하나로 묶어 줘요.
        // new PresetLabel(상황, 이름, 색, 순서) 는 표의 한 줄에 해당하는 카드를 만들어요.
        // - 상황: 어느 상황의 라벨인지. SHIFT_WORKER 처럼 영어로 적어요.
        //   (user 폴더의 Situation 에 적힌 영어 이름과 같아야 읽어 갈 때 찾을 수 있어요.)
        // - 이름: 달력 칸에 보이는 글자예요.
        // - 색: blue, purple 같은 색 이름이에요. 실제 색은 화면 코드가 정해요.
        // - 순서: 작은 숫자가 앞에 보여요. 상황마다 1번부터 시작해요.
        presetLabelRepository.saveAll(List.of(
                // 교대 근무
                new PresetLabel("SHIFT_WORKER", "데이", "blue", 1),
                new PresetLabel("SHIFT_WORKER", "이브닝", "purple", 2),
                new PresetLabel("SHIFT_WORKER", "나이트", "green", 3),
                // 아래 세 줄도 같은 모양이에요. 이름, 색, 순서만 달라요.
                new PresetLabel("SHIFT_WORKER", "오프", "orange", 4),
                new PresetLabel("SHIFT_WORKER", "휴가", "teal", 5),
                new PresetLabel("SHIFT_WORKER", "교육", "yellow", 6),
                // 대학생
                new PresetLabel("STUDENT", "수업", "blue", 1),
                new PresetLabel("STUDENT", "과제", "purple", 2),
                new PresetLabel("STUDENT", "시험", "orange", 3),
                new PresetLabel("STUDENT", "알바", "green", 4),
                new PresetLabel("STUDENT", "휴일", "gray", 5),
                // 직장인
                new PresetLabel("OFFICE_WORKER", "출근", "blue", 1),
                new PresetLabel("OFFICE_WORKER", "재택", "teal", 2),
                new PresetLabel("OFFICE_WORKER", "회의", "purple", 3),
                new PresetLabel("OFFICE_WORKER", "출장", "orange", 4),
                new PresetLabel("OFFICE_WORKER", "휴가", "green", 5),
                // 취업 준비 중
                new PresetLabel("JOB_SEEKER", "면접", "blue", 1),
                new PresetLabel("JOB_SEEKER", "서류", "purple", 2),
                new PresetLabel("JOB_SEEKER", "스터디", "green", 3),
                new PresetLabel("JOB_SEEKER", "시험", "orange", 4),
                new PresetLabel("JOB_SEEKER", "휴일", "gray", 5)));
    }

}
