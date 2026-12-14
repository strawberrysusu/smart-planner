// 이 파일 한눈에 보기: ScheduleList.tsx
// 기존 CalendarPage 에서 한 날짜에 보일 일정 목록을 그려요. 현재 PlannerApp 의 달력 보기는 ui/components 안에 있어요.
// 예를 들어 밤 10시부터 다음 날 아침 7시까지 이어지는 일정은 양쪽 날짜에서 같은 번호로 보여요.
// 이 화면에서 "고치기"를 누르면 해당 줄이 ScheduleEditForm 으로 바뀌고, 저장이나 삭제는 바깥 화면에 맡겨요.

// 날짜와 알림을 사람이 읽을 말로 바꾸는 함수를 가져와요. DayEntry 는 화면에 보여 줄 항목 한 건의 모양이에요.
import { CONTINUED_FROM, koreanDate, timeRange, type DayEntry } from './dates'
import { remindText } from './reminders'
import ScheduleEditForm from './ScheduleEditForm'
import type { ScheduleEditValues } from './ScheduleFields'
import type { Schedule } from './types'

// Props 는 부모 화면에서 받아야 하는 값과 동작이에요. [] 는 한 건이 아닌 여러 건을 차례로 담은 배열이에요.
type Props = {
  // 고른 날짜에 보이는 일정들 (dates.ts 의 schedulesOn). continued = 앞선 날짜에 시작해서 이어지는 일정
  entries: DayEntry<Schedule>[]
  editingId: number | null // 고치고 있는 일정 번호 (없으면 null)
  busy: boolean // 저장하는 동안 true. 버튼을 막는다
  // 고치기에는 일정 번호를, 실제 저장에는 번호와 바꾼 값을 보내요. Promise<boolean> 은 나중에 성공 여부를 알려 줘요.
  onEdit: (id: number) => void // "고치기"
  onCancelEdit: () => void
  onSave: (id: number, values: ScheduleEditValues) => Promise<boolean>
  onDelete: (schedule: Schedule) => void // "지우기" (화면이 받은 판 번호와 함께 지운다)
}

// continued 는 이 날보다 먼저 시작했는지를 알려 줘요. 일정 자체를 복사해 새로 만들지 않아도 이어지는 표시를 그릴 수 있어요.
// 고른 날짜의 일정 목록. 고치고 있는 줄은 고치기 칸으로 바뀐다.
// 전날 밤에 시작한 일정(나이트 근무 22:00 ~ 07:00)은 다음 날 맨 위에 "(전날부터) ~ 07:00"으로 보인다 (독립 리뷰 E6).
// 같은 일정이라 여기서 고치거나 지워도 된다 (고치기 칸에는 시작한 날짜가 보인다)
function ScheduleList({ entries, editingId, busy, onEdit, onCancelEdit, onSave, onDelete }: Props) {
  // 목록 길이가 0이면 안내 문장만 돌려주고 아래 버튼과 목록을 그리지 않아요.
  if (entries.length === 0) {
    return <p className="sub small">이 날은 일정이 없어요.</p>
  }

  // 아래 JSX 의 map 은 목록에서 한 줄씩 꺼내요. { schedule: s, continued } 는 일정에 s 라는 짧은 이름을 붙여요.
  // 번호가 editingId 와 같으면 편집 칸을, 아니면 시작·끝과 제목을 그려요. key 로 각 줄을 구분해요.
  // 시작일에만 알림 문구를 붙여요. 나만 보기는 제목 옆에 표시해요. 버튼은 저장하는 동안 잠가요.
  // aria-label 에 일정 제목도 넣어 화면 읽기 도구가 여러 "고치기"를 구별할 수 있게 해요.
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
              // "(전날부터) ~ 07:00" (dates.ts 의 continuedRange 와 같은 글). 좁은 칸에서는 "(전날부터)"와 "~ 07:00" 사이에서만 줄을 바꾼다
              <span className="time">
                <span className="nowrap">{CONTINUED_FROM}</span> <span className="nowrap">~ {s.endTime}</span>
              </span>
            ) : (
              <span className="time">{timeRange(s)}</span>
            )}
            <span className="schedule-title">
              {s.title}
              {/* 이어지는 일정은 언제 시작했는지 알려 준다. 알림은 시작하는 날의 것이라 여기서는 보이지 않는다 */}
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
