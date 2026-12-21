// 이 파일 한눈에 보기: plannerUrlNavigation.test.ts
// 위쪽 주 메뉴를 누를 때 주소창이 /calendar, /task/, ?week=, ?search= 로 바뀌는지 확인해요.
// 사이드 메뉴(설정 등)를 열어도 주소는 그대로여야 해요.
// 실제 PlannerApp을 그리되 서버 통신은 빈 답으로 대신해요.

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

async function render() {
  globalThis.fetch = async (input) => {
    const url = new URL(String(input), win.location.href)
    if (url.pathname === '/api/teams/me') return Response.json({ team: null })
    if (url.pathname === '/api/calendar') {
      return Response.json({ month: url.searchParams.get('month'), labels: [], dayLabels: [], schedules: [] })
    }
    if (url.pathname === '/api/calendar/search') return Response.json({ items: [], hasNext: false })
    return new Response(null, { status: 404 })
  }
  root = createRoot(doc.body.appendChild(doc.createElement('div')))
  await act(async () => root.render(createElement(PlannerApp, {
    me: { id: 2, nickname: '사용자', email: 'test@example.org', situation: 'STUDENT', useType: 'TEAM' },
    onLogout() {}, onMeChange() {},
  })))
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
  const element = doc.querySelector<HTMLElement>(selector)
  assert.ok(element, `화면에 ${selector} 요소가 있어야 해요.`)
  return element
}
const click = (element: HTMLElement) => act(async () => { element.click() })

test('위쪽 메뉴의 달력/할 일 전환은 /calendar 와 /task/ 로, 보기 전환은 ?week= 로 남는다', async () => {
  await render()
  assert.equal(win.location.pathname, '/calendar')
  assert.equal(win.location.search, '')

  await click(find('header button[aria-label="할 일"]'))
  assert.equal(win.location.pathname, '/task/')
  assert.equal(win.location.search, '')

  await click(find('header button[aria-label="캘린더"]'))
  assert.equal(win.location.pathname, '/calendar')

  await click(find('header button[aria-label="캘린더 보기 방식"]'))
  const week = [...doc.querySelectorAll<HTMLElement>('header [role="menuitemradio"]')]
    .find(element => element.textContent.includes('주간'))
  assert.ok(week)
  await click(week)
  assert.match(win.location.search, /^\?week=\d{4}-\d{2}-\d{2}$/)
})

test('검색을 열고 입력하면 ?search= 로 남고, 사이드 메뉴를 열어도 주소는 그대로다', async () => {
  await render()
  await click(find('header button[aria-label="일정 및 할 일 검색"]'))
  assert.equal(win.location.pathname, '/calendar')
  assert.match(win.location.search, /^\?search=$/)
  assert.ok(find('input[aria-label="검색어"]'))

  await act(async () => {
    const input = find('input[aria-label="검색어"]') as HTMLInputElement
    Object.getOwnPropertyDescriptor(win.HTMLInputElement.prototype, 'value')!.set!.call(input, '면접')
    input.dispatchEvent(new win.Event('input', { bubbles: true }))
  })
  assert.equal(new URLSearchParams(win.location.search).get('search'), '면접')

  // 사이드 메뉴의 설정 화면은 주소를 만들지 않아요.
  const before = win.location.pathname + win.location.search
  await click(find('nav[aria-label="더 보기"] button:last-child'))
  assert.equal(win.location.pathname + win.location.search, before)
})

test('이끼풀과 상점을 오간 뒤에도 상점의 캘린더 아이콘을 누르면 바로 캘린더로 간다', async () => {
  await render()
  const press = async (text: string) => {
    const button = [...doc.querySelectorAll<HTMLElement>('.feature-shell button')].find(element => element.textContent === text || element.getAttribute('aria-label') === text)
    assert.ok(button, text)
    await click(button)
  }
  const loaded = async (title: string) => {
    for (let i = 0; i < 250 && doc.querySelector('.feature-shell h1')?.textContent !== title; i++) {
      await act(async () => { await new Promise(resolve => setTimeout(resolve, 20)) })
    }
    assert.equal(find('.feature-shell h1').textContent, title)
  }
  await click(find('button[aria-label="상점"]'))
  await loaded('상점')
  await press('캘린더')
  assert.equal(doc.querySelector('.feature-shell'), null)
  assert.equal(win.location.pathname, '/calendar')

  await click(find('button[aria-label="이끼풀"]'))
  await loaded('이끼풀')
  await press('상점')
  await loaded('상점')
  await press('이끼풀')
  await loaded('이끼풀')
  await press('상점')
  await loaded('상점')
  await press('캘린더')
  assert.equal(doc.querySelector('.feature-shell'), null)
  assert.equal(win.location.pathname, '/calendar')
})
