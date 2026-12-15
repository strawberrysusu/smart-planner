import { useState } from 'react'
import { addDays } from './dates'
import { letterLimit } from './letters'
import { EndDateField, PrivateCheck, RemindSelect, TITLE_MAX, type ScheduleEditValues } from './ScheduleFields'
import type { Schedule } from './types'

type Props = {
  schedule: Schedule
  busy: boolean
  onSave: (values: ScheduleEditValues) => Promise<boolean>
  onCancel: () => void
}

function ScheduleEditForm({ schedule, busy, onSave, onCancel }: Props) {
  const [date, setDate] = useState(schedule.date)
  const [endDate, setEndDate] = useState(schedule.endDate ?? '')
  const [startTime, setStartTime] = useState(schedule.startTime)
  const [endTime, setEndTime] = useState(schedule.endTime ?? '')
  const [title, setTitle] = useState(schedule.title)
  const [remind, setRemind] = useState(schedule.remindMinutes)
  const [privateToMe, setPrivateToMe] = useState(schedule.privateToMe)
  const [revision] = useState(schedule.revision)

  async function submit(event: { preventDefault: () => void }) {
    event.preventDefault()
    const defaultEnd = date && endTime && endTime < startTime ? addDays(date, 1) : date
    const savedEndDate = endDate || (schedule.endDate ? defaultEnd : null)
    await onSave({ date, endDate: savedEndDate, startTime, endTime, title, remindMinutes: remind, privateToMe, revision })
  }

  return (
    <form className="schedule-edit-form" onSubmit={submit} noValidate aria-label={`${schedule.title} 고치기`}>
      <label>
        시작일
        <input type="date" value={date} disabled={busy} onChange={(event) => setDate(event.target.value)} />
      </label>
      <EndDateField startDate={date} value={endDate} disabled={busy} onChange={setEndDate} />
      <div className="time-row">
        <label>
          시작
          <input type="time" value={startTime} disabled={busy} onChange={(event) => setStartTime(event.target.value)} />
        </label>
        <label>
          끝 (여러 날 일정은 필수)
          <input type="time" value={endTime} disabled={busy} onChange={(event) => setEndTime(event.target.value)} />
        </label>
      </div>
      <label>
        제목
        <input type="text" value={title} disabled={busy} {...letterLimit(title, TITLE_MAX, setTitle)} />
      </label>
      <RemindSelect value={remind} onChange={setRemind} disabled={busy} />
      <PrivateCheck value={privateToMe} onChange={setPrivateToMe} disabled={busy} />
      <div className="button-row">
        <button type="submit" className="btn-primary" disabled={busy}>
          저장
        </button>
        <button type="button" className="btn-secondary" disabled={busy} onClick={onCancel}>
          취소
        </button>
      </div>
    </form>
  )
}

export default ScheduleEditForm
