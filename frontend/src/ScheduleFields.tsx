import { REMIND_CHOICES } from './reminders'

// 일정 제목의 최대 글자 수 (서버 CalendarController 의 검사와 같은 50자, 이모지·𠮷 도 한 글자).
// 추가 칸과 고치기 칸이 letters.ts 의 letterLimit 으로 이 수만큼만 받는다 (HTML maxLength 는 이모지를 2로 세서 쓰지 않는다)
export const TITLE_MAX = 50

// 일정을 만들거나 고칠 때 서버에 보내는 값 (일정 추가 칸과 고치기 칸이 같이 쓴다)
export type ScheduleValues = {
  date: string
  endDate?: string | null
  startTime: string
  endTime: string
  title: string
  remindMinutes: number | null
  privateToMe: boolean
}

// 고칠 때 보내는 값: 위의 값 + 고치기 칸을 열 때 받은 판 번호
export type ScheduleEditValues = ScheduleValues & { revision: number }

export function EndDateField({ startDate, value, disabled, onChange }: {
  startDate: string; value: string; disabled: boolean; onChange: (value: string) => void
}) {
  return (
    <label>
      종료일 (여러 날 일정)
      <input type="date" min={startDate} value={value} disabled={disabled} onChange={(e) => onChange(e.target.value)} />
    </label>
  )
}

// 알림 고르기 (없음 / 5분 전 / ... / 하루 전)
type RemindSelectProps = {
  value: number | null
  onChange: (minutes: number | null) => void
  disabled: boolean
}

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

// "나만 보기" 체크 상자. 팀에 들어가 있을 때 팀원에게 이 일정의 제목을 숨긴다 (시간은 보인다)
type PrivateCheckProps = {
  value: boolean
  onChange: (on: boolean) => void
  disabled: boolean
}

export function PrivateCheck({ value, onChange, disabled }: PrivateCheckProps) {
  return (
    <label className="check">
      <input type="checkbox" checked={value} disabled={disabled} onChange={(event) => onChange(event.target.checked)} />
      나만 보기 (팀원에게는 제목 대신 "비공개 일정"과 시간만 보여요)
    </label>
  )
}
