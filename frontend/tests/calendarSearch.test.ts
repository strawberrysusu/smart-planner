// 이 파일 한눈에 보기: calendarSearch.test.ts
// 검색 결과가 오래된 응답에 덮이거나 잘못된 달력으로 이동하는 실수를 찾아요.
// 예를 들어 12월 31일부터 이어진 팀 약속을 1월 1일로 찾으면 검색에 걸린 1월 1일도 결과에 남아야 해요.
// 실제 SearchModal을 그리되 통신은 테스트 함수로 대신해요. assert는 보낸 주소와 화면에 보이는 결과를 차례로 확인해요.

import assert from 'node:assert/strict'
import { after, afterEach, beforeEach, test } from 'node:test'
import { act, createElement } from 'react'
import { Window, type HTMLButtonElement, type HTMLInputElement } from 'happy-dom'
import { createServer } from 'vite'

// happy-dom의 Window가 브라우저 문서와 버튼을 흉내 내요. Vite는 React로 작성한 화면 코드를 불러오는 역할이에요.
const win = new Window({ url: 'http://localhost/' })
const doc = win.document
Object.assign(globalThis, { window: win, document: doc, IS_REACT_ACT_ENVIRONMENT: true })
const { createRoot } = await import('react-dom/client')
const vite = await createServer({ configFile: false, server: { middlewareMode: true, hmr: false, watch: null } })
const { SearchModal } = await vite.ssrLoadModule('/src/ui/components/SearchModal.tsx')
const originalFetch = globalThis.fetch
// 가려진 일정 한 건을 미리 만들어요. id가 null이고 date는 원래 시작일, matchDate는 검색에 걸린 날이에요.
const hit = { id: null, ownerId: 7, title: '비공개 일정', date: '2039-12-31', matchDate: '2040-01-01', startTime: '22:00' }
const json = (data: unknown, status = 200) => new Response(JSON.stringify(data), { status })
let root: ReturnType<typeof createRoot>
let requests: URL[]
let respond: (url: URL) => Promise<Response> | Response
let chosen: unknown[]
let closed: number
// act는 React의 화면 갱신이 반영될 때까지 기다리게 해요. 결과 선택은 chosen에 기록하고 닫기 요청은 횟수만 세요.
function render(isOpen = true, hasTeam = true) {
  return act(async () => root.render(createElement(SearchModal, { isOpen, activeSection: 'calendar', calendarScope: 'personal', calendarYear: '2040', events: [], onSelectCurrent: () => {},
    teamMembers: hasTeam ? [{ id: 7, nickname: '동료' }] : undefined, tasks: [], taskLists: [],
    onClose: () => {closed++}, onSelectResult: (...args: unknown[]) => { chosen = args }, onSelectTask: () => {},
    onCreateFromQuery: () => {}, onCreateTaskFromQuery: () => {},
  })))
}
// 검색 창이 빠른 타자를 모아 200밀리초 뒤에 요청하므로 그보다 조금 긴 260밀리초를 기다려요.
function waitForSearch() { return act(async () => { await new Promise(resolve => setTimeout(resolve, 260)) }) }
function button(text: string) { return [...doc.querySelectorAll<HTMLButtonElement>('button')].find(n => n.textContent.trim() === text)! }
function click(text: string) { return act(async () => button(text).click()) }
// 입력 칸에 글자를 쓰고 input·change 사건을 직접 발생시켜요. bubbles가 참이면 위쪽에 연결된 React 처리 함수까지 전달돼요.
function edit(type: string, index: number, value: string) {
  return act(async () => {
    const n = [...doc.querySelectorAll<HTMLInputElement>(`input[type="${type}"]`)][index]
    Object.getOwnPropertyDescriptor(win.HTMLInputElement.prototype, 'value')!.set!.call(n, value)
    n.dispatchEvent(new win.Event('input', { bubbles: true }))
    n.dispatchEvent(new win.Event('change', { bubbles: true }))
  })
}
// 각 검사 전에 새 기록을 시작해요. fetch를 바꿔 실제로 보낼 주소를 requests에 모으고 respond 함수의 모의 답을 돌려줘요.
beforeEach(() => {
  requests = []; chosen = []; closed = 0
  respond = () => json({ items: [hit], hasNext: true })
  globalThis.fetch = async input => {
    const url = new URL(String(input), 'http://localhost')
    requests.push(url); return respond(url)
  }
  doc.body.replaceChildren(); root = createRoot(doc.body.appendChild(doc.createElement('div')))
})
// 각 검사가 끝나면 화면과 통신 함수를 정리해요. 이 파일의 검사가 모두 끝날 때만 Vite와 창을 닫아요.
afterEach(async () => { await act(async () => root.unmount()); globalThis.fetch = originalFetch })
after(async () => { await vite.close(); await win.happyDOM.close() })

test('월 없는 조회와 팀 전환, 날짜 범위 변경은 첫 페이지로, 선택은 겹친 날짜로 이동', async () => {
  await render(); await waitForSearch()
  assert.equal(requests[0].pathname, '/api/calendar/search')
  // deepEqual로 주소 뒤의 조건을 묶어서 확인해요. page=0이 첫 페이지이고 .at(-1)은 가장 최근 요청이에요.
  assert.deepEqual(Object.fromEntries(requests[0].searchParams), {scope:'personal',q:'',page:'0',size:'20'})
  await click('다음'); await waitForSearch(); assert.equal(requests.at(-1)!.searchParams.get('page'), '1')
  await act(async () => { const sel = doc.querySelector<import('happy-dom').HTMLSelectElement>('[aria-label="검색할 캘린더"]')!; sel.value = 'team'; sel.dispatchEvent(new win.Event('change', {bubbles:true})) })
  await edit('date', 0, '2040-01-01'); await edit('date', 1, '2040-02-01'); await waitForSearch()
  assert.deepEqual(Object.fromEntries(requests.at(-1)!.searchParams), {scope:'team',q:'',page:'0',size:'20',from:'2040-01-01',to:'2040-02-01'})
  const b = [...doc.querySelectorAll<HTMLButtonElement>('button')].find(n => n.textContent.includes('비공개 일정'))!
  assert.match(b.textContent, /2040-01-01.*동료/)
  await act(async () => b.click()); assert.deepEqual(chosen, [hit, 'team']); assert.equal(closed, 1)
})

test('낡은 검색 응답은 새 검색을 덮지 않고, 닫고 열면 초기화된다', { timeout: 5000 }, async () => {
  // 'old'의 응답을 일부러 지연해요. Promise를 끝낼 함수를 finish에 기억해 뒀다가 'new'가 도착한 뒤에 불러요.
  // 만약 요청 순서가 뒤집혀 예전 결과가 화면에 남으면 doesNotMatch 검사가 실패해요.
  let finish!: (r: Response) => void
  let expired = false
  respond = url => url.searchParams.get('q') === 'old' ? new Promise(resolve => {
    // 테스트 앞 단계가 실패해도 모의 fetch를 무한 대기로 남기지 않는다.
    const guard = setTimeout(() => { expired = true; resolve(json({}, 504)) }, 2500)
    finish = response => { clearTimeout(guard); resolve(response) }
  }) : json({items: [], hasNext: false})
  await render(true, false); assert.equal(doc.querySelector('option[value=team]'), null)
  await edit('search', 0, 'old'); await waitForSearch(); await edit('search', 0, 'new'); await waitForSearch()
  await act(async () => finish(json({ items: [hit], hasNext: true })))
  assert.equal(expired, false)
  assert.doesNotMatch(doc.body.textContent, /비공개 일정/); assert.match(doc.body.textContent, /일치하는 항목이 없습니다/)
  await render(false); await render(true); assert.equal(doc.querySelector<HTMLInputElement>('input[type=search]')!.value, '')
})

test('잘못된 날짜와 실패는 빈 결과로 오인하지 않고 재시도와 할 일 독립 검색을 제공', async () => {
  // 503은 검색에 실패한 응답이에요. '결과 없음'으로 보이면 구별을 못 한 거예요. 다시 시도할 때 같은 주소에 성공 응답을 줘요.
  respond = () => json({message:'잠시 후 검색하세요'}, 503)
  await render(); await waitForSearch(); assert.match(doc.querySelector('[role=alert]')!.textContent, /잠시 후 검색/)
  assert.doesNotMatch(doc.body.textContent, /일치하는 항목이 없습니다/)
  respond = () => json({ items: [hit], hasNext: false }); await click('다시 시도'); await waitForSearch()
  assert.match(doc.body.textContent, /비공개 일정/)
  // 현재 요청 수를 기억해요. 날짜가 거꾸로거나 할 일만 검색할 때 일정 조회가 한 번이라도 더 발생하면 실패해요.
  const count = requests.length
  await edit('date', 0, '2030-02-02'); await edit('date', 1, '2030-01-01'); await waitForSearch()
  assert.equal(requests.length, count); assert.match(doc.querySelector('[role=alert]')!.textContent, /종료일/)
  await click('할 일'); await edit('search', 0, '할 일 검색'); await waitForSearch()
  assert.equal(requests.length, count); assert.equal(doc.querySelector('[role=alert]'), null)
})

test('전체 검색에서 종일과 자정에 시작한 시간 일정을 구분한다', async () => {
  const item = { ...hit, date: hit.matchDate, startTime: '00:00' }
  respond = () => json({ items: [
    { ...item, id: 1, title: '연차', allDay: true },
    { ...item, id: 2, title: '야간 근무' },
  ], hasNext: false })
  await render(); await waitForSearch()
  const rows = [...doc.querySelectorAll('button')].map(b => b.textContent)
  assert.ok(rows.some(text => text.includes('연차') && text.includes('종일')))
  assert.ok(rows.some(text => text.includes('야간 근무') && text.includes('00:00 시작')))
})
