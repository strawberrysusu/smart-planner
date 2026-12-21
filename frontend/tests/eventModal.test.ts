// 이 파일 한눈에 보기: eventModal.test.ts
// 새 일정과 수정 창의 날짜 계산, 입력 검증, 실패했을 때 초안 보존을 확인해요.
// 예를 들어 기간 11~13일을 입력해 저장 요청을 두 번 빠르게 보내도 한 번만 처리하고, 실패하면 입력 칸이 남아야 해요.
// 실제 EventModal을 가상 문서에 그려요. 부모에게 넘긴 값은 saved에, 닫기 요청 횟수는 closed에 남겨 살펴봐요.
// 서버 데이터베이스에 저장하지 않고 onSave의 반환값(reply)을 직접 정해요.

import assert from 'node:assert/strict'
import { beforeEach, afterEach, after, test } from 'node:test'
import { act, createElement } from 'react'
import { Window, type HTMLSelectElement, type HTMLInputElement, type HTMLButtonElement, type HTMLElement } from 'happy-dom'
import { createServer } from 'vite'
import type { CalendarEvent } from '../src/ui/types/calendar.ts'

// happy-dom이 화면 요소를 제공해요. Vite로 .tsx를 읽어 오고 createRoot로 React가 버튼과 입력을 그릴 공간을 만들어요.
const win = new Window({ url: 'http://localhost/' })
const doc = win.document
Object.assign(globalThis, { window: win, document: doc, IS_REACT_ACT_ENVIRONMENT: true })
const { createRoot } = await import('react-dom/client')
const vite = await createServer({ configFile: false, server: { middlewareMode: true, hmr: false, watch: null } })
const { EventModal } = await vite.ssrLoadModule('/src/ui/components/EventModal.tsx')
let root: ReturnType<typeof createRoot>
let closed: number
let saved: { data: Omit<CalendarEvent, 'id'>; id?: string }[]
let reply: () => boolean | void | Promise<boolean | string | null | void>
const initial: CalendarEvent = { id: 's-7', date: '2026-12-31', startTime: '22:00', endTime: '06:30', title: '야간',
  calendarId: 'work', layer: 'focus', spoons: 1, icon: 'event', notes: '원본 메모', members: ['one'], privateToMe: true, remindMinutes: 15 }
// null을 넘기면 추가 창, 기존 일정을 넘기면 수정 창이에요. act는 클릭과 그리기 뒤에 React의 상태 변화가 반영되게 해요.
function render(initialEvent: CalendarEvent | null = null, isOpen = true) {
  return act(async () => root.render(createElement(EventModal, { isOpen, initialEvent, defaultDate: '2028-01-01', defaultTitle: '시험',
    categories: [{ id: 'work', label: '업무', layer: 'focus', colorLabel: 'teal-label', swatchClass: '', checkClass: '', icon: 'work' }],
    onClose: () => { closed++ }, onSave: (data: Omit<CalendarEvent, 'id'>, id?: string) => { saved.push({ data, id }); return reply() },
  })))
}
// querySelectorAll로 같은 종류의 칸을 모으고 map으로 값만 꺼내요. 날짜와 시각을 각각 시작·끝 순서로 비교할 수 있어요.
function inputs(type: string) { return [...doc.querySelectorAll<HTMLInputElement>(`input[type=${type}]`)] }
function dates() { return inputs('date').map(n => n.value) }
function times() { return inputs('time').map(n => n.value) }
// 테스트가 브라우저의 값 변경 동작을 직접 부르고 input과 change 이벤트도 보내요. 화면 글자와 React가 기억하는 값이 모두 바뀌어야 해요.
function edit(type: string, index: number, value: string) {
  return act(async () => {
    const n = inputs(type)[index]
    Object.getOwnPropertyDescriptor(win.HTMLInputElement.prototype, 'value')!.set!.call(n, value)
    n.dispatchEvent(new win.Event('input', { bubbles: true }))
    n.dispatchEvent(new win.Event('change', { bubbles: true }))
  })
}
function send() { doc.querySelector('form')!.dispatchEvent(new win.Event('submit', { bubbles: true, cancelable: true })) }
// 잘못된 입력이면 경고가 보이고 버튼도 잠기고, submit을 따로 발생시켜도 저장 함수가 불리지 않아야 해요.
// assert.match는 경고 글자가 /.../에 적은 규칙에 맞는지, equal은 저장 횟수가 같은지 확인해요.
async function checkBlocked(message: RegExp) {
  assert.match(doc.querySelector('[role=alert]')?.textContent ?? '', message)
  assert.equal(doc.querySelector<HTMLButtonElement>('button[type=submit]')!.disabled, true)
  const count = saved.length
  await act(async () => send())
  assert.equal(saved.length, count, 'Enter나 프로그램 제출도 저장을 건너뛴다')
}
// 각 검사 전에는 빈 화면과 성공하는 답으로 되돌려요. 검사 뒤에는 화면을 떼고 마지막에만 Vite와 가상 창을 닫아요.
beforeEach(() => {
  closed = 0; saved = []; reply = () => true
  doc.body.replaceChildren()
  root = createRoot(doc.body.appendChild(doc.createElement('div')))
})
afterEach(async () => { await act(async () => root.unmount()) })
after(async () => { await vite.close(); await win.happyDOM.close() })

test('새 일정의 종료 날짜는 같은 날로 따라가지만, 사용자가 잡은 여러 날 범위를 덮어쓰지 않는다', async () => {
  await render()
  assert.deepEqual(dates(), ['2028-01-01', '2028-01-01'])
  assert.deepEqual(times(), ['10:00', '11:00'])
  await edit('date', 0, '2028-02-28')
  assert.deepEqual(dates(), ['2028-02-28', '2028-02-28'])
  await edit('date', 1, '2028-03-02'); await edit('date', 0, '2028-02-29')
  await render() // 부모가 바빠지거나 날짜 라벨을 새 배열로 받아도 기간은 그대로
  assert.deepEqual(dates(), ['2028-02-29', '2028-03-02'])
  assert.match(doc.body.textContent, /2028-02-29 10:00 ~ 2028-03-02 11:00/)
  await act(async () => send()); assert.equal(closed, 1)
  assert.deepEqual([saved[0].data.date, saved[0].data.endDate], dates())
})

// 2028년은 윤년이에요. 시작일을 포함해서 1월 1일~12월 31일은 366일, 다음 해 1월 1일까지면 367일이에요.
test('거꾸로 된 날짜는 저장할 수 없고 윤년 366일은 가능하지만 367일은 안 된다', async () => {
  await render(); await edit('date', 1, '2027-12-31'); await checkBlocked(/종료 날짜.*이후/)
  await edit('date', 1, '2029-01-01'); await checkBlocked(/366일/)
  await edit('date', 1, '2028-12-31')
  assert.equal(doc.querySelector<HTMLButtonElement>('button[type=submit]')!.disabled, false)
  await act(async () => send()); assert.equal(saved.length, 1)
})

// sentinel은 특별한 뜻을 정해 둔 값이에요. 여기서는 종일임을 나타내는 00:00과 23:59가 날짜와 함께 전달되는지 봐요.
test('여러 날 시간 지정에는 끝 시각이 필요하지만 종일은 두 날짜와 sentinel을 저장한다', async () => {
  await render(); await edit('date', 1, '2028-01-04'); await edit('time', 1, '')
  await checkBlocked(/종료 시각이 필요/)
  await act(async () => doc.querySelector<HTMLButtonElement>('button[role=switch]')!.click())
  assert.deepEqual(times(), []); assert.deepEqual(dates(), ['2028-01-01', '2028-01-04'])
  assert.match(doc.body.textContent, /2028-01-01 ~ 2028-01-04 · 종일/)
  await act(async () => send())
  const e = saved[0].data
  assert.deepEqual([e.date, e.endDate, e.startTime, e.endTime, e.isAllDay, e.spoons], ['2028-01-01', '2028-01-04', '00:00', '23:59', true, 0])
})

// 표시용 끝 23:55와 실제 종료 미정(null)을 따로 주고, 편집한 뒤에도 원래 빈 끝 시각을 유지하는지 검사해요.
test('같은 날 같은/이른 끝 시각은 안 되며, 끝 없는 한 시각 일정은 표시용 끝을 저장하지 않는다', async () => {
  await render({ ...initial, endDate: null, sourceEndTime: null, startTime: '23:58', endTime: '23:55' })
  assert.deepEqual(dates(), ['2026-12-31', '2026-12-31']); assert.deepEqual(times(), ['23:58', ''])
  await edit('time', 1, '23:58'); await checkBlocked(/늦어야/)
  await edit('time', 1, '09:00'); await checkBlocked(/늦어야/)
  await edit('time', 1, ''); await act(async () => send())
  assert.equal(saved[0].data.endTime, ''); assert.equal(saved[0].data.endDate, initial.date)
})

test('연말 야간 일정은 다음 날로 열리고, 명시적 종료 날짜가 있으면 원래 범위가 우선한다', async () => {
  await render(initial)
  assert.deepEqual(dates(), ['2026-12-31', '2027-01-01']); assert.deepEqual(times(), ['22:00', '06:30'])
  await act(async () => send()); assert.equal(saved[0].data.endDate, '2027-01-01')
  await render(null, false); await render({ ...initial, endDate: '2027-01-03' })
  await edit('text', 0, '새 제목'); await act(async () => send())
  const { data, id } = saved[1]
  assert.deepEqual([id, data.title, data.date, data.endDate, data.startTime, data.endTime, data.notes, data.privateToMe, data.remindMinutes, data.members],
    ['s-7', '새 제목', '2026-12-31', '2027-01-03', '22:00', '06:30', '원본 메모', true, 15, ['one']])
})

test('같은 일정 재등록 안내는 창을 닫지 않고 제목·기간·선택한 색상을 보존한다', async () => {
  const message = '같은 날짜와 시간에 같은 제목의 일정이 이미 있어요.'
  reply = async () => message
  await render(); await edit('text', 0, '회의'); await edit('date', 1, '2028-01-04')
  const color = doc.querySelector<HTMLSelectElement>('select[aria-describedby="event-color-hint"]')!
  await act(async () => { color.value = 'yellow'; color.dispatchEvent(new win.Event('change', { bubbles: true })) })
  await act(async () => send())
  assert.equal(doc.querySelector('[role=alert]')!.textContent, message)
  assert.equal(closed, 0); assert.equal(saved.length, 1)
  assert.equal(inputs('text')[0].value, '회의'); assert.equal(color.value, 'yellow')
  assert.deepEqual(dates(), ['2028-01-01', '2028-01-04'])
  await edit('text', 0, '다른 회의')
  assert.equal(doc.querySelector('[role=alert]'), null)
})

test('오프라인에서는 저장을 막고 입력을 보존하며 연결이 돌아오면 같은 입력으로 저장한다', async () => {
  try {
    await render()
    await act(async () => { win.dispatchEvent(new win.Event('offline')) })
    await edit('text', 0, '오프라인 회의')
    await act(async () => send())
    assert.equal(saved.length, 0)
    assert.equal(closed, 0)
    assert.match(doc.querySelector('[role=alert]')?.textContent ?? '', /오프라인.*저장하지 못했어요/)
    assert.equal(inputs('text')[0].value, '오프라인 회의')

    await act(async () => { win.dispatchEvent(new win.Event('online')) })
    await act(async () => send())
    assert.equal(saved.length, 1)
    assert.equal(saved[0].data.title, '오프라인 회의')
    assert.equal(closed, 1)
  } finally {
    await act(async () => { win.dispatchEvent(new win.Event('online')) })
  }
})

test('저장 중에는 닫기와 중복 요청을 막고 false/예외 후에도 입력과 재시도를 보존한다', async () => {
  // Promise를 일부러 바로 끝내지 않고 resolve에 끝낼 함수를 기록해요. 저장 대기 중 클릭과 실패 후 재시도를 분리해서 살펴볼 수 있어요.
  let resolve!: (ok: boolean) => void
  reply = () => new Promise(done => { resolve = done })
  await render(); await edit('text', 0, '유지할 제목'); await edit('date', 1, '2028-01-08')
  await act(async () => { send(); send() })
  assert.equal(saved.length, 1); assert.equal(doc.querySelector('fieldset')!.disabled, true)
  await act(async () => { doc.querySelector<HTMLButtonElement>('button[aria-label=닫기]')!.click(); (doc.querySelector('[role=dialog]')!.parentElement as HTMLElement).click() })
  assert.equal(closed, 0)
  await render(); await act(async () => resolve(false))
  assert.equal(closed, 0); assert.equal(inputs('text')[0].value, '유지할 제목'); assert.equal(dates()[1], '2028-01-08')
  assert.match(doc.querySelector('[role=alert]')!.textContent, /다시 시도/)
  reply = async () => { throw new Error('offline') }; await act(async () => send()); assert.equal(closed, 0)
  reply = () => undefined; await act(async () => send()); assert.equal(closed, 1)
  assert.deepEqual(saved[0].data, saved[2].data)
})

// 이전 요청을 기다리는 중에 닫은 뒤 새 창을 열어요. 이전 창의 뒤늦은 성공이 지금 창을 닫아 버리면 실패해요.
test('강제로 닫고 다시 연 뒤에는 이전 요청이 새 초안을 닫지 않는다', async () => {
  let resolve!: (ok: boolean) => void
  reply = () => new Promise(done => { resolve = done })
  await render(initial); await act(async () => send())
  await render(null, false); await render(); await edit('text', 0, '새 초안')
  await act(async () => resolve(true))
  assert.equal(closed, 0); assert.equal(inputs('text')[0].value, '새 초안')
})

test('기존 하루 종일 일정을 시간으로 바꿔도 날짜는 같고 다시 종일로 바꾸면 sentinel이 유지된다', async () => {
  await render({ ...initial, startTime: '00:00', endTime: '23:59', isAllDay: true })
  const toggle = () => act(async () => doc.querySelector<HTMLButtonElement>('button[role=switch]')!.click())
  assert.deepEqual(dates(), ['2026-12-31', '2026-12-31']); assert.deepEqual(times(), [])
  await toggle(); assert.deepEqual(times(), ['10:00', '11:00'])
  await toggle(); await act(async () => send())
  assert.deepEqual([saved[0].data.isAllDay, saved[0].data.startTime, saved[0].data.endTime], [true, '00:00', '23:59'])
})

// 확인 창 대신 allow에 따라 답하는 함수를 잠시 넣고 몇 번 불렸는지도 세요. finally에서 가상 창에 붙인 임시 함수를 치워요.
test('내용을 바꾸지 않았으면 바로 닫고, 바꾼 내용은 폐기에 동의한 경우에만 닫는다', async () => {
  const dialog = () => doc.querySelector<HTMLElement>('[role=alertdialog]')
  const answer = (action: 'cancel' | 'confirm') => act(async () => {
    dialog()!.querySelector<HTMLButtonElement>(`button[data-action="${action}"]`)!.click()
  })
  const close = () => act(async () => doc.querySelector<HTMLButtonElement>('button[aria-label=닫기]')!.click())
  await render(); await close(); assert.equal(closed, 1); assert.equal(dialog(), null)
  await edit('date', 1, '2028-01-02'); await close(); assert.equal(closed, 1)
  assert.match(dialog()!.textContent!, /저장하지 않은 변경 사항을 버릴까요/)
  assert.equal(dates()[1], '2028-01-02')
  await answer('cancel'); assert.equal(dialog(), null); assert.equal(closed, 1)
  await close(); await answer('confirm'); assert.equal(closed, 2); assert.equal(dialog(), null)
})

const pickLabel = (text: string) => act(async () => {
  const option = [...doc.querySelectorAll<HTMLButtonElement>('button')].find(b => b.textContent.trim() === text)
  assert.ok(option, text)
  option.click()
})

async function renderOther() {
  const calls: unknown[][] = []
  await act(async () => root.render(createElement(EventModal, {
    isOpen: true, initialEvent: null, defaultDate: '2028-01-01', defaultTitle: '도서관',
    categories: [{ id: '-1', label: '기타', layer: 'focus', colorLabel: 'olive-label', swatchClass: '', checkClass: '', icon: 'label' }],
    dayLabels: [{ date: '2028-01-02', labelId: -1, customName: '면접', customColor: 'purple' }],
    onClose() {}, onSave: (...args: unknown[]) => { calls.push(args); return true },
  })))
  return calls
}

test('기타 입력은 빈 이름으로 저장 불가, 날짜 라벨 색과 일정 색을 분리하고 저장 시에만 반영', async () => {
  const calls = await renderOther()
  await pickLabel('기타')
  assert.equal(inputs('radio').length, 7)
  await edit('text', 1, '   ')
  await act(async () => send())
  assert.equal(calls.length, 0)
  await edit('text', 1, ' 독서 모임 ')
  await act(async () => inputs('radio').find(n => n.value === 'teal')!.click())
  await act(async () => send())
  assert.equal(calls.length, 1)
  const [event, , picked, other] = calls[0]
  assert.equal((event as CalendarEvent).calendarId, '-1')
  assert.equal((event as CalendarEvent).eventColor, '')
  assert.equal(picked, true)
  assert.deepEqual(other, { customName: '독서 모임', customColor: 'teal' })
})

test("'기타' 칸에서 내 라벨로 추가하면 새 라벨이 일정의 라벨로 골라지고, 실패하면 까닭과 입력이 남는다", async () => {
  const other = { id: '-1', label: '기타', layer: 'focus', colorLabel: 'olive-label', swatchClass: '', checkClass: '', icon: 'label' }
  const calls: unknown[][] = []; const asked: unknown[] = []
  let answer: number | string = '같은 이름의 라벨이 이미 있습니다.'
  const draw = (categories: unknown[]) => act(async () => root.render(createElement(EventModal, {
    isOpen: true, initialEvent: null, defaultDate: '2028-01-01', defaultTitle: '도서관', categories, dayLabels: [],
    onClose() {}, onSave: (...args: unknown[]) => { calls.push(args); return true },
    onCreateLabel: async (value: unknown) => { asked.push(value); return answer },
  })))
  const button = () => [...doc.querySelectorAll<HTMLButtonElement>('button')].find(b => b.textContent === '내 라벨로 추가')!
  await draw([other])
  await pickLabel('기타')
  assert.equal(button().disabled, true, '이름이 비면 추가할 수 없다')
  await edit('text', 1, ' 공부 ')
  await pickLabel('내 라벨로 추가')
  assert.deepEqual(asked, [{ customName: '공부', customColor: 'blue' }])
  assert.match(doc.querySelector('[aria-label="기타 라벨 편집"] [role=alert]')!.textContent, /이미 있습니다/)
  assert.equal(inputs('text')[1].value, ' 공부 ')
  answer = 9
  await pickLabel('내 라벨로 추가')
  assert.equal(doc.querySelector('[aria-label="기타 라벨 편집"]'), null)
  await draw([{ ...other, id: '9', label: '공부' }, other])
  await act(async () => send())
  const [event, , picked, custom] = calls[0]
  assert.deepEqual([(event as CalendarEvent).calendarId, picked, custom], ['9', true, undefined])
})

test('기타 편집 취소는 별도의 라벨 저장을 유발하지 않고 날짜를 바꾸면 저장된 이름·색을 복원', async () => {
  const calls = await renderOther()
  await edit('date', 0, '2028-01-02')
  await pickLabel('기타 · 면접')
  assert.equal(inputs('text')[1].value, '면접')
  assert.equal(inputs('radio').find(r => r.checked)?.value, 'purple')
  await edit('text', 1, '수정 중')
  await pickLabel('편집 취소')
  assert.equal(inputs('radio').length, 0)
  await act(async () => send())
  assert.equal(calls[0][2], false)
  assert.equal(calls[0][3], undefined)
})

// 원본의 날짜 라벨과 현재 날짜 라벨을 다르게 줘서, 원본 라벨을 복사하거나 다시 쓰지 않는지 살펴봐요.
async function renderCopy(duplicateFrom: CalendarEvent) {
  const calls: [Omit<CalendarEvent, 'id'>, string | undefined, boolean, unknown][] = []
  await act(async () => root.render(createElement(EventModal, {
    isOpen: true, initialEvent: null, duplicateFrom, defaultDate: duplicateFrom.date, defaultCalendarId: '3',
    categories: [{ id: '3', label: '근무', layer: 'focus', colorLabel: 'teal-label', icon: 'work' }],
    onClose: () => { closed++ },
    onSave: (...args: typeof calls[number]) => { calls.push(args); return reply() },
  })))
  return calls
}

test('복사본은 저장할 때만 한 번 생성하고, 계정 메모와 기본 알림은 유지하되 공유·초대·원본 번호는 넘기지 않는다', async () => {
  const source = Object.freeze({ ...initial, endDate: '2027-01-03', sourceEndTime: '06:30',
    privateToMe: false, memoShared: true, legacyLocalNote: '기기 메모', revision: 8, invitees: ['two'],
    remindMinutes: 30, eventColor: 'purple', address: '회의실', meetingUrl: 'https://example.org/meet' })
  await render()
  const calls = await renderCopy(source)
  assert.equal(doc.querySelector('[role=dialog]')!.getAttribute('aria-label'), '일정 복사')
  assert.match(doc.body.textContent, /기본적으로 나만 보기.*메모 공유는 꺼져/)
  assert.doesNotMatch(doc.body.textContent, /이전 메모|기기 메모/)
  assert.equal(inputs('text')[0].value, source.title)
  assert.deepEqual(dates(), [source.date, source.endDate]); assert.deepEqual(times(), ['22:00', '06:30'])
  assert.equal(doc.querySelector('textarea')!.value, source.notes)
  assert.deepEqual([...doc.querySelectorAll('select')].map(s => s.value), ['purple', '30'])
  assert.deepEqual(inputs('checkbox').map(n => n.checked), [false, true])
  assert.equal(inputs('checkbox')[0].disabled, true)
  await edit('text', 0, '새 회의')
  assert.equal(calls.length, 0)
  let finish!: (ok: boolean) => void
  reply = () => new Promise(resolve => { finish = resolve })
  await pickLabel('복사본 저장'); await act(async () => send())
  assert.equal(calls.length, 1); assert.equal(closed, 0)
  await act(async () => finish(true)); assert.equal(closed, 1)
  const [data, id, picked, other] = calls[0]
  assert.deepEqual([id, picked, other, data.calendarId], [undefined, false, undefined, '3'])
  for (const key of ['id', 'revision', 'legacyLocalNote', 'members', 'invitees']) assert.equal(key in data, false, key)
  assert.deepEqual([data.title, data.notes, data.address, data.meetingUrl, data.eventColor, data.remindMinutes, data.privateToMe, data.memoShared],
    ['새 회의', source.notes, source.address, source.meetingUrl, 'purple', 30, true, false])
  assert.equal(source.title, initial.title)
})

test('복사할 때 종료 미정은 표시용 시각 대신 빈칸으로 두고, 다른 원본으로 바꾸면 종일 기간을 새로 채운다', async () => {
  const calls = await renderCopy({ ...initial, sourceEndTime: null, notes: '', legacyLocalNote: '가져오지 않음' })
  assert.deepEqual(times(), ['22:00', '']); assert.equal(doc.querySelector('textarea')!.value, '')
  await edit('date', 0, '2027-01-02'); await pickLabel('복사본 저장')
  const [data, , picked] = calls[0]
  assert.deepEqual([data.date, data.endDate, data.endTime, data.calendarId, picked], ['2027-01-02', '2027-01-02', '', 'none', false])
  const allDay = await renderCopy({ ...initial, id: 's-8', isAllDay: true, endDate: '2027-01-05', startTime: '00:00', endTime: '23:59' })
  assert.deepEqual(times(), []); assert.deepEqual(dates(), [initial.date, '2027-01-05'])
  await pickLabel('복사본 저장')
  const [full] = allDay[0]
  assert.deepEqual([full.isAllDay, full.startTime, full.endTime, full.endDate], [true, '00:00', '23:59', '2027-01-05'])
})

test('복사 초안을 수정하고 취소해도 원본이나 다음 새 일정에 반영되지 않는다', async () => {
  const source = structuredClone(initial)
  const calls = await renderCopy(source)
  await edit('text', 0, '버릴 제목')
  await pickLabel('취소')
  const dialog = doc.querySelector<HTMLElement>('[role=alertdialog]')!
  assert.ok(dialog)
  await act(async () => dialog.querySelector<HTMLButtonElement>('button[data-action=confirm]')!.click())
  assert.equal(closed, 1); assert.equal(calls.length, 0); assert.deepEqual(source, initial)
  await render(); assert.equal(inputs('text')[0].value, '시험')
  assert.equal(doc.querySelector('button[type=submit]')!.textContent, '일정 추가')
})

test('일정마다 라벨을 따로 정하고, 다시 누르면 떼어서 그날의 날짜 라벨을 따라간다', async () => {
  const calls: [CalendarEvent, string | undefined, boolean, unknown][] = []
  const category = (id: string, label: string) => ({ id, label, layer: 'focus', colorLabel: 'olive-label', swatchClass: '', checkClass: '', icon: 'label' })
  const open = (props: object) => act(async () => root.render(createElement(EventModal, {
    key: calls.length, isOpen: true, initialEvent: null, defaultDate: '2028-01-01', defaultTitle: '공부',
    categories: [category('3', '공부'), category('4', '면접'), category('-1', '기타')],
    dayLabels: [{ date: '2028-01-01', labelId: 3 }, { date: initial.date, labelId: 4 }],
    onClose() {}, onSave: (...args: typeof calls[number]) => { calls.push(args); return true }, ...props,
  })))
  // 고른 라벨 번호, 직접 골랐는지, 떼었는지(null), 기타 내용 순서예요.
  const submit = async () => {
    await act(async () => send())
    const [data, , picked, other] = calls.at(-1)!
    return [data.calendarId, picked, data.occurrenceLabel, other]
  }
  const own = (labelId: number) => ({ ...initial, occurrenceLabel: { labelId, customName: labelId === -1 ? '독서' : '공부', customColor: 'teal' } })
  await open({})
  assert.match(doc.body.textContent, /이 일정에만 적용돼요/)
  assert.deepEqual(await submit(), ['3', false, undefined, undefined], '고르지 않으면 날짜 라벨을 따라간다')
  await open({})
  await pickLabel('면접')
  await edit('date', 0, '2028-01-05')
  assert.deepEqual(await submit(), ['4', true, undefined, undefined], '고른 라벨은 날짜를 옮겨도 그대로')
  await open({})
  await pickLabel('면접')
  await pickLabel('면접')
  assert.deepEqual(await submit(), ['3', false, undefined, undefined])
  await open({ initialEvent: own(3) })
  assert.deepEqual(await submit(), ['3', false, undefined, undefined], '다른 내용만 고치면 라벨을 보내지 않는다')
  await open({ initialEvent: own(3) })
  await pickLabel('공부')
  await edit('date', 0, '2028-01-01')
  await edit('date', 0, initial.date)
  assert.deepEqual(await submit(), ['4', false, null, undefined], '떼면 날짜 라벨로 돌아간다')
  await open({ initialEvent: own(-1) })
  await pickLabel('기타 · 독서')
  await pickLabel('기타 해제')
  assert.deepEqual(await submit(), ['4', false, null, undefined])
  await open({ duplicateFrom: own(3) })
  await pickLabel('복사본 저장')
  assert.deepEqual(await submit(), ['3', true, undefined, undefined], '복사본도 일정의 라벨을 가져간다')
  await open({ duplicateFrom: own(-1) })
  assert.deepEqual((await submit())[3], { customName: '독서', customColor: 'teal' })
})

async function renderRecurring(labelId: number | null, editing = labelId !== null) {
  const calls: unknown[][] = []
  const occurrenceLabel = labelId === null ? null : { labelId, customName: '기존 회차', customColor: 'purple' }
  await act(async () => root.render(createElement(EventModal, {
    isOpen: true, isRecurring: editing, defaultDate: '2028-01-01', defaultTitle: '도서관',
    initialEvent: editing ? { ...initial, date: '2028-01-01', endTime: '23:00', occurrenceLabel, eventColor: 'orange' } : null,
    categories: [{ id: '-1', label: '기타' }, { id: '7', label: '업무' }, { id: '8', label: '수업' }],
    dayLabels: [{ date: '2028-01-01', labelId: 8 }, { date: '2028-01-02', labelId: -1, customName: '날짜용', customColor: 'green' }],
    onClose() {}, onSave: (...args: unknown[]) => { calls.push(args); return true },
  })))
  return calls
}

test('회차 기타의 이름·색과 편집 초안은 날짜 이동 후에도 유지되고 취소하면 선택하지 않은 상태로 저장한다', async () => {
  const calls = await renderRecurring(-1)
  await pickLabel('기타 · 기존 회차')
  assert.equal(inputs('text')[1].value, '기존 회차')
  assert.equal(inputs('radio').find(r => r.checked)?.value, 'purple')
  await edit('text', 1, '새 이름')
  await edit('date', 0, '2028-01-02')
  assert.equal(inputs('text')[1].value, '새 이름')
  await pickLabel('편집 취소')
  await act(async () => send())
  assert.equal((calls[0][0] as CalendarEvent).calendarId, '-1')
  assert.equal((calls[0][0] as CalendarEvent).eventColor, 'orange')
  assert.deepEqual(calls[0].slice(1, 4), ['s-7', false, undefined])
})

test('일반 회차의 저장된 이름을 표시하고 직접 선택한 일반 라벨은 기타 취소와 날짜 이동 후에도 유지한다', async () => {
  const calls = await renderRecurring(7)
  assert.match(doc.querySelector('[aria-pressed=true]')!.textContent, /기존 회차/)
  assert.match(doc.body.textContent, /다른 일정의 날짜 라벨은 바뀌지 않아요/)
  await pickLabel('수업')
  await pickLabel('기타')
  assert.equal(inputs('text')[1].value, '')
  await pickLabel('편집 취소')
  await edit('date', 0, '2028-01-02')
  await act(async () => send())
  assert.equal((calls[0][0] as CalendarEvent).calendarId, '8')
  assert.deepEqual(calls[0].slice(1, 4), ['s-7', true, undefined])
})

test('반복 추가 시 기타 이름은 필수이고 선택한 색과 이름은 다른 날짜 라벨로 바뀌지 않는다', async () => {
  const calls = await renderRecurring(null)
  await act(async () => {
    const select = doc.querySelector<HTMLSelectElement>('select[aria-label="반복"]')!
    select.value = 'DAILY'
    select.dispatchEvent(new win.Event('change', { bubbles: true }))
  })
  assert.match(doc.body.textContent, /다른 일정의 날짜 라벨은 바뀌지 않아요/)
  await edit('date', 2, '2028-01-05')
  await pickLabel('기타')
  await edit('text', 1, '   ')
  await act(async () => send())
  assert.equal(calls.length, 0)
  await edit('text', 1, '  연습 ')
  await act(async () => inputs('radio').find(r => r.value === 'teal')!.click())
  await edit('date', 0, '2028-01-02')
  await act(async () => send())
  assert.deepEqual(calls[0].slice(2, 4), [true, { customName: '연습', customColor: 'teal' }])
})

test('스냅샷 없는 기존 반복 일정에서 직접 고른 일반 라벨도 날짜 이동으로 바뀌지 않는다', async () => {
  const calls = await renderRecurring(null, true)
  assert.match(doc.body.textContent, /다른 일정의 날짜 라벨은 바뀌지 않아요/)
  await pickLabel('업무')
  await edit('date', 0, '2028-01-02')
  await act(async () => send())
  assert.equal((calls[0][0] as CalendarEvent).calendarId, '7')
  assert.deepEqual(calls[0].slice(1, 4), ['s-7', true, undefined])
})

test('회차 기타 편집은 이동한 날짜가 아니라 회차 이름과 색을 복원하고 바꾼 값만 넘긴다', async () => {
  const calls = await renderRecurring(-1)
  await edit('date', 0, '2028-01-02')
  await pickLabel('기타 · 기존 회차')
  assert.equal(inputs('text')[1].value, '기존 회차')
  assert.equal(inputs('radio').find(r => r.checked)?.value, 'purple')
  await edit('text', 1, ' 서류 제출 ')
  await act(async () => inputs('radio').find(r => r.value === 'yellow')!.click())
  await act(async () => send())
  assert.equal((calls[0][0] as CalendarEvent).eventColor, 'orange')
  assert.deepEqual(calls[0].slice(1, 4), ['s-7', true, { customName: '서류 제출', customColor: 'yellow' }])
})

test('반복 적용 범위 선택을 취소하면 오류 없이 수정 초안을 유지한다', async () => {
  reply = async () => null
  await render(initial); await edit('text', 0, '서류 제출'); await act(async () => send())
  assert.equal(closed, 0)
  assert.equal(inputs('text')[0].value, '서류 제출')
  assert.equal(doc.querySelector('[role=alert]'), null)
  assert.equal(doc.querySelector('fieldset')!.disabled, false)
})

test('공개 회차에서 새 메모를 입력하면 이전 공유 동의가 새 내용에 자동 적용되지 않는다', async () => {
  await act(async () => root.render(createElement(EventModal, {
    isOpen: true, isRecurring: true, initialEvent: { ...initial, privateToMe: false, memoShared: true },
    defaultDate: initial.date, categories: [], onClose() {},
    onSave: (data: Omit<CalendarEvent, 'id'>) => { saved.push({ data }); return true },
  })))
  const sharing = inputs('checkbox').find(n => n.closest('label')?.textContent.includes('메모도 팀원에게 공개'))!
  assert.equal(sharing.checked, true)
  const memo = doc.querySelector('textarea')!
  await act(async () => {
    Object.getOwnPropertyDescriptor(win.HTMLTextAreaElement.prototype, 'value')!.set!.call(memo, '새 비공개 내용')
    memo.dispatchEvent(new win.Event('input', { bubbles: true }))
  })
  assert.equal(sharing.checked, false)
  await act(async () => send())
  assert.equal(saved[0].data.memoShared, false)
  assert.equal(saved[0].data.notes, '새 비공개 내용')
})
