// 이 파일 한눈에 보기: ScheduleEditForm.tsx
// [어느 화면인가요]
// 기존 CalendarPage 의 일정 목록에서 "고치기"를 눌렀을 때 한 줄 대신 보이는 입력 칸이에요.
// 현재 주 화면의 일정 편집은 PlannerApp 과 ui/components/EventModal.tsx 에서 처리해요.
//
// [저장 흐름]
// ScheduleList 에서 원본을 받음 → 수정 중인 값만 여기 보관 → submit → 바깥의 onSave → 서버.
// 예를 들어 12월 1일 22시부터 3일 07시까지인 일정을 고치다가 종료일만 지우면 2일 07시로 줄여 보내요.

// useState 는 React 가 화면을 다시 그려도 쓴 값을 기억해요. addDays 는 밤을 넘기는 일정의 다음 날을 구해요.
import { useState } from 'react'
import { addDays } from './dates'
import { letterLimit } from './letters'
import { EndDateField, PrivateCheck, RemindSelect, TITLE_MAX, type ScheduleEditValues } from './ScheduleFields'
import type { Schedule } from './types'

// Props 는 바깥 화면이 건넨 일정과 버튼 동작이에요. 저장과 취소는 이 파일 밖에서 실제 처리를 정해요.
type Props = {
  schedule: Schedule
  busy: boolean // 저장하는 동안 true. 입력과 버튼을 막는다
  // Promise<boolean> 은 기다렸다가 성공 여부를 참·거짓으로 전달받는다는 뜻이에요.
  onSave: (values: ScheduleEditValues) => Promise<boolean> // 저장에 성공하면 true (이 칸이 닫힌다)
  onCancel: () => void
}

// 일정 고치기 칸. 일정 목록의 그 줄이 이 칸으로 바뀐다
function ScheduleEditForm({ schedule, busy, onSave, onCancel }: Props) {
  // useState 의 첫 값은 지금 보이는 값, 두 번째는 고칠 함수예요. 처음 열면 저장된 일정 내용으로 시작해요.
  const [date, setDate] = useState(schedule.date)
  // ?? 뒤의 빈 글자는 값이 없는 날짜와 시각을 입력 칸에서 공백으로 보이게 해요.
  const [endDate, setEndDate] = useState(schedule.endDate ?? '')
  const [startTime, setStartTime] = useState(schedule.startTime)
  const [endTime, setEndTime] = useState(schedule.endTime ?? '')
  const [title, setTitle] = useState(schedule.title)
  const [remind, setRemind] = useState(schedule.remindMinutes)
  const [privateToMe, setPrivateToMe] = useState(schedule.privateToMe)
  // revision 은 편집 중에 바꾸면 안 되므로 읽을 값만 받아요. 예를 들어 3번 상태로 열고 다른 탭이 4번으로 바꾸면
  // 서버가 3번에서 시작한 저장을 거절해 다른 탭의 수정을 덮어쓰지 않아요.
  // 이 칸을 열 때의 판 번호. 칸의 값이 이 판에서 시작했다는 표시로 같이 보낸다.
  // 그사이 다른 탭·다른 기기에서 이 일정을 고쳤으면 서버의 판 번호가 달라서 저장되지 않는다(409)
  const [revision] = useState(schedule.revision)

  // submit 은 저장 버튼이나 양식 제출에서 불려요. preventDefault 는 브라우저가 페이지를 새로 여는 걸 막아요.
  async function submit(event: { preventDefault: () => void }) {
    event.preventDefault()
    // 구형 클라이언트를 위해 서버는 null이면 원래 기간을 보존한다. 기간을 직접 비운 경우만
    // 보통 일정의 종료일(당일 또는 다음 날)을 명시해 줄여 저장한다.
    // 날짜와 종료 시각이 있고 그 시각이 시작보다 이르면 하루를 더해요. 22:00 뒤 07:00은 다음 날 아침이에요.
    const defaultEnd = date && endTime && endTime < startTime ? addDays(date, 1) : date
    // 직접 고른 종료일이 가장 먼저예요. 비워 둔 경우 원래 종료일이 있었으면 계산한 날, 없었으면 null 이에요.
    const savedEndDate = endDate || (schedule.endDate ? defaultEnd : null)
    // await 로 저장 요청이 끝나길 기다려요. 원본의 변경 번호와 사용자가 입력한 새 값들을 한꺼번에 넘겨요.
    await onSave({ date, endDate: savedEndDate, startTime, endTime, title, remindMinutes: remind, privateToMe, revision })
  }

  // 아래 JSX 의 input 은 value 를 보여 주고 입력할 때 onChange 로 새 값을 기록해요.
  // 공통 선택 칸은 ScheduleFields 에서 가져와요. 저장은 submit, 취소는 type="button"이라 양식을 보내지 않아요.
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
