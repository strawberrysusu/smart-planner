// ====================================================================================
// 이 파일 한눈에 보기: SurveyService.java
// ====================================================================================
// [한마디로]
// 설문의 실제 규칙을 처리하는 주방이에요. 두 가지 일을 해요. 설문 화면에 보여 줄 상황 목록을 만들고,
// 설문 결과를 저장하면서 고른 상황의 기본 라벨을 그 사람의 "내 라벨"로 복사해 줘요.
//
// [왜 필요한가요]
// 컨트롤러(주문 받는 직원)는 주문서만 확인하고, DB 를 만지는 일은 주방이 해요.
// "설문은 처음 한 번만", "라벨은 한 번만 복사" 같은 규칙이 여기에 있어서, 이 파일이 없으면
// 설문을 두 번 보내거나 다른 탭에서 보낼 때 라벨이 중복되거나 값이 덮어씌워질 수 있어요.
//
// [사이트에서 언제 실행되나요]
// 설문 화면이 열릴 때(situationOptions)와 설문 저장을 누를 때(complete) SurveyController 가 불러요.
//
// [앞뒤로 이어지는 파일]
// SurveyController → 이 파일 → UserRepository(회원 줄), PresetLabelRepository(기본 라벨),
// LabelRepository(내 라벨)
//
// [이 파일에 나오는 낯선 말]
// - @Service: "이 클래스는 실제 규칙을 처리하는 곳"이라는 이름표예요.
// - 주입(생성자 주입): 필요한 객체를 우리가 new 로 만들지 않고, 스프링이 생성자에 넣어 주는 것이에요.
// - 리포지토리(Repository): 창고 담당이에요. DB 의 장부에서 꺼내 오고 적어 넣어요.
// - 트랜잭션(@Transactional): 여러 DB 작업을 한 묶음으로 만드는 거예요. 중간에 실패하면 전부 없던 일이 돼요.
// - null: "비어 있음"이에요. 아무것도 가리키지 않는 상태예요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 com.planner.survey 폴더(패키지)에 있어요. 가입 뒤 처음 보는 설문에 관한 것을 모아 둔 곳이에요.
package com.planner.survey;

import java.util.ArrayList;
import java.util.List;

// [가져오기(import)]
// 다른 곳에 만들어져 있는 도구를 이 파일에서 쓰겠다고 알리는 줄들이에요.
// - ArrayList: 목록을 만들어 하나씩 추가할 수 있게 해 주는 자바 기본 도구
// - Service: "이 클래스는 실제 규칙을 처리하는 곳"이라는 이름표(@Service)
// - Transactional: 여러 저장을 한 묶음으로 만드는 이름표(@Transactional)
// - Label, PresetLabel: 한 사람의 "내 라벨" 카드와, 상황마다 미리 정해 둔 "기본 라벨" 카드 (label 폴더)
// - UserRepository 등 Repository: DB 에서 꺼내고 넣는 창고 담당들
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.planner.label.Label;
import com.planner.label.LabelRepository;
import com.planner.label.PresetLabel;
import com.planner.label.PresetLabelRepository;
import com.planner.user.Situation;
import com.planner.user.UseType;
import com.planner.user.User;
import com.planner.user.UserRepository;

// 설문의 실제 일을 하는 곳.
//
// @Service: 스프링이 서버를 켤 때 이 클래스의 객체를 하나 만들어 보관해 둬요.
// 그래서 SurveyController 가 필요하다고 하면 스프링이 이 객체를 넣어 줘요.
@Service
public class SurveyService {

    // 회원 줄을 꺼내고 고치는 창고 담당이에요.
    private final UserRepository userRepository;
    // 상황마다 미리 정해 둔 기본 라벨을 꺼내는 창고 담당이에요.
    private final PresetLabelRepository presetLabelRepository;
    // 한 사람이 가진 "내 라벨"을 꺼내고 적어 넣는 창고 담당이에요.
    private final LabelRepository labelRepository;

    // 이 생성자는 스프링이 불러요. 필요한 창고 담당 세 명을 스프링이 만들어서 넣어 줘요(주입).
    public SurveyService(UserRepository userRepository, PresetLabelRepository presetLabelRepository,
            LabelRepository labelRepository) {
        this.userRepository = userRepository;
        this.presetLabelRepository = presetLabelRepository;
        this.labelRepository = labelRepository;
    }

    // ------------------------------------------------------------------------------
    // situationOptions: 설문에 보여 줄 상황 목록 만들기
    // ------------------------------------------------------------------------------
    // [하는 일] 고를 수 있는 상황마다 한국어 이름과 기본 라벨을 모아 목록으로 만들어요.
    // [언제 불리나요] SurveyController 의 options 가 설문 화면이 열릴 때 불러요.
    // [받는 것] 없어요.
    // [돌려주는 것] 상황 하나하나(SituationOption)의 목록. 상황이 네 개면 네 줄이에요.
    //
    // 설문 화면에 보여 줄 상황 목록. 상황마다 기본 라벨이 무엇인지도 같이 담는다
    public List<SurveyOptionsResponse.SituationOption> situationOptions() {
        // 결과를 담을 빈 목록을 만들어 둬요. 아래에서 상황마다 한 줄씩 채워요.
        List<SurveyOptionsResponse.SituationOption> options = new ArrayList<>();
        // Situation.values() 는 enum 에 적힌 네 가지 상황을 목록으로 돌려줘요. 하나씩 꺼내 아래를 되풀이해요.
        for (Situation situation : Situation.values()) {
            // 이 상황의 기본 라벨들을 담을 빈 목록이에요.
            List<SurveyOptionsResponse.PresetLabelView> labels = new ArrayList<>();
            // DB 에서 이 상황의 기본 라벨을 꺼내요. 메서드 이름대로 "상황이 같은 것을
            // 정렬 순서(sortOrder) 오름차순으로" 가져와요. 그래서 화면에 늘 같은 순서로 보여요.
            for (PresetLabel preset : presetLabelRepository.findBySituationOrderBySortOrderAsc(situation.name())) {
                // DB 카드(PresetLabel)에서 화면에 필요한 이름과 색만 뽑아 담아요.
                labels.add(new SurveyOptionsResponse.PresetLabelView(preset.getName(), preset.getColor()));
            }
            // 상황의 영어 이름(code), 한국어 이름(name), 기본 라벨들을 묶어 결과 목록에 추가해요.
            options.add(new SurveyOptionsResponse.SituationOption(situation.name(), situation.getKoreanName(), labels));
        }
        return options;
    }

    // ------------------------------------------------------------------------------
    // complete: 설문 결과 저장
    // ------------------------------------------------------------------------------
    // [하는 일] 회원의 상황과 쓰는 방식을 저장하고, 라벨이 아직 없으면 기본 라벨을 복사해 줘요.
    // [언제 불리나요] SurveyController 의 submit 이 설문 저장 요청을 받으면 불러요.
    // [받는 것] userId = 로그인한 회원 번호, situation = 고른 상황, useType = 고른 쓰는 방식
    // [돌려주는 것] 저장됐으면 갱신된 회원(User). 이미 설문을 마쳤으면 null (컨트롤러가 409 로 답해요).
    // [예로 따라가 보기]
    //   처음 설문하는 회원 7번이 STUDENT, SOLO 를 보냈다면
    //   1) 7번 회원 줄을 잠그고 읽어요. 아직 상황이 비어 있어요.
    //   2) 상황과 쓰는 방식을 적어 저장해요.
    //   3) 7번 회원의 라벨이 하나도 없어서, 대학생의 기본 라벨들을 7번의 "내 라벨"로 복사해요.
    //   4) 갱신된 회원을 돌려줘요. 같은 사람이 다시 보내면 1)에서 이미 채워져 있어 null 이 돌아가요.
    //
    // 설문 결과를 저장한다.
    // 이 회원에게 아직 라벨이 없으면, 고른 상황의 기본 라벨을 "내 라벨"로 복사해 준다.
    // @Transactional: 이 안의 저장은 전부 되거나 전부 안 된다. 중간에 실패하면 앞의 저장도 취소된다
    // 이미 설문을 마친 회원이면 아무것도 바꾸지 않고 null 을 돌려준다 (컨트롤러가 409 로 답한다).
    // 설문은 처음 한 번만이다. 다른 탭에 남아 있던 설문 화면이 나중에 저장해서 이미 고른 상황을 덮어쓰던 일을 막는다 (독립 리뷰 C5).
    // 상황과 쓰는 방식을 바꾸는 것은 설정 화면에서 한다
    @Transactional
    public User complete(Long userId, Situation situation, UseType useType) {
        // 1단계. 회원 줄을 잠그고 읽는다. 설문이 두 번 동시에 들어와도 라벨이 두 번 복사되지 않고, 둘째는 "이미 마침"이 된다.
        // 잠그는 동안 같은 회원 줄을 다른 요청이 읽으려 하면 기다려요. 번호가 없는 회원이면 예외가 나요.
        User user = userRepository.findByIdForUpdate(userId).orElseThrow();
        // 2단계. 상황과 쓰는 방식이 둘 다 이미 채워져 있으면 설문을 마친 사람이에요.
        // 아무것도 바꾸지 않고 null 을 돌려줘요. (문법) && 는 "그리고"예요. 양쪽이 모두 맞아야 전체가 맞아요.
        if (user.getSituation() != null && user.getUseType() != null) {
            return null;
        }
        // 3단계. 회원 카드에 고른 값을 적고 DB 에 저장해요.
        user.completeSurvey(situation, useType);
        userRepository.save(user);

        // 4단계. 이 회원의 라벨이 하나도 없을 때만 기본 라벨을 복사해요.
        // 이미 라벨이 있는 사람(예: 설정에서 먼저 만든 사람)의 라벨을 건드리지 않으려는 거예요.
        // (문법) ! 는 "아니다"예요. existsByUserId 는 "이 회원의 라벨이 있나"를 물어요.
        if (!labelRepository.existsByUserId(userId)) {
            // 고른 상황의 기본 라벨을 하나씩 꺼내서, 이 회원의 새 라벨 카드로 만들어 저장해요.
            // 이름, 색, 정렬 순서를 그대로 베껴 와요. 그다음부터는 이 회원의 것이라 마음대로 고칠 수 있어요.
            for (PresetLabel preset : presetLabelRepository.findBySituationOrderBySortOrderAsc(situation.name())) {
                labelRepository.save(new Label(userId, preset.getName(), preset.getColor(), preset.getSortOrder()));
            }
        }
        return user;
    }

}
