import type { AddFormValues } from './addForm'
import { letterLimit } from './letters'
import { EndDateField, PrivateCheck, RemindSelect, TITLE_MAX } from './ScheduleFields'

type Props = {
  date: string
  values: AddFormValues
  onChange: (values: AddFormValues) => void
  error: string
  busy: boolean
  hidden: boolean
  onAdd: () => void
}

function ScheduleForm({ date, values, onChange, error, busy, hidden, onAdd }: Props) {
  function submit(event: { preventDefault: () => void }) {
    event.preventDefault()
    onAdd()
  }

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
