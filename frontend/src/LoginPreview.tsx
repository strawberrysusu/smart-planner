import { tr, weekdayLabels } from './i18n.ts'
import { useEffect, useId, useLayoutEffect, useRef, useState } from 'react'
import { addDays, buildMonthCells, koreanDate, sortByTime, todayKey } from './dates.ts'
import { msUntilSeoulMidnight } from './koreaTime.ts'
import './LoginPreview.css'

const steps: Record<string, number> = { ArrowLeft: -1, ArrowRight: 1, ArrowUp: -7, ArrowDown: 7 }

function SampleCalendar({ guest }: { guest: boolean }) {
  const [today, setToday] = useState(() => todayKey())
  const [selected, select] = useState(today)
  const [year, month] = selected.split('-').map(Number)
  const cells = buildMonthCells(year, month - 1)
  const [events, setEvents] = useState(() => [
    { id: 1, date: today, startTime: '10:00', title: tr('팀 주간 회의') },
    { id: 2, date: today, startTime: '18:30', title: tr('한강 러닝') },
  ])
  const [done, setDone] = useState(false)
  const [title, setTitle] = useState('')
  const [time, setTime] = useState('14:00')
  const nextId = useRef(3)
  const activeDay = useRef<HTMLButtonElement>(null)
  const focusDay = useRef(guest)
  const titleInput = useRef<HTMLInputElement>(null)
  const visible = sortByTime(events.filter(event => event.date === selected))

  useEffect(() => {
    if (!guest) return
    let timer: ReturnType<typeof setTimeout>
    function refresh() {
      clearTimeout(timer)
      const now = new Date()
      setToday(todayKey(now))
      timer = setTimeout(refresh, msUntilSeoulMidnight(now))
    }
    refresh()
    document.addEventListener('visibilitychange', refresh)
    window.addEventListener('pageshow', refresh)
    window.addEventListener('focus', refresh)
    return () => {
      clearTimeout(timer)
      document.removeEventListener('visibilitychange', refresh)
      window.removeEventListener('pageshow', refresh)
      window.removeEventListener('focus', refresh)
    }
  }, [guest])

  function goToday() {
    const date = todayKey()
    setToday(date)
    select(date)
  }

  function moveMonth(offset: number) {
    const first = new Date(Date.UTC(year, month - 1 + offset, 1))
    select(first.toISOString().slice(0, 10))
  }

  useLayoutEffect(() => {
    if (focusDay.current) activeDay.current?.focus()
    focusDay.current = false
  }, [selected])

  return <>
    <div className="lp-month">
      <strong>{tr('{0}년 {1}월', year, month)}</strong>
      {guest ? <>
        <button type="button" onClick={goToday}>{tr('오늘')}</button>
        <button type="button" aria-label={tr('이전 달')} onClick={() => moveMonth(-1)}>‹</button>
        <button type="button" aria-label={tr('다음 달')} onClick={() => moveMonth(1)}>›</button>
      </> : <span>{tr('예시 일정')}</span>}
    </div>
    <div className="lp-grid" role="group" aria-label={guest ? tr('{0}년 {1}월, 방향키로 날짜 이동', year, month) : tr('{0}년 {1}월', year, month)}>
      {weekdayLabels(true).map(day => <small key={day}>{day}</small>)}
      {cells.map(({ day, key, inMonth }) => {
        if (!inMonth) return <span key={key} />
        const chosen = key === selected
        const count = events.filter(event => event.date === key).length
        const label = count ? tr('{0}, 일정 {1}건', koreanDate(key), count) : koreanDate(key)
        const number = <span className="lp-day" data-selected={chosen} data-marked={count > 0}>{day}</span>
        return guest ? <button key={key} type="button" aria-label={label} aria-pressed={chosen}
          aria-current={key === today ? 'date' : undefined} tabIndex={chosen ? 0 : -1}
          ref={chosen ? activeDay : null} onClick={() => select(key)} onKeyDown={e => {
            const step = steps[e.key]
            if (!step) return
            e.preventDefault()
            focusDay.current = true
            select(addDays(key, step))
          }}>{number}</button> : <span key={key}>{number}</span>
      })}
    </div>
    <div className="lp-agenda">
      <div className="lp-summary" aria-live="polite">
        <strong>{koreanDate(selected)}</strong><span>{tr('일정 {0}건', visible.length)}</span>
      </div>
      <ul>
        {visible.map(event => <li key={event.id}>
          <time dateTime={`${selected}T${event.startTime}`}>{event.startTime}</time>
          <span>{event.title}</span>
          {guest && <button type="button" aria-label={tr('{0} 삭제', event.title)} onClick={() => {
            setEvents(events.filter(item => item.id !== event.id))
            titleInput.current?.focus()
          }}>{tr('삭제')}</button>}
        </li>)}
      </ul>
      {guest && <form autoComplete="off" onSubmit={e => {
        e.preventDefault()
        if (!title.trim() || !time) return
        setEvents([...events, { id: nextId.current++, date: selected, startTime: time, title: title.trim() }])
        setTitle('')
        titleInput.current?.focus()
      }}>
        <input type="text" ref={titleInput} aria-label={tr('일정 제목')} placeholder={tr('새 일정')} maxLength={60}
          value={title} onChange={e => setTitle(e.target.value)} required />
        <input type="time" aria-label={tr('시작 시간')} required value={time} onChange={e => setTime(e.target.value)} />
        <button type="submit" disabled={!title.trim() || !time}>{tr('일정 추가')}</button>
      </form>}
      <label className="lp-task">
        <input type="checkbox" disabled={!guest} checked={done} onChange={e => setDone(e.target.checked)} />
        <span>{tr('발표 자료 검토')}</span><small>{tr('할 일')}</small>
      </label>
    </div>
  </>
}

export default function LoginPreview() {
  const [expanded, setExpanded] = useState(false)
  const [guest, setGuest] = useState(false)
  const id = useId()
  return <section className="login-preview" aria-label={tr('캘린더 미리보기')}>
    <button className="lp-toggle" type="button" aria-expanded={expanded} aria-controls={id}
      onClick={() => setExpanded(!expanded)}>{expanded ? tr('예시 일정 접기') : tr('예시 일정 보기')}</button>
    <div id={id} className="lp-panel" data-expanded={expanded}>
      <SampleCalendar key={guest ? 'guest' : 'preview'} guest={guest} />
      <p id={`${id}-notice`}>{tr('체험 중 변경한 내용은 저장되지 않아요.')}</p>
      <button type="button" className="lp-guest" aria-describedby={`${id}-notice`}
        onClick={() => setGuest(!guest)}>{guest ? tr('체험 종료') : tr('게스트로 체험하기')}</button>
    </div>
  </section>
}
