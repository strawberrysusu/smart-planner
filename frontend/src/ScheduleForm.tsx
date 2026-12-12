// 이 파일 한눈에 보기: ScheduleForm.tsx
// 기존 개인 달력 CalendarPage 의 새 일정 입력 칸이에요. 현재 주 달력의 일정 추가는 PlannerApp 과 EventModal 에서 찾아요.
// 예를 들어 제목에 "치과"를 쓰고 알림을 고르면, 입력할 때마다 바깥 CalendarPage 가 초안을 기억해요.
// "일정 추가"를 눌러야 onAdd 를 통해 서버에 저장하는 단계로 넘어가요.

// import type 으로 입력값의 모양을 받아요. 실제 글자 검사와 공통 입력 칸은 아래 두 줄에서 받아요.
import type { AddFormValues } from './addForm'
import { letterLimit } from './letters'
import { EndDateField, PrivateCheck, RemindSelect, TITLE_MAX } from './ScheduleFields'

// Props 는 이 화면 조각을 쓸 때 필요한 재료예요. date 는 달력에서 고른 날, values 는 직접 입력하던 내용이에요.
type Props = {
  date: string
  values: AddFormValues // 쓰고 있는 값 (CalendarPage 가 쥐고 있다)
  // onChange 는 바뀐 입력 한 묶음을 건네줄 함수예요. void 는 실행한 뒤 돌려받을 값이 필요 없다는 뜻이에요.
  onChange: (values: AddFormValues) => void
  error: string // 추가하다 실패한 까닭. 칸 바로 아래(버튼 위)에 보인다 (빈 글자 = 없음)
  busy: boolean // 저장하는 동안 true. 입력과 버튼을 막는다
  hidden: boolean // 일정을 고치는 동안 true (칸을 숨기지만 입력한 값은 그대로 둔다)
  onAdd: () => void
}

// 다른 일정을 고칠 때 입력 칸을 잠시 감춰도 기존 제목은 보관해요. busy 는 저장 중이라 입력을 막는 상태예요.
// 고른 날짜에 일정 넣기 칸. 값은 CalendarPage 가 쥐고 있어서, 달력을 다시 받아 와도(다른 탭에서 라벨이 지워진 것을 알았을 때 등)
// 쓰던 제목이 사라지지 않는다. 예전에는 이 칸이 값을 쥐고 있어서 달력을 다시 그릴 때 같이 지워졌다 (Codex 3차 3번)
function ScheduleForm({ date, values, onChange, error, busy, hidden, onAdd }: Props) {
  // submit 은 양식의 전송 동작이에요. 브라우저가 기본 방식으로 페이지를 옮기는 걸 막고 onAdd 를 불러요.
  function submit(event: { preventDefault: () => void }) {
    event.preventDefault()
    onAdd()
  }

  // 아래는 JSX 예요. value 는 현재 칸에 보이는 값, onChange 는 입력했을 때 새 값을 전하는 동작이에요.
  // 예를 들어 { ...values, startTime: event.target.value }는 나머지 입력을 모두 복사하고 시작 시각만 바꿔요.
  // 종료일이 없을 때는 빈칸으로 보여요. 제목은 letterLimit 이 글자 수를 확인하고 바깥에 넘겨요.
  // 추가에 실패하면 저장 버튼 근처에 오류 문장을 표시해요. role="alert" 는 화면 읽기 도구에도 알려 줘요.
  return (
    <form className="schedule-form" onSubmit={submit} noValidate hidden={hidden}>
      <EndDateField startDate={date} value={values.endDate ?? ''} disabled={busy}
        onChange={(endDate) => onChange({ ...values, endDate: endDate || undefined })} />
      <div className="time-row">
        <label>
          시작
          <input
            type="time"
            value={values.startTime}
            disabled={busy}
            onChange={(event) => onChange({ ...values, startTime: event.target.value })}
          />
        </label>
        <label>
          끝 (여러 날 일정은 필수, 종료일 없이 시작보다 이르면 다음 날)
          <input
            type="time"
            value={values.endTime}
            disabled={busy}
            onChange={(event) => onChange({ ...values, endTime: event.target.value })}
          />
        </label>
      </div>
      <label>
        제목
        {/* 50자까지 (서버와 같은 셈: 이모지·𠮷 도 한 글자, letters.ts 의 letterLimit) */}
        <input
          type="text"
          value={values.title}
          placeholder="예: 치과, 팀 회의"
          disabled={busy}
          {...letterLimit(values.title, TITLE_MAX, (title) => onChange({ ...values, title }))}
        />
      </label>
      <RemindSelect
        value={values.remindMinutes}
        onChange={(remindMinutes) => onChange({ ...values, remindMinutes })}
        disabled={busy}
      />
      <PrivateCheck value={values.privateToMe} onChange={(privateToMe) => onChange({ ...values, privateToMe })} disabled={busy} />
      {/* 추가하다 실패한 까닭은 이 칸 바로 아래에 보인다. 예전에는 일정 목록 위에 떠서, 휴대폰에서는 화면 밖이라 보이지 않았다 (독립 리뷰 C11) */}
      {error !== '' && (
        <p className="error" role="alert">
          {error}
        </p>
      )}
      <button type="submit" className="btn-primary" disabled={busy}>
        일정 추가
      </button>
    </form>
  )
}

export default ScheduleForm
