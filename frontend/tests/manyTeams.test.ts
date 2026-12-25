import assert from 'node:assert/strict'
import { after, afterEach, test } from 'node:test'
import { Window, type HTMLElement, type HTMLInputElement } from 'happy-dom'
import { act, createElement } from 'react'
import { createServer } from 'vite'
import { deferredResponse } from './deferredResponse.ts'

const win = new Window({ url: 'http://localhost/calendar' })
const doc = win.document
const originalFetch = globalThis.fetch
Object.assign(globalThis, {
  window: win, document: doc, localStorage: win.localStorage, React: await import('react'), IS_REACT_ACT_ENVIRONMENT: true,
})
const { createRoot } = await import('react-dom/client')
const vite = await createServer({ configFile: false, server: { middlewareMode: true, hmr: false, watch: null } })
const { default: PlannerApp } = await vite.ssrLoadModule('/src/PlannerApp.tsx')
const { default: TeamPage } = await vite.ssrLoadModule('/src/TeamPage.tsx')
const { default: GoalsPage } = await vite.ssrLoadModule('/src/GoalsPage.tsx')
const { setCurrentUserId } = await vite.ssrLoadModule('/src/api.ts')
const { TeamToolsPanel } = await vite.ssrLoadModule('/src/review/TeamToolsPanel.tsx')

type Call = { method: string; path: string; query: URLSearchParams; body: Record<string, unknown> }
type Row = { id: number; title: string; teamIds: number[] }
const names: Record<number, string> = { 1: '현동이와 아이들', 2: '회사팀', 3: '독서모임' }
let root: ReturnType<typeof createRoot> | null = null
let userId = 100
let mine: number[] = []
let rows: Row[] = []
let calls: Call[] = []
// 요청을 붙잡아 두거나 실패시킬 때 쓴다.
let intercept: (call: Call) => Response | Promise<Response> | undefined = () => undefined

const me = () => ({ id: userId, nickname: '나', email: 'test@example.org', situation: 'STUDENT', useType: 'TEAM' })
const teamOf = (id: number) => ({ id, name: names[id], inviteCode: `CODE0${id}`, members: [{ id: userId, nickname: '나' }, { id: id * 1000, nickname: `${names[id]} 친구` }] })
const myTeam = (wanted: number | null) => {
  const id = wanted !== null && mine.includes(wanted) ? wanted : mine[0]
  return { team: id ? teamOf(id) : null, teams: mine.map(item => ({ id: item, name: names[item], memberCount: 2 })) }
}
const schedule = (row: Row) => ({
  id: row.id, title: row.title, date: '2026-12-15', endDate: '2026-12-15', startTime: `${String(9 + row.id % 10).padStart(2, '0')}:00`, endTime: `${String(9 + row.id % 10).padStart(2, '0')}:50`,
  privateToMe: row.teamIds.length === 0, teamIds: row.teamIds, revision: 0, remindMinutes: null,
})
const teamCalendar = (id: number, month: string | null) => ({
  teamId: id, teamName: names[id], month, members: [
    { userId, nickname: '나', labels: [], dayLabels: [], schedules: month === '2026-12' ? rows.filter(row => row.teamIds.includes(id)).map(schedule) : [] },
    { userId: id * 1000, nickname: `${names[id]} 친구`, labels: [], dayLabels: [], schedules: month === '2026-12' ? [{ ...schedule({ id: id * 10, title: `${names[id]} 일정`, teamIds: [id] }) }] : [] },
  ],
})

globalThis.fetch = async (input, init) => {
  const url = new URL(String(input), win.location.href)
  const call: Call = {
    method: init?.method ?? 'GET', path: url.pathname, query: url.searchParams,
    body: init?.body ? JSON.parse(String(init.body)) : {},
  }
  calls.push(call)
  const held = await intercept(call)
  if (held) return held
  const month = url.searchParams.get('month')
  const wanted = url.searchParams.get('teamId') === null ? null : Number(url.searchParams.get('teamId'))
  if (call.path === '/api/teams/me') return Response.json(myTeam(wanted))
  if (call.path === '/api/teams/calendar') {
    const id = wanted ?? mine[0]
    return mine.includes(id) ? Response.json(teamCalendar(id, month)) : Response.json({ message: '팀 정보가 바뀌었습니다.' }, { status: 404 })
  }
  if (call.path === '/api/teams/leave') { mine = mine.filter(id => id !== call.body.teamId); return new Response(null, { status: 204 }) }
  if (call.path === '/api/teams' && call.method === 'POST') { mine = [...mine, 3]; return Response.json(myTeam(3), { status: 201 }) }
  if (/^\/api\/teams\/\d+\/memo$/.test(call.path)) return Response.json({ text: `메모 ${call.path.split('/')[3]}`, revision: 1 })
  if (call.path === '/api/calendar') return Response.json({ month, labels: [], dayLabels: [], schedules: month === '2026-12' ? rows.map(schedule) : [] })
  if (call.path === '/api/calendar/search') return Response.json({ items: [], hasNext: false })
  if (call.path === '/api/calendar/collab/members') return Response.json([{ id: (wanted ?? 0) * 1000, nickname: `${names[wanted ?? 1]} 친구` }])
  if (call.path === '/api/calendar/collab/inbox') return Response.json([])
  if (call.path === '/api/calendar/collab/schedules/7') return Response.json({ away: false, guests: [] })
  if (call.path === '/api/calendar/collab/slots') return Response.json([])
  if (call.path === '/api/goals') return Response.json({ goals: [], limit: 10, titleMax: 50, shared: true, teamIds: [1] })
  if (call.path === '/api/goals/share') return Response.json({ goals: [], limit: 10, titleMax: 50, shared: call.body.shared, teamIds: call.body.teamIds })
  if (call.path === '/api/tasks') return Response.json({ lists: [{ id: 'list-a', title: '장보기', color: 'primary', shared: false, teamIds: [] }], tasks: [] })
  if (call.path.endsWith('/share')) return Response.json({ id: 'list-a', shared: call.body.shared, teamIds: call.body.teamIds })
  if (call.path === '/api/schedules/range' && call.method === 'POST') {
    const teamIds = call.body.privateToMe ? [] : call.body.teamIds as number[]
    const row = { id: 77, title: String(call.body.title), teamIds }
    rows = [...rows, row]
    return Response.json({ ...schedule(row), date: call.body.date }, { status: 201 })
  }
  return new Response(null, { status: 404 })
}

const all = (selector: string, text = '') => [...doc.querySelectorAll<HTMLElement>(selector)].filter(el => el.textContent.includes(text))
const find = (selector: string, text = '') => {
  const el = all(selector, text)[0]
  assert.ok(el, `${selector} ${text}`)
  return el
}
const settle = (ms = 0) => act(async () => { await new Promise(resolve => setTimeout(resolve, ms)) })
const click = async (el: HTMLElement) => { await act(async () => el.click()); await settle() }
const press = async (key: string) => { await act(async () => { doc.activeElement!.dispatchEvent(new win.KeyboardEvent('keydown', { key, bubbles: true, cancelable: true })) }) }
const type = async (el: HTMLElement, value: string) => act(async () => {
  Object.getOwnPropertyDescriptor(Object.getPrototypeOf(el), 'value')!.set!.call(el, value)
  el.dispatchEvent(new win.Event('input', { bubbles: true }))
})
// 나중에 불러오는 화면은 뜰 때까지 기다린다.
async function until(ready: () => unknown, what: string) {
  for (let i = 0; i < 200 && !ready(); i++) await settle(10)
  assert.ok(ready(), what)
}
const sent = (path: string, method = 'GET') => calls.filter(call => call.path === path && call.method === method)

async function mount(element: Parameters<ReturnType<typeof createRoot>['render']>[0]) {
  root = createRoot(doc.body.appendChild(doc.createElement('div')) as never)
  await act(async () => root!.render(element))
  await settle()
}
async function openPlanner(teams: number[], events: Row[] = [], date = '2026-12-15') {
  mine = teams
  rows = events
  win.history.replaceState(null, '', `/calendar?day=${date}`)
  await mount(createElement(PlannerApp, { me: me(), onLogout() {}, onMeChange() {} }))
  await click(find('button[aria-pressed]', '팀 달력'))
  await until(() => !page().includes('확인 중...'), '달력')
}
const switcher = () => all('main button[aria-haspopup="menu"]', '팀 달력 ·')[0]
const menuItems = () => all('[role="menu"] [role^="menuitem"]')
async function pick(name: string) {
  await click(switcher())
  await click(find('[role="menuitemradio"]', name))
}
const page = () => doc.querySelector('main')!.textContent

afterEach(async () => {
  await act(async () => root?.unmount())
  root = null
  doc.body.replaceChildren()
  win.localStorage.clear()
  intercept = () => undefined
  calls = []
  userId++
})
after(async () => {
  globalThis.fetch = originalFetch
  await vite.close()
  await win.happyDOM.close()
})

test('팀이 하나면 팀 이름만 보이고, 여럿이면 화살표가 달린 메뉴가 된다', async () => {
  await openPlanner([1])
  assert.equal(switcher(), undefined)
  assert.match(page(), /팀 달력 · 현동이와 아이들/)
  await act(async () => root!.unmount())
  doc.body.replaceChildren()

  await openPlanner([1, 2])
  assert.equal(switcher().getAttribute('aria-expanded'), 'false')
  await click(switcher())
  assert.deepEqual(menuItems().map(el => [el.getAttribute('role'), el.getAttribute('aria-checked')]),
    [['menuitemradio', 'true'], ['menuitemradio', 'false'], ['menuitem', null]])
  assert.match(menuItems()[2].textContent, /팀 관리/)
  assert.equal(doc.activeElement, menuItems()[0])
  await press('ArrowDown')
  assert.equal(doc.activeElement, menuItems()[1])
  await press('Escape')
  assert.equal(menuItems().length, 0)
  assert.equal(doc.activeElement, switcher())
})

test('팀을 바꾸면 그 팀의 일정만 보이고 다시 열어도 마지막에 본 팀이 나온다', async () => {
  const events = [{ id: 1, title: '친구 약속', teamIds: [1] }, { id: 2, title: '주간 회의', teamIds: [2] }, { id: 3, title: '둘 다', teamIds: [1, 2] }]
  await openPlanner([1, 2], events)
  for (const [shown, hidden] of [['친구 약속', '주간 회의'], ['현동이와 아이들 일정', '회사팀 일정'], ['둘 다', '회사팀 일정']]) {
    assert.ok(page().includes(shown), shown)
    assert.ok(!page().includes(hidden), hidden)
  }
  calls = []
  await pick('회사팀')
  assert.match(switcher().textContent, /회사팀/)
  assert.ok(page().includes('주간 회의') && page().includes('회사팀 일정') && page().includes('둘 다'))
  assert.ok(!page().includes('친구 약속') && !page().includes('현동이와 아이들'))
  assert.deepEqual([...new Set(sent('/api/teams/calendar').map(call => call.query.get('teamId')))], ['2'])

  await act(async () => root!.unmount())
  doc.body.replaceChildren()
  await openPlanner([1, 2], events)
  assert.match(switcher().textContent, /회사팀/)
})

test('빠르게 여러 번 바꾸면 응답이 뒤바뀌어 와도 마지막에 고른 팀만 남는다', async () => {
  await openPlanner([1, 2, 3])
  const slow = deferredResponse()
  intercept = call => call.path === '/api/teams/me' && call.query.get('teamId') === '2' ? slow.promise : undefined
  await pick('회사팀')
  // 응답이 오기 전에는 이름과 일정 모두 보던 팀이다.
  assert.match(switcher().textContent, /현동이와 아이들/)
  assert.ok(page().includes('현동이와 아이들 일정'))
  assert.equal(switcher().getAttribute('aria-busy'), 'true')
  await pick('독서모임')
  assert.match(switcher().textContent, /독서모임/)
  slow.resolve(Response.json(myTeam(2)))
  await settle(5)
  assert.match(switcher().textContent, /독서모임/)
  assert.ok(page().includes('독서모임 일정') && !page().includes('회사팀 일정'))
  assert.equal(switcher().getAttribute('aria-busy'), null)
})

test('늦게 온 앞 팀의 달력은 바꾼 팀 화면에 섞이지 않는다', async () => {
  await openPlanner([1, 2])
  const slow = deferredResponse()
  await pick('회사팀')
  intercept = call => call.path === '/api/teams/calendar' && call.query.get('teamId') === '1' ? slow.promise : undefined
  await pick('현동이와 아이들')
  assert.ok(!page().includes('회사팀 일정'))
  await pick('회사팀')
  slow.resolve(Response.json(teamCalendar(1, '2026-12')))
  await settle(5)
  assert.ok(page().includes('회사팀 일정') && !page().includes('현동이와 아이들 일정'))
})

test('팀을 바꾸지 못하면 보던 팀을 그대로 두고 알려 준다', async () => {
  await openPlanner([1, 2])
  intercept = call => call.path === '/api/teams/me' ? Response.json({ message: '서버 점검 중' }, { status: 503 }) : undefined
  await pick('회사팀')
  assert.match(switcher().textContent, /현동이와 아이들/)
  assert.ok(page().includes('현동이와 아이들 일정'))
  assert.match(doc.body.textContent, /팀을 바꾸지 못했어요/)
  intercept = () => undefined
  await pick('회사팀')
  assert.match(switcher().textContent, /회사팀/)
})

test('보던 팀에서 내보내지면 남은 팀을 보여 주고 이유를 알려 준다', async () => {
  await openPlanner([1, 2, 3], [], '2026-12-31')
  await pick('회사팀')
  mine = [1, 3]
  await pick('독서모임')
  await pick('현동이와 아이들')
  mine = [3]
  await click(find('button[aria-label*="다음"]'))
  await settle(5)
  assert.match(page(), /팀 달력 · 독서모임/)
  assert.match(doc.body.textContent, /들어가 있지 않은 팀이라 '독서모임' 팀을 보여 드려요/)
  assert.equal(switcher(), undefined)
})

test('팀마다 쓰던 메모를 따로 지킨다', async () => {
  await openPlanner([1, 2, 3])
  const box = () => find('textarea') as unknown as HTMLInputElement
  await click(find('button[aria-label="일정 패널 펼치기"]'))
  await until(() => all('textarea').length && box().value === '메모 1', '첫 팀 메모')
  await type(box() as never, '친구 초안')
  await pick('회사팀')
  assert.equal(box().value, '메모 2')
  await type(box() as never, '회사 초안')
  await pick('독서모임')
  assert.equal(box().value, '메모 3')
  await pick('현동이와 아이들')
  assert.equal(box().value, '친구 초안')
  await pick('회사팀')
  assert.equal(box().value, '회사 초안')
  assert.equal(calls.filter(call => call.path.endsWith('/memo') && call.method === 'PUT').length, 0)
})

async function openNewEvent() {
  await click(find('main button[aria-label="새 일정"]'))
  await until(() => all('[role="dialog"] button[type="submit"]').length, '새 일정 창')
}
const teamBoxes = () => all('[role="dialog"] fieldset label').filter(el => Object.values(names).includes(el.textContent.trim()))
const checked = () => teamBoxes().filter(el => (el.querySelector('input') as HTMLInputElement).checked).map(el => el.textContent.trim())

test('새 일정은 지금 보는 팀만 골라져 있고 고른 팀만 서버로 보낸다', async () => {
  await openPlanner([1, 2, 3])
  await pick('회사팀')
  await openNewEvent()
  assert.deepEqual(checked(), ['회사팀'])
  assert.equal(all('[role="dialog"] label', '나만 보기 (팀').length, 0)
  await type(find('[role="dialog"] input[type="text"]'), '분기 발표')
  await click(teamBoxes()[2].querySelector('input') as unknown as HTMLElement)
  await click(find('[role="dialog"] button[type="submit"]'))
  const [post] = sent('/api/schedules/range', 'POST')
  assert.deepEqual([post.body.teamIds, post.body.privateToMe], [[2, 3], false])
  assert.ok(page().includes('분기 발표'))
  await pick('현동이와 아이들')
  assert.ok(!page().includes('분기 발표'))
})

test('팀을 하나도 고르지 않으면 나만 보기로 저장하고 메모도 공개하지 않는다', async () => {
  await openPlanner([1, 2])
  await openNewEvent()
  assert.deepEqual(checked(), ['현동이와 아이들'])
  await type(find('[role="dialog"] input[type="text"]'), '병원')
  await click(teamBoxes()[0].querySelector('input') as unknown as HTMLElement)
  assert.match(doc.body.textContent, /나만 볼 수 있어요/)
  await click(find('[role="dialog"] button[type="submit"]'))
  const [post] = sent('/api/schedules/range', 'POST')
  assert.deepEqual([post.body.teamIds, post.body.privateToMe, post.body.memoShared], [undefined, true, false])
  assert.ok(!page().includes('병원'))
})

test('다른 팀만 고르면 지금 화면에 없다고 알려 준다', async () => {
  await openPlanner([1, 2])
  await openNewEvent()
  await type(find('[role="dialog"] input[type="text"]'), '팀 회식')
  for (const label of teamBoxes()) await click(label.querySelector('input') as unknown as HTMLElement)
  await click(find('[role="dialog"] button[type="submit"]'))
  assert.deepEqual(sent('/api/schedules/range', 'POST')[0].body.teamIds, [2])
  assert.match(doc.body.textContent, /고른 팀의 달력에 보여요/)
})

test('팀이 하나면 예전처럼 나만 보기 칸이 보이고 그 팀 번호를 보낸다', async () => {
  await openPlanner([2])
  await openNewEvent()
  assert.equal(teamBoxes().length, 0)
  assert.equal(all('[role="dialog"] label', '나만 보기 (팀').length, 1)
  await type(find('[role="dialog"] input[type="text"]'), '회의')
  await click(find('[role="dialog"] button[type="submit"]'))
  assert.deepEqual(sent('/api/schedules/range', 'POST')[0].body.teamIds, [2])
})

test('팀에서 검색하면 지금 보는 팀에서만 찾는다', async () => {
  await openPlanner([1, 2])
  await pick('회사팀')
  await click(find('header button[aria-label="일정 및 할 일 검색"]'))
  await settle(260)
  assert.deepEqual([...new Set(sent('/api/calendar/search').map(call => call.query.get('teamId')))], ['2'])
})

const openTeamPage = async (teams: number[]) => {
  mine = teams
  await mount(createElement(TeamPage, { meId: userId, onAddEvent() {} }))
}
const badge = () => find('.page-head ~ * button[aria-haspopup="menu"]')

test('팀 관리에서 이름을 눌러 팀을 바꾸면 초대 코드와 팀원도 그 팀 것으로 바뀐다', async () => {
  await openTeamPage([1, 2])
  await click(find('[data-team-info-toggle]'))
  assert.match(doc.body.textContent, /CODE01/)
  await click(badge())
  assert.deepEqual(menuItems().map(el => el.getAttribute('role')), ['menuitemradio', 'menuitemradio', 'menuitem', 'menuitem'])
  await click(find('[role="menuitemradio"]', '회사팀'))
  assert.match(badge().textContent, /회사팀/)
  assert.match(doc.body.textContent, /CODE02/)
  assert.doesNotMatch(doc.body.textContent, /CODE01|현동이와 아이들/)
  assert.equal(win.localStorage.getItem(`planner-team:${userId}`), '2')
})

test('팀이 하나여도 새 팀을 만들 수 있고, 응답을 못 받아 다시 눌러도 같은 요청 번호를 쓴다', async () => {
  await openTeamPage([1])
  await click(badge())
  await click(find('[role="menuitem"]', '새 팀 만들기'))
  assert.equal(all('form').length, 1)
  await type(find('form input'), '독서모임')
  let lost = true
  intercept = call => {
    if (call.path !== '/api/teams' || !lost) return undefined
    lost = false
    return Promise.reject(new TypeError('Failed to fetch'))
  }
  await click(find('form button[type="submit"]'))
  await click(find('form button[type="submit"]'))
  const posts = sent('/api/teams', 'POST')
  assert.equal(posts.length, 2)
  assert.ok(posts[0].body.requestId)
  assert.equal(posts[0].body.requestId, posts[1].body.requestId)
  assert.match(badge().textContent, /독서모임/)
})

test('이미 들어간 팀의 초대 코드를 넣으면 보던 팀을 두고 이유만 보여 준다', async () => {
  await openTeamPage([1, 2])
  await click(badge())
  await click(find('[role="menuitem"]', '초대 코드로 들어가기'))
  await type(find('form input'), 'CODE02')
  intercept = call => call.path === '/api/teams/join' ? Response.json({ message: '이미 들어가 있는 팀이에요.' }, { status: 409 }) : undefined
  await click(find('form button[type="submit"]'))
  assert.match(find('[role="alert"]').textContent, /이미 들어가 있는 팀이에요/)
  await click(find('button', '돌아가기'))
  assert.match(badge().textContent, /현동이와 아이들/)
})

test('팀이 없다는 안내 창은 Escape로도 닫혀 내 달력으로 돌아간다', async () => {
  await openPlanner([])
  find('[role="dialog"]', '아직 팀이 없어요')
  await act(async () => { win.dispatchEvent(new win.KeyboardEvent('keydown', { key: 'Escape' })) })
  await settle(20)
  assert.equal(all('[role="dialog"]', '아직 팀이 없어요').length, 0)
  assert.equal(find('button[aria-pressed]', '내 달력').getAttribute('aria-pressed'), 'true')
})

test('나가기 확인 창이 떠 있는 동안 계정이 바뀌면 새 계정을 팀에서 빼지 않는다', async () => {
  await openTeamPage([1, 2])
  await click(find('[data-team-info-toggle]'))
  await click(find('button', '팀에서 나가기'))
  const dialog = find('dialog, [role="alertdialog"], [role="dialog"]', '나갈까요')
  setCurrentUserId(101)
  await click([...dialog.querySelectorAll('button')].find(el => el.textContent.includes('나가기')) as unknown as HTMLElement)
  setCurrentUserId(null)
  assert.equal(sent('/api/teams/leave', 'POST').length, 0)
})

test('한 팀에서 나가면 남은 팀이 그대로 열린다', async () => {
  await openTeamPage([1, 2])
  await click(badge())
  await click(find('[role="menuitemradio"]', '회사팀'))
  await click(find('[data-team-info-toggle]'))
  await click(find('button', '팀에서 나가기'))
  const dialog = find('dialog, [role="alertdialog"], [role="dialog"]', '나갈까요')
  assert.match(dialog.textContent, /'회사팀' 팀에서 나갈까요.*나만 보기로 바뀌어요/)
  await click([...dialog.querySelectorAll('button')].find(el => el.textContent.includes('나가기')) as unknown as HTMLElement)
  assert.deepEqual(sent('/api/teams/leave', 'POST').map(call => call.body.teamId), [2])
  assert.match(badge().textContent, /현동이와 아이들/)
  assert.equal(win.localStorage.getItem(`planner-team:${userId}`), '1')
})

test('팀 약속은 고른 팀의 팀원만 보여 주고 팀을 바꾸면 고른 사람을 비운다', async () => {
  mine = [1, 2]
  await mount(createElement(TeamToolsPanel, { scheduleId: 7, onChanged() {}, teams: myTeam(1).teams, teamId: 1 }))
  await click(find('label', '현동이와 아이들 친구').querySelector('input') as unknown as HTMLElement)
  await click(find('button', '공통 30분'))
  assert.deepEqual([sent('/api/calendar/collab/slots', 'POST')[0].body.teamId, sent('/api/calendar/collab/slots', 'POST')[0].body.memberIds], [1, [1000]])
  const select = find('select') as unknown as HTMLInputElement
  await act(async () => {
    select.value = '2'
    select.dispatchEvent(new win.Event('change', { bubbles: true }))
  })
  await settle()
  assert.equal(all('label', '현동이와 아이들 친구').length, 0)
  assert.equal((find('label', '회사팀 친구').querySelector('input') as unknown as HTMLInputElement).checked, false)
  assert.equal(sent('/api/calendar/collab/members').at(-1)!.query.get('teamId'), '2')
})

test('목표는 보여 줄 팀을 하나씩 고른다', async () => {
  mine = [1, 2]
  await mount(createElement(GoalsPage, { onBack() {}, teams: myTeam(1).teams }))
  await click(find('button[aria-haspopup="menu"]', '현동이와 아이들'))
  await click(find('[role="menuitemcheckbox"]', '회사팀'))
  await click(find('[role="menuitemcheckbox"]', '현동이와 아이들'))
  await click(find('[role="menuitemcheckbox"]', '회사팀'))
  assert.deepEqual(sent('/api/goals/share', 'PUT').map(call => call.body), [
    { shared: true, teamIds: [1, 2] }, { shared: true, teamIds: [2] }, { shared: false, teamIds: [] },
  ])
})

test('할 일 목록의 팀을 잇달아 골라도 보낸 순서대로 저장하고 마지막 선택이 남는다', async () => {
  await openPlanner([1, 2])
  await click(find('button', '할 일'))
  await until(() => all('main', '장보기').length, '할 일 화면')
  const share = () => find('main button[aria-haspopup="menu"]')
  const first = deferredResponse()
  let held = false
  intercept = call => {
    if (!call.path.endsWith('/list-a/share') || held) return undefined
    held = true
    return first.promise
  }
  await click(share())
  await click(find('[role="menuitemcheckbox"]', '현동이와 아이들'))
  await click(find('[role="menuitemcheckbox"]', '회사팀'))
  // 첫 저장이 끝나기 전에는 둘째 요청을 보내지 않는다.
  assert.equal(sent('/api/tasks/lists/list-a/share', 'PUT').length, 1)
  first.resolve(Response.json({ id: 'list-a', shared: true, teamIds: [1] }))
  await settle(5)
  assert.deepEqual(sent('/api/tasks/lists/list-a/share', 'PUT').map(call => call.body.teamIds), [[1], [1, 2]])
  assert.deepEqual(menuItems().map(el => el.getAttribute('aria-checked')), ['true', 'true'])

  intercept = call => call.path.endsWith('/list-a/share') ? Response.json({ message: '실패' }, { status: 500 }) : undefined
  await click(find('[role="menuitemcheckbox"]', '회사팀'))
  await settle(5)
  assert.deepEqual(menuItems().map(el => el.getAttribute('aria-checked')), ['true', 'true'])
})

test('팀 달력에서도 일정 도구에서 보고 있는 달의 내 일정을 고를 수 있다', async () => {
  const events = [{ id: 1, title: '친구 약속', teamIds: [1] }, { id: 2, title: '혼자 보는 일정', teamIds: [] }]
  await openPlanner([1, 2], events, '2026-12-31')
  const options = () => all('.calendar-tools select option').map(el => el.textContent)
  const openTools = () => click(find('main button[aria-label="일정 도구"]'))
  const closeTools = () => click(find('button[aria-label="일정 도구 닫기"]'))
  const mineOnly = ['내 일정 선택', '2026-12-15 · 친구 약속', '2026-12-15 · 혼자 보는 일정']
  await openTools()
  for (const tool of ['반복 일정', '추가 알림']) {
    await click(find('.calendar-tools nav button', tool))
    assert.deepEqual(options(), mineOnly)
    assert.equal((find('.calendar-tools select') as unknown as HTMLInputElement).value, '')
  }
  await click(find('.calendar-tools nav button', '휴지통'))
  assert.equal(all('.calendar-tools .tools-restore').length, 0, '날짜로 복원하기는 내 달력에만 있다')
  await closeTools()

  // 옮긴 달을 아직 읽지 못했으면 지난달 일정을 고르게 하지 않는다.
  const january = deferredResponse()
  intercept = call => call.path === '/api/calendar' && call.query.get('month') === '2027-01' ? january.promise : undefined
  await click(find('header button[aria-label="다음 날"]'))
  await openTools()
  await click(find('.calendar-tools nav button', '반복 일정'))
  assert.deepEqual(options(), ['내 일정 선택'])
  await closeTools()
  await act(async () => january.resolve(Response.json({ month: '2027-01', labels: [], dayLabels: [], schedules: [] })))
  await click(find('header button[aria-label="이전 날"]'))

  await click(find('button[aria-pressed]', '내 달력'))
  await openTools()
  await click(find('.calendar-tools nav button', '반복 일정'))
  assert.deepEqual(options(), mineOnly)
})

// 새 팀원이 들어온 뒤의 팀과 팀 달력을 돌려준다.
const withNewcomer = (call: Call) => {
  if (call.path === '/api/teams/me') {
    const data = myTeam(null)
    data.team!.members.push({ id: 555, nickname: '새 팀원' })
    return Response.json(data)
  }
  if (call.path !== '/api/teams/calendar') return undefined
  const data = teamCalendar(1, call.query.get('month'))
  data.members.push({ userId: 555, nickname: '새 팀원', labels: [], dayLabels: [], schedules: [schedule({ id: 551, title: '첫 인사', teamIds: [1] })] })
  return Response.json(data)
}

test('팀 달력을 열어 둔 사이 새로 들어온 팀원의 일정도 탭으로 돌아오면 보인다', async () => {
  await openPlanner([1])
  assert.ok(page().includes('현동이와 아이들 일정'))
  intercept = withNewcomer
  await act(async () => { doc.dispatchEvent(new win.Event('visibilitychange')) })
  await settle(5)
  assert.ok(page().includes('첫 인사'))
  assert.ok(page().includes('현동이와 아이들 일정'))
})

test('내 달력을 보는 사이 새로 들어온 팀원의 일정도 팀 달력을 열면 보이고 팀은 한 번만 다시 읽는다', async () => {
  await openPlanner([1])
  await click(find('button[aria-pressed]', '내 달력'))
  intercept = withNewcomer
  calls = []
  await click(find('button[aria-pressed]', '팀 달력'))
  await settle(5)
  assert.ok(page().includes('첫 인사'))
  assert.equal(sent('/api/teams/me').length, 1)
})

const picked = () => all('[role="dialog"] fieldset label').filter(el => el.querySelector<HTMLInputElement>('input[type=checkbox]')?.checked && Object.values(names).includes(el.textContent)).map(el => el.textContent)

test('팀에 막 들어온 뒤 내 일정 추가를 누르면 팀 목록이 늦게 와도 새 팀에 보여 준다', async () => {
  await openPlanner([1])
  // 창 코드를 미리 받아 두어 팀 목록보다 창이 먼저 열리게 한다.
  await openNewEvent()
  await click(find('[role="dialog"] button[aria-label="닫기"]'))
  await settle(5)
  await click(find('#planner-sidebar nav[aria-label="더 보기"] button', '팀'))
  await until(() => badge(), '팀 화면')
  await click(badge())
  await click(find('[role="menuitem"]', '초대 코드로 들어가기'))
  await type(find('form input'), 'CODE03')
  intercept = call => {
    if (call.path !== '/api/teams/join') return undefined
    mine = [1, 3]
    return Response.json(myTeam(3))
  }
  await click(find('form button[type="submit"]'))
  assert.match(badge().textContent, /독서모임/)
  const slow = deferredResponse()
  intercept = call => call.path === '/api/teams/me' ? slow.promise.then(response => response.clone()) : undefined
  await click(find('button', '내 일정 추가'))
  await until(() => all('[role="dialog"] button[type="submit"]').length, '새 일정 창')
  assert.deepEqual(picked(), ['독서모임'], '팀 목록을 다시 읽는 답을 기다리지 않는다')
  await type(find('[role="dialog"] input[type="text"]'), '첫 모임')
  await click(find('[role="dialog"] button[type="submit"]'))
  assert.deepEqual(sent('/api/schedules/range', 'POST')[0].body.teamIds, [3])
  slow.resolve(Response.json(myTeam(3)))
  await settle(5)
})

test('팀을 바꾸는 중에 연 새 일정은 달력에 보이게 된 팀으로 저장한다', async () => {
  await openPlanner([1, 2])
  await openNewEvent()
  await click(find('[role="dialog"] button[aria-label="닫기"]'))
  await settle(5)
  const slow = deferredResponse()
  intercept = call => call.path === '/api/teams/me' ? slow.promise.then(response => response.clone()) : undefined
  await pick('회사팀')
  await openNewEvent()
  assert.deepEqual(picked(), ['현동이와 아이들'])
  slow.resolve(Response.json(myTeam(2)))
  await settle(5)
  assert.deepEqual(picked(), ['회사팀'])
  await type(find('[role="dialog"] input[type="text"]'), '주간 회의')
  await click(find('[role="dialog"] button[type="submit"]'))
  assert.deepEqual(sent('/api/schedules/range', 'POST')[0].body.teamIds, [2])
})

test('창을 연 사이 보던 팀에서 빠지면 저장을 다시 눌러도 남은 팀에 보이지 않고 나만 보기로 저장한다', async () => {
  await openPlanner([1, 2, 3])
  await openNewEvent()
  await type(find('[role="dialog"] input[type="text"]'), '병원')
  mine = [2, 3]
  intercept = call => call.path === '/api/schedules/range' && (call.body.teamIds as number[] | undefined)?.includes(1)
    ? Response.json({ message: '팀 정보가 바뀌었어요. 보여 줄 팀을 다시 골라 주세요.' }, { status: 400 }) : undefined
  await click(find('[role="dialog"] button[type="submit"]'))
  await settle(5)
  assert.match(find('[role="dialog"] form').textContent, /보여 줄 팀을 다시 골라 주세요/)
  assert.deepEqual(picked(), [])
  assert.match(find('[role="dialog"] form').textContent, /고른 팀이 없어서 나만 볼 수 있어요/)
  await click(find('[role="dialog"] button[type="submit"]'))
  const last = sent('/api/schedules/range', 'POST').at(-1)!.body
  assert.deepEqual([last.privateToMe, last.teamIds], [true, undefined])
})

test('설정을 닫을 때 팀이 그대로면 팀 달력을 한 번만 다시 읽고, 읽는 동안 보던 일정을 비우지 않는다', async () => {
  await openPlanner([1, 2], [{ id: 1, title: '친구 약속', teamIds: [1] }])
  await click(find('#planner-sidebar nav[aria-label="더 보기"] button:last-child'))
  await until(() => all('.settings-menu').length, '설정')
  const slow = deferredResponse()
  intercept = call => call.path === '/api/teams/calendar' ? slow.promise.then(response => response.clone()) : undefined
  calls = []
  await act(async () => { win.history.back() })
  await settle(5)
  assert.equal(all('.settings-menu').length, 0)
  assert.ok(page().includes('친구 약속'))
  assert.deepEqual([sent('/api/teams/me').length, sent('/api/teams/calendar').length, sent('/api/calendar').length], [1, 1, 1])
  rows = [{ id: 1, title: '바뀐 약속', teamIds: [1] }]
  slow.resolve(Response.json(teamCalendar(1, '2026-12')))
  await settle(5)
  assert.ok(page().includes('바뀐 약속') && !page().includes('친구 약속'))
})
