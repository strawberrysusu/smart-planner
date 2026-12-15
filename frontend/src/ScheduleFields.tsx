import { REMIND_CHOICES } from './reminders'

export const TITLE_MAX = 50

export type ScheduleValues = {
  date: string
  endDate?: string | null
  startTime: string
  endTime: string
  title: string
  remindMinutes: number | null
  privateToMe: boolean
}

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
