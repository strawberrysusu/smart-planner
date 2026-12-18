import { useCallback, useEffect, useRef, useState } from 'react'
import { clearedAfterAdd, readAddDraft, type AddDraft, type AddFormValues } from './addForm'
import { api, getCurrentUserId, isStale } from './api'
import DayLabelPicker from './DayLabelPicker'
import { inMonthView, koreanDate, monthKey, schedulesOn, showsOn, sortByTime, todayKey } from './dates'
import { loadDraft, saveDraft, SCHEDULE_DRAFT } from './drafts'
import { msUntilSeoulMidnight } from './koreaTime'
import { colorOf } from './labelColors'
import MonthGrid from './MonthGrid'
import MonthNav from './MonthNav'
import { pendingRequest } from './requestIds'
import type { ScheduleEditValues } from './ScheduleFields'
import ScheduleForm from './ScheduleForm'
import ScheduleList from './ScheduleList'
import type { DayLabel, MonthData, Schedule } from './types'
import { offerTrashUndo } from './review/trashUndo'

function CalendarPage() {
  const today = todayKey()
  const [year, setYear] = useState(() => Number(today.slice(0, 4)))
  const [month, setMonth] = useState(() => Number(today.slice(5, 7)) - 1)
  const [selected, setSelected] = useState(today)
  const [data, setData] = useState<MonthData | null>(null)
  const [loadError, setLoadError] = useState('')
  const [busy, setBusy] = useState(false)
  const [panelError, setPanelError] = useState('')
  const [editingId, setEditingId] = useState<number | null>(null)
  const [reloadKey, setReloadKey] = useState(0)
  const viewing = useRef(monthKey(year, month))
  const loadSeq = useRef(0)
  const loading = useRef(false)
  const changing = useRef(0)
  const reloadWanted = useRef(false)
  const quietReload = useRef(false)
  const lastWake = useRef(0)
  const [midnightTick, setMidnightTick] = useState(0)

  const [meId] = useState(getCurrentUserId)
  const [addDraft, setAddDraft] = useState<AddDraft>(() =>
    readAddDraft(meId === null ? null : loadDraft(SCHEDULE_DRAFT, meId, 'new')),
  )
  const [addError, setAddError] = useState('')

  useEffect(() => {
    let cancelled = false
    const key = monthKey(year, month)

    const mine = ++loadSeq.current
    loading.current = true
    const background = quietReload.current
    quietReload.current = false
    async function load() {
      setData((prev) => (prev !== null && prev.month === key ? prev : null))
      setLoadError('')
      const result = await api<MonthData>('GET', `/api/calendar?month=${key}`, undefined, { background })
      if (cancelled || mine !== loadSeq.current) {
        return
      }
      loading.current = false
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
  }, [year, month, reloadKey])

  function startChange() {
    const interrupted = loading.current
    loadSeq.current++
    loading.current = false
    changing.current++
    return interrupted
  }

  function finishChange(interrupted: boolean) {
    changing.current = Math.max(0, changing.current - 1)
    if (interrupted) {
      reloadWanted.current = true
    }
    if (reloadWanted.current && changing.current === 0) {
      reloadWanted.current = false
      setReloadKey((n) => n + 1)
    }
  }

  const reloadMonth = useCallback((quiet: boolean) => {
    if (changing.current > 0) {
      reloadWanted.current = true
      return
    }
    quietReload.current = quiet
    setReloadKey((n) => n + 1)
  }, [])

  useEffect(() => {
    function wake() {
      if (document.visibilityState !== 'visible') {
        return
      }
      const now = Date.now()
      if (now - lastWake.current < 1000) {
        return
      }
      lastWake.current = now
      reloadMonth(true)
    }
    document.addEventListener('visibilitychange', wake)
    window.addEventListener('focus', wake)
    return () => {
      document.removeEventListener('visibilitychange', wake)
      window.removeEventListener('focus', wake)
    }
  }, [reloadMonth])

  useEffect(() => {
    const id = window.setTimeout(() => setMidnightTick((n) => n + 1), msUntilSeoulMidnight(new Date()) + 1000)
    return () => window.clearTimeout(id)
  }, [midnightTick])
  function changeAddDraft(next: AddDraft) {
    setAddDraft(next)
    if (meId !== null) {
      saveDraft(SCHEDULE_DRAFT, meId, 'new', next)
    }
  }

  function showMonth(nextYear: number, nextMonth: number) {
    const key = monthKey(nextYear, nextMonth)
    const now = todayKey()
    viewing.current = key
    setYear(nextYear)
    setMonth(nextMonth)
    setSelected(now.startsWith(`${key}-`) ? now : `${key}-01`)
    setPanelError('')
    setAddError('')
    setEditingId(null)
  }

  function goToday() {
    const now = todayKey()
    if (!now.startsWith(`${viewing.current}-`)) {
      showMonth(Number(now.slice(0, 4)), Number(now.slice(5, 7)) - 1)
      return
    }
    setSelected(now)
    setPanelError('')
    setAddError('')
    setEditingId(null)
    reloadMonth(false)
  }

  function showError(result: { message: string; status: number; code: string }, staleStatuses: number[]) {
    setPanelError(result.message)
    if (isStale(result, staleStatuses)) {
      setEditingId(null)
      setReloadKey((n) => n + 1)
    }
  }

  function dayLabelOf(key: string) {
    return data?.dayLabels.find((d) => d.date === key)
  }

  function labelById(id: number) {
    return data?.labels.find((l) => l.id === id)
  }

  async function pickLabel(labelId: number) {
    const date = selected
    const current = dayLabelOf(date)
    setBusy(true)
    setPanelError('')
    const interrupted = startChange()

    if (current !== undefined && current.labelId === labelId) {
      const result = await api<null>('DELETE', `/api/day-labels/${date}?labelId=${current.labelId}`)
      if (result.ok) {
        setData((prev) => prev && { ...prev, dayLabels: prev.dayLabels.filter((d) => d.date !== date) })
      } else {
        showError(result, [409])
      }
    } else {
      const result = await api<DayLabel>('PUT', `/api/day-labels/${date}`, {
        labelId,
        previousLabelId: current === undefined ? 0 : current.labelId,
      })
      const saved = result.data
      if (result.ok && saved !== null) {
        setData((prev) =>
          prev && prev.month === saved.date.slice(0, 7)
            ? { ...prev, dayLabels: [...prev.dayLabels.filter((d) => d.date !== saved.date), saved] }
            : prev,
        )
      } else {
        showError(result, [400, 409])
      }
    }
    setBusy(false)
    finishChange(interrupted)
  }

  async function addSchedule() {
    const values: AddFormValues = addDraft.values
    const pending = pendingRequest(addDraft.pending, { ...values, date: selected })
    changeAddDraft({ values, pending })
    setBusy(true)
    setAddError('')
    setPanelError('')
    const interrupted = startChange()
    const result = await api<Schedule>('POST', '/api/schedules/range', { ...pending.sent, requestId: pending.requestId })
    setBusy(false)
    finishChange(interrupted)
    const saved = result.data
    if (!result.ok || saved === null) {
      setAddError(result.message)
      return
    }
    finishAdd(pending.requestId)
    setData((prev) =>
      prev && inMonthView(saved, prev.month)
        ? {
            ...prev,
            schedules: sortByTime([...prev.schedules.filter((s) => s.id !== saved.id), saved]),
          }
        : prev,
    )
  }

  function finishAdd(requestId: string) {
    if (meId !== null) {
      const stored = readAddDraft(loadDraft(SCHEDULE_DRAFT, meId, 'new'))
      if (stored.pending?.requestId === requestId) {
        saveDraft(SCHEDULE_DRAFT, meId, 'new', { values: clearedAfterAdd(stored.values), pending: null })
      }
    }
    setAddDraft((prev) =>
      prev.pending?.requestId === requestId ? { values: clearedAfterAdd(prev.values), pending: null } : prev,
    )
  }

  async function updateSchedule(id: number, values: ScheduleEditValues) {
    const beforeDate = data?.schedules.find((s) => s.id === id)?.date
    setBusy(true)
    setPanelError('')
    const interrupted = startChange()
    const result = await api<Schedule>('PUT', `/api/schedules/range/${id}`, values)
    setBusy(false)
    finishChange(interrupted)
    const saved = result.data
    if (!result.ok || saved === null) {
      showError(result, [404, 409])
      return false
    }
    setData((prev) => {
      if (prev === null) {
        return prev
      }
      const others = prev.schedules.filter((s) => s.id !== id)
      const schedules = inMonthView(saved, prev.month) ? sortByTime([...others, saved]) : others
      return { ...prev, schedules }
    })
    if (saved.date.slice(0, 7) === viewing.current) {
      setSelected((day) => (saved.date !== beforeDate || !showsOn(saved, day) ? saved.date : day))
    }
    setEditingId(null)
    return true
  }

  async function deleteSchedule(schedule: Schedule) {
    setBusy(true)
    setPanelError('')
    const interrupted = startChange()
    const result = await api<null>('DELETE', `/api/schedules/${schedule.id}?revision=${schedule.revision}`)
    if (result.ok) {
      setData((prev) => prev && { ...prev, schedules: prev.schedules.filter((s) => s.id !== schedule.id) })
      offerTrashUndo(schedule.id, schedule.revision + 1, () => reloadMonth(false), schedule)
    } else {
      showError(result, [404, 409])
    }
    setBusy(false)
    finishChange(interrupted)
  }

  const dayEntries = data === null ? [] : schedulesOn(data.schedules, selected)
  const selectedLabel = dayLabelOf(selected)
  const editingShown = editingId !== null && dayEntries.some((entry) => entry.schedule.id === editingId)
  const editingLost = editingId !== null && data !== null && !editingShown

  function countOn(key: string) {
    return data === null ? 0 : data.schedules.filter((s) => showsOn(s, key)).length
  }

  return (
    <>
      <MonthNav year={year} month={month} onChange={showMonth} onToday={goToday} disabled={busy} />

      {loadError !== '' && (
        <p className="error" role="alert">
          {loadError}
        </p>
      )}
      {data === null && loadError === '' && <p className="sub">불러오는 중...</p>}

      {data !== null && (
        <div className="calendar-layout">
          <section aria-label="달력">
            <div className="legend">
              {data.labels.map((label) => {
                const color = colorOf(label.color)
                const count = data.dayLabels.filter((d) => d.labelId === label.id && d.date.startsWith(`${data.month}-`)).length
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
              disabled={busy}
              onSelect={(key) => {
                setSelected(key)
                setPanelError('')
                setAddError('')
                setEditingId(null)
              }}
              describe={(key) => {
                const dayLabel = dayLabelOf(key)
                const label = dayLabel ? labelById(dayLabel.labelId) : undefined
                const count = countOn(key)
                return `${koreanDate(key)}${label ? `, ${label.name}` : ''}${count > 0 ? `, 일정 ${count}개` : ''}`
              }}
              renderCell={(key) => {
                const dayLabel = dayLabelOf(key)
                const label = dayLabel ? labelById(dayLabel.labelId) : undefined
                const hasSchedule = countOn(key) > 0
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

            <DayLabelPicker
              labels={data.labels}
              selectedLabelId={selectedLabel ? selectedLabel.labelId : null}
              busy={busy}
              onPick={pickLabel}
            />

            {panelError !== '' && (
              <p className="error" role="alert">
                {panelError}
              </p>
            )}
            {editingLost && (
              <p className="error" role="alert">
                고치던 일정이 다른 화면에서 지워졌거나 바뀌어서 이 날짜에 더는 없어요. 고치던 내용은 저장하지 않았어요.
              </p>
            )}

            <h3>일정</h3>
            <ScheduleList
              entries={dayEntries}
              editingId={editingId}
              busy={busy}
              onEdit={(id) => {
                setEditingId(id)
                setPanelError('')
              }}
              onCancelEdit={() => setEditingId(null)}
              onSave={updateSchedule}
              onDelete={deleteSchedule}
            />

            <ScheduleForm
              date={selected}
              values={addDraft.values}
              onChange={(values) => {
                changeAddDraft({ values, pending: addDraft.pending })
                setAddError('')
              }}
              error={addError}
              busy={busy}
              hidden={editingShown}
              onAdd={addSchedule}
            />
          </section>
        </div>
      )}
    </>
  )
}

export default CalendarPage
