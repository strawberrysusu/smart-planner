import { CONTINUED_FROM, koreanDate, timeRange, type DayEntry } from './dates'
import { remindText } from './reminders'
import ScheduleEditForm from './ScheduleEditForm'
import type { ScheduleEditValues } from './ScheduleFields'
import type { Schedule } from './types'

type Props = {
  // 고른 날짜에 보이는 일정들 (dates.ts 의 schedulesOn). continued = 전날 밤에 시작해 이날 새벽까지 이어지는 일정
  entries: DayEntry<Schedule>[]
  editingId: number | null // 고치고 있는 일정 번호 (없으면 null)
  busy: boolean // 저장하는 동안 true. 버튼을 막는다
  onEdit: (id: number) => void // "고치기"
  onCancelEdit: () => void
  onSave: (id: number, values: ScheduleEditValues) => Promise<boolean>
  onDelete: (schedule: Schedule) => void // "지우기" (화면이 받은 판 번호와 함께 지운다)
}

// 고른 날짜의 일정 목록. 고치고 있는 줄은 고치기 칸으로 바뀐다.
// 전날 밤에 시작한 일정(나이트 근무 22:00 ~ 07:00)은 다음 날 맨 위에 "(전날부터) ~ 07:00"으로 보인다 (독립 리뷰 E6).
// 같은 일정이라 여기서 고치거나 지워도 된다 (고치기 칸에는 시작한 날짜가 보인다)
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
            {continued ? (
              // "(전날부터) ~ 07:00" (dates.ts 의 continuedRange 와 같은 글). 좁은 칸에서는 "(전날부터)"와 "~ 07:00" 사이에서만 줄을 바꾼다
              <span className="time">
                <span className="nowrap">{CONTINUED_FROM}</span> <span className="nowrap">~ {s.endTime}</span>
              </span>
            ) : (
              <span className="time">{s.allDay ? '종일' : timeRange(s)}</span>
            )}
            <span className="schedule-title">
              {s.title}
              {s.location && <span className="schedule-detail">장소: {s.location}</span>}
              {s.memo && <span className="schedule-detail">메모: {s.memo}</span>}
              {/* 이어지는 일정은 언제 시작했는지 알려 준다. 알림은 시작하는 날의 것이라 여기서는 보이지 않는다 */}
              {continued && (
                <span className="remind">
                  {koreanDate(s.date)} {s.startTime}에 시작
                </span>
              )}
              {!continued && !s.allDay && s.remindMinutes !== null && <span className="remind">알림 {remindText(s.remindMinutes)}</span>}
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
