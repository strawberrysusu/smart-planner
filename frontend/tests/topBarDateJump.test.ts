import assert from 'node:assert/strict'
import { after, afterEach, test } from 'node:test'
import { Window, type HTMLElement, type HTMLInputElement, type HTMLSelectElement } from 'happy-dom'
import { act, createElement } from 'react'
import { createServer } from 'vite'

const win = new Window({ url: 'http://localhost/' })
const doc = win.document
Object.assign(globalThis, { window: win, document: doc, React: await import('react'), IS_REACT_ACT_ENVIRONMENT: true })
const { createRoot } = await import('react-dom/client')
const vite = await createServer({ configFile: false, server: { middlewareMode: true, hmr: false, watch: null } })
const { TopBar } = await vite.ssrLoadModule('/src/ui/components/TopBar.tsx')
let root: ReturnType<typeof createRoot>

async function render(activeSection = 'calendar', viewMode = 'month') {
  const calls: string[] = []
  const record = (value: string) => { calls.push(value) }
  root = createRoot(doc.body.appendChild(doc.createElement('div')))
  await act(async () => root.render(createElement(TopBar, {
    activeSection, viewMode, selectedDate: '2026-12-31', activeMembers: {}, members: [],
    weeklyTotalLoad: 1, weeklyTotalDrain: 2, weeklyTotalRecovery: 1, weeklyIdealMin: 3, weeklyIdealMax: 8,
    onJumpDate: record, onViewModeChange: record, onChangeSection: record,
    onPrev: () => record('prev'), onNext: () => record('next'),
  })))
  return calls
}

afterEach(async () => {
  await act(async () => root.unmount())
  doc.body.replaceChildren()
})
after(async () => { await vite.close(); await win.happyDOM.close() })

function find(selector: string) {
  const node = doc.querySelector<HTMLElement>(selector)
  assert.ok(node, selector)
  return node
}
const click = (node: HTMLElement) => act(async () => { node.click() })
const trigger = () => find('header button[aria-label*="날짜 이동"]')
const submit = () => find('dialog button[type="submit"]')
const year = () => doc.querySelector<HTMLInputElement>('dialog input')!
const month = () => doc.querySelectorAll<HTMLSelectElement>('dialog select')[0]
const day = () => doc.querySelectorAll<HTMLSelectElement>('dialog select')[1]
const changeYear = (value: string) => act(async () => {
  Object.getOwnPropertyDescriptor(win.HTMLInputElement.prototype, 'value')!.set!.call(year(), value)
  year().dispatchEvent(new win.Event('input', { bubbles: true }))
})
const choose = (field: HTMLSelectElement, value: string) => act(async () => {
  field.value = value
  field.dispatchEvent(new win.Event('change', { bubbles: true }))
})

test('할 일에서 목록을 선택하면 캘린더로 돌아가고 메뉴가 닫힌다', async () => {
  const calls = await render('tasks')
  assert.equal(doc.querySelector('header button[aria-label*="날짜 이동"]'), null)
  const menu = find('button[aria-label="캘린더 보기 방식"]')
  await click(menu)
  const option = [...doc.querySelectorAll<HTMLElement>('button[role="menuitemradio"]')].find(b => b.textContent.includes('목록'))
  assert.ok(option)
  await click(option)
  assert.deepEqual(calls, ['agenda', 'calendar'])
  assert.equal(menu.getAttribute('aria-expanded'), 'false')
})

test('목록은 이전 달·다음 달로 표시하고 부모의 이동 함수를 호출한다', async () => {
  const calls = await render('calendar', 'agenda')
  assert.match(find('button[aria-label="캘린더 보기 방식"]').textContent, /목록/)
  await click(find('button[aria-label="이전 달"]'))
  await click(find('button[aria-label="다음 달"]'))
  assert.deepEqual(calls, ['prev', 'next'])
})

test('31일에서 짧은 달로 이동할 때 윤년과 평년을 구분하고 선택한 일자로 이동한다', async () => {
  const calls = await render()
  await click(trigger())
  await choose(month(), '4')
  assert.equal(day().value, '30')
  await choose(month(), '2')
  for (const [y, d] of [['1900', '28'], ['2000', '29'], ['2100', '28'], ['2024', '29']]) {
    await changeYear(y)
    assert.equal(day().value, d)
    assert.equal(day().options.length, Number(d))
  }
  await choose(month(), '3')
  assert.equal(day().value, '31')
  await choose(day(), '7')
  await click(submit())
  assert.deepEqual(calls, ['2024-03-07'])
  assert.ok(doc.activeElement === trigger())
})

test('1900~2999년만 허용하고 잘못된 입력은 Enter로도 제출할 수 없다', async () => {
  const calls = await render()
  await click(trigger())
  for (const value of ['', '1899', '3000', '2e03', '2024.5', '02024']) {
    await changeYear(value)
    assert.equal(year().getAttribute('aria-invalid'), 'true')
    assert.ok(submit().hasAttribute('disabled'))
    await act(async () => { find('dialog form').dispatchEvent(new win.Event('submit', { bubbles: true, cancelable: true })) })
  }
  assert.deepEqual(calls, [])
  await changeYear('1900')
  await choose(month(), '1')
  await choose(day(), '1')
  await click(submit())
  await click(trigger())
  await changeYear('2999')
  await click(submit())
  assert.deepEqual(calls, ['1900-01-01', '2999-12-31'])
})

test('열면 연도에 초점을 두고 Escape나 취소는 입력을 버리고 기존 버튼으로 돌아간다', async () => {
  const calls = await render()
  await click(find('button[aria-label="캘린더 보기 방식"]'))
  await click(trigger())
  assert.equal(find('button[aria-label="캘린더 보기 방식"]').getAttribute('aria-expanded'), 'false')
  assert.ok(doc.activeElement === year())
  await changeYear('2032')
  await act(async () => { year().dispatchEvent(new win.KeyboardEvent('keydown', { key: 'Escape', bubbles: true })) })
  assert.equal(doc.querySelector('dialog[open]'), null)
  assert.ok(doc.activeElement === trigger())
  await click(trigger())
  assert.equal(year().value, '2026')
  await click(find('dialog button[type="button"]'))
  assert.ok(doc.activeElement === trigger())
  assert.deepEqual(calls, [])
})

test('모바일 도구를 접으면 열려 있던 보기 메뉴도 닫힌다', async () => {
  await render()
  const toggle = find('button[aria-controls="planner-actions"]')
  assert.equal(toggle.getAttribute('aria-expanded'), 'false')
  await click(toggle)
  assert.equal(toggle.getAttribute('aria-expanded'), 'true')
  const view = find('#planner-actions button[aria-haspopup="menu"]')
  await click(view)
  assert.equal(view.getAttribute('aria-expanded'), 'true')
  await click(toggle)
  assert.equal(toggle.getAttribute('aria-expanded'), 'false')
  assert.equal(view.getAttribute('aria-expanded'), 'false')
})
