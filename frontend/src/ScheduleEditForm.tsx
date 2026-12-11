import { useState } from 'react'
import { addDays } from './dates'
import { letterLimit } from './letters'
import { EndDateField, PrivateCheck, RemindSelect, TITLE_MAX, type ScheduleEditValues } from './ScheduleFields'
import type { Schedule } from './types'

type Props = {
  schedule: Schedule
  busy: boolean // 저장하는 동안 true. 입력과 버튼을 막는다
  onSave: (values: ScheduleEditValues) => Promise<boolean> // 저장에 성공하면 true (이 칸이 닫힌다)
  onCancel: () => void
}

// 일정 고치기 칸. 일정 목록의 그 줄이 이 칸으로 바뀐다
function ScheduleEditForm({ schedule, busy, onSave, onCancel }: Props) {
  const [date, setDate] = useState(schedule.date)
  const [endDate, setEndDate] = useState(schedule.endDate ?? '')
  const [startTime, setStartTime] = useState(schedule.startTime)
  const [endTime, setEndTime] = useState(schedule.endTime ?? '')
  const [title, setTitle] = useState(schedule.title)
  const [remind, setRemind] = useState(schedule.remindMinutes)
  const [privateToMe, setPrivateToMe] = useState(schedule.privateToMe)
  // 이 칸을 열 때의 판 번호. 칸의 값이 이 판에서 시작했다는 표시로 같이 보낸다.
  // 그사이 다른 탭·다른 기기에서 이 일정을 고쳤으면 서버의 판 번호가 달라서 저장되지 않는다(409)
  const [revision] = useState(schedule.revision)

  async function submit(event: { preventDefault: () => void }) {
    event.preventDefault()
    // 구형 클라이언트를 위해 서버는 null이면 원래 기간을 보존한다. 기간을 직접 비운 경우만
    // 보통 일정의 종료일(당일 또는 다음 날)을 명시해 줄여 저장한다.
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
