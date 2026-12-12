// 이 파일 한눈에 보기: ScheduleFields.tsx
// [무엇을 함께 쓰나요]
// 기존 개인 달력의 추가·편집 화면에서 종료일, 알림 시간, 나만 보기 칸을 공유해요.
// 현재 추천 화면 RecommendPage 도 PrivateCheck 를 가져다 써요. 주 달력의 편집 창은 ui/components/EventModal.tsx 예요.
//
// [예로 따라가기]
// "10분 전"을 고르면 브라우저가 주는 글자 "10"을 숫자 10으로 바꿔 onChange 에 넘겨요.
// 여기서 직접 서버에 저장하지 않아요. 바깥 화면이 나머지 입력과 합쳐 저장할 때 보내요.

// 알림의 분 숫자와 한글 문구는 reminders.ts 에 모아 두고 여러 화면이 같은 선택지를 써요.
import { REMIND_CHOICES } from './reminders'

// export const 는 다른 파일에서도 가져다 쓸 고정값을 선언하는 문법이에요.
// 일정 제목의 최대 글자 수 (서버 CalendarController 의 검사와 같은 50자, 이모지·𠮷 도 한 글자).
// 추가 칸과 고치기 칸이 letters.ts 의 letterLimit 으로 이 수만큼만 받는다 (HTML maxLength 는 이모지를 2로 세서 쓰지 않는다)
export const TITLE_MAX = 50

// type 은 입력 한 건의 칸과 자료 종류를 정해요. endDate? 는 칸이 생략될 수 있고 null 은 비어 있다는 뜻이에요.
// 일정을 만들거나 고칠 때 서버에 보내는 값 (일정 추가 칸과 고치기 칸이 같이 쓴다)
export type ScheduleValues = {
  date: string
  endDate?: string | null
  startTime: string
  endTime: string
  title: string
  // 알림은 분 단위 숫자 또는 없음이고, 공개 여부는 true 나 false 예요.
  remindMinutes: number | null
  privateToMe: boolean
}

// & 로 기존 입력 항목에 revision 을 더해요. 편집하던 사이에 남이 고친 내용을 덮어쓰지 않도록 붙이는 번호예요.
// 고칠 때 보내는 값: 위의 값 + 고치기 칸을 열 때 받은 판 번호
export type ScheduleEditValues = ScheduleValues & { revision: number }

// EndDateField 는 시작일보다 앞선 날짜를 선택하지 않도록 min 에 시작일을 넣어요.
export function EndDateField({ startDate, value, disabled, onChange }: {
  startDate: string; value: string; disabled: boolean; onChange: (value: string) => void
}) {
  // JSX 는 HTML 모양으로 화면을 적는 문법이에요. onChange 안의 e.target.value 에는 새로 고른 날짜가 들어 있어요.
  return (
    <label>
      종료일 (여러 날 일정)
      <input type="date" min={startDate} value={value} disabled={disabled} onChange={(e) => onChange(e.target.value)} />
    </label>
  )
}

// RemindSelectProps 는 알림을 고르는 화면 조각이 받을 값, 바꿀 방법, 잠금 여부예요.
// 알림 고르기 (없음 / 5분 전 / ... / 하루 전)
type RemindSelectProps = {
  value: number | null
  onChange: (minutes: number | null) => void
  disabled: boolean
}

// RemindSelect 는 목록의 각 항목을 map 으로 option 하나씩 만들어요. 빈 글자는 알림 없음으로 약속해요.
// 고른 값을 돌려줄 때 빈 글자부터 살펴요. 바로 Number 로 바꾸면 빈 글자가 숫자 0이 되어 뜻이 달라져요.
export function RemindSelect({ value, onChange, disabled }: RemindSelectProps) {
  return (
    <label>
      알림
      <select
        value={value === null ? '' : String(value)}
        disabled={disabled}
        onChange={(event) => onChange(event.target.value === '' ? null : Number(event.target.value))}
      >
        {REMIND_CHOICES.map((choice) => (
          <option key={choice.text} value={choice.minutes === null ? '' : String(choice.minutes)}>
            {choice.text}
          </option>
        ))}
      </select>
    </label>
  )
}

// 체크 여부는 글자 대신 boolean(참이나 거짓)으로 받아요. disabled 는 저장 중처럼 만지면 안 될 때 켜요.
// "나만 보기" 체크 상자. 팀에 들어가 있을 때 팀원에게 이 일정의 제목을 숨긴다 (시간은 보인다)
type PrivateCheckProps = {
  value: boolean
  onChange: (on: boolean) => void
  disabled: boolean
}

// PrivateCheck 는 입력 글자인 value 대신 체크 여부인 event.target.checked 를 읽어 바깥 함수에 알려요.
export function PrivateCheck({ value, onChange, disabled }: PrivateCheckProps) {
  return (
    <label className="check">
      <input type="checkbox" checked={value} disabled={disabled} onChange={(event) => onChange(event.target.checked)} />
      나만 보기 (팀원에게는 제목 대신 "비공개 일정"과 시간만 보여요)
    </label>
  )
}
