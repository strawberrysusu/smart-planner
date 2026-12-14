// 이 파일 한눈에 보기: addForm.ts
// [이 파일을 찾는 경우]
// 기존 개인 달력 CalendarPage 의 일정 추가 칸에서 입력 중인 값을 임시로 보관하고 읽는 방법이에요.
// 현재 주 화면 PlannerApp 의 일정 저장을 찾는다면 그 파일의 handleSaveEvent 와 EventModal.tsx 를 보세요.
//
// [예로 따라가기]
// "도서관"을 9시부터 11시까지로 적었는데 응답을 못 받았다면, 입력한 내용과 보내 본 요청 번호를 구분해 기억해요.
// 성공하면 다음 일정을 위해 제목·종료 시각·종료일은 비워요. 서버가 실제 저장을 마쳤는지 확인하는 일은 바깥 화면이 해요.

// 내 캘린더 "일정 추가" 칸의 값을 다루는 계산. npm test 로 확인한다 (tests/addForm.test.ts).
// 다른 파일을 가져올 때 .ts 까지 적는다 (Node 로 테스트를 돌린다)
import type { PendingRequest } from './requestIds.ts'

// type 은 사용할 값의 종류와 칸을 정해요. endDate? 는 종료일 칸이 빠져 있어도 된다는 뜻이에요.
// 칸에 쓰고 있는 값 (날짜는 달력에서 고른 날짜를 쓴다)
export type AddFormValues = {
  endDate?: string // 종료일을 고르지 않은 초안은 예전과 같은 모양으로 보존
  startTime: string
  endTime: string
  title: string
  // null 은 알림 선택 없음, boolean 은 나만 보기를 켰는지 나타내는 참·거짓 값이에요.
  remindMinutes: number | null
  privateToMe: boolean
}

// & 로 기존 칸에 시작 날짜 하나를 더해요. 화면의 입력과 달력에서 고른 날짜를 합쳐 보내는 모양이에요.
// 서버에 보내는 값: 위의 값 + 날짜
export type AddSent = AddFormValues & { date: string }

// values 는 지금 쓰던 값이에요. pending 은 앞서 보낸 내용이라 이후 입력을 고쳤다면 두 값이 다를 수도 있어요.
// 탭에 맡겨 두는 칸 (drafts.ts 의 SCHEDULE_DRAFT). pending = 보냈는데 성공을 확인하지 못한 추가 (같은 내용으로 다시 보내면 같은 요청 번호)
export type AddDraft = { values: AddFormValues; pending: PendingRequest<AddSent> | null }

// 초기 화면은 09:00 시작, 종료와 제목은 비어 있고 알림과 나만 보기는 꺼져 있어요.
export const EMPTY_ADD_FORM: AddFormValues = { startTime: '09:00', endTime: '', title: '', remindMinutes: null, privateToMe: false }

// readAddDraft 는 브라우저에 맡긴 초안을 읽어요. unknown 은 어떤 자료인지 확인하기 전까지 모른다는 뜻이에요.
// 맡겨 둔 값이 위 모양인지 보고, 아니면 빈 칸 (탭 저장소의 값은 그대로 믿지 않는다)
export function readAddDraft(value: unknown): AddDraft {
  const empty: AddDraft = { values: EMPTY_ADD_FORM, pending: null }
  // 객체가 아니거나 값 자체가 비어 있으면 기본값을 돌려줘요. typeof null 도 object 라서 null 을 따로 확인해요.
  if (typeof value !== 'object' || value === null) {
    return empty
  }
  // as 는 자바스크립트 값을 바꾸지 않아요. 칸의 이름만 알려 두고 실제 입력 검사는 readValues 에서 해요.
  const v = value as { values?: unknown; pending?: unknown }
  const values = readValues(v.values)
  if (values === null) {
    return empty
  }
  // 보내 본 기록이 없거나 일부가 망가졌더라도 정상적으로 읽은 입력값은 남겨요.
  let pending: AddDraft['pending'] = null
  if (typeof v.pending === 'object' && v.pending !== null) {
    const p = v.pending as { requestId?: unknown; sent?: unknown }
    const sent = readValues(p.sent)
    // ?. 는 sent 가 있을 때만 date 를 읽어요. 이전 요청 번호와 보냈던 날짜까지 글자여야 기록을 다시 사용해요.
    const date = (p.sent as { date?: unknown } | undefined)?.date
    if (typeof p.requestId === 'string' && sent !== null && typeof date === 'string') {
      pending = { requestId: p.requestId, sent: { ...sent, date } }
    }
  }
  // 확인이 끝난 입력과 이전 요청을 함께 돌려줘요.
  return { values, pending }
}

// readValues 는 화면 입력과 보냈던 값 두 곳에 같은 검사를 적용해요.
function readValues(value: unknown): AddFormValues | null {
  if (typeof value !== 'object' || value === null) {
    return null
  }
  // Record<string, unknown> 은 이름은 글자지만 각 값의 종류는 아직 확인해야 하는 상자예요.
  const v = value as Record<string, unknown>
  const remind = v.remindMinutes
  // || 는 하나라도 해당하면 참이에요. 시각·제목이 글자가 아니거나 공개 여부가 참·거짓이 아니면 실패해요.
  // 여기서는 자료 모양을 봐요. 날짜가 실제 있는 날인지 같은 항목별 검사는 별도로 필요해요.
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
  // 확인한 칸만 새 상자에 넣어요. ... 는 다른 상자에 담긴 칸을 펼쳐 넣는 문법이에요.
  return {
    startTime: v.startTime,
    endTime: v.endTime,
    title: v.title,
    remindMinutes: remind as number | null,
    privateToMe: v.privateToMe,
    ...(typeof v.endDate === 'string' && v.endDate ? { endDate: v.endDate } : {}),
  }
}

// { endDate: _endDate, ...rest } 는 종료일을 따로 꺼내고 나머지만 rest 로 모아요.
// 그 나머지를 복사한 다음 제목과 끝 시각만 덮어써서 시작 시각, 알림, 공개 여부는 유지해요.
// 다음 일정에 종료일이 뜻하지 않게 따라가지 않도록 제목·종료 시각과 함께 비운다.
export function clearedAfterAdd(values: AddFormValues): AddFormValues {
  const { endDate: _endDate, ...rest } = values
  return { ...rest, title: '', endTime: '' }
}
