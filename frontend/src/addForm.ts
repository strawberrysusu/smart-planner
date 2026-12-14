// 내 캘린더 "일정 추가" 칸의 값을 다루는 계산. npm test 로 확인한다 (tests/addForm.test.ts).
// 다른 파일을 가져올 때 .ts 까지 적는다 (Node 로 테스트를 돌린다)
import type { PendingRequest } from './requestIds.ts'

// 칸에 쓰고 있는 값 (날짜는 달력에서 고른 날짜를 쓴다)
export type AddFormValues = {
  startTime: string
  endTime: string
  title: string
  remindMinutes: number | null
  privateToMe: boolean
  allDay: boolean
  memo: string
  location: string
}

// 서버에 보내는 값: 위의 값 + 날짜
export type AddSent = AddFormValues & { date: string }

// 탭에 맡겨 두는 칸 (drafts.ts 의 SCHEDULE_DRAFT). pending = 보냈는데 성공을 확인하지 못한 추가 (같은 내용으로 다시 보내면 같은 요청 번호)
export type AddDraft = { values: AddFormValues; pending: PendingRequest<AddSent> | null }

export const EMPTY_ADD_FORM: AddFormValues = {
  startTime: '09:00',
  endTime: '',
  title: '',
  remindMinutes: null,
  privateToMe: false,
  allDay: false,
  memo: '',
  location: '',
}

export function setAllDay(values: AddFormValues, allDay: boolean): AddFormValues {
  return {
    ...values,
    allDay,
    startTime: allDay ? '00:00' : EMPTY_ADD_FORM.startTime,
    endTime: '',
    remindMinutes: null,
  }
}

// 맡겨 둔 값이 위 모양인지 보고, 아니면 빈 칸 (탭 저장소의 값은 그대로 믿지 않는다)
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
  const { allDay = false, memo = '', location = '' } = v
  if (
    typeof v.startTime !== 'string' ||
    typeof v.endTime !== 'string' ||
    typeof v.title !== 'string' ||
    typeof v.privateToMe !== 'boolean' ||
    typeof allDay !== 'boolean' ||
    typeof memo !== 'string' ||
    typeof location !== 'string' ||
    (remind !== null && typeof remind !== 'number')
  ) {
    return null
  }
  const values = {
    startTime: v.startTime,
    endTime: v.endTime,
    title: v.title,
    remindMinutes: remind as number | null,
    privateToMe: v.privateToMe,
    allDay,
    memo,
    location,
  }
  return allDay ? setAllDay(values, true) : values
}

// 시간 지정 일정의 시작 시각·알림과 나만 보기 설정은 다음 추가에도 유지한다.
export function clearedAfterAdd(values: AddFormValues): AddFormValues {
  return {
    ...EMPTY_ADD_FORM,
    startTime: values.allDay ? EMPTY_ADD_FORM.startTime : values.startTime,
    remindMinutes: values.allDay ? null : values.remindMinutes,
    privateToMe: values.privateToMe,
  }
}
