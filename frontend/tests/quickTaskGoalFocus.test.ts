import { deferredResponse } from './deferredResponse.ts'
import assert from 'node:assert/strict'
import { after, afterEach, test } from 'node:test'
import { Window, type HTMLElement, type HTMLInputElement } from 'happy-dom'
import { act, createElement } from 'react'
import { createServer } from 'vite'

const win = new Window({ url: 'http://localhost/task/' })
const doc = win.document
const originalFetch = globalThis.fetch
Object.assign(globalThis, {
  window: win, document: doc, localStorage: win.localStorage, React: await import('react'), IS_REACT_ACT_ENVIRONMENT: true,
})
const { createRoot } = await import('react-dom/client')
const vite = await createServer({ configFile: false, server: { middlewareMode: true, hmr: false, watch: null } })
const { default: PlannerApp } = await vite.ssrLoadModule('/src/PlannerApp.tsx')
await Promise.all([vite.ssrLoadModule('/src/ui/components/TasksView.tsx'), vite.ssrLoadModule('/src/ui/components/TaskModal.tsx'), vite.ssrLoadModule('/src/GoalsPage.tsx')])
let root: ReturnType<typeof createRoot>
async function render(width: number, limit = 20, tasks: object[] = []) {
  win.happyDOM.setInnerWidth(width)
  const posts: string[] = []
  const first = deferredResponse()
  globalThis.fetch = async (input, init) => {
    const url = new URL(String(input), win.location.href)
    const post = init?.method === 'POST'
    if (url.pathname === '/api/tasks') {
      if (!post) return Response.json({ lists: [{ id: 'work', title: '업무', color: 'primary' }], tasks })
      const task = JSON.parse(String(init.body))
      posts.push(task.title)
      return posts.length === 1 ? first.promise : Response.json(task)
    }
    if (url.pathname === '/api/goals') {
      const goals = post ? [{ id: 1, title: JSON.parse(String(init.body)).title, targetDate: null, done: false }] : []
      return Response.json({ goals, limit, titleMax: 80 })
    }
    if (url.pathname === '/api/teams/me') return Response.json({ team: null })
    if (url.pathname === '/api/calendar') return Response.json({ month: url.searchParams.get('month'), labels: [], dayLabels: [], schedules: [] })
    return new Response(null, { status: 404 })
  }
  root = createRoot(doc.body.appendChild(doc.createElement('div')))
  await act(async () => root.render(createElement(PlannerApp, {
    me: { id: 2, nickname: '회원', email: 'test@example.org', situation: 'STUDENT', useType: 'SOLO' },
    onLogout() {}, onMeChange() {},
  })))
  return { posts, first }
}
afterEach(async () => {
  await act(async () => root.unmount())
  globalThis.fetch = originalFetch
  doc.body.replaceChildren()
  win.localStorage.clear()
  win.history.replaceState(null, '', '/task/')
})
after(async () => { await vite.close(); await win.happyDOM.close() })
function find(selector: string) {
  const el = doc.querySelector<HTMLElement>(selector)
  assert.ok(el, selector)
  return el
}
function button(text: string) {
  const el = [...doc.querySelectorAll<HTMLElement>('button')].find(b => b.textContent.trim().endsWith(text) && !b.closest('[inert]'))
  assert.ok(el, text)
  return el
}
const click = (el: HTMLElement) => act(async () => { el.focus(); el.click() })
const key = (key: string, shiftKey = false, isComposing = false) => act(async () => {
  doc.activeElement!.dispatchEvent(new win.KeyboardEvent('keydown', { bubbles: true, cancelable: true, key, shiftKey, isComposing }))
})
const type = (el: HTMLElement, value: string) => act(async () => {
  el.focus()
  Object.getOwnPropertyDescriptor(win.HTMLInputElement.prototype, 'value')!.set!.call(el, value)
  el.dispatchEvent(new win.InputEvent('input', { bubbles: true }))
})

test('빠른 추가는 서버 거절 시 초안을 유지하고 재시도 성공 후에만 알린다', async () => {
  const { posts, first } = await render(390)
  await click(button('할 일 추가'))
  const input = find('input[placeholder^="할 일을 입력"]') as HTMLInputElement
  await type(input, '  Java 공부  ')
  await key('Enter', false, true)
  assert.deepEqual(posts, [])
  await key('Enter')
  await key('Enter')
  assert.deepEqual(posts, ['Java 공부'])
  assert.ok(input.readOnly)
  assert.ok(!doc.body.textContent.includes('새 할 일을 추가했어요.'))
  await act(async () => { first.resolve(Response.json({ message: '저장 실패' }, { status: 400 })) })
  assert.ok(input.isConnected && !input.readOnly)
  assert.equal(input.value, '  Java 공부  ')
  assert.ok(!doc.body.textContent.includes('새 할 일을 추가했어요.'))
  await click(button('다시 시도'))
  assert.deepEqual(posts, ['Java 공부', 'Java 공부'])
  assert.ok(!input.isConnected)
  assert.ok(doc.body.textContent.includes('새 할 일을 추가했어요.'))
  assert.ok(doc.body.textContent.includes('Java 공부'))
})

for (const width of [390, 1440]) {
  test(`목표 ${width}: 저장 후 포커스, Tab 순환, 조합 중 Escape 무시 및 호출자 복귀`, async () => {
    await render(width, width === 390 ? 20 : 1)
    const menu = find('header button[aria-controls]')
    if (width === 390) await click(menu)
    const opener = button('목표')
    await click(opener)
    const heading = find('.feature-shell h1')
    assert.ok(doc.activeElement === heading)
    const input = find('.goals input[type=text]')
    await type(input, '운동')
    await click(find('.goals button[type=submit]'))
    assert.ok(find('.goal-title').textContent === '운동')
    assert.ok(doc.activeElement === (width === 390 ? input : heading))
    await key('Escape', false, true)
    assert.ok(heading.isConnected)
    const back = find('.feature-shell .back-link')
    back.focus()
    await key('Tab', true)
    assert.ok(doc.activeElement === find(width === 390 ? '.goals button[type=submit]' : '.goals .danger'))
    await key('Tab')
    assert.ok(doc.activeElement === back)
    await key('Escape')
    assert.ok(!heading.isConnected)
    assert.ok(doc.activeElement === (width === 390 ? menu : opener))
  })
}

for (const width of [390,1280]) test(`할 일에서 팀 달력 선택은 섹션과 범위를 함께 바꾸고 메뉴를 닫는다 ${width}`, async () => {
  await render(width)
  const menu = find('header button[aria-controls]')
  if (width === 390) await click(menu)
  await click(button('팀 달력'))
  assert.equal(win.location.pathname, '/calendar')
  if (width === 390) assert.equal(menu.getAttribute('aria-expanded'), 'false')
  assert.ok([...doc.querySelectorAll('button')].some(el => el.textContent.includes('팀 달력') && el.getAttribute('aria-pressed') === 'true'))
})

test('빠른 추가에 적던 제목은 자세히 창으로 옮기고 빠른 칸은 비운다', async () => {
  await render(1440)
  await click(button('할 일 추가'))
  await type(find('input[placeholder^="할 일을 입력"]'), ' 면접 준비 ')
  await click(button('자세히'))
  assert.equal((find('#task-title') as HTMLInputElement).value, '면접 준비')
  await click(button('할 일 추가'))
  assert.equal((find('input[placeholder^="할 일을 입력"]') as HTMLInputElement).value, '')
})

test('정렬과 완료 숨기기는 달력에 다녀와도 그대로다', async () => {
  await render(1440)
  await click(button('완료 항목 숨기기'))
  await click(find('button[aria-label="업무 · 정렬 기준"]'))
  await click(find('fieldset label:nth-of-type(5) input'))
  await click(button('팀 달력'))
  assert.equal(doc.querySelector('button[aria-label="업무 · 정렬 기준"]'), null)
  await click(find('header button[aria-label="할 일"]'))
  assert.ok(button('완료 항목 표시'))
  await click(find('button[aria-label="업무 · 정렬 기준"]'))
  assert.ok((find('fieldset label:nth-of-type(5) input') as HTMLInputElement).checked)
})

test('마감이 지나 보관한 할 일은 위쪽과 목록의 완료 수에서 똑같이 뺀다', async () => {
  const task = (id: string, more = {}) => ({
    id, revision: 0, listId: 'work', title: id, notes: '', dueDate: null, layer: 'focus', spoons: 1,
    completed: false, starred: false, subtasks: [], createdAt: 1, ...more,
  })
  await render(1440, 20, [
    task('남은 일'), task('끝낸 일', { completed: true, archivedAt: 2, archiveReason: 'completed' }),
    task('지난 일', { dueDate: '2026-12-01', archivedAt: 3, archiveReason: 'overdue' }),
  ])
  assert.match(find('main').textContent, /1 \/ 2 완료 \(50%\)/)
  assert.match(find('header').textContent, /· 1 \/ 2 완료/)
})

test('할 일 창도 휴대폰에서는 완료 키로 제목 입력을 끝내고, PC에서는 그대로 둔다', async t => {
  t.after(() => { Reflect.deleteProperty(win.navigator, 'maxTouchPoints') })
  for (const width of [390, 1440]) {
    Object.defineProperty(win.navigator, 'maxTouchPoints', { value: width === 390 ? 5 : 0, configurable: true })
    await render(width)
    await click(find('main button[aria-label="새 할 일"]'))
    assert.equal(find('#task-title').getAttribute('enterkeyhint'), width === 390 ? 'done' : null)
    if (width === 390) await act(async () => { root.unmount(); doc.body.replaceChildren() })
  }
})

test('지난 날을 보다가 연 회복 미션은 오늘 할 일로 넣는다', async t => {
  t.mock.timers.enable({ apis: ['Date'], now: Date.parse('2026-12-15T12:00:00+09:00') })
  for (const [selected, shown] of [['2026-12-10', '12월 15일'], ['2026-12-20', '12월 20일']]) {
    win.history.replaceState(null, '', `/calendar?month=2026-12&selected=${selected}`)
    await render(1440)
    await click(find('button[aria-label="회복 미션"]'))
    for (let i = 0; i < 200 && !doc.querySelector('.rw-recovery-date'); i++) await act(async () => { await new Promise(resolve => setTimeout(resolve, 10)) })
    assert.equal(find('.rw-recovery-date').textContent, shown)
    if (selected === '2026-12-10') await act(async () => { root.unmount(); doc.body.replaceChildren() })
  }
})

test('월간 달력에서 만드는 할 일은 마감일이 될 날짜가 오늘부터일 때만 마감일을 켠다', async t => {
  t.mock.timers.enable({ apis: ['Date'], now: Date.parse('2026-12-15T12:00:00+09:00') })
  win.history.replaceState(null, '', '/calendar?month=2026-12&selected=2026-12-15')
  await render(1440)
  const until = async (selector: string) => {
    for (let i = 0; i < 200 && !doc.querySelector(selector); i++) await act(async () => { await new Promise(resolve => setTimeout(resolve, 10)) })
    return find(selector)
  }
  const pick = async (cell: string, changed?: string) => {
    await click(find(`.month-cell[data-restore-date="${cell}"]`))
    await until('#event-title')
    if (changed) await type(find('.create-dates input[type=date]'), changed)
    await click([...doc.querySelectorAll<HTMLElement>('.create-tabs button')].find(el => el.textContent === '할 일')!)
    if (changed) await click(find('.planner-confirm-ok'))
    await until('#task-title')
    const due = doc.querySelector<HTMLInputElement>('#task-due')?.value ?? null
    await act(async () => { win.history.back() })
    assert.equal(doc.querySelector('#task-title'), null)
    return due
  }
  assert.equal(await pick('2026-12-14'), null, '지난 날짜는 다음에 열 때 보관함으로 가므로 켜지 않는다')
  assert.equal(await pick('2026-12-15'), '2026-12-15')
  assert.equal(await pick('2026-12-20'), '2026-12-20')
  assert.equal(await pick('2026-12-14', '2026-12-18'), '2026-12-18', '창에서 고친 날짜를 기준으로 정한다')
  assert.equal(await pick('2026-12-20', '2026-12-10'), null)
})
