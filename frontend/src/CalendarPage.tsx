import { useEffect, useState } from 'react'
import { api } from './api'
import { koreanDate, monthKey, sortByTime, timeRange, todayKey } from './dates'
import { colorOf } from './labelColors'
import MonthGrid from './MonthGrid'
import MonthNav from './MonthNav'
import { REMIND_CHOICES, remindText } from './reminders'
import type { DayLabel, MonthData, Schedule } from './types'

// 내 캘린더. 날짜를 고르고, 라벨을 붙이고, 시간이 있는 일정을 넣는다
function CalendarPage() {
  const today = todayKey()
  const [year, setYear] = useState(() => Number(today.slice(0, 4)))
  const [month, setMonth] = useState(() => Number(today.slice(5, 7)) - 1)
  const [selected, setSelected] = useState(today)
  // 서버에서 받은 한 달 치. null = 아직 받는 중
  const [data, setData] = useState<MonthData | null>(null)
  const [loadError, setLoadError] = useState('')
  // 서버에 저장하는 동안 true. 버튼을 여러 번 누르지 못하게 한다
  const [busy, setBusy] = useState(false)
  const [panelError, setPanelError] = useState('')
  // 일정 추가 칸
  const [startTime, setStartTime] = useState('09:00')
  const [endTime, setEndTime] = useState('')
  const [title, setTitle] = useState('')
  // 알림: 시작 몇 분 전 (null = 알림 없음)
  const [remind, setRemind] = useState<number | null>(null)

  // 보고 있는 달이 바뀔 때마다 그 달을 서버에서 받아 온다
  useEffect(() => {
    let cancelled = false
    async function load() {
      setData(null)
      setLoadError('')
      const result = await api<MonthData>('GET', `/api/calendar?month=${monthKey(year, month)}`)
      if (cancelled) {
        return
      }
      if (result.ok && result.data !== null) {
        setData(result.data)
      } else {
        setLoadError(result.message)
      }
    }
    load()
    return () => {
      cancelled = true
    }
  }, [year, month])

  // 다른 달로 넘어가면 그 달의 1일을 고른다 (이번 달이면 오늘)
  function showMonth(nextYear: number, nextMonth: number) {
    setYear(nextYear)
    setMonth(nextMonth)
    const key = monthKey(nextYear, nextMonth)
    setSelected(today.startsWith(key) ? today : `${key}-01`)
    setPanelError('')
  }

  // 그 날짜에 붙은 라벨 줄 (없으면 undefined)
  function dayLabelOf(key: string) {
    return data?.dayLabels.find((d) => d.date === key)
  }

  function labelById(id: number) {
    return data?.labels.find((l) => l.id === id)
  }

  // 라벨을 누르면 붙이고, 이미 붙은 라벨을 다시 누르면 뗀다
  async function pickLabel(labelId: number) {
    const date = selected
    const current = dayLabelOf(date)
    setBusy(true)
    setPanelError('')

    if (current !== undefined && current.labelId === labelId) {
      const result = await api<null>('DELETE', `/api/day-labels/${date}`)
      if (result.ok) {
        setData((prev) => prev && { ...prev, dayLabels: prev.dayLabels.filter((d) => d.date !== date) })
      } else {
        setPanelError(result.message)
      }
    } else {
      const result = await api<DayLabel>('PUT', `/api/day-labels/${date}`, { labelId })
      const saved = result.data
      if (result.ok && saved !== null) {
        // 기다리는 사이에 다른 달로 넘어갔으면 그 달의 화면은 건드리지 않는다
        setData((prev) =>
          prev && prev.month === saved.date.slice(0, 7)
            ? { ...prev, dayLabels: [...prev.dayLabels.filter((d) => d.date !== saved.date), saved] }
            : prev,
        )
      } else {
        setPanelError(result.message)
      }
    }
    setBusy(false)
  }

  async function addSchedule(event: { preventDefault: () => void }) {
    event.preventDefault()
    setBusy(true)
    setPanelError('')
    const result = await api<Schedule>('POST', '/api/schedules', {
      date: selected,
      startTime,
      endTime,
      title,
      remindMinutes: remind,
    })
    const saved = result.data
    if (result.ok && saved !== null) {
      setData((prev) =>
        prev && prev.month === saved.date.slice(0, 7)
          ? { ...prev, schedules: sortByTime([...prev.schedules, saved]) }
          : prev,
      )
      setTitle('')
      setEndTime('')
    } else {
      setPanelError(result.message)
    }
    setBusy(false)
  }

  async function deleteSchedule(id: number) {
    setBusy(true)
    setPanelError('')
    const result = await api<null>('DELETE', `/api/schedules/${id}`)
    if (result.ok) {
      setData((prev) => prev && { ...prev, schedules: prev.schedules.filter((s) => s.id !== id) })
    } else {
      setPanelError(result.message)
    }
    setBusy(false)
  }

  const daySchedules = data?.schedules.filter((s) => s.date === selected) ?? []
  const selectedLabel = dayLabelOf(selected)

  return (
    <>
      <MonthNav year={year} month={month} onChange={showMonth} />

      {loadError !== '' && (
        <p className="error" role="alert">
          {loadError}
        </p>
      )}
      {data === null && loadError === '' && <p className="sub">불러오는 중...</p>}

      {data !== null && (
        <div className="calendar-layout">
          <section aria-label="달력">
            {/* 라벨마다 이번 달에 몇 번 붙였는지 */}
            <div className="legend">
              {data.labels.map((label) => {
                const color = colorOf(label.color)
                const count = data.dayLabels.filter((d) => d.labelId === label.id).length
                return (
                  <span key={label.id} className="legend-item">
                    <span className="legend-dot" style={{ background: color.fg }} aria-hidden="true"></span>
                    {label.name} {count}
                  </span>
                )
              })}
            </div>

            <MonthGrid
              year={year}
              month={month}
              selected={selected}
              today={today}
              onSelect={(key) => {
                setSelected(key)
                setPanelError('')
              }}
              describe={(key) => {
                const dayLabel = dayLabelOf(key)
                const label = dayLabel ? labelById(dayLabel.labelId) : undefined
                const count = data.schedules.filter((s) => s.date === key).length
                return `${koreanDate(key)}${label ? `, ${label.name}` : ''}${count > 0 ? `, 일정 ${count}개` : ''}`
              }}
              renderCell={(key) => {
                const dayLabel = dayLabelOf(key)
                const label = dayLabel ? labelById(dayLabel.labelId) : undefined
                const hasSchedule = data.schedules.some((s) => s.date === key)
                const color = label ? colorOf(label.color) : null
                return (
                  <>
                    {label && color && (
                      <span className="tag" style={{ background: color.bg, color: color.fg }}>
                        {label.name}
                      </span>
                    )}
                    {hasSchedule && <span className="dot" aria-hidden="true"></span>}
                  </>
                )
              }}
            />
          </section>

          <section className="panel day-panel" aria-labelledby="day-title">
            <h2 id="day-title">{koreanDate(selected)}</h2>

            <p className="sub small">라벨을 누르면 붙고, 한 번 더 누르면 떼어져요.</p>
            <div className="chips">
              {data.labels.map((label) => {
                const color = colorOf(label.color)
                const on = selectedLabel?.labelId === label.id
                return (
                  <button
                    key={label.id}
                    type="button"
                    className="chip"
                    aria-pressed={on}
                    disabled={busy}
                    onClick={() => pickLabel(label.id)}
                    style={{ background: color.bg, color: color.fg, borderColor: on ? color.fg : 'transparent' }}
                  >
                    {label.name}
                  </button>
                )
              })}
            </div>

            {panelError !== '' && (
              <p className="error" role="alert">
                {panelError}
              </p>
            )}

            <h3>일정</h3>
            {daySchedules.length === 0 ? (
              <p className="sub small">이 날은 일정이 없어요.</p>
            ) : (
              <ul className="schedule-list">
                {daySchedules.map((s) => (
                  <li key={s.id}>
                    <span className="time">{timeRange(s)}</span>
                    <span className="schedule-title">
                      {s.title}
                      {s.remindMinutes !== null && <span className="remind">알림 {remindText(s.remindMinutes)}</span>}
                    </span>
                    <button
                      type="button"
                      className="text-button"
                      disabled={busy}
                      onClick={() => deleteSchedule(s.id)}
                      aria-label={`${s.title} 지우기`}
                    >
                      지우기
                    </button>
                  </li>
                ))}
              </ul>
            )}

            <form className="schedule-form" onSubmit={addSchedule} noValidate>
              <div className="time-row">
                <label>
                  시작
                  <input type="time" value={startTime} onChange={(event) => setStartTime(event.target.value)} />
                </label>
                <label>
                  끝 (없어도 돼요, 시작보다 이르면 다음 날)
                  <input type="time" value={endTime} onChange={(event) => setEndTime(event.target.value)} />
                </label>
              </div>
              <label>
                제목
                <input
                  type="text"
                  value={title}
                  maxLength={50}
                  placeholder="예: 치과, 팀 회의"
                  onChange={(event) => setTitle(event.target.value)}
                />
              </label>
              <label>
                알림
                <select
                  value={remind === null ? '' : String(remind)}
                  onChange={(event) => setRemind(event.target.value === '' ? null : Number(event.target.value))}
                >
                  {REMIND_CHOICES.map((choice) => (
                    <option key={choice.text} value={choice.minutes === null ? '' : String(choice.minutes)}>
                      {choice.text}
                    </option>
                  ))}
                </select>
              </label>
              <button type="submit" className="btn-primary" disabled={busy}>
                일정 추가
              </button>
            </form>
          </section>
        </div>
      )}
    </>
  )
}

export default CalendarPage
