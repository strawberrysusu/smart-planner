import { useRef, useState } from 'react'
import { api, OFFLINE, TIMED_OUT, type User } from './api'
import { calendarLabels, dayLabelChange, OTHER_ID, type DayCustomization } from './dayLabelChoices'
import { memoNotice, readSeries, selectedLabel, type OccurrenceScope, type SeriesView } from './review/seriesActions'
import { offerTrashUndo } from './review/trashUndo'
import type { MonthData, Schedule } from './types'
import { displayEventInZone, storedEvent } from './ui/utils/calendarTimeZone'
import { eventSliceOnDay, formatTime12h } from './ui/utils/calendarUtils'
import { restAfter } from './ui/utils/restBuffer'
import { labelOn, makeEvent } from './ui/data/serverEvents'
import { pendingRequest, type PendingRequest } from './requestIds'
import type { RepeatDraft } from './ui/utils/repeatDraft'
import type { CalendarEvent } from './ui/types/calendar'
import type { TimeZoneId } from './settingsPreferences'
import { tr } from './i18n'

type CalendarScope = 'personal' | 'team'

type Dialogs = {
  editingSeries: SeriesView | null
  editingRevision: { current: number | null }
  duplicateFrom: CalendarEvent | null
  beginCreateEvent: (dateIso: string, hour?: number, defaultTitle?: string, copy?: CalendarEvent | null) => void
  beginEditEvent: (event: CalendarEvent, series: SeriesView | null, revision: number) => void
  askScope: (view: SeriesView, deleting: boolean, notice?: string) => Promise<OccurrenceScope | null>
}

type Options = {
  me: User
  scope: CalendarScope
  selectedDate: string
  isDesktop: boolean
  timeZone: TimeZoneId
  personal: MonthData | null
  events: CalendarEvent[]
  choices: ReturnType<typeof calendarLabels>
  dayLabelId: string | null
  hasWalk: boolean
  walkDate: string
  dialogs: Dialogs
  recoveryAvailable: boolean
  rememberLabel: (id: number) => void
  showToast: (message: string) => void
  reloadAfterChange: () => void
  setLoadError: (message: string) => void
  setSelectedEventId: (id: string | null, fromSearch?: boolean) => void
  setDesktopPanelOpen: (open: boolean) => void
  setRecoveryOpen: (open: boolean) => void
  openPanel: (panel: 'event' | 'inspector') => void
  closePanel: (panel: 'inspector') => void
  showSavedEvent: (date: string, mobile: boolean) => void
}

export function usePlannerEvents({
  me, scope, selectedDate, isDesktop, timeZone, personal, events, choices, dayLabelId,
  hasWalk, walkDate, dialogs, recoveryAvailable, rememberLabel, showToast, reloadAfterChange, setLoadError,
  setSelectedEventId, setDesktopPanelOpen, setRecoveryOpen, openPanel, closePanel, showSavedEvent,
}: Options) {
  const {
    editingSeries, editingRevision, duplicateFrom, beginCreateEvent, beginEditEvent, askScope,
  } = dialogs
  const [busy, setBusy] = useState(false)
  const opening = useRef(0)
  const createAttempt = useRef<PendingRequest<unknown> | null>(null)
  const seriesAttempt = useRef<PendingRequest<unknown> | null>(null)
  const repeatDeleteAttempt = useRef<PendingRequest<unknown> | null>(null)
  const quickRecoveryAttempt = useRef<PendingRequest<unknown> | null>(null)
  const restBufferAttempt = useRef<PendingRequest<unknown> | null>(null)
  const addingWalk = useRef(false)

  const myScheduleIdFromEvent = (eventId: string): number | null => {
    const prefix = `t-${me.id}-`
    if (!eventId.startsWith(prefix)) return null
    const rest = eventId.slice(prefix.length)
    return /^\d+$/.test(rest) ? Number(rest) : null
  }

  const openCreateModal = (dateIso = selectedDate, hour = 10, defaultTitle = '', copy?: CalendarEvent) => {
    createAttempt.current = null
    opening.current++
    beginCreateEvent(dateIso, hour, defaultTitle, copy)
    setSelectedEventId(null)
    openPanel('event')
  }

  const openEditModal = async (event: CalendarEvent) => {
    const id = scope === 'team' ? myScheduleIdFromEvent(event.id) : Number(event.id.replace(/^s-/, ''))
    if (id === null) {
      showToast(tr('팀원의 일정은 고칠 수 없어요. 내 일정만 고칠 수 있어요.'))
      return
    }
    const saved = personal?.schedules.find(s => s.id === id)
    if (!saved || !events.some(ev => ev.id === event.id)) return
    const token = ++opening.current
    const result = saved.recurring ? await readSeries(saved) : null
    if (token !== opening.current) return
    if (result && !result.view) {
      showToast(result.error)
      await reloadAfterChange()
      return
    }
    seriesAttempt.current = null
    const label = labelOn(choices.labels, choices.dayLabels, saved.date)
    beginEditEvent(
      makeEvent(saved, label, String(me.id), {}, 's-' + id, choices.normalizeLabelId),
      result?.view ?? null,
      saved.revision,
    )
    openPanel('event')
  }

  async function writeDayLabel(date: string, id: number | null, other?: DayCustomization) {
    const current = personal?.dayLabels.find(d => d.date === date)
    const change = dayLabelChange(date, current, id, other)
    const result = await api<unknown>(change.method, change.path, change.body)
    if (result.ok && id !== null && !other) rememberLabel(id)
    return result
  }

  async function handlePickLabel(categoryId: string, other?: DayCustomization) {
    if (scope !== 'personal' || !personal || busy || categoryId === 'none') return
    const id = Number(categoryId)
    const remove = !other && dayLabelId === categoryId
    if (!Number.isFinite(id) || (id === OTHER_ID && !other && !remove)) return
    setBusy(true)
    try {
      const result = await writeDayLabel(selectedDate, remove ? null : id, other)
      if (!result.ok) showToast(result.message)
      else if (other) showToast(tr('이 날짜에 기타 라벨을 적용했어요.'))
      await reloadAfterChange()
    } finally {
      setBusy(false)
    }
  }

  async function handleSaveEvent(
    data: Omit<CalendarEvent, 'id'>, existingId?: string, dayLabelPicked = false,
    other?: DayCustomization, repeat?: RepeatDraft,
  ): Promise<boolean | string | null> {
    const series = existingId ? editingSeries : null
    const range = series ? await askScope(series, false, memoNotice(series.schedule, data.notes ?? '', Boolean(data.memoShared))) : null
    if (series && !range) return null
    const occurrenceLabel = selectedLabel(dayLabelPicked, data.calendarId, other)
    const rule = repeat && { ...repeat, occurrenceLabel }
    setBusy(true)
    setLoadError('')
    const payload = {
      date: data.date, endDate: data.endDate ?? data.date,
      startTime: data.startTime, endTime: data.endTime || null,
      title: data.title, remindMinutes: data.remindMinutes ?? null, privateToMe: Boolean(data.privateToMe),
      memo: data.notes, memoShared: Boolean(data.memoShared), address: data.address ?? '',
      meetingUrl: data.meetingUrl ?? '', eventColor: data.eventColor ?? '',
    }
    if (!existingId) createAttempt.current = pendingRequest(createAttempt.current, { payload, repeat: rule })
    const edit = series && { scope: range, version: series.version, occurrenceLabel, schedule: { ...payload, revision: editingRevision.current } }
    if (edit) seriesAttempt.current = pendingRequest(seriesAttempt.current, edit)
    const result = edit && series
      ? await api<Schedule>('PUT', `/api/calendar/repeat/${series.schedule.id}/edit`, { ...edit, requestId: seriesAttempt.current!.requestId })
      : existingId
      ? await api<Schedule>('PUT', `/api/schedules/range/${Number(existingId.replace(/^s-/, ''))}`, { ...payload, revision: editingRevision.current })
      : repeat ? await api<Schedule>('POST', '/api/schedules/series', {
          schedule: { ...payload, requestId: createAttempt.current!.requestId }, repeat: rule,
        })
      : await api<Schedule>('POST', '/api/schedules/range', {
          ...payload, requestId: createAttempt.current!.requestId, preventDuplicate: !duplicateFrom,
        })
    if (!result.ok || result.data === null) {
      setBusy(false)
      if (result.code === 'DUPLICATE_SCHEDULE') {
        await reloadAfterChange()
        return result.message
      }
      if (result.code === 'SCHEDULE_CHANGED' || result.status === 409) await reloadAfterChange()
      if (series || result.code === OFFLINE || result.code === TIMED_OUT) {
        return result.message || tr('요청을 완료하지 못했습니다.')
      }
      showToast(result.message)
      return false
    }
    const saved = result.data
    createAttempt.current = null
    if ((series || repeat) && occurrenceLabel) rememberLabel(occurrenceLabel.labelId)
    let labelWarning = ''
    if (!series && !repeat && dayLabelPicked && data.calendarId && data.calendarId !== 'none') {
      const current = choices.dayLabels.find(d => d.date === data.date)
      const id = Number(data.calendarId)
      const changed = other
        ? current?.customName !== other.customName || current?.customColor !== other.customColor
        : id !== OTHER_ID && current?.labelId !== id
      if (changed && Number.isFinite(id)) {
        const labelResult = await writeDayLabel(data.date, id, other)
        if (!labelResult.ok) labelWarning = tr('일정은 저장했지만 시작일 라벨은 바꾸지 못했어요. {0}', labelResult.message)
      }
    }

    setBusy(false)
    const displayed = displayEventInZone({ ...data, id: existingId ?? String(saved.id) }, timeZone)
    const savedDate = existingId && eventSliceOnDay(displayed, selectedDate) ? selectedDate : displayed.date
    showSavedEvent(savedDate, !isDesktop)
    setSelectedEventId(scope === 'team' ? `t-${me.id}-${saved.id}` : `s-${saved.id}`)
    if (isDesktop) setDesktopPanelOpen(true)
    if (series) {
      showToast(tr('{0}회 변경했습니다.', range === 'ALL' ? series.count : range === 'FOLLOWING' ? series.following : 1))
    } else if (scope === 'team') {
      showToast(
        labelWarning ||
          (existingId ? tr('일정을 저장했어요. 팀 달력에도 반영돼요.') : tr('팀 달력에 함께 보이도록 내 일정으로 추가했어요.'))
      )
    } else {
      showToast(labelWarning || (repeat ? tr('반복 일정을 추가했어요.') : existingId ? tr('일정을 저장했어요.') : duplicateFrom ? tr('일정 복사본을 저장했어요.') : tr('일정을 추가했어요.')))
    }
    await reloadAfterChange()
    return true
  }

  async function handleDeleteEvent(eventId: string) {
    let id: number | null = null
    if (eventId.startsWith('s-')) {
      id = Number(eventId.replace(/^s-/, ''))
    } else if (scope === 'team') {
      id = myScheduleIdFromEvent(eventId)
      if (id === null) {
        showToast(tr('팀원의 일정은 지울 수 없어요. 내 일정만 지울 수 있어요.'))
        return
      }
    }
    if (id === null || !Number.isFinite(id)) {
      showToast(tr('일정을 찾지 못했어요.'))
      return
    }
    const original = personal?.schedules.find((s) => s.id === id)
    if (!original) {
      showToast(tr('일정을 찾지 못했어요.'))
      return
    }
    if (original.recurring) {
      const token = ++opening.current
      const info = await readSeries(original)
      if (token !== opening.current) return
      if (!info.view) {
        showToast(info.error)
        await reloadAfterChange()
        return
      }
      const choice = await askScope(info.view, true)
      if (!choice) return
      setBusy(true)
      const deleteBody = { version: info.view.version, scope: choice, action: 'DELETE' }
      repeatDeleteAttempt.current = pendingRequest(repeatDeleteAttempt.current, deleteBody)
      const result = await api<{ affected: number }>('PUT', '/api/calendar/repeat/' + id, {
        ...deleteBody, requestId: repeatDeleteAttempt.current.requestId,
      })
      setBusy(false)
      if (!result.ok || !result.data) {
        showToast(result.message)
      } else {
        repeatDeleteAttempt.current = null
        setSelectedEventId(null)
        if (!isDesktop) closePanel('inspector')
        if (result.data.affected === 1) offerTrashUndo(id, original.revision + 1, () => { void reloadAfterChange() }, original)
        else showToast(tr('{0}건을 휴지통으로 옮겼어요. 30일 동안 하나씩 복원할 수 있어요.', result.data.affected))
      }
      await reloadAfterChange()
      return
    }
    setBusy(true)
    const result = await api<null>('DELETE', `/api/schedules/${id}?revision=${original.revision}`)
    setBusy(false)
    if (!result.ok) {
      showToast(result.message)
      if (result.status === 404 || result.code === 'SCHEDULE_CHANGED') await reloadAfterChange()
      return
    }
    setSelectedEventId(null)
    if (!isDesktop) closePanel('inspector')
    offerTrashUndo(id, original.revision + 1, () => { void reloadAfterChange() }, original)
    await reloadAfterChange()
  }

  async function quickAddRecovery() {
    if (addingWalk.current || hasWalk) return
    addingWalk.current = true
    const body = {
      date: walkDate,
      startTime: '15:30',
      endTime: '15:50',
      title: tr('20분 리프레시 산책'),
      remindMinutes: null,
      privateToMe: false,
    }
    quickRecoveryAttempt.current = pendingRequest(quickRecoveryAttempt.current, body)
    const result = await api<Schedule>('POST', '/api/schedules', {
      ...body,
      requestId: quickRecoveryAttempt.current.requestId,
    })
    addingWalk.current = false
    if (!result.ok) {
      showToast(result.message)
      return
    }
    quickRecoveryAttempt.current = null
    showToast(timeZone === 'Asia/Seoul' ? tr('오후 3:30에 20분 리프레시 산책을 넣었어요.') : tr('일정을 추가했어요.'))
    await reloadAfterChange()
  }

  function openRecovery() {
    if (!recoveryAvailable) {
      showToast(tr('내 할 일을 확인할 수 없어요. 새로고침한 뒤 다시 시도해 주세요.'))
      return
    }
    setRecoveryOpen(true)
  }

  async function handleAddRestBuffer(targetEvent: CalendarEvent) {
    if (scope === 'team' && myScheduleIdFromEvent(targetEvent.id) === null) {
      showToast(tr('휴식 버퍼는 내 일정에만 붙일 수 있어요.'))
      return
    }
    const rest = restAfter(storedEvent(targetEvent))
    if (!rest) {
      showToast(tr('종료 시각이 정해진 일정 뒤에 휴식을 추가할 수 있어요.'))
      return
    }
    const buffer = { ...rest, title: tr('15분 휴식 버퍼'), remindMinutes: null, privateToMe: false }
    restBufferAttempt.current = pendingRequest(restBufferAttempt.current, buffer)
    const result = await api<Schedule>('POST', '/api/schedules/range', {
      ...buffer,
      requestId: restBufferAttempt.current.requestId,
    })
    if (!result.ok) {
      showToast(result.message)
      return
    }
    restBufferAttempt.current = null
    showToast(tr('{0} {1}에 15분 휴식 버퍼를 넣었어요.', rest.date, formatTime12h(rest.startTime)))
    await reloadAfterChange()
  }

  return {
    busy, openCreateModal, openEditModal, handlePickLabel, handleSaveEvent, handleDeleteEvent,
    quickAddRecovery, openRecovery, handleAddRestBuffer,
  }
}
