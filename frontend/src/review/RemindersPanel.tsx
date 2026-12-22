import { useEffect, useRef, useState } from 'react'
import { api } from '../api'
import { REMIND_CHOICES, remindText } from '../reminders'
import { tr } from '../i18n'

type Props = { scheduleId: number | null; onChanged: () => void; noEvents?: boolean }
type Settings = { primaryMinutes: number | null; extraMinutes: number[]; expiredMinutes?: number[] }

export function RemindersPanel({ scheduleId, onChanged, noEvents }: Props) {
  if (scheduleId === null) return <section className="tools-panel">
    <p className="tools-empty">{noEvents ? tr('지금 보고 있는 달에 내 일정이 없어요. 먼저 새 일정을 추가해 주세요.') : tr('추가 알림을 설정할 저장된 일정을 먼저 선택하세요.')}</p>
  </section>
  return <SavedReminders key={scheduleId} id={scheduleId} onChanged={onChanged} />
}

function SavedReminders({ id, onChanged }: { id: number; onChanged: () => void }) {
  const [settings, setSettings] = useState<Settings | null>(null)
  const [pending, setPending] = useState<number | null>(null)
  const [message, setMessage] = useState('')
  const [error, setError] = useState('')
  const [attempt, setAttempt] = useState(0)
  const alive = useRef(false)
  const url = `/api/schedules/${id}/extra-reminders`
  useEffect(() => {
    let active = true
    alive.current = true
    void api<Settings>('GET', url).then(result => {
      if (!active) return
      if (result.ok && result.data) setSettings(result.data)
      else setError(result.message || tr('알림 설정을 불러오지 못했어요.'))
    })
    return () => { active = false; alive.current = false }
  }, [url, attempt])

  async function toggle(minutes: number, selected: boolean) {
    setPending(minutes); setMessage(''); setError('')
    const result = await api<Settings>(selected ? 'DELETE' : 'PUT', `${url}/${minutes}`)
    if (!alive.current) return
    setPending(null)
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
          if (minutes === null) return null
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
      setError(''); setMessage(''); setSettings(null); setAttempt(n => n + 1)
    }}>{tr('설정 다시 불러오기')}</button></div>}
  </section>
}
