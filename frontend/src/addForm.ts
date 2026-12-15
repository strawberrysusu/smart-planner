import type { PendingRequest } from './requestIds.ts'

export type AddFormValues = {
  endDate?: string
  startTime: string
  endTime: string
  title: string
  remindMinutes: number | null
  privateToMe: boolean
}

export type AddSent = AddFormValues & { date: string }

export type AddDraft = { values: AddFormValues; pending: PendingRequest<AddSent> | null }

export const EMPTY_ADD_FORM: AddFormValues = { startTime: '09:00', endTime: '', title: '', remindMinutes: null, privateToMe: false }

export function readAddDraft(value: unknown): AddDraft {
  const empty: AddDraft = { values: EMPTY_ADD_FORM, pending: null }
  if (typeof value !== 'object' || value === null) {
    return empty
  }
  const v = value as { values?: unknown; pending?: unknown }
  const values = readValues(v.values)
  if (values === null) {
    return empty
  }
  let pending: AddDraft['pending'] = null
  if (typeof v.pending === 'object' && v.pending !== null) {
    const p = v.pending as { requestId?: unknown; sent?: unknown }
    const sent = readValues(p.sent)
    const date = (p.sent as { date?: unknown } | undefined)?.date
    if (typeof p.requestId === 'string' && sent !== null && typeof date === 'string') {
      pending = { requestId: p.requestId, sent: { ...sent, date } }
    }
  }
  return { values, pending }
}

function readValues(value: unknown): AddFormValues | null {
  if (typeof value !== 'object' || value === null) {
    return null
  }
  const v = value as Record<string, unknown>
  const remind = v.remindMinutes
  if (
    typeof v.startTime !== 'string' ||
    typeof v.endTime !== 'string' ||
    (v.endDate != null && typeof v.endDate !== 'string') ||
    typeof v.title !== 'string' ||
    typeof v.privateToMe !== 'boolean' ||
    (remind !== null && typeof remind !== 'number')
  ) {
    return null
  }
  return {
    startTime: v.startTime,
    endTime: v.endTime,
    title: v.title,
    remindMinutes: remind as number | null,
    privateToMe: v.privateToMe,
    ...(typeof v.endDate === 'string' && v.endDate ? { endDate: v.endDate } : {}),
  }
}

export function clearedAfterAdd(values: AddFormValues): AddFormValues {
  const { endDate: _endDate, ...rest } = values
  return { ...rest, title: '', endTime: '' }
}
