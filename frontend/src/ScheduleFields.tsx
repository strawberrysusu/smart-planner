import { setAllDay, type AddFormValues, type AddSent } from './addForm'
import { letterLimit } from './letters'
import { REMIND_CHOICES } from './reminders'
import './ScheduleFields.css'

// 일정 제목의 최대 글자 수 (서버 CalendarController 의 검사와 같은 50자, 이모지·𠮷 도 한 글자).
// 추가 칸과 고치기 칸이 letters.ts 의 letterLimit 으로 이 수만큼만 받는다 (HTML maxLength 는 이모지를 2로 세서 쓰지 않는다)
export const TITLE_MAX = 50
const LOCATION_MAX = 100
const MEMO_MAX = 500

// 일정을 만들거나 고칠 때 서버에 보내는 값 (일정 추가 칸과 고치기 칸이 같이 쓴다)
export type ScheduleValues = AddSent

// 고칠 때 보내는 값: 위의 값 + 고치기 칸을 열 때 받은 판 번호
export type ScheduleEditValues = ScheduleValues & { revision: number }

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

type ScheduleFieldsProps = {
  values: AddFormValues
  onChange: (values: AddFormValues) => void
  busy: boolean
}

export function ScheduleFields({ values, onChange, busy }: ScheduleFieldsProps) {
  return (
    <>
      <label className="check">
        <input
          type="checkbox"
          checked={values.allDay}
          disabled={busy}
          onChange={(event) => onChange(setAllDay(values, event.target.checked))}
        />
        종일
      </label>
      <div className="time-row">
        <label>
          시작
          <input
            type="time"
            value={values.allDay ? '' : values.startTime}
            disabled={busy || values.allDay}
            onChange={(event) => onChange({ ...values, startTime: event.target.value })}
          />
        </label>
        <label>
          끝 (없어도 돼요, 시작보다 이르면 다음 날)
          <input
            type="time"
            value={values.allDay ? '' : values.endTime}
            disabled={busy || values.allDay}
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
      <label>
        장소 (나만 보기 · 최대 {LOCATION_MAX}자)
        <input
          type="text"
          value={values.location}
          disabled={busy}
          {...letterLimit(values.location, LOCATION_MAX, (location) => onChange({ ...values, location }))}
        />
      </label>
      <label>
        메모 (나만 보기 · 최대 {MEMO_MAX}자)
        <textarea
          rows={3}
          value={values.memo}
          disabled={busy}
          {...letterLimit(values.memo, MEMO_MAX, (memo) => onChange({ ...values, memo }))}
        />
      </label>
      <RemindSelect
        value={values.allDay ? null : values.remindMinutes}
        onChange={(remindMinutes) => onChange({ ...values, remindMinutes })}
        disabled={busy || values.allDay}
      />
      <PrivateCheck value={values.privateToMe} onChange={(privateToMe) => onChange({ ...values, privateToMe })} disabled={busy} />
    </>
  )
}
