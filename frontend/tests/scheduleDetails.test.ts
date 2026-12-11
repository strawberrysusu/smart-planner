import { after, afterEach, beforeEach, test } from 'node:test'
import assert from 'node:assert/strict'
import { act, createElement } from 'react'
import { Window, type HTMLButtonElement, type HTMLSelectElement } from 'happy-dom'
import { createServer } from 'vite'
import type { CalendarEvent } from '../src/ui/types/calendar.ts'

const win = new Window({ url: 'http://localhost/' })
const doc = win.document
Object.assign(globalThis, { window: win, document: doc, IS_REACT_ACT_ENVIRONMENT: true })
const { createRoot } = await import('react-dom/client')
const vite = await createServer({ configFile: false, server: { middlewareMode: true, hmr: false, watch: null } })
const { makeEvent } = await vite.ssrLoadModule('/src/ui/data/serverEvents.ts')
const { EventModal } = await vite.ssrLoadModule('/src/ui/components/EventModal.tsx')
const { ScheduleDetails } = await vite.ssrLoadModule('/src/ui/components/InspectorDrawer.tsx')
const { getEventColorClasses } = await vite.ssrLoadModule('/src/ui/utils/calendarUtils.ts')
const source = { id: 7, date: '2032-06-01', startTime: '10:00', endTime: '11:00', title: '회의', privateToMe: false }
const label = { id: 3, color: 'green' }
const legacy = { 'personal:7': '브라우저에만 남긴 메모' }
const event = (patch = {}, key = 's-7'): CalendarEvent => makeEvent({ ...source, ...patch }, label, '2', legacy, key)
let root: ReturnType<typeof createRoot>
beforeEach(() => { doc.body.replaceChildren(); root = createRoot(doc.body.appendChild(doc.createElement('div'))) })
afterEach(async () => { await act(async () => root.unmount()) })
after(async () => { await vite.close(); await win.happyDOM.close() })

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
    assert.equal(writes[0].body.memoShared, false); assert.equal(writes[0].body.eventColor, 'purple'); assert.equal(writes[0].body.memo, '비공개 메모')
    assert.match(doc.querySelector('[aria-label="일정 상세 정보"]')!.textContent, /서울 회의실/)
    assert.ok([...doc.querySelectorAll('button')].some(b => b.textContent.includes('실제 일정') && b.className.includes('bg-lavender-label')))
    await act(async () => doc.querySelector<HTMLButtonElement>('button[aria-label="일정 수정"]')!.click()); await changeText('#event-title', '제목 수정'); await submit()
    assert.deepEqual(writes.map(w => w.path), ['/api/schedules/range','/api/schedules/range/7'])
    assert.deepEqual([writes[1].body.title, writes[1].body.revision, writes[1].body.memo, writes[1].body.address, writes[1].body.meetingUrl, writes[1].body.eventColor],
      ['제목 수정', 0, '비공개 메모', '서울 회의실', 'https://meet.example.org/room', 'purple'])
  } finally { globalThis.fetch = originalFetch; win.localStorage.clear() }
})
