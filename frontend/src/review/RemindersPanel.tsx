// 이 파일 한눈에 보기: RemindersPanel.tsx
// [화면에서 찾아보기]
// 현재 달력의 "일정 도구 → 추가 알림"이에요. 예를 들어 기본 알림이 10분 전이라면
// 여기서 하루 전도 골라 두 시각에 각각 알림을 받을 수 있어요. 기본 알림 자체는 일정 수정에서 바꿔요.
//
// [체크하면 어디로 가나요]
// CalendarTools 에서 내 일정을 고름 → 이 파일의 toggle → api.ts → ExtraReminderController.
// 서버가 돌려준 최신 목록으로 체크 표시를 다시 그리고, 바깥 달력에도 변경을 알려요.

// import 는 다른 파일의 도구를 이 파일에서 쓰겠다는 말이에요. 분 단위 숫자와 한글 설명은 reminders.ts 에서 받아요.
import { useEffect, useRef, useState } from 'react'
import { api } from '../api'
import { REMIND_CHOICES, remindText } from '../reminders'
import { tr } from '../i18n'

// Props 는 바깥에서 건넨 값이에요. scheduleId 가 null 이면 아직 고른 일정이 없어요.
type Props = { scheduleId: number | null; onChanged: () => void }
type Settings = { primaryMinutes: number | null; extraMinutes: number[]; expiredMinutes?: number[] }

export function RemindersPanel({ scheduleId, onChanged }: Props) {
  if (scheduleId === null) return <section className="tools-panel">
    <p className="tools-empty">{tr('추가 알림을 설정할 저장된 일정을 먼저 선택하세요.')}</p>
  </section>
  // key 가 일정 번호라 다른 일정을 고르면 React 가 입력 상태를 새로 만들어요.
  // Isolate pending requests and UI state when switching schedules.
  return <SavedReminders key={scheduleId} id={scheduleId} onChanged={onChanged} />
}

// 이 안에서는 id 가 숫자로 확정돼요. onChanged 는 변경 후 바깥에서 실행할 함수예요.
function SavedReminders({ id, onChanged }: { id: number; onChanged: () => void }) {
  // useState 는 화면이 기억할 값과 바꿀 함수를 짝으로 줘요. null 은 아직 설정을 읽지 못한 상태예요.
  const [settings, setSettings] = useState<Settings | null>(null)
  const [pending, setPending] = useState<number | null>(null)
  const [message, setMessage] = useState('')
  const [error, setError] = useState('')
  // 다시 읽기 버튼은 attempt 를 올려요. alive 는 지금 이 화면이 열려 있는지 다시 그리지 않고 기억해요.
  const [attempt, setAttempt] = useState(0)
  const alive = useRef(false)
  // 예를 들어 일정 42번이면 주소 중간에 42를 넣어요. 이렇게 글 안에 값을 끼우는 기호가 달러와 중괄호예요.
  const url = `/api/schedules/${id}/extra-reminders`
  // useEffect 는 화면이 나타나거나 아래 [url, attempt] 중 하나가 바뀔 때 설정을 읽어요.
  useEffect(() => {
    let active = true
    alive.current = true
    void api<Settings>('GET', url).then(result => {
      // 이미 다른 조회를 시작했거나 화면이 사라졌으면 늦게 도착한 답은 버려요.
      if (!active) return
      if (result.ok && result.data) setSettings(result.data)
      else setError(result.message || tr('알림 설정을 불러오지 못했어요.'))
    })
    // 반환한 함수는 이전 작업을 정리해요. 조회와 저장 양쪽 모두 옛 화면에 결과를 붙이지 않도록 해요.
    return () => { active = false; alive.current = false }
  }, [url, attempt])

  // toggle 은 이미 체크된 추가 알림이면 DELETE 로 해제하고, 처음 고르면 PUT 으로 등록해요.
  async function toggle(minutes: number, selected: boolean) {
    setPending(minutes); setMessage(''); setError('')
    // 예를 들어 10분 전을 추가할 때는 주소 끝에 /10 을 붙여요. await 는 서버 답이 올 때까지 이 함수의 다음 줄을 기다려요.
    const result = await api<Settings>(selected ? 'DELETE' : 'PUT', `${url}/${minutes}`)
    if (!alive.current) return
    setPending(null)
    // 성공하면 서버가 알려 준 실제 상태로 교체하고, 실패하면 이유를 보여 줘요.
    if (result.ok && result.data) {
      setSettings(result.data)
      setMessage(selected ? tr('{0} 추가 알림을 해제했어요.', remindText(minutes)) : tr('{0} 추가 알림을 설정했어요.', remindText(minutes)))
      onChanged()
    } else setError(result.message || tr('알림 설정을 변경하지 못했어요.'))
  }
  return <section className="tools-panel">
    <p className="tools-hint">{tr('하루 전과 10분 전처럼 여러 시간을 선택하면 각각 알림함에서 알려드려요.')}</p>
    {settings && <>
      <div className="tools-summary">
        <span>{tr('일정의 기본 알림: ')}</span>
        <strong>{settings.primaryMinutes === null ? tr('없음') : remindText(settings.primaryMinutes)}</strong>
      </div>
      <fieldset className="reminder-times" disabled={pending !== null}>
        <legend>{tr('추가로 알릴 시간')}</legend>
        {REMIND_CHOICES.map(({ minutes, text }) => {
          // map 은 선택지마다 이 부분을 실행해요. "알림 없음"은 여러 개 고르는 칸에서 빼요.
          if (minutes === null) return null
          // 기본 알림과 추가 알림의 시각이 같을 수도 있어요. 둘 중 하나라도 있으면 체크해요.
          // 기본만 있으면 비활성화하고, 둘 다 있는 경우엔 추가 설정만 해제할 수 있게 해요.
          const extra = settings.extraMinutes.includes(minutes)
          const primary = minutes === settings.primaryMinutes
          const expired = !extra && !primary && settings.expiredMinutes?.includes(minutes)
          return <label key={minutes}>
            <input type="checkbox" checked={primary || (pending === minutes ? !extra : extra)}
              disabled={(primary && !extra) || expired} onChange={() => void toggle(minutes, extra)} />
            <span>{tr(text)}</span>
            {primary && <small>{extra ? tr(' (기본과 겹침: 추가 설정만 해제 가능)') : tr(' (기본 알림)')}</small>}
            {expired && <small>{tr('이미 지난 시각')}</small>}
            {pending === minutes && <small>{tr('저장 중…')}</small>}
          </label>
        })}
      </fieldset>
      <small className="tools-hint">{tr('기본 알림은 일정 수정에서 바꿀 수 있어요. 같은 시각에는 한 번만 알려드려요.')}</small>
    </>}
    <p role="status" aria-live="polite" className="tools-status">{pending !== null ? tr('저장 중…') : !settings && !error ? tr('불러오는 중…') : message}</p>
    {error && <div className="tools-error"><p role="alert">{error}</p><button type="button" className="tools-link" onClick={() => {
      // 실패 후 다시 읽기를 누르면 안내와 이전 값을 비우고 attempt 를 1 올려요.
      setError(''); setMessage(''); setSettings(null); setAttempt(n => n + 1)
    }}>{tr('설정 다시 불러오기')}</button></div>}
  </section>
}
