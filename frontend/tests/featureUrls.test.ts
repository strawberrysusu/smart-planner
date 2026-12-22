import assert from 'node:assert/strict'
import { after, afterEach, test } from 'node:test'
import { Window, type HTMLElement } from 'happy-dom'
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

async function render() {
  globalThis.fetch = async (input) => {
    const url = new URL(String(input), win.location.href)
    if (url.pathname === '/api/teams/me') return Response.json({ team: null })
    if (url.pathname === '/api/calendar') {
      return Response.json({ month: url.searchParams.get('month'), labels: [], dayLabels: [], schedules: [] })
    }
    if (url.pathname === '/api/spoons/start' || url.pathname === '/api/spoons') {
      return Response.json({ marketUnlocked: true, balance: 50, earnedThisWeek: 0, weeklyLimit: 50, earnedThisMonth: 0, monthlyLimit: 200 })
    }
    if (url.pathname === '/api/spoons/shop') {
      return Response.json({
        spoons: { marketUnlocked: true, balance: 50, earnedThisWeek: 0, weeklyLimit: 50, earnedThisMonth: 0, monthlyLimit: 200 },
        products: [],
      })
    }
    if (url.pathname === '/api/kokedama') {
      return Response.json({
        month: '2026-12', stage: 'EARLY', waterUsed: 0, waterLeft: 0, color: 'GREEN',
        ownedColors: ['GREEN'], nutrientLeft: 0, accessories: [],
      })
    }
    if (url.pathname === '/api/kokedama/shelf') return Response.json([])
    return new Response(null, { status: 404 })
  }
  root = createRoot(doc.body.appendChild(doc.createElement('div')))
  await act(async () => root.render(createElement(PlannerApp, { me, onLogout() {}, onMeChange() {} })))
  await settle()
}

async function settle() {
  const deadline = Date.now() + 5000
  while (doc.querySelector('[data-loading-screen]') && Date.now() < deadline) {
    await act(async () => { await new Promise(resolve => setTimeout(resolve, 10)) })
  }
}

async function click(element: HTMLElement) {
  await act(async () => { element.focus(); element.click() })
  await settle()
}

async function travel(direction: 'back' | 'forward') {
  await act(async () => { win.history[direction]() })
  await settle()
}

function find(selector: string) {
  const element = doc.querySelector<HTMLElement>(selector)
  assert.ok(element, `화면에 ${selector} 요소가 있어야 해요.`)
  return element
}

function sidebar(name: string) {
  const button = [...doc.querySelectorAll<HTMLElement>('#planner-sidebar button')].find(el => {
    if (el.closest('[inert]')) return false
    const copy = el.cloneNode(true) as HTMLElement
    copy.querySelectorAll('[aria-hidden="true"]').forEach(icon => icon.remove())
    return copy.textContent.replace(/\s+/g, ' ').trim().includes(name)
  })
  assert.ok(button, `왼쪽 메뉴에서 ${name} 버튼을 사용할 수 있어야 해요.`)
  return button
}

const title = () => find('.feature-shell h1').textContent.trim()

afterEach(async () => {
  if (root) await act(async () => root.unmount())
  globalThis.fetch = originalFetch
  doc.body.replaceChildren()
  win.localStorage.clear()
  win.history.replaceState(null, '', '/calendar')
})
after(async () => { await vite.close(); await win.happyDOM.close() })

test('왼쪽 메뉴에서 이끼풀·상점·진열장을 열면 각자 주소가 되고 뒤로·앞으로 이동한다', async () => {
  win.happyDOM.setInnerWidth(1280)
  await render()
  assert.equal(win.location.pathname, '/calendar')

  const press = async (text: string) => {
    const button = [...doc.querySelectorAll<HTMLElement>('.feature-shell button')]
      .find(element => element.textContent === text || element.getAttribute('aria-label') === text)
    assert.ok(button, text)
    await click(button)
  }
  await click(sidebar('이끼풀'))
  assert.equal(win.location.pathname, '/kokedama')
  assert.equal(title(), '이끼풀')
  await press('상점')
  assert.equal(win.location.pathname, '/shop')
  assert.equal(title(), '상점')
  await press('이끼풀')
  assert.equal(win.location.pathname, '/kokedama')
  assert.equal(title(), '이끼풀')

  await travel('back')
  assert.equal(win.location.pathname, '/shop')
  assert.equal(title(), '상점')
  await travel('back')
  assert.equal(win.location.pathname, '/kokedama')
  assert.equal(title(), '이끼풀')
  await travel('back')
  assert.equal(win.location.pathname, '/calendar')
  assert.equal(doc.querySelector('.feature-shell'), null)
  await travel('forward')
  assert.equal(win.location.pathname, '/kokedama')
  assert.equal(title(), '이끼풀')
  await travel('back')

  await click(sidebar('상점'))
  assert.equal(win.location.pathname, '/shop')
  assert.equal(title(), '상점')
  await travel('back')
  await click(sidebar('진열장'))
  assert.equal(win.location.pathname, '/showcase')
  assert.equal(title(), '진열장')
  await travel('back')
  assert.equal(win.location.pathname, '/calendar')
})

test('이끼풀·상점·진열장의 돌아가기는 이전 이끼풀 화면이 아니라 달력으로 간다', async () => {
  win.happyDOM.setInnerWidth(1280)
  await render()
  const press = async (text: string) => {
    const button = [...doc.querySelectorAll<HTMLElement>('.feature-shell button')]
      .find(element => element.textContent === text || element.getAttribute('aria-label') === text)
    assert.ok(button, text)
    await click(button)
  }
  const backToCalendar = async () => {
    await click(find('.feature-shell .back-link'))
    assert.equal(win.location.pathname, '/calendar')
    assert.equal(doc.querySelector('.feature-shell'), null)
  }

  await click(sidebar('상점'))
  await press('이끼풀')
  assert.equal(title(), '이끼풀')
  await backToCalendar()

  await click(sidebar('이끼풀'))
  await press('상점')
  assert.equal(title(), '상점')
  await backToCalendar()

  await click(sidebar('상점'))
  await press('진열장')
  assert.equal(title(), '진열장')
  await backToCalendar()
})

for (const [path, heading] of [['/kokedama', '이끼풀'], ['/shop', '상점'], ['/showcase', '진열장']] as const) {
  test(`주소 ${path}로 바로 들어오면 그 화면을 열고 주소를 유지한다`, async () => {
    win.happyDOM.setInnerWidth(1280)
    win.history.replaceState(null, '', path)
    await render()
    assert.equal(win.location.pathname, path)
    assert.equal(title(), heading)
  })
}
