import { addDays } from './dates.ts'
import { dayLabelChange } from './dayLabelChoices.ts'
import { ACCOUNT_CHANGED, api, getCurrentUserId } from './api.ts'
import { loadDraft, removeDraft, saveDraft } from './drafts.ts'
import { newRequestId } from './requestIds.ts'
import type { DayLabel, MonthData, Schedule } from './types.ts'

type BatchSchedule = Omit<Schedule, 'id' | 'date' | 'endDate' | 'revision'>
export type BatchSelection = { dates: string[]; labelId: number | null }
type ConfirmReplace = (message: string) => boolean
type Result = { failed: string[]; message: string }
type Attempt = { formKey: string; ids: Record<string, string>; done: string[] }
const draft = 'schedule-batch'
const fallback = new Map<number, Attempt>()
const running = new Set<number>()

function attemptFor(user: number, dates: string[], form: BatchSchedule): Attempt {
  const formKey = JSON.stringify(form, Object.keys(form).sort())
  const old = (fallback.get(user) ?? loadDraft(draft, user, 'pending')) as Attempt | null
  const same = old?.formKey === formKey && old.ids && Array.isArray(old.done)
    && dates.some(date => old.ids[date] && !old.done.includes(date))
  const ids: Record<string, string> = {}
  for (const date of dates) {
    const id = same && old.ids[date]
    ids[date] = typeof id === 'string' && /^[a-f0-9-]{36}$/i.test(id) ? id : newRequestId()
  }
  const done = same ? dates.filter(date => old.done.includes(date)) : []
  return { formKey, ids, done }
}

function remember(user: number, attempt: Attempt) {
  fallback.set(user, attempt)
  saveDraft(draft, user, 'pending', attempt)
}

async function execute(user: number, dates: string[], labelId: number | null, form: BatchSchedule, confirmReplace: ConfirmReplace): Promise<Result> {
  const pending = new Set(dates)
  const previous = new Map<string, DayLabel>()
  const attempt = labelId === null ? attemptFor(user, dates, form) : null
  if (attempt) {
    for (const date of attempt.done) pending.delete(date)
    remember(user, attempt)
  } else {
    for (const month of new Set(dates.map(date => date.slice(0, 7)))) {
      if (user !== getCurrentUserId()) return { failed: dates, message: '계정이 바뀌어 등록을 중단했습니다.' }
      const result = await api<MonthData>('GET', `/api/calendar?month=${month}`)
      if (!result.ok || result.data?.month !== month || !Array.isArray(result.data.dayLabels)) {
        return { failed: dates, message: result.message || '기존 근무 라벨을 확인하지 못했습니다.' }
      }
      if (!Array.isArray(result.data.labels) || !result.data.labels.some(label => label.id === labelId)) {
        return { failed: dates, message: '선택한 근무 라벨이 없습니다. 다시 선택해 주세요.' }
      }
      for (const item of result.data.dayLabels) previous.set(item.date, item)
    }
    const replace = dates.filter(date => previous.has(date) && previous.get(date)?.labelId !== labelId)
    if (replace.length && !confirmReplace(`${replace.length}일의 기존 근무 라벨을 교체할까요?\n${replace.join(', ')}`)) {
      return { failed: dates, message: '근무 라벨 등록을 취소했습니다.' }
    }
    for (const date of dates) if (previous.get(date)?.labelId === labelId) pending.delete(date)
  }

  let error = ''
  for (const date of pending) {
    if (user !== getCurrentUserId()) {
      error = '계정이 바뀌어 등록을 중단했습니다.'
      break
    }
    const result = attempt
      ? await api<Schedule>('POST', '/api/schedules/range', { ...form, date, endDate: date, requestId: attempt.ids[date], preventDuplicate: true })
      : await api<DayLabel>('PUT', `/api/day-labels/${date}`, dayLabelChange(date, previous.get(date), labelId).body)
    if (!result.ok || result.data?.date !== date || (labelId !== null && (!('labelId' in result.data) || result.data.labelId !== labelId))) {
      error ||= result.message || '저장 결과를 확인할 수 없습니다.'
      if (result.status === 0 || result.status === 401 || result.code === ACCOUNT_CHANGED) break
      continue
    }
    pending.delete(date)
    if (attempt) {
      attempt.done.push(date)
      remember(user, attempt)
    }
  }
  if (pending.size) {
    return { failed: [...pending], message: `${error} 미완료 ${pending.size}일만 다시 등록해 주세요.` }
  }
  if (attempt) {
    fallback.delete(user)
    removeDraft(draft, user, 'pending')
  }
  return { failed: [], message: `${dates.length}일에 ${attempt ? '일정' : '근무 라벨'} 등록을 완료했습니다.` }
}

export async function registerBatch(value: BatchSelection, form: BatchSchedule, confirmReplace: ConfirmReplace = () => false): Promise<Result> {
  const dates = [...new Set(value.dates)].sort()
  const user = getCurrentUserId()
  if (!dates.length) return { failed: [], message: '날짜를 선택해 주세요.' }
  if (dates.some(date => !/^\d{4}-\d{2}-\d{2}$/.test(date) || date < '1900-01-01' || date > '2999-12-31' || addDays(date, 0) !== date)) {
    return { failed: dates, message: '1900년부터 2999년까지의 올바른 날짜를 선택해 주세요.' }
  }
  if (user === null) return { failed: dates, message: '다시 로그인해 주세요.' }
  if (running.has(user)) return { failed: dates, message: '이미 등록 중입니다.' }
  running.add(user)
  try {
    return await execute(user, dates, value.labelId, { ...form }, confirmReplace)
  } finally {
    running.delete(user)
  }
}
