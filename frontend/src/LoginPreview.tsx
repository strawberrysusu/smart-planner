import { tr, weekdayLabels } from './i18n.ts'
import { useEffect, useId, useLayoutEffect, useRef, useState } from 'react'
import { addDays, buildMonthCells, koreanDate, sortByTime, todayKey } from './dates.ts'
import { msUntilSeoulMidnight } from './koreaTime.ts'
import { MonthView } from './ui/components/MonthView'
import { MonthNavigation } from './ui/components/MonthNavigation'
import { useCalendarToday } from './ui/components/useSeoulClock'
import { addMonths, getEventColorClasses } from './ui/utils/calendarUtils'
import type { CalendarEvent } from './ui/types/calendar'
import { useSettingsPreferences } from './settingsPreferences'
import { weekdayOrder, weekColumnWeekday } from './weekStart'
import './LoginPreview.css'

const steps: Record<string, number> = { ArrowLeft: -1, ArrowRight: 1, ArrowUp: -7, ArrowDown: 7 }

function todaySamples(date: string) {
  return [
    { id: 1, date, startTime: '10:00', title: '팀 주간 회의', sample: true },
    { id: 2, date, startTime: '18:30', title: '한강 러닝', sample: true },
  ]
}

function previewEvents(today: string): CalendarEvent[] {
  const [meeting, run] = todaySamples(today).map(event => ({ ...event, title: tr(event.title) }))
  const base = { notes: '', icon: '', spoons: 0 }
  const events: CalendarEvent[] = [
    { ...base, ...meeting, id: 'meeting', endTime: '11:00', layer: 'collab', colorLabel: 'slate-blue' },
    { ...base, ...run, id: 'run', endTime: '19:30', layer: 'recovery', colorLabel: 'sage-emerald' },
  ]
  const month = today.slice(0, 8)
  const samples = [
    ['03', '09:00', '10:00', tr('면접 연습'), 'lavender-label'],
    ['07', '11:00', '12:00', tr('발표 자료 검토'), 'amber-label'],
    ['11', '18:30', '19:30', tr('한강 러닝'), 'sage-emerald'],
    ['17', '10:00', '11:00', tr('팀 주간 회의'), 'slate-blue'],
    ['22', '15:30', '15:50', tr('20분 리프레시 산책'), 'teal-label'],
    ['26', '14:00', '15:00', tr('면접 연습'), 'lavender-label'],
  ]
  for (const [day, startTime, endTime, title, colorLabel] of samples) {
    const date = month + day
    if (date !== today) events.push({ ...base, id: day, date, startTime, endTime, title, colorLabel, layer: 'focus' })
  }
  return events
}

function PreviewMonth() {
  const today = useCalendarToday()
  const { lunarCalendar } = useSettingsPreferences().preferences
  const [choice, select] = useState<string | null>(null)
  const selected = choice ?? today
  const events = previewEvents(today)
  const visible = events.filter(event => event.date === selected)
  const [focused, focusEvent] = useState<string | null>(null)
  function choose(date: string | null) {
    select(date)
    focusEvent(null)
  }
  return <>
    <div className="lp-preview-month" data-lunar={lunarCalendar}>
      <div className="lp-nav">
        <MonthNavigation preview selectedDate={selected} onToday={() => choose(null)} onJumpDate={choose}
          prevLabel={tr('이전 달')} nextLabel={tr('다음 달')}
          onPrev={() => choose(addMonths(selected, -1))} onNext={() => choose(addMonths(selected, 1))} />
      </div>
      <MonthView preview selectedDate={selected} onSelectDate={choose} events={events} dailyCapacity={10}
        selectedEventId={focused} onSelectEvent={event => focusEvent(event.id)} onCreateOnDate={choose} flushBottom />
    </div>
    <div className="lp-details" role="region" aria-label={tr('예시 일정')}>
      <div className="lp-summary" aria-live="polite">
        <strong>{koreanDate(selected)}</strong><span>{tr('일정 {0}건', visible.length)}</span>
      </div>
      <ul>{visible.map(event => <li key={event.id} data-focused={focused === event.id}>
        <span className={getEventColorClasses(event).chip} aria-hidden="true" />
        <time dateTime={selected + 'T' + event.startTime}>{event.startTime}</time>
        <span>{event.title}</span>
      </li>)}</ul>
      <label className="lp-task"><input type="checkbox" disabled />
        <span>{tr('발표 자료 검토')}</span><small>{tr('할 일')}</small>
      </label>
    </div>
  </>
}

function GuestCalendar() {
  const [today, setToday] = useState(() => todayKey())
  const [selected, select] = useState(today)
  const [year, month] = selected.split('-').map(Number)
  const { weekStartsOn, saturdayBlue } = useSettingsPreferences().preferences
  function weekend(column: number) {
    const day = weekColumnWeekday(column, weekStartsOn)
    return day === 0 || day === 6 ? (day === 6 && saturdayBlue ? 'blue' : 'red') : undefined
  }
  const cells = buildMonthCells(year, month - 1, weekStartsOn)
  const [events, setEvents] = useState(() => todaySamples(today))
  const [done, setDone] = useState(false)
  const [title, setTitle] = useState('')
  const [time, setTime] = useState('14:00')
  const nextId = useRef(3)
  const activeDay = useRef<HTMLButtonElement>(null)
  const focusDay = useRef(true)
  const titleInput = useRef<HTMLInputElement>(null)
  // 체험 중 언어를 바꿔도 직접 쓴 제목은 예시와 같은 글자라도 그대로 둔다.
  const visible = sortByTime(events.filter(event => event.date === selected))
    .map(event => event.sample ? { ...event, title: tr(event.title) } : event)

  useEffect(() => {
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
  }, [])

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
      <button type="button" onClick={goToday}>{tr('오늘')}</button>
      <button type="button" aria-label={tr('이전 달')} onClick={() => moveMonth(-1)}>‹</button>
      <button type="button" aria-label={tr('다음 달')} onClick={() => moveMonth(1)}>›</button>
    </div>
    <div className="lp-grid" role="group" aria-label={tr('{0}년 {1}월, 방향키로 날짜 이동', year, month)}>
      {weekdayOrder(weekdayLabels(true), weekStartsOn).map((day, index) => <small key={day} data-tone={weekend(index)}>{day}</small>)}
      {cells.map(({ day, key, inMonth }, index) => {
        if (!inMonth) return <span key={key} />
        const chosen = key === selected
        const count = events.filter(event => event.date === key).length
        const label = count ? tr('{0}, 일정 {1}건', koreanDate(key), count) : koreanDate(key)
        const number = <span className="lp-day" data-selected={chosen} data-marked={count > 0}>{day}</span>
        return <button key={key} data-tone={weekend(index)} type="button" aria-label={label} aria-pressed={chosen}
          aria-current={key === today ? 'date' : undefined} tabIndex={chosen ? 0 : -1}
          ref={chosen ? activeDay : null} onClick={() => select(key)} onKeyDown={e => {
            const step = steps[e.key]
            if (!step) return
            e.preventDefault()
            focusDay.current = true
            select(addDays(key, step))
          }}>{number}</button>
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
          <button type="button" aria-label={tr('{0} 삭제', event.title)} onClick={() => {
            setEvents(events.filter(item => item.id !== event.id))
            titleInput.current?.focus()
          }}>{tr('삭제')}</button>
        </li>)}
      </ul>
      <form autoComplete="off" onSubmit={e => {
        e.preventDefault()
        if (!title.trim() || !time) return
        setEvents([...events, { id: nextId.current++, date: selected, startTime: time, title: title.trim(), sample: false }])
        setTitle('')
        titleInput.current?.focus()
      }}>
        <input type="text" ref={titleInput} aria-label={tr('일정 제목')} placeholder={tr('새 일정')} maxLength={60}
          value={title} onChange={e => setTitle(e.target.value)} required />
        <input type="time" aria-label={tr('시작 시간')} required value={time} onChange={e => setTime(e.target.value)} />
        <button type="submit" disabled={!title.trim() || !time}>{tr('일정 추가')}</button>
      </form>
      <label className="lp-task">
        <input type="checkbox" checked={done} onChange={e => setDone(e.target.checked)} />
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
      <div className={guest ? 'lp-interactive' : 'lp-sample'}>{guest ? <GuestCalendar /> : <PreviewMonth />}</div>
      <p id={`${id}-notice`}>{tr('체험 중 변경한 내용은 저장되지 않아요.')}</p>
      <button type="button" className="lp-guest" aria-describedby={`${id}-notice`}
        onClick={() => setGuest(!guest)}>{guest ? tr('체험 종료') : tr('게스트로 체험하기')}</button>
    </div>
  </section>
}
