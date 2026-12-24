import assert from 'node:assert/strict'
import { after, afterEach, beforeEach, test } from 'node:test'
import { Window, type HTMLButtonElement, type HTMLElement, type HTMLInputElement } from 'happy-dom'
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
const proof = await vite.ssrLoadModule('/src/settingsProof.ts')
let root: ReturnType<typeof createRoot>

const me = { id: 2, nickname: '사용자', email: 'test@example.org', situation: 'STUDENT', useType: 'TEAM' }
const team = { id: 1, name: '예시팀', members: [me], inviteCode: 'ABC123' }
const calendar = '/calendar?month=2025-03&selected=2025-03-17'
const requests: string[] = []

beforeEach(async () => {
  win.history.replaceState(null, '', '/calendar?agenda=2024-05')
  win.history.pushState(null, '', calendar)
  win.happyDOM.setInnerWidth(1280)
  requests.length = 0
  globalThis.fetch = async (input, init) => {
    const url = new URL(String(input), win.location.href)
    const month = url.searchParams.get('month')
    requests.push((init?.method ?? 'GET') + ' ' + url.pathname)
    switch (url.pathname) {
      case '/api/reauth': return Response.json(init?.method === 'POST'
        ? { token: 'verified', ttlMs: 600000 } : { emailAllowed: false, mailAvailable: false })
      case '/api/settings': return Response.json({
        user: me, emailNotify: false, mailAvailable: false, situations: [], useTypes: [],
        labels: [], otherLabel: { id: -1, name: '기타', color: 'gray', dayCount: 0, spoonReward: 2, spoonMin: 1, spoonMax: 5 }, labelLimit: 10, labelNameMax: 10, teamName: team.name,
      })
      case '/api/teams/me': return Response.json({ team })
      case '/api/calendar': return Response.json({ month, labels: [], dayLabels: [], schedules: [] })
      case '/api/teams/calendar': return Response.json({
        teamId: team.id, teamName: team.name, month,
        members: [{ userId: me.id, nickname: me.nickname, dayLabels: [], labels: [], schedules: [] }],
      })
      case '/api/tasks': return Response.json({
        lists: [{ id: 'work', title: '업무', color: 'primary' }],
        tasks: [{
          id: 'task-a', revision: 3, listId: 'work', title: '초안 작성', notes: '', dueDate: null,
          layer: 'focus', spoons: 1, completed: false, starred: false, subtasks: [], createdAt: 1,
        }],
      })
      case '/api/tasks/task-a': {
        const task = JSON.parse(String(init?.body))
        assert.equal(task.revision, 3)
        return Response.json({ ...task, revision: 4 })
      }
      case '/api/goals': return Response.json({ goals: [], limit: 20, titleMax: 80 })
      case '/api/recommend': return Response.json({
        ready: true, itemLimit: 30, titleMax: 30, categories: [{ id: 12, name: '메뉴', items: [] }],
      })
      default: return new Response(null, { status: 404 })
    }
  }
  await render()
})

async function render() {
  root = createRoot(doc.body.appendChild(doc.createElement('div')))
  await act(async () => root.render(createElement(PlannerApp, { me, onLogout() {}, onMeChange() {} })))
  await settle()
}

async function remount(width = win.innerWidth) {
  await act(async () => root.unmount())
  doc.body.replaceChildren()
  win.happyDOM.setInnerWidth(width)
  await render()
}

async function resize(width: number) {
  await act(async () => { win.happyDOM.setInnerWidth(width) })
}

afterEach(async () => {
  await act(async () => root.unmount())
  proof.clearSettingsProof()
  globalThis.fetch = originalFetch
  doc.body.replaceChildren()
  win.localStorage.clear()
})
after(async () => { await vite.close(); await win.happyDOM.close() })

async function settle() {
  const deadline = Date.now() + 5000
  while (doc.querySelector('[data-loading-screen]') && Date.now() < deadline) {
    await act(async () => { await new Promise(resolve => setTimeout(resolve, 10)) })
  }
}

function find(selector: string) {
  const element = doc.querySelector<HTMLElement>(selector)
  assert.ok(element, '화면에 ' + selector + ' 요소가 있어야 해요.')
  return element
}

function sidebar(name: string) {
  const button = [...doc.querySelectorAll<HTMLElement>('#planner-sidebar button')]
    .find(el => {
      if (el.closest('[inert]')) return false
      const copy = el.cloneNode(true) as HTMLElement
      copy.querySelectorAll('[aria-hidden="true"]').forEach(icon => icon.remove())
      return copy.textContent.replace(/\s+/g, ' ').trim().includes(name)
    })
  assert.ok(button, '왼쪽 메뉴에서 ' + name + ' 버튼을 사용할 수 있어야 해요.')
  return button
}

async function click(element: HTMLElement) {
  await act(async () => { element.focus(); element.click() })
  await settle()
}

async function type(input: HTMLElement, value: string) {
  await act(async () => {
    Object.getOwnPropertyDescriptor(win.HTMLInputElement.prototype, 'value')!.set!.call(input, value)
    input.dispatchEvent(new win.InputEvent('input', { bubbles: true }))
  })
}

async function travel(direction: 'back' | 'forward') {
  await act(async () => { win.history[direction]() })
  await settle()
}

function checkCalendar() {
  assert.equal(win.location.pathname + win.location.search, calendar)
  assert.ok(!doc.querySelector('.feature-shell'))
  assert.ok(!find('header').closest('[inert]'))
  assert.ok(!find('main').closest('[inert]'))
  const day = find('main button[aria-pressed="true"][aria-label*="년 "]')
  assert.match(day.getAttribute('aria-label')!, /2025년 3월 17일/)
}

function discardDialog() {
  return doc.querySelector<HTMLElement>('[role=alertdialog]')
}

async function answerDiscard(action: 'cancel' | 'confirm') {
  const dialog = discardDialog()
  assert.ok(dialog, '저장하지 않은 변경을 버릴지 묻는 창이 있어야 해요.')
  const button = dialog.querySelector<HTMLButtonElement>(`button[data-action="${action}"]`)!
  await act(async () => { button.click() })
  await settle()
}

function warnsOnReload() {
  const event = new win.Event('beforeunload', { cancelable: true })
  win.dispatchEvent(event)
  return event.defaultPrevented
}

const password = '.settings-reauth input[type=password]'
test('달력 → 설정 → 본인 확인의 뒤로·앞으로 이동은 비밀번호를 남기거나 재인증을 건너뛰지 않는다', async () => {
  checkCalendar()
  await click(sidebar('설정'))
  await click(find('.settings-menu > .settings-row'))
  await type(find(password), 'sample-password')
  assert.equal(win.location.pathname + win.location.search, calendar)
  assert.ok(!JSON.stringify(win.history.state).includes('sample-password'))

  await travel('back')
  assert.ok(!doc.querySelector(password))
  find('.settings-menu')
  await travel('back')
  checkCalendar()

  await travel('forward')
  find('.settings-menu')
  assert.ok(!doc.querySelector(password))
  await travel('forward')
  assert.equal((find(password) as HTMLInputElement).value, '')
  assert.ok(!requests.includes('GET /api/settings'))
  assert.ok(!requests.includes('POST /api/reauth'))
})

test('본인 확인이 만료된 뒤 앞으로 가면 계정 정보를 읽기 전에 다시 묻는다', async () => {
  await click(sidebar('설정'))
  await click(find('.settings-menu > .settings-row'))
  await type(find(password), 'test-only')
  await click(find('.settings-reauth button[type=submit]'))
  assert.equal(find('.feature-shell h1').textContent.trim(), '계정 및 달력 설정')
  assert.ok(requests.includes('GET /api/settings'))
  assert.ok(!JSON.stringify(win.history.state).includes('verified'))
  await travel('back')
  find('.settings-menu')
  await act(async () => proof.expireSettingsProof())
  requests.length = 0
  await travel('forward')
  find(password)
  assert.ok(!requests.includes('GET /api/settings'))
  await type(find(password), 'new-proof')
  await click(find('.settings-reauth button[type=submit]'))
  assert.equal(find('.feature-shell h1').textContent.trim(), '계정 및 달력 설정')
  assert.ok(requests.includes('GET /api/settings'))
})

test('팀 달력에서 할 일로 갔다 돌아오면 팀 달력이 보이고 한 번 더 돌아오면 내 달력이 보인다', async () => {
  await click(sidebar('팀 달력'))
  assert.equal(sidebar('팀 달력').getAttribute('aria-pressed'), 'true')
  await click(find('header button[aria-label="할 일"]'))
  assert.equal(win.location.pathname, '/task/')
  await travel('back')
  checkCalendar()
  assert.equal(sidebar('팀 달력').getAttribute('aria-pressed'), 'true')
  await travel('back')
  checkCalendar()
  assert.equal(sidebar('내 달력').getAttribute('aria-pressed'), 'true')
  await travel('forward')
  assert.equal(sidebar('팀 달력').getAttribute('aria-pressed'), 'true')
})

test('휴대폰에서 월 선택 창과 오늘의 균형을 연 채 뒤로 가면 창만 닫힌다', async () => {
  await remount(390)
  await click(find('.planner-topbar h1 button'))
  const next = find('dialog [role="listbox"][aria-label="월"] [aria-selected="true"]').nextElementSibling as HTMLElement
  await click(next)
  await click(next.nextElementSibling as HTMLElement)
  await travel('back')
  assert.equal(doc.querySelector('dialog[open]'), null)
  assert.equal(win.location.search, '?month=2025-05&selected=2025-05-17')
  await travel('back')
  assert.equal(win.location.pathname + win.location.search, calendar)

  const balance = find('button[aria-label^="오늘의 균형"]')
  await click(balance)
  assert.equal(balance.getAttribute('aria-expanded'), 'true')
  await travel('back')
  assert.equal(balance.getAttribute('aria-expanded'), 'false')
  assert.equal(win.location.pathname + win.location.search, calendar)
})

test('새 일정에서 뒤로 가면 선택한 날짜가 유지되고 작성 창만 닫힌다', async () => {
  await click(sidebar('새 일정'))
  find('#event-title')
  await travel('back')
  assert.ok(!doc.querySelector('#event-title'))
  checkCalendar()
})

test('작성 중인 일정 버리기를 취소하면 입력이 남고 뒤로 가기를 다시 시도할 수 있다', async () => {
  await click(sidebar('새 일정'))
  assert.equal(warnsOnReload(), false)
  const title = '아직 저장하지 않은 일정'
  await type(find('#event-title'), title)
  assert.equal(warnsOnReload(), true)
  await travel('back')
  assert.ok(discardDialog())
  assert.equal((find('#event-title') as HTMLInputElement).value, title)
  assert.ok(!JSON.stringify(win.history.state).includes(title))
  await answerDiscard('cancel')
  assert.equal(discardDialog(), null)
  assert.equal((find('#event-title') as HTMLInputElement).value, title)
  await travel('back')
  assert.ok(discardDialog())
  await answerDiscard('confirm')
  assert.ok(!doc.querySelector('#event-title'))
  assert.equal(warnsOnReload(), false)
  checkCalendar()
  assert.ok(!requests.some(request => request.startsWith('POST ')))
})

test('일정 저장 응답을 기다리는 동안 뒤로 가기를 막고 성공한 뒤에는 버릴지 묻지 않는다', async () => {
  let finish!: (response: Response) => void
  const saved = new Promise<Response>(resolve => { finish = resolve })
  const fetch = globalThis.fetch
  globalThis.fetch = (input, init) => String(input) === '/api/schedules/range' ? saved : fetch(input, init)
  await click(sidebar('새 일정'))
  await type(find('#event-title'), '응답 대기 중')
  await click(find('[role="dialog"] button[type=submit]'))
  find('form[aria-busy="true"]')
  await travel('back')
  find('form[aria-busy="true"]')
  assert.equal(discardDialog(), null)
  assert.equal(win.location.pathname + win.location.search, calendar)
  await act(async () => finish(Response.json({ id: 7 })))
  assert.ok(!doc.querySelector('#event-title'))
  assert.equal(warnsOnReload(), false)
  checkCalendar()
  await travel('forward')
  assert.ok(!doc.querySelector('#event-title'))
  checkCalendar()
  await travel('back')
  assert.equal(win.location.pathname + win.location.search, '/calendar?agenda=2024-05')
})

test('일정 저장이 실패한 뒤에는 뒤로 가기를 취소하면 입력이 남고 승인하면 창만 닫힌다', async () => {
  const fetch = globalThis.fetch
  globalThis.fetch = (input, init) => String(input) === '/api/schedules/range'
    ? Promise.resolve(new Response(null, { status: 500 })) : fetch(input, init)
  await click(sidebar('새 일정'))
  await type(find('#event-title'), '저장 실패한 일정')
  await click(find('[role="dialog"] button[type=submit]'))
  find('form[aria-busy="false"]')
  await travel('back')
  assert.ok(discardDialog())
  assert.equal((find('#event-title') as HTMLInputElement).value, '저장 실패한 일정')
  await answerDiscard('cancel')
  await travel('back')
  assert.ok(discardDialog())
  await answerDiscard('confirm')
  assert.ok(!doc.querySelector('#event-title'))
  checkCalendar()
})

test('할 일 작성 중 뒤로 가면 할 일 목록이 나오고 한 번 더 누르면 달력으로 돌아간다', async () => {
  await click(find('header button[aria-label="할 일"]'))
  await click(sidebar('새 할 일'))
  find('#task-title')
  await travel('back')
  assert.ok(!doc.querySelector('#task-title'))
  assert.equal(win.location.pathname, '/task/')
  sidebar('새 할 일')
  await travel('back')
  checkCalendar()
})

test('닫힌 작성 창의 빈 기록으로 앞으로 간 뒤에는 뒤로 한 번에 달력이 나온다', async () => {
  await click(find('header button[aria-label="할 일"]'))
  await click(sidebar('새 할 일'))
  await travel('back')
  await travel('forward')
  assert.equal(win.location.pathname, '/task/')
  assert.ok(!doc.querySelector('#task-title'))
  await travel('back')
  checkCalendar()
  await travel('forward')
  assert.equal(win.location.pathname, '/task/')
  assert.ok(!doc.querySelector('#task-title'))
})

test('할 일을 수정하고 저장한 뒤 앞으로 가도 예전 내용의 수정 창이 다시 열리지 않는다', async () => {
  await click(find('header button[aria-label="할 일"]'))
  const task = [...doc.querySelectorAll<HTMLElement>('main button')].find(el => el.textContent === '초안 작성')
  assert.ok(task)
  await click(task)
  await type(find('#task-title'), '초안 검토')
  await click(find('[role="dialog"] button[type=submit]'))
  assert.ok(requests.includes('PUT /api/tasks/task-a'))
  assert.ok(!doc.querySelector('#task-title'))
  find('main button[aria-label="초안 검토 완료 표시"]')
  await travel('forward')
  assert.ok(!doc.querySelector('#task-title'))
  find('main button[aria-label="초안 검토 완료 표시"]')

  await click(sidebar('설정'))
  await travel('back')
  assert.equal(win.location.pathname, '/task/')
  await travel('back')
  checkCalendar()
})

test('할 일 수정이 충돌하면 최신 내용을 표시하고 다음 변경에 새 버전을 쓴다', async () => {
  await click(find('header button[aria-label="할 일"]'))
  const original = globalThis.fetch
  const revisions: number[] = []
  let deletedRevision: string | null = null
  globalThis.fetch = async (input, init) => {
    const path = new URL(String(input), win.location.href).pathname
    if (path === '/api/tasks/task-a') {
      if (init?.method === 'DELETE') {
        deletedRevision = new URL(String(input), win.location.href).searchParams.get('revision')
        return new Response(null, { status: 204 })
      }
      const task = JSON.parse(String(init?.body))
      revisions.push(task.revision)
      if (revisions.length === 1) return Response.json({ message: '수정 충돌' }, { status: 409 })
      return Response.json({ ...task, revision: 6 })
    }
    const response = await original(input, init)
    if (path !== '/api/tasks') return response
    const board = await response.json() as import('../src/ui/data/serverTasks.ts').ServerTaskBoard
    return Response.json({ ...board, tasks: [{ ...board.tasks[0], title: '다른 기기 수정', revision: 5 }] })
  }
  await click(find('main button[aria-label="중요 표시"]'))
  find('main button[aria-label="다른 기기 수정 완료 표시"]')
  await click(find('main button[aria-label="중요 표시"]'))
  assert.deepEqual(revisions, [3, 5])
  const task = [...doc.querySelectorAll<HTMLElement>('main button')].find(el => el.textContent === '다른 기기 수정')
  assert.ok(task)
  await click(task)
  await click(find('[role="dialog"] button[aria-label="할 일 삭제"]'))
  assert.equal(deletedRevision, null)
  await answerDiscard('confirm')
  assert.equal(deletedRevision, '6')
  assert.ok(!doc.querySelector('main button[aria-label="다른 기기 수정 완료 표시"]'))
})

test('추가 전 세부 단계도 보호하고 닫기를 승인하면 한 번만 묻고 입력 창을 닫는다', async () => {
  await click(find('header button[aria-label="할 일"]'))
  await click(sidebar('새 할 일'))
  const step = find('input[placeholder^="세부 단계"]') as HTMLInputElement
  await type(step, '자료 조사')
  assert.equal(warnsOnReload(), true)
  await type(step, '')
  assert.equal(warnsOnReload(), false)
  await type(step, '자료 조사')
  await travel('back')
  assert.ok(discardDialog())
  assert.equal(step.value, '자료 조사')
  assert.equal(win.location.pathname, '/task/')
  await answerDiscard('cancel')
  assert.equal(discardDialog(), null)
  await click(find('[aria-label="새 할 일"][role="dialog"] button[aria-label="닫기"]'))
  assert.ok(discardDialog())
  await answerDiscard('confirm')
  assert.equal(discardDialog(), null)
  assert.ok(!doc.querySelector('#task-title'))
  assert.equal(warnsOnReload(), false)
  await travel('back')
  checkCalendar()
})

const selectedDate = 'main button[aria-pressed="true"][aria-label*="년 "]'
const profile = '[role="dialog"][aria-label="프로필과 설정"]'
const detail = '[role="dialog"][aria-modal="true"][aria-label="선택한 날짜 일정 및 상세"]'
const drawer = '#planner-drawer:not([inert])'

for (const [name, opener, dialog, wide] of [
  ['모바일 메뉴', 'header button[aria-label="메뉴 열기"]', drawer, 896],
  ['날짜 상세', selectedDate, detail, 1024],
] as const) {
  test(name + '를 넓혀 닫은 뒤 한 번씩 뒤로·앞으로 가면 이전 달과 원래 달이 보인다', async () => {
    await remount(390)
    await click(find('header button[aria-label*="날짜 이동"]'))
    const monthList = '[role="listbox"][aria-label="월"]'
    const selectedMonth = find(`header dialog ${monthList} [role="option"][aria-selected="true"]`)
    await click(selectedMonth.nextElementSibling as HTMLElement)
    await click(find('header dialog'))
    const april = '/calendar?month=2025-04&selected=2025-04-17'
    assert.equal(win.location.pathname + win.location.search, april)
    await click(find(opener))
    find(dialog)
    await resize(wide)
    assert.equal(win.location.pathname + win.location.search, april)
    assert.ok(!doc.querySelector(dialog))
    await travel('back')
    checkCalendar()
    await travel('forward')
    assert.equal(win.location.pathname + win.location.search, april)
    assert.match(find(selectedDate).getAttribute('aria-label')!, /2025년 4월 17일/)
    assert.ok(!doc.querySelector(dialog))
  })

  test(name + '를 연 상태에서 화면 폭을 바꿔도 방문 기록이 이동하거나 창이 다시 열리지 않는다', async t => {
    await remount(390)
    await click(find(opener))
    find(dialog)
    const moved = t.mock.fn()
    win.addEventListener('popstate', moved)
    t.after(() => { win.removeEventListener('popstate', moved) })
    await resize(wide)
    checkCalendar()
    await resize(390)
    assert.ok(!doc.querySelector(dialog))
    checkCalendar()
    assert.equal(moved.mock.callCount(), 0)
    await travel('back')
    assert.equal(win.location.pathname + win.location.search, '/calendar?agenda=2024-05')
    await travel('forward')
    checkCalendar()
  })

  test(name + '를 닫고 넓은 화면에서 앞으로 가도 숨은 창이 달력을 막지 않는다', async () => {
    await remount(390)
    await click(find(opener))
    find(dialog)
    await travel('back')
    await resize(wide)
    await travel('forward')
    checkCalendar()
    await resize(390)
    assert.ok(!doc.querySelector(dialog))
    checkCalendar()
  })
}

test('달력에 들어오기 전 화면이 할 일이라면 메뉴를 넓혀 닫은 뒤 한 번에 할 일로 돌아간다', async () => {
  await remount(390)
  await click(find('header button[aria-label="할 일"]'))
  await click(find('header button[aria-label="캘린더"]'))
  await click(find('header button[aria-label="메뉴 열기"]'))
  await resize(1280)
  checkCalendar()
  await travel('back')
  assert.equal(win.location.pathname, '/task/')
  await travel('forward')
  checkCalendar()
})

test('기록의 소유자가 달라졌으면 달력이 같아 보여도 더 뒤로 이동하지 않는다', async () => {
  await remount(390)
  const { planner } = win.history.state as { planner: object }
  win.history.replaceState({ planner: { ...planner, owner: me.id + 1 } }, '', calendar)
  await click(find('header button[aria-label="메뉴 열기"]'))
  await resize(1280)
  await travel('back')
  checkCalendar()
})

test('직접 들어온 주소의 임시 창 기록만으로 이전 기록까지 건너뛰지 않는다', async () => {
  const { planner } = win.history.state as { planner: object }
  win.history.pushState({ planner: { ...planner, panel: 'drawer', index: 1 } }, '', calendar)
  await remount()
  checkCalendar()
  await travel('back')
  checkCalendar()
  await travel('forward')
  await travel('back')
  checkCalendar()
})

for (const [name, opener, dialog] of [
  ['모바일 메뉴', 'header button[aria-label="메뉴 열기"]', drawer],
  ['날짜 상세', selectedDate, detail],
  ['프로필', 'header button[aria-label="설정 및 프로필"]', profile],
]) {
  test(name + ' 화면에서 앱을 다시 열면 원래 날짜로 돌아오고 임시 창은 닫힌다', async () => {
    await remount(390)
    await click(find(opener))
    find(dialog)
    await remount()
    assert.ok(!doc.querySelector(dialog))
    checkCalendar()
  })
}

for (const [name, heading] of [['설정', '설정'], ['목표', '목표'], ['추천', '추천 룰렛'], ['팀 관리', '팀']]) {
  test(name + ' 화면은 뒤로·앞으로 이동하고 같은 기록에서 앱을 다시 열어도 복원된다', async () => {
    await click(sidebar(name))
    assert.equal(find('.feature-shell h1').textContent.trim(), heading)
    await travel('back')
    checkCalendar()
    await travel('forward')
    assert.equal(find('.feature-shell h1').textContent.trim(), heading)
    await remount()
    assert.equal(find('.feature-shell h1').textContent.trim(), heading)
    await travel('back')
    checkCalendar()
  })
}

test('설정을 닫을 때만 내 달력과 팀을 한 번씩 다시 읽는다', async () => {
  const reads = () => requests.filter(request => request === 'GET /api/calendar' || request === 'GET /api/teams/me').sort()
  const once = reads()
  assert.equal(once.filter(request => request === 'GET /api/teams/me').length, 1)
  const openAccount = async () => {
    await click(find('header button[aria-label="설정 및 프로필"]'))
    const button = [...find('[aria-label="프로필과 설정"]').querySelectorAll<HTMLElement>('button')].find(el => el.textContent.includes('계정 설정'))
    assert.ok(button)
    await click(button)
    find(password)
  }

  requests.length = 0
  await click(sidebar('목표'))
  await travel('back')
  await click(find('header button[aria-label="설정 및 프로필"]'))
  await travel('back')
  await click(sidebar('설정'))
  await click(find('.settings-menu > .settings-row'))
  await travel('back')
  await click(find('.settings-menu button[aria-haspopup="dialog"]'))
  find('dialog.photo-editor')
  await travel('back')
  find('.settings-menu')
  assert.deepEqual(reads(), [], '다른 화면을 닫거나 설정 안에서 옮겨 다닐 때는 읽지 않는다')
  await travel('back')
  checkCalendar()
  assert.deepEqual(reads(), once)

  requests.length = 0
  await openAccount()
  assert.deepEqual(reads(), [])
  await travel('back')
  checkCalendar()
  assert.deepEqual(reads(), once)
})

test('설정을 닫을 때 팀 조회가 실패해도 보던 팀 달력이 팀 없음 안내로 바뀌지 않는다', async () => {
  await click(sidebar('팀 달력'))
  assert.match(find('main').textContent, /팀 달력 · 예시팀/)
  await click(sidebar('설정'))
  const answer = globalThis.fetch
  globalThis.fetch = (input, init) => String(input).includes('/api/teams/me')
    ? Promise.resolve(new Response(null, { status: 503 })) : answer(input, init)
  await travel('back')
  checkCalendar()
  assert.match(find('main').textContent, /팀 달력 · 예시팀/)
  assert.doesNotMatch(doc.body.textContent, /아직 팀이 없어요/)
})

test('설정에서 바꾼 라벨과 닉네임은 설정을 닫자마자 달력에 보인다', async () => {
  await click(sidebar('설정'))
  const answer = globalThis.fetch
  globalThis.fetch = async (input, init) => {
    const url = new URL(String(input), win.location.href)
    if (url.pathname === '/api/teams/me') return Response.json({ team: { ...team, members: [{ ...me, nickname: '새이름' }] } })
    if (url.pathname === '/api/calendar') return Response.json({
      month: url.searchParams.get('month'), labels: [{ id: 3, name: '새라벨', color: 'blue' }], dayLabels: [], schedules: [],
    })
    return answer(input, init)
  }
  await travel('back')
  assert.match(find('#planner-sidebar').textContent, /새라벨/)
  await click(sidebar('팀 달력'))
  assert.match(find('section[aria-label="팀원 필터"]').textContent, /새이름/)
})
