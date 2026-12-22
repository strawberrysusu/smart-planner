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
async function render(width: number, limit = 20) {
  win.happyDOM.setInnerWidth(width)
  const posts: string[] = []
  const first = deferredResponse()
  globalThis.fetch = async (input, init) => {
    const url = new URL(String(input), win.location.href)
    const post = init?.method === 'POST'
    if (url.pathname === '/api/tasks') {
      if (!post) return Response.json({ lists: [{ id: 'work', title: '업무', color: 'primary' }], tasks: [] })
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
