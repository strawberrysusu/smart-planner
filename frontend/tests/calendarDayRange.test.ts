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
let monthRequests: string[] = []
type Schedule = {
  id: number; title: string; date: string; startTime: string; endTime: string; revision: number; privateToMe: boolean
}
const schedule = (id: number, date: string, title: string): Schedule =>
  ({ id, title, date, startTime: '10:00', endTime: '11:00', revision: 0, privateToMe: false })

async function render(url: string, requests: string[], schedulesByMonth: Record<string, Schedule[]>, width = 1440) {
  win.history.replaceState(null, '', url)
  win.happyDOM.setInnerWidth(width)
  monthRequests = requests
  globalThis.fetch = async (input) => {
    const request = new URL(String(input), win.location.href)
    if (request.pathname === '/api/teams/me') return Response.json({ team: null })
    if (request.pathname === '/api/calendar') {
      const month = request.searchParams.get('month') ?? ''
      monthRequests.push(month)
      return Response.json({
        month, labels: [], dayLabels: [], schedules: schedulesByMonth[month] ?? [],
      })
    }
    return new Response(null, { status: 404 })
  }
  root = createRoot(doc.body.appendChild(doc.createElement('div')))
  await act(async () => root.render(createElement(PlannerApp, {
    me: { id: 2, nickname: '사용자', email: 'test@example.org', situation: 'STUDENT', useType: 'TEAM' },
    onLogout() {}, onMeChange() {},
  })))
}

async function waitFor<T>(find: () => T | null, label: string, timeout = 5000): Promise<T> {
  const deadline = Date.now() + timeout
  while (Date.now() < deadline) {
    const found = find()
    if (found !== null) return found
    await act(async () => { await new Promise(resolve => setTimeout(resolve, 10)) })
  }
  throw new Error(`기다린 화면이 나타나지 않았어요: ${label}`)
}

const click = (element: HTMLElement) => act(async () => { element.click() })
function find(selector: string) {
  const element = doc.querySelector<HTMLElement>(selector)
  assert.ok(element, `화면에 ${selector} 요소가 있어야 해요.`)
  return element
}

afterEach(async () => {
  await act(async () => root.unmount())
  globalThis.fetch = originalFetch
  doc.body.replaceChildren()
  win.localStorage.clear()
  win.history.replaceState(null, '', '/calendar')
})
after(async () => { await vite.close(); await win.happyDOM.close() })

test('데스크톱 보기 메뉴에서 직접 입력한 26일이 한 줄로 펼쳐지고 다음 달 일정도 보인다', async () => {
  const requests: string[] = []
  const january = schedule(7, '2027-01-05', '새해 일정')
  await render('/calendar?month=2026-12&selected=2026-12-21', requests, { '2027-01': [january] })

  const beforeRange = requests.filter(month => month === '2027-01').length
  const picker = find('header button[aria-label="캘린더 보기 방식"]')
  await click(picker)
  const daysTrigger = [...doc.querySelectorAll<HTMLElement>('header [role="menuitem"]')]
    .find(button => button.textContent?.includes('일수'))
  assert.ok(daysTrigger)
  await click(daysTrigger)
  const submenu = find('[role="menu"][aria-label="일수 선택"]')
  const custom = [...submenu.querySelectorAll<HTMLElement>('[role="menuitem"]')]
    .find(button => button.textContent?.includes('직접 입력'))
  assert.ok(custom)
  await click(custom)
  const input = find('[role="menu"][aria-label="일수 선택"] input[type="number"]') as HTMLInputElement
  await act(async () => {
    Object.getOwnPropertyDescriptor(win.HTMLInputElement.prototype, 'value')!.set!.call(input, '26')
    input.dispatchEvent(new win.Event('input', { bubbles: true }))
  })
  await click(find('[role="menu"][aria-label="일수 선택"] button[type="submit"]'))

  assert.equal(win.location.search, '?days=2026-12-21&count=26')
  assert.match(find('header button[aria-label="캘린더 보기 방식"]').textContent ?? '', /26일/)
  const grid = await waitFor(
    () => doc.querySelector<HTMLElement>('main [data-time-grid][data-day-count="26"]'),
    '26일 시간표')
  const headings = [...grid.querySelectorAll<HTMLElement>('.week-heading')]
  assert.equal(headings.length, 26)
  assert.match(headings[0].getAttribute('aria-label') ?? '', /^2026년 12월 21일/)
  assert.match(headings.at(-1)!.getAttribute('aria-label') ?? '', /^2027년 1월 15일/)
  assert.equal(grid.getAttribute('aria-label'), '26일 시간표')
  assert.ok(grid.querySelector('.dense-days'))
  const gridRow = grid.querySelector<HTMLElement>('.dense-days .grid')
  assert.ok(gridRow?.getAttribute('style')?.includes('repeat(26'))
  await waitFor(() => grid.textContent?.includes(january.title) ? true : null, '다음 달 일정')
  assert.ok(requests.includes('2026-12'))
  assert.ok(requests.includes('2027-01'))
  assert.equal(requests.filter(month => month === '2027-01').length - beforeRange, 1)

  await click(find('header button[aria-label="다음 26일"]'))
  assert.equal(win.location.search, '?days=2027-01-16&count=26')
})

test('1~9일 선택은 기존 일간·2일 보기로 연결한다', async () => {
  await render('/calendar?month=2026-12&selected=2026-12-21', [], {})
  const openDays = async () => {
    await click(find('header button[aria-label="캘린더 보기 방식"]'))
    await click([...doc.querySelectorAll<HTMLElement>('header [role="menuitem"]')]
      .find(button => button.textContent?.includes('일수'))!)
  }
  const pick = async (label: string) => {
    await openDays()
    const submenu = find('[role="menu"][aria-label="일수 선택"]')
    await click([...submenu.querySelectorAll<HTMLElement>('button[role="menuitemradio"]')]
      .find(button => button.textContent?.trim() === label)!)
  }
  await pick('2일')
  assert.equal(win.location.search, '?2day=2026-12-21')
  await waitFor(() => doc.querySelector('main [data-time-grid][data-day-count="2"]'), '2일 시간표')
  await pick('1일')
  assert.equal(win.location.search, '?day=2026-12-21')
  await waitFor(() => doc.querySelector('main [aria-label="일간 시간표"]'), '일간 시간표')
})

test('31일 보기는 두 달 경계를 넘어 세 달의 일정을 한 줄에 합친다', async () => {
  const requests: string[] = []
  const events = [
    schedule(1, '2027-01-31', '1월 마지막 날'),
    schedule(2, '2027-02-15', '2월 중간'),
    schedule(3, '2027-03-01', '3월 첫날'),
  ]
  await render('/calendar?days=2027-01-30&count=31', requests, {
    '2027-01': [events[0]], '2027-02': [events[1]], '2027-03': [events[2]],
  })
  const grid = await waitFor(
    () => doc.querySelector<HTMLElement>('main [data-time-grid][data-day-count="31"]'),
    '31일 시간표')
  const headings = [...grid.querySelectorAll<HTMLElement>('.week-heading')]
  assert.equal(headings.length, 31)
  assert.match(headings[0].getAttribute('aria-label') ?? '', /^2027년 1월 30일/)
  assert.match(headings.at(-1)!.getAttribute('aria-label') ?? '', /^2027년 3월 1일/)
  await waitFor(() => events.every(event => grid.textContent?.includes(event.title)) ? true : null, '세 달 일정')
  assert.ok(requests.includes('2027-01'))
  assert.ok(requests.includes('2027-02'))
  assert.ok(requests.includes('2027-03'))
  assert.equal(requests.filter(month => month === '2027-02').length, 1)
  assert.equal(requests.filter(month => month === '2027-03').length, 1)
})
