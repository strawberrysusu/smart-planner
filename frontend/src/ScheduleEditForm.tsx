import { useState } from 'react'
import type { AddFormValues } from './addForm'
import { ScheduleFields, type ScheduleEditValues } from './ScheduleFields'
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
  const [values, setValues] = useState<AddFormValues>(() => ({
    startTime: schedule.startTime,
    endTime: schedule.endTime ?? '',
    title: schedule.title,
    remindMinutes: schedule.allDay ? null : schedule.remindMinutes,
    privateToMe: schedule.privateToMe,
    allDay: schedule.allDay,
    location: schedule.location ?? '',
    memo: schedule.memo ?? '',
  }))
  // 이 칸을 열 때의 판 번호. 칸의 값이 이 판에서 시작했다는 표시로 같이 보낸다.
  // 그사이 다른 탭·다른 기기에서 이 일정을 고쳤으면 서버의 판 번호가 달라서 저장되지 않는다(409)
  const [revision] = useState(schedule.revision)

  async function submit(event: { preventDefault: () => void }) {
    event.preventDefault()
    await onSave({ ...values, date, revision })
  }

  return (
    <form className="schedule-edit-form" onSubmit={submit} noValidate aria-label={`${schedule.title} 고치기`}>
      <label>
        날짜
        <input type="date" value={date} disabled={busy} onChange={(event) => setDate(event.target.value)} />
      </label>
      <ScheduleFields values={values} onChange={setValues} busy={busy} />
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
