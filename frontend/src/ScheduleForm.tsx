import { useState } from 'react'
import { PrivateCheck, RemindSelect, type ScheduleValues } from './ScheduleFields'

type Props = {
  date: string // 고른 날짜 "2026-12-09". 이 날짜에 일정을 넣는다
  busy: boolean // 저장하는 동안 true. 입력과 버튼을 막는다
  hidden: boolean // 일정을 고치는 동안 true (칸을 숨기지만 입력한 값은 그대로 둔다)
  onAdd: (values: ScheduleValues) => Promise<boolean> // 저장에 성공하면 true
}

// 고른 날짜에 일정 넣기 칸. 입력한 값은 이 칸이 기억한다
function ScheduleForm({ date, busy, hidden, onAdd }: Props) {
  const [startTime, setStartTime] = useState('09:00')
  const [endTime, setEndTime] = useState('')
  const [title, setTitle] = useState('')
  // 알림: 시작 몇 분 전 (null = 알림 없음)
  const [remind, setRemind] = useState<number | null>(null)
  // "나만 보기": 팀원에게 제목 대신 "비공개 일정"과 시간만 보인다
  const [privateToMe, setPrivateToMe] = useState(false)

  async function submit(event: { preventDefault: () => void }) {
    event.preventDefault()
    const sentTitle = title
    const saved = await onAdd({ date, startTime, endTime, title, remindMinutes: remind, privateToMe })
    if (saved) {
      // 보낸 뒤에 새로 쓴 제목은 지우지 않는다 (보낸 제목 그대로일 때만 비운다)
      setTitle((now) => (now === sentTitle ? '' : now))
      setEndTime('')
    }
  }

  return (
    <form className="schedule-form" onSubmit={submit} noValidate hidden={hidden}>
      <div className="time-row">
        <label>
          시작
          <input type="time" value={startTime} disabled={busy} onChange={(event) => setStartTime(event.target.value)} />
        </label>
        <label>
          끝 (없어도 돼요, 시작보다 이르면 다음 날)
          <input type="time" value={endTime} disabled={busy} onChange={(event) => setEndTime(event.target.value)} />
        </label>
      </div>
      <label>
        제목
        <input
          type="text"
          value={title}
          maxLength={50}
          placeholder="예: 치과, 팀 회의"
          disabled={busy}
          onChange={(event) => setTitle(event.target.value)}
        />
      </label>
      <RemindSelect value={remind} onChange={setRemind} disabled={busy} />
      <PrivateCheck value={privateToMe} onChange={setPrivateToMe} disabled={busy} />
      <button type="submit" className="btn-primary" disabled={busy}>
        일정 추가
      </button>
    </form>
  )
}

export default ScheduleForm
