import assert from 'node:assert/strict'
import { after, afterEach, test } from 'node:test'
import { Window, type HTMLElement } from 'happy-dom'
import { act, createElement } from 'react'
import { createServer } from 'vite'

const win = new Window({ url: 'http://localhost/' })
const doc = win.document
const originalFetch = globalThis.fetch
Object.assign(globalThis, {
  window: win, document: doc, localStorage: win.localStorage, React: await import('react'), IS_REACT_ACT_ENVIRONMENT: true,
})
const { createRoot } = await import('react-dom/client')
const vite = await createServer({ configFile: false, server: { middlewareMode: true, hmr: false, watch: null } })
const { default: PlannerApp } = await vite.ssrLoadModule('/src/PlannerApp.tsx')
let root: ReturnType<typeof createRoot>

const { todayKey } = await vite.ssrLoadModule('/src/dates.ts')
const day = todayKey()
const schedules = Array.from({ length: 9 }, (_, i) => ({
  id: i + 1, date: day, startTime: '10:00', endTime: '11:00', title: `회의 ${i + 1}`, privateToMe: false,
}))
async function render(width: number) {
  win.happyDOM.setInnerWidth(width)
  const writes: string[] = []
  globalThis.fetch = async (input, init) => {
    const url = new URL(String(input), win.location.href)
    if (init?.method === 'PUT') writes.push(url.pathname)
    if (url.pathname === '/api/teams/me') return Response.json({ team: null })
    if (url.pathname === '/api/calendar/search') return Response.json({ items: [{ ...schedules[0], matchDate: day }], hasNext: false })
    if (url.pathname === '/api/calendar') return Response.json({ month: url.searchParams.get('month'), labels: [{ id: 3, name: '출근', color: 'green' }], dayLabels: [], schedules })
    return new Response(null, { status: 404 })
  }
  root = createRoot(doc.body.appendChild(doc.createElement('div')))
  await act(async () => root.render(createElement(PlannerApp, {
    me: { id: 2, nickname: '회원', email: 'test@example.org', situation: 'STUDENT', useType: 'SOLO' },
    onLogout() {}, onMeChange() {},
  })))
  return writes
}

afterEach(async () => {
  await act(async () => root.unmount())
  globalThis.fetch = originalFetch
  doc.body.replaceChildren()
  win.localStorage.clear()
  win.history.replaceState(null, '', '/calendar')
})
after(async () => { await vite.close(); await win.happyDOM.close() })

function find(selector: string) {
  const el = doc.querySelector<HTMLElement>(selector)
  assert.ok(el, selector)
  return el
}
const click = (el: HTMLElement) => act(async () => { el.focus(); el.click() })
const key = (key: string, shiftKey = false) => act(async () => {
  doc.activeElement!.dispatchEvent(new win.KeyboardEvent('keydown', { key, shiftKey, bubbles: true, cancelable: true }))
})
const dialog = '[role="dialog"][aria-label="선택한 날짜 일정 및 상세"]'
test('닫은 날짜 시트의 라벨은 모두 Tab 대상에서 제외되고 호출 버튼으로 복귀한다', async () => {
  const writes = await render(390)
  const more = find('main .month-more')
  await click(more)
  await click(find(`${dialog} button[aria-label="일정 패널 접기"]`))
  assert.ok(doc.activeElement === more)
  const labels = [...doc.querySelectorAll('button')].filter(el => el.textContent.includes('출근'))
  assert.ok(labels.length >= 2)
  assert.ok(labels.every(el => el.closest('[inert]')))
  await key('Tab'); await key(' ')
  assert.deepEqual(writes, [])
})

test('모바일 +N개는 제목으로 진입하고 Tab 양방향 순환 후 Escape로 복귀한다', async () => {
  await render(390)
  const more = find('main .month-more')
  await click(more)
  assert.ok(doc.activeElement === find(`${dialog} h2`))
  assert.ok(more.closest('[inert]'))
  assert.ok(find('header').hasAttribute('inert'))
  const first = find(`${dialog} button:not(:disabled)`)
  const memo = find(`${dialog} textarea[aria-label="고정 메모 내용"]`)
  await key('Tab', true)
  assert.ok(doc.activeElement === memo)
  await key('Tab')
  assert.ok(doc.activeElement === first)
  await key('Tab', true)
  assert.ok(doc.activeElement === memo)
  await key('Escape')
  assert.ok(!more.closest('[inert]'))
  assert.ok(doc.activeElement === more)
})

const search = 'header button[aria-label="일정 및 할 일 검색"]'
test('검색 Escape는 사이드바가 아닌 돋보기로 복귀한다', async () => {
  await render(1440)
  const opener = find(search)
  await click(opener)
  assert.ok(doc.activeElement === find('input[type=search]'))
  await key('Escape')
  await act(async () => { await new Promise(resolve => setTimeout(resolve, 20)) })
  assert.ok(doc.activeElement === opener)
})

for (const period of ['전체 기간', '현재 달']) test(`${period} 검색 결과를 열면 PC 상세의 일정 제목에 초점을 둔다`, async () => {
  await render(1440)
  await click(find(search))
  if (period === '현재 달') {
    const select = doc.querySelector<import('happy-dom').HTMLSelectElement>('select[aria-label="검색 기간"]')!
    await act(async () => {
      select.value = 'month'
      select.dispatchEvent(new win.Event('change', { bubbles: true }))
    })
  } else {
    await act(async () => { await new Promise(resolve => setTimeout(resolve, 230)) })
  }
  const result = [...doc.querySelectorAll<HTMLElement>('[role=dialog] button')].find(b => b.textContent.includes('회의 1') && !b.closest('[inert]'))
  assert.ok(result)
  await click(result)
  assert.ok(doc.activeElement === find('aside[aria-label="선택한 날짜 일정 및 상세"] h2'))
  assert.equal(doc.activeElement?.textContent, '회의 1')
})

test('PC 일정·메모 분할은 기본 3:2에서 위아래로 조절하고 범위 내 비율만 복원한다', async () => {
  await render(1280)
  await click(find('button[aria-label="일정 패널 펼치기"]'))
  const selector = '[role="separator"][aria-label="일정과 메모 높이 조절"]'
  const separator = find(selector)
  const ratio = () => find(selector).getAttribute('aria-valuenow')
  assert.equal(ratio(), '60')
  separator.focus()
  await key('ArrowUp')
  assert.equal(ratio(), '55')
  await key('Home'); await key('ArrowUp')
  assert.equal(ratio(), '30')
  await key('End'); await key('ArrowDown')
  assert.equal(ratio(), '70')
  await key('ArrowUp')
  assert.equal(win.localStorage.getItem('smart-planner:inspector-split:v1'), '65')
  await act(async () => root.unmount())
  await render(1280)
  assert.equal(ratio(), '65')
})

async function openMobileMemo() {
  await render(390)
  await click(find('main .month-more'))
  const panel = find(dialog)
  const memo = panel.querySelector('textarea')!
  const toggle = find(`${dialog} button[aria-controls="${memo.parentElement!.id}"]`)
  return { panel, memo, toggle }
}

test('모바일 메모를 접으면 입력칸은 탭 순서에서 빠지고 다시 펼칠 수 있다', async () => {
  const { panel, memo, toggle } = await openMobileMemo()
  assert.equal(panel.querySelector('[role=separator]'), null)
  assert.equal(toggle.getAttribute('aria-expanded'), 'true')
  await click(toggle)
  assert.ok(memo.closest('[hidden]'))
  await key('Tab')
  assert.ok(doc.activeElement === panel.querySelector('button'))
  await click(toggle)
  assert.equal(memo.closest('[hidden]'), null)
})

test('모바일 메모 접힘은 재마운트 후 복원되며 PC 메모는 항상 보인다', async () => {
  await click((await openMobileMemo()).toggle)
  await act(async () => root.unmount())
  await render(1280)
  assert.equal(find('textarea[aria-label="고정 메모 내용"]').closest('[hidden]'), null)
  await act(async () => root.unmount())
  const { toggle } = await openMobileMemo()
  assert.equal(toggle.getAttribute('aria-expanded'), 'false')
  await click(toggle)
  await act(async () => root.unmount())
  assert.equal((await openMobileMemo()).toggle.getAttribute('aria-expanded'), 'true')
})

test('기기 설정 저장이 실패해도 모바일 메모를 접고 펼칠 수 있다', async t => {
  const { toggle } = await openMobileMemo()
  const save = t.mock.fn(() => { throw new Error('quota') })
  Object.assign(globalThis, { localStorage: { setItem: save } })
  t.after(() => { globalThis.localStorage = win.localStorage })
  await click(toggle)
  assert.equal(toggle.getAttribute('aria-expanded'), 'false')
  await click(toggle)
  assert.equal(toggle.getAttribute('aria-expanded'), 'true')
  assert.equal(save.mock.callCount(), 2)
})
