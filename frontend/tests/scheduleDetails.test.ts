// 이 파일 한눈에 보기: scheduleDetails.test.ts
// 달력에 '회의'를 넣었다가 제목만 고쳤을 때 장소나 메모가 사라지지 않는지 확인해요.
// 날짜 전체에 붙인 라벨과 일정 하나의 색을 따로 다루고, 예전 기기 메모를 본인 모르게 올리지 않도록 검사해요.
// 화면의 자료를 만드는 serverEvents.ts → 입력 창 EventModal.tsx → 상세 화면 InspectorDrawer.tsx 순으로 살펴보세요.
// 마지막 검사에서는 PlannerApp도 열어 봐요. 실제 React 화면 코드를 사용하되 서버와 DB의 응답은 여기서 만들어 줘요.

import { after, afterEach, beforeEach, test } from 'node:test'
import assert from 'node:assert/strict'
import { act, createElement } from 'react'
import { Window, type HTMLButtonElement, type HTMLSelectElement } from 'happy-dom'
import { createServer } from 'vite'
import type { CalendarEvent } from '../src/ui/types/calendar.ts'

// 브라우저가 보통 제공하는 창과 문서를 happy-dom으로 준비해요. Vite의 ssrLoadModule로 화면 코드를 가져와요.
// 이렇게 해야 Node.js에서 버튼을 누르거나 입력하는 과정을 기기 화면을 띄우지 않고 따라갈 수 있어요.
const win = new Window({ url: 'http://localhost/' })
const doc = win.document
Object.assign(globalThis, { window: win, document: doc, IS_REACT_ACT_ENVIRONMENT: true })
const { createRoot } = await import('react-dom/client')
const vite = await createServer({ configFile: false, server: { middlewareMode: true, hmr: false, watch: null } })
const { makeEvent } = await vite.ssrLoadModule('/src/ui/data/serverEvents.ts')
const { EventModal } = await vite.ssrLoadModule('/src/ui/components/EventModal.tsx')
const { ScheduleDetails } = await vite.ssrLoadModule('/src/ui/components/InspectorDrawer.tsx')
const { getEventColorClasses } = await vite.ssrLoadModule('/src/ui/utils/calendarUtils.ts')
// 서버에서 내려온 7번 회의와, 브라우저에만 남아 있던 같은 일정의 메모를 일부러 따로 만들어요.
// { ...source, ...patch }는 기존 칸을 먼저 복사하고, 바꿔 보고 싶은 칸만 나중에 덮어쓰는 방식이에요.
const source = { id: 7, date: '2032-06-01', startTime: '10:00', endTime: '11:00', title: '회의', privateToMe: false }
const label = { id: 3, color: 'green' }
const legacy = { 'personal:7': '브라우저에만 남긴 메모' }
const event = (patch = {}, key = 's-7'): CalendarEvent => makeEvent({ ...source, ...patch }, label, '2', legacy, key)
let root: ReturnType<typeof createRoot>
// 새 검사마다 화면을 붙일 빈자리를 만들어요. 이전 검사의 메모나 단추가 남으면 엉뚱한 값을 읽을 수 있어요.
// afterEach는 각 검사가 끝나면 그 화면을 떼어 내고, after는 마지막에 창과 도구를 닫아요.
beforeEach(() => { doc.body.replaceChildren(); root = createRoot(doc.body.appendChild(doc.createElement('div'))) })
afterEach(async () => { await act(async () => root.unmount()) })
after(async () => { await vite.close(); await win.happyDOM.close() })

// saves는 저장 버튼을 눌렀을 때 부모 화면으로 전달된 자료를 순서대로 모아요.
// onSave에 전달되는 picked는 사용자가 날짜 라벨을 직접 골랐는지 알려 줘요. 일정 색과는 별도예요.
// act는 실행한 동작에 따라 React가 화면에 바뀐 내용을 반영할 때까지 기다리게 해요.
async function open(initialEvent = event()) {
  const saves: { data: CalendarEvent; picked: boolean }[] = []
  await act(async () => root.render(createElement(EventModal, {
    isOpen: true, initialEvent, defaultDate: source.date,
    categories: [{ id: '3', label: '근무', layer: 'recovery', colorLabel: 'sage-emerald', icon: 'label' }],
    onClose() {}, onSave(data: CalendarEvent, _id: string, picked: boolean) { saves.push({ data, picked }); return true },
  })))
  return saves
}
const submit = () => act(async () => { doc.querySelector('form')!.dispatchEvent(new win.Event('submit', { bubbles: true, cancelable: true })) })

// 첫 제출에서는 메모가 비어 있어야 하고, 사용자가 복사한 뒤 두 번째로 제출할 때만 들어가야 해요.
// 두 경우 모두 memoShared는 false예요. 개인 메모를 계정에 저장한 것과 팀에 공유한 것은 별개예요.
test('구형 브라우저 메모는 제목만 저장할 때 전송되지 않고 명시적 복사 때만 비공개 계정 메모가 된다', async () => {
  const saves = await open()
  await submit()
  assert.equal(saves[0].data.notes, ''); assert.equal(saves[0].data.memoShared, false)
  assert.equal(saves[0].data.legacyLocalNote, undefined); assert.equal(saves[0].picked, false)
  await act(async () => { [...doc.querySelectorAll('button')].find(b => b.textContent.includes('빈 계정 메모로 가져오기'))!.click() })
  await submit()
  assert.equal(saves[1].data.notes, legacy['personal:7']); assert.equal(saves[1].data.memoShared, false)
  assert.equal(event({}, 't-2-7').legacyLocalNote, undefined)
})

// 하나는 보라색으로 지정하고 하나는 기본색을 쓰게 해요. 날짜 라벨 번호는 같은데 카드에 붙는 CSS 클래스는 달라야 해요.
// 보라색 지정을 해제할 때도 날짜 라벨까지 바꾸려고 하면 실패예요.
test('같은 날의 일정별 색상은 카드만 바꾸고 날짜 라벨·레이어·다른 일정은 유지한다', async () => {
  const one = event({ eventColor: 'purple', address: '회의실', meetingUrl: 'https://meet.example.org/abc', memo: '동기화' })
  const two = event()
  assert.equal(one.calendarId, two.calendarId); assert.equal(one.layer, two.layer)
  assert.notEqual(getEventColorClasses(one).compactCard, getEventColorClasses(two).compactCard)
  const saves = await open(one)
  await submit()
  assert.deepEqual([saves[0].data.notes, saves[0].data.address, saves[0].data.meetingUrl, saves[0].data.eventColor, saves[0].picked],
    ['동기화', '회의실', 'https://meet.example.org/abc', 'purple', false])
  const select = [...doc.querySelectorAll('select')].find(n => n.value === 'purple')!
  await act(async () => { select.value = ''; select.dispatchEvent(new win.Event('change', { bubbles: true })) }); await submit()
  assert.equal(saves[1].data.eventColor, ''); assert.equal(saves[1].picked, false)
})

// 상세 화면만 읽기 전용으로 그려 봐요. 검사하는 건 주소를 클릭해 외부 사이트에 방문한 결과가 아니라
// 클릭할 수 있는 링크 요소(a)가 만들어졌는지 여부예요. 비공개 일정에서는 상세 글자도 남지 않아야 해요.
test('상세는 안전한 링크만 열고 팀 보기에는 기기 메모와 마스킹된 상세가 없다', async () => {
  const details = { address: '회의실', memo: '공개 메모', meetingUrl: 'https://example.org/meet', memoShared: true }
  async function render(ev: CalendarEvent) { await act(async () => root.render(createElement(ScheduleDetails, { event: ev, readOnly: true }))) }
  await render(event(details, 't-2-7')); assert.equal(doc.querySelector('a')?.getAttribute('rel'), 'noopener noreferrer')
  assert.match(doc.body.textContent, /회의실/); assert.doesNotMatch(doc.body.textContent, /브라우저/)
  for (const bad of ['javascript:void(0)', '//example.org', 'https://a:b@example.org', 'http://example.org', 'https:///missing', 'https://example.org:99999']) {
    await render({ ...event(details), meetingUrl: bad }); assert.equal(doc.querySelector('a'), null)
  }
  await render(event({ ...details, id: null, privateToMe: true }, 't-2-hidden'))
  assert.equal(doc.body.textContent, '')
})

// 잘못된 회의 주소를 넣으면 이유를 설명하는 안내가 보이고 저장은 한 번도 호출되지 않아야 해요.
// 안내만 보이고 뒤에서 저장되는 실수까지 잡기 위해 두 조건을 함께 확인해요.
test('안전하지 않은 회의 링크의 폼 제출은 차단된다', async () => {
  const saves = await open(); const input = doc.querySelector('input[type=url]')!
  await act(async () => {
    Object.getOwnPropertyDescriptor(win.HTMLInputElement.prototype, 'value')!.set!.call(input, 'http://example.org')
    input.dispatchEvent(new win.Event('input', { bubbles: true }))
  }); await submit()
  assert.match(doc.querySelector('[role=alert]')!.textContent, /https/); assert.equal(saves.length, 0)
})

test('실제 개인 달력의 생성 → 카드/상세 → 편집 → 재조회는 같은 상세를 보존하고 날짜 라벨 요청을 만들지 않는다', async () => {
  const { default: PlannerApp } = await vite.ssrLoadModule('/src/PlannerApp.tsx')
  const { todayKey } = await vite.ssrLoadModule('/src/dates.ts')
  const day = todayKey(), writes: { path: string; body: Record<string, unknown> }[] = []
  // rows는 서버에 남았다고 가정할 데이터이고 쓰기 요청은 writes에 따로 기록해요.
  // 추가 시 id 7과 판 번호 0을 주고 수정되면 1로 올려요. 재조회에 이 목록을 그대로 돌려주면 저장 후 화면을 확인할 수 있어요.
  const rows: Record<string, unknown>[] = []
  const originalFetch = globalThis.fetch
  Object.assign(globalThis, { localStorage: win.localStorage, React: await import('react') })
  globalThis.fetch = async (input, init) => {
    const path = String(input), body = init?.body && JSON.parse(String(init.body))
    const response = (data: unknown, status = 200) => new Response(JSON.stringify(data), { status, headers: { 'Content-Type': 'application/json' } })
    if (path === '/api/teams/me') return response({ team: null })
    if (path.startsWith('/api/calendar?')) return response({ month: day.slice(0, 7), labels: [{ id: 3, name: '근무', color: 'green' }], dayLabels: [{ date: day, labelId: 3 }], schedules: rows })
    if (body) writes.push({ path, body })
    if (path === '/api/schedules/range') { rows.push({ ...body, id: 7, revision: 0 }); return response(rows[0], 201) }
    if (path === '/api/schedules/range/7') { rows[0] = { ...rows[0], ...body, revision: 1 }; return response(rows[0]) }
    return response({}, 404)
  }
  try {
    await act(async () => root.render(createElement(PlannerApp, { me: { id: 2, nickname: '사용자', email: 'test@example.org', situation: 'STUDENT', useType: 'TEAM' }, onLogout() {}, onMeChange() {} })))
    await act(async () => doc.querySelector<HTMLButtonElement>('button[aria-label="새 일정"]')!.click())
    // 입력 칸과 여러 줄 메모 칸은 종류가 달라서 각각 맞는 값 설정 함수를 찾아요.
    // 글자를 바꾼 뒤 input 이벤트도 보내야 React에서 작성 중인 값으로 받아들여요.
    const changeText = (selector: string, value: string, textarea = false) => act(async () => {
      const n = doc.querySelector(selector)!
      Object.getOwnPropertyDescriptor(textarea ? win.HTMLTextAreaElement.prototype : win.HTMLInputElement.prototype, 'value')!.set!.call(n, value)
      n.dispatchEvent(new win.Event('input', { bubbles: true }))
    })
    await changeText('#event-title', '실제 일정'); await changeText('#event-notes', '비공개 메모', true)
    await changeText('form input[type=text]:not(#event-title)', '서울 회의실'); await changeText('form input[type=url]', 'https://meet.example.org/room')
    await act(async () => { const select = doc.querySelector<HTMLSelectElement>('form select')!; select.value = 'purple'; select.dispatchEvent(new win.Event('change', { bubbles: true })) })
    await submit()
    assert.equal(writes[0].path, '/api/schedules/range'); assert.ok(writes[0].body.requestId)
    assert.equal(writes[0].body.preventDuplicate, true)
    assert.equal(writes[0].body.memoShared, false); assert.equal(writes[0].body.eventColor, 'purple'); assert.equal(writes[0].body.memo, '비공개 메모')
    assert.match(doc.querySelector('[aria-label="일정 상세 정보"]')!.textContent, /서울 회의실/)
    assert.ok([...doc.querySelectorAll('button')].some(b => b.textContent.includes('실제 일정') && b.classList.contains('bg-[#8145cd]')))
    await act(async () => doc.querySelector<HTMLButtonElement>('button[aria-label="일정 수정"]')!.click()); await changeText('#event-title', '제목 수정'); await submit()
    // 추가와 수정, 두 주소만 남아야 해요. 날짜 라벨까지 따로 고쳤다면 세 번째 요청이 잡혀요.
    // 마지막 비교에서는 바꾼 제목뿐만 아니라 그대로 남아야 할 메모·장소·링크·색과 수정 전에 받은 판 번호까지 확인해요.
    // finally는 검사 도중에 실패해도 통신 함수를 복구하고 이 가상 창에서 쓴 브라우저 저장소를 정리해요.
    assert.deepEqual(writes.map(w => w.path), ['/api/schedules/range','/api/schedules/range/7'])
    assert.deepEqual([writes[1].body.title, writes[1].body.revision, writes[1].body.memo, writes[1].body.address, writes[1].body.meetingUrl, writes[1].body.eventColor],
      ['제목 수정', 0, '비공개 메모', '서울 회의실', 'https://meet.example.org/room', 'purple'])
  } finally { globalThis.fetch = originalFetch; win.localStorage.clear() }
})

test('여러 날 일정은 중간 날짜에서 고쳐 저장해도 양끝 날짜·시각·판 번호가 그대로 간다', async () => {
  const { default: PlannerApp } = await vite.ssrLoadModule('/src/PlannerApp.tsx')
  const { todayKey, addDays } = await vite.ssrLoadModule('/src/dates.ts')
  const day = todayKey()
  const range = { id: 9, date: addDays(day, -1), endDate: addDays(day, 1), startTime: '22:00', endTime: '07:00',
    title: '출장', remindMinutes: 10, privateToMe: true, revision: 4 }
  const writes: { path: string; method: string; body: Record<string, unknown> }[] = []
  const originalFetch = globalThis.fetch
  Object.assign(globalThis, { localStorage: win.localStorage, React: await import('react') })
  globalThis.fetch = async (input, init) => {
    const path = String(input), method = init?.method ?? 'GET'
    if (path === '/api/teams/me') return Response.json({ team: null })
    if (path.startsWith('/api/calendar?')) return Response.json({ month: day.slice(0, 7), labels: [], dayLabels: [], schedules: [range] })
    if (method !== 'GET') writes.push({ path, method, body: JSON.parse(String(init?.body ?? '{}')) })
    if (path === '/api/schedules/range/9') return Response.json({ ...range, revision: 5 })
    return Response.json({}, { status: 404 })
  }
  try {
    await act(async () => root.render(createElement(PlannerApp, { me: { id: 2, nickname: '회원', email: 'test@example.org', situation: 'STUDENT', useType: 'SOLO' }, onLogout() {}, onMeChange() {} })))
    const cell = doc.querySelector(`.month-cell[data-restore-date="${day}"]`)!
    await act(async () => cell.querySelector<HTMLButtonElement>('button[aria-pressed]')!.click())
    await act(async () => doc.querySelector<HTMLButtonElement>('button[title^="출장 ·"]')!.click())
    await act(async () => doc.querySelector<HTMLButtonElement>('button[aria-label="일정 수정"]')!.click())
    await submit()
    assert.deepEqual(writes.map(w => [w.method, w.path]), [['PUT', '/api/schedules/range/9']])
    const sent = writes[0].body
    assert.deepEqual([sent.date, sent.endDate, sent.startTime, sent.endTime, sent.revision, sent.remindMinutes, sent.privateToMe],
      [range.date, range.endDate, range.startTime, range.endTime, 4, 10, true])
  } finally { globalThis.fetch = originalFetch; win.localStorage.clear() }
})

test('월간 일정의 빠른 메뉴는 편집과 복사를 구별하고 복사본만 비공개로 추가한다', async () => {
  const { default: PlannerApp } = await vite.ssrLoadModule('/src/PlannerApp.tsx')
  const { todayKey } = await vite.ssrLoadModule('/src/dates.ts')
  const day = todayKey()
  const rows = [{ ...source, date: day, revision: 4, memo: '초안', memoShared: true, title: '발표 연습' }]
  const writes: Array<{ path: string; method: string; body: Record<string, unknown> }> = []
  const originalFetch = globalThis.fetch
  Object.assign(globalThis, { localStorage: win.localStorage, React: await import('react') })
  globalThis.fetch = async (input, init) => {
    const path = String(input), method = init?.method ?? 'GET'
    if (path === '/api/teams/me') return Response.json({ team: null })
    if (path.startsWith('/api/calendar?')) return Response.json({ month: day.slice(0, 7), labels: [], dayLabels: [], schedules: rows })
    if (method !== 'GET') {
      const body = JSON.parse(String(init?.body ?? '{}'))
      writes.push({ path, method, body })
      if (path === '/api/schedules/range') {
        rows.push({ ...body, id: 8, revision: 0 })
        return Response.json(rows[1], { status: 201 })
      }
    }
    return Response.json({}, { status: 404 })
  }
  const openMenu = () => act(async () => {
    const chip = doc.querySelector<HTMLButtonElement>('button[title^="발표 연습 ·"]')!
    assert.ok(chip)
    chip.dispatchEvent(new win.MouseEvent('contextmenu', { button: 2, clientX: 60, clientY: 80, bubbles: true, cancelable: true }))
  })
  const pick = (label: string) => act(async () => {
    const item = doc.querySelector<HTMLButtonElement>(`[role=menuitem][aria-label="${label}"]`)!
    assert.ok(item, label); item.click()
  })
  try {
    await act(async () => root.render(createElement(PlannerApp, { me: { id: 2, nickname: '회원', email: 'test@example.org', situation: 'STUDENT', useType: 'SOLO' }, onLogout() {}, onMeChange() {} })))
    await openMenu()
    await pick('편집')
    assert.match(doc.querySelector('form')!.textContent, /일정 수정|저장/)
    await act(async () => doc.querySelector<HTMLButtonElement>('form button[type=button][aria-label*="닫기"]')?.click())
    if (doc.querySelector('form')) await act(async () => [...doc.querySelectorAll('button')].find(b => b.textContent.trim() === '취소')!.click())
    await openMenu(); await pick('복사')
    assert.equal(writes.length, 0)
    assert.equal(doc.querySelector<HTMLButtonElement>('form button[type=submit]')!.textContent.trim(), '복사본 저장')
    await submit()
    assert.deepEqual(writes.map(w => [w.method, w.path]), [['POST', '/api/schedules/range']])
    const copy = writes[0].body
    assert.equal(copy.preventDuplicate, false)
    assert.ok(copy.requestId); assert.equal(copy.id, undefined); assert.equal(copy.revision, undefined)
    assert.equal(copy.title, rows[0].title); assert.equal(copy.privateToMe, true); assert.equal(copy.memoShared, false)
    assert.equal(rows[0].revision, 4); assert.equal(rows[0].memoShared, true)
  } finally { globalThis.fetch = originalFetch; win.localStorage.clear() }
})

test('반복 등록부터 이후 회차 편집까지 기타 라벨을 한 요청에 넣고 날짜 라벨은 건드리지 않는다', async t => {
  const { default: PlannerApp } = await vite.ssrLoadModule('/src/PlannerApp.tsx')
  const { todayKey, addDays } = await vite.ssrLoadModule('/src/dates.ts')
  const day = todayKey()
  const writes: { path: string; body: Record<string, unknown> }[] = []
  const rows: Record<string, unknown>[] = []
  Object.assign(globalThis, { localStorage: win.localStorage, React: await import('react') })
  t.mock.method(globalThis, 'fetch', async (input: string, init: RequestInit) => {
    const path = String(input)
    if (path === '/api/teams/me') return Response.json({ team: null })
    if (path.startsWith('/api/calendar?')) return Response.json({ month: day.slice(0, 7), labels: [], dayLabels: [], schedules: rows })
    if (path === '/api/calendar/repeat/7') return Response.json({ schedule: rows[0], version: 'r1', frequency: 'MONTHLY', count: 3, following: 3, originalDate: day })
    if (init.body) {
      const body = JSON.parse(String(init.body))
      writes.push({ path, body })
      if (path === '/api/schedules/series') {
        rows.push({ ...body.schedule, recurring: true, occurrenceLabel: body.repeat.occurrenceLabel, id: 7, revision: 0 })
        return Response.json(rows[0], { status: 201 })
      }
      if (path === '/api/calendar/repeat/7/edit') return Response.json({ ...rows[0], ...body.schedule, revision: 1 })
    }
    return Response.json({}, { status: 404 })
  })
  const click = (selector: string) => act(async () => doc.querySelector<HTMLButtonElement>(selector)!.click())
  const fill = (selector: string, value: string) => act(async () => {
    const input = [...doc.querySelectorAll(selector)].at(-1)!
    Object.getOwnPropertyDescriptor(win.HTMLInputElement.prototype, 'value')!.set!.call(input, value)
    input.dispatchEvent(new win.Event('input', { bubbles: true }))
    input.dispatchEvent(new win.Event('change', { bubbles: true }))
  })
  try {
    await act(async () => root.render(createElement(PlannerApp, { me: { id: 2, nickname: '회원', email: 'test@example.org', situation: 'STUDENT', useType: 'SOLO' }, onLogout() {}, onMeChange() {} })))
    await click('button[aria-label="새 일정"]')
    await fill('#event-title', '월간 마감')
    await act(async () => [...doc.querySelectorAll<HTMLButtonElement>('form button')].find(n => n.textContent.trim() === '기타')!.click())
    await fill('input[placeholder="예: 자격증 시험"]', '서류 제출')
    await click('input[value="purple"]')
    await act(async () => {
      const select = doc.querySelector<HTMLSelectElement>('select[aria-label="반복"]')!
      select.value = 'MONTHLY'; select.dispatchEvent(new win.Event('change', { bubbles: true }))
    })
    await fill('form label input[type=date][min][max]', addDays(day, 96))
    await submit()
    assert.deepEqual(writes.map(w => w.path), ['/api/schedules/series'])
    assert.deepEqual(writes[0].body.repeat, { frequency: 'MONTHLY', until: addDays(day, 96), weekdays: [], occurrenceLabel: { labelId: -1, customName: '서류 제출', customColor: 'purple' } })
    await click('button[aria-label="일정 수정"]')
    await fill('#event-title', '수정한 마감')
    await submit()
    assert.equal(writes.length, 1)
    await click('dialog input[value="FOLLOWING"]')
    await click('dialog button:last-child')
    assert.deepEqual(writes.map(w => w.path), ['/api/schedules/series', '/api/calendar/repeat/7/edit'])
    assert.equal(writes[1].body.scope, 'FOLLOWING')
    assert.equal(writes[1].body.version, 'r1')
    assert.equal(writes[1].body.occurrenceLabel, undefined)
  } finally { win.localStorage.clear() }
})
