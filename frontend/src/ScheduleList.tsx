import { timeRange } from './dates'
import { remindText } from './reminders'
import ScheduleEditForm from './ScheduleEditForm'
import type { ScheduleEditValues } from './ScheduleFields'
import type { Schedule } from './types'

type Props = {
  schedules: Schedule[] // 고른 날짜의 일정들
  editingId: number | null // 고치고 있는 일정 번호 (없으면 null)
  busy: boolean // 저장하는 동안 true. 버튼을 막는다
  onEdit: (id: number) => void // "고치기"
  onCancelEdit: () => void
  onSave: (id: number, values: ScheduleEditValues) => Promise<boolean>
  onDelete: (schedule: Schedule) => void // "지우기" (화면이 받은 판 번호와 함께 지운다)
}

// 고른 날짜의 일정 목록. 고치고 있는 줄은 고치기 칸으로 바뀐다
function ScheduleList({ schedules, editingId, busy, onEdit, onCancelEdit, onSave, onDelete }: Props) {
  if (schedules.length === 0) {
    return <p className="sub small">이 날은 일정이 없어요.</p>
  }

  return (
    <ul className="schedule-list">
      {schedules.map((s) =>
        s.id === editingId ? (
          <li key={s.id} className="schedule-edit">
            <ScheduleEditForm
              schedule={s}
              busy={busy}
              onSave={(values) => onSave(s.id, values)}
              onCancel={onCancelEdit}
            />
          </li>
        ) : (
          <li key={s.id}>
            <span className="time">{timeRange(s)}</span>
            <span className="schedule-title">
              {s.title}
              {s.remindMinutes !== null && <span className="remind">알림 {remindText(s.remindMinutes)}</span>}
              {s.privateToMe && <span className="remind">나만 보기 (팀원에게는 비공개 일정)</span>}
            </span>
            <button
              type="button"
              className="text-button"
              disabled={busy}
              onClick={() => onEdit(s.id)}
              aria-label={`${s.title} 고치기`}
            >
              고치기
            </button>
            <button
              type="button"
              className="text-button danger"
              disabled={busy}
              onClick={() => onDelete(s)}
              aria-label={`${s.title} 지우기`}
            >
              지우기
            </button>
          </li>
        ),
      )}
    </ul>
  )
}

export default ScheduleList
