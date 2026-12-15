import { CONTINUED_FROM, koreanDate, timeRange, type DayEntry } from './dates'
import { remindText } from './reminders'
import ScheduleEditForm from './ScheduleEditForm'
import type { ScheduleEditValues } from './ScheduleFields'
import type { Schedule } from './types'

type Props = {
  entries: DayEntry<Schedule>[]
  editingId: number | null
  busy: boolean
  onEdit: (id: number) => void
  onCancelEdit: () => void
  onSave: (id: number, values: ScheduleEditValues) => Promise<boolean>
  onDelete: (schedule: Schedule) => void
}

function ScheduleList({ entries, editingId, busy, onEdit, onCancelEdit, onSave, onDelete }: Props) {
  if (entries.length === 0) {
    return <p className="sub small">이 날은 일정이 없어요.</p>
  }

  return (
    <ul className="schedule-list">
      {entries.map(({ schedule: s, continued }) =>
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
          <li key={s.id} className={continued ? 'continued' : undefined}>
            {continued && !s.endDate ? (
              <span className="time">
                <span className="nowrap">{CONTINUED_FROM}</span> <span className="nowrap">~ {s.endTime}</span>
              </span>
            ) : (
              <span className="time">{timeRange(s)}</span>
            )}
            <span className="schedule-title">
              {s.title}
              {continued && !s.endDate && (
                <span className="remind">
                  {koreanDate(s.date)} {s.startTime}에 시작
                </span>
              )}
              {!continued && s.remindMinutes !== null && <span className="remind">알림 {remindText(s.remindMinutes)}</span>}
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
