import assert from 'node:assert/strict'
import { after, afterEach, test } from 'node:test'
import { Window, type HTMLElement, type HTMLInputElement } from 'happy-dom'
import { act, createElement } from 'react'
import { createServer } from 'vite'

const win = new Window({ url: 'http://localhost/calendar' })
const doc = win.document
const originalFetch = globalThis.fetch
Object.assign(globalThis, {
  window: win, document: doc, localStorage: win.localStorage, React: await import('react'), IS_REACT_ACT_ENVIRONMENT: true,
})
const { createRoot } = await import('react-dom/client')
const vite = await createServer({ configFile: false, server: { middlewareMode: true, hmr: false, watch: null } })
const { default: PlannerApp } = await vite.ssrLoadModule('/src/PlannerApp.tsx')
let root: ReturnType<typeof createRoot>

const me = { id: 2, nickname: '사용자', email: 'test@example.org', situation: 'STUDENT', useType: 'TEAM' }
const span = { id: 8, title: '연말연시기간검증', date: '2026-12-31', endDate: '2027-01-02', startTime: '00:00', endTime: '23:59', privateToMe: false, revision: 0 }
const single = { ...span, id: 9, title: '신년단일검증', date: '2027-01-01', endDate: '2027-01-01' }
const midnight = { ...span, id: 10, title: '자정종료검증', startTime: '22:00', endTime: '00:00', endDate: '2027-01-01' }
const find = (selector: string, text = '') => {
  const el = [...doc.querySelectorAll<HTMLElement>(selector)].find(n => n.textContent.includes(text))
  assert.ok(el, selector + text)
  return el
}
const click = (el: HTMLElement) => act(async () => el.click())
async function render(date = span.date) {
  win.history.replaceState(null, '', `/calendar?month=${date.slice(0,7)}&selected=${date}`)
  globalThis.fetch = async input => {
    const url = new URL(String(input), win.location.href)
    const month = url.searchParams.get('month')
    if (url.pathname === '/api/teams/me') return Response.json({ team: { id: 1, name: '예시팀', members: [me] } })
    if (url.pathname === '/api/calendar') return Response.json({ month, labels: [], dayLabels: [], schedules: [] })
    if (url.pathname === '/api/teams/calendar') return Response.json({ teamId: 1, teamName: '예시팀', month, members: [
      { userId: me.id, nickname: me.nickname, dayLabels: [], labels: [], schedules: month === '2026-12' ? [span, midnight] : [span, single] },
    ] })
    if (url.pathname === '/api/calendar/search') return Response.json({ items: [span, single].map(row => ({ ...row, ownerId: me.id, matchDate: url.searchParams.get('q') === '2027-01' ? single.date : row.date })), hasNext: false })
    return new Response(null, { status: 404 })
  }
  root = createRoot(doc.body.appendChild(doc.createElement('div')))
  await act(async () => root.render(createElement(PlannerApp, { me, onLogout() {}, onMeChange() {} })))
  await click(find('button[aria-pressed]', '팀 달력'))
}
afterEach(async () => {
  await act(async () => root.unmount())
  globalThis.fetch = originalFetch
  doc.body.replaceChildren()
  win.localStorage.clear()
})
after(async () => { await vite.close(); await win.happyDOM.close() })
const search = () => click(find('header button[aria-label="일정 및 할 일 검색"]'))
const waitResults = () => act(async () => { await new Promise(resolve => setTimeout(resolve, 270)) })
const mine = () => find('main button[aria-pressed]', '내 일정')
test('팀 전체 기간 검색은 필터를 바꾸지 않고 고른 일정만 표시한다', async () => {
  await render()
  await click(mine())
  await search()
  await waitResults()
  await click(find('[role="dialog"] button', span.title))
  assert.equal(mine().getAttribute('aria-pressed'), 'false')
  assert.ok(doc.body.textContent.includes(span.title))
  assert.ok(!doc.body.textContent.includes(midnight.title))
  assert.ok(!doc.body.textContent.includes('예정된 일정이 없습니다'))
  await click(find('button[aria-label="일정 패널 접기"]'))
  assert.ok(!doc.body.textContent.includes(span.title))
})

test('팀의 현재 달과 전체 기간 연월 검색 모두 연말 종일과 단일을 찾고 1월 1일을 선택한다', async () => {
  await render(single.date)
  await search()
  await act(async () => {
    const input = find('input[type="search"]') as HTMLInputElement
    Object.getOwnPropertyDescriptor(win.HTMLInputElement.prototype, 'value')!.set!.call(input, '2027-01')
    input.dispatchEvent(new win.Event('input', { bubbles: true }))
  })
  await waitResults()
  const results = () => [span, single].forEach(row => find('[role="dialog"] button', row.title))
  results()
  await act(async () => {
    const sel = doc.querySelector<import('happy-dom').HTMLSelectElement>('[aria-label="검색 기간"]')!
    sel.value = 'month'
    sel.dispatchEvent(new win.Event('change', { bubbles:true }))
  })
  results()
  await click(find('[role="dialog"] button', span.title))
  assert.equal(new URLSearchParams(win.location.search).get('selected'), single.date)
})

test('팀 월간에서 주간으로 전환해도 1월 일정은 보이되 12월 건수에는 포함하지 않는다', async () => {
  await render()
  for (const mode of ['주간', '월간']) {
    assert.match(mine().textContent, /2$/)
    await click(find('header button[aria-label="캘린더 보기 방식"]'))
    await click(find('header [role="menuitemradio"]', mode))
    const deadline = Date.now() + 5000
    while (doc.querySelector('[data-loading-screen]') && Date.now() < deadline) {
      await act(async () => { await new Promise(resolve => setTimeout(resolve, 10)) })
    }
    if (mode === '주간') assert.ok(doc.body.textContent.includes(single.title))
    assert.match(mine().textContent, /2$/)
    assert.match(find('section[aria-label="일정 구분"]').textContent, /2개/)
  }
})
