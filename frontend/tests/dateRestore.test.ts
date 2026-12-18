import assert from 'node:assert/strict'
import { after, beforeEach, test } from 'node:test'
import { act, createElement } from 'react'
import { Window, type HTMLButtonElement, type HTMLElement } from 'happy-dom'
import { createServer } from 'vite'

const win = new Window({ url: 'http://localhost/' })
const doc = win.document
Object.assign(globalThis, { window: win, document: doc, IS_REACT_ACT_ENVIRONMENT: true })
const { createRoot } = await import('react-dom/client')
const vite = await createServer({ configFile: false, server: { middlewareMode: true, hmr: false, watch: null } })
const { default: DateRestore } = await vite.ssrLoadModule('/src/ui/components/DateRestore.tsx')
const { setCurrentUserId } = await vite.ssrLoadModule('/src/api.ts')
const root = createRoot(doc.body.appendChild(doc.createElement('div')))
const realFetch = globalThis.fetch
const day = doc.createElement('div')
doc.body.appendChild(day)
day.dataset.restoreDate = '2030-12-31'
const child = day.appendChild(doc.createElement('span'))
const selectedDate = '2031-01-01'
const row = { id: 9, revision: 3, date: selectedDate, endDate: null }
const paths: string[] = []
const restored: string[] = []
const action = () => doc.querySelector<HTMLButtonElement>('[role=menuitem]')
const more = () => doc.querySelector<HTMLButtonElement>('[aria-label="날짜 더보기"]')!
const context = () => new win.MouseEvent('contextmenu', { bubbles: true, cancelable: true })

beforeEach(async () => {
  setCurrentUserId(1)
  paths.length = restored.length = 0
  await act(async () => root.render(createElement(DateRestore, { selectedDate, onRestored: (date: string) => restored.push(date) })))
})
after(async () => {
  globalThis.fetch = realFetch
  await act(async () => root.unmount())
  await vite.close()
  await win.happyDOM.close()
})

test('선택일과 다른 날짜의 자식 우클릭: 날짜별 단일 조회로 기간 끝날을 포함한 최신 1건만 복원', async () => {
  globalThis.fetch = async (url, init) => {
    paths.push(`${init?.method} ${url}`)
    if (init?.method === 'POST') return new Response(null, { status: 204 })
    return Response.json({ items: [
      { ...row, date: '2030-12-29', endDate: day.dataset.restoreDate },
    ], hasMore: false })
  }
  const event = context()
  await act(async () => { child.dispatchEvent(event) })
  assert.ok(event.defaultPrevented)
  assert.match(action()!.textContent, /삭제한 일정 복원/)
  assert.equal(paths.length, 0)
  await act(async () => { const button = action()!; button.click(); button.click() })
  assert.deepEqual(paths, ['GET /api/calendar/trash/latest?date=2030-12-31', 'POST /api/calendar/trash/9/restore?revision=3'])
  assert.deepEqual(restored, [day.dataset.restoreDate])
  assert.equal(action(), null)
})

test('기존 일정 메뉴와 일반 영역 유지, Escape·외부 누르기로 닫기', async () => {
  child.addEventListener('contextmenu', e => e.preventDefault(), { once: true })
  await act(async () => { child.dispatchEvent(context()) })
  assert.equal(action(), null)
  assert.equal(doc.body.dispatchEvent(context()), true)
  await act(async () => more().click())
  await act(async () => { action()!.dispatchEvent(new win.KeyboardEvent('keydown', { key: 'Escape', bubbles: true })) })
  assert.equal(action(), null)
  assert.equal(doc.activeElement, more())
  await act(async () => more().click())
  await act(async () => { day.dispatchEvent(new win.PointerEvent('pointerdown', { bubbles: true })) })
  assert.equal(action(), null)
})

test('더보기는 선택일만 대상으로 하고 일치 항목이 없으면 POST하지 않음', async () => {
  globalThis.fetch = async url => {
    paths.push(String(url))
    return Response.json({ items: [], hasMore: false })
  }
  await act(async () => more().click())
  await act(async () => action()!.click())
  assert.deepEqual(paths, ['/api/calendar/trash/latest?date=2031-01-01'])
  assert.match(doc.querySelector('[role=status]')!.textContent, /2031-01-01.*30일.*없어요/)
  assert.deepEqual(restored, [])
})

test('복원 충돌 시 이전 항목으로 넘어가지 않고 재시도 성공 시 한 번만 갱신', async () => {
  let attempts = 0
  globalThis.fetch = async (_, init) => {
    if (init?.method === 'GET') return Response.json({ items: [row, { ...row, id: 8 }], hasMore: false })
    return ++attempts === 1 ? Response.json({ message: '다른 화면에서 바뀐 일정이에요.' }, { status: 409 }) : new Response(null, { status: 204 })
  }
  await act(async () => more().click())
  await act(async () => action()!.click())
  assert.equal(attempts, 1)
  assert.match(doc.querySelector('[role=status]')!.textContent, /바뀐 일정/)
  assert.deepEqual(restored, [])
  await act(async () => more().click())
  await act(async () => action()!.click())
  assert.deepEqual(restored, [selectedDate])
})

test('조회 도중 계정 변경 시 복원 요청 중단', async () => {
  globalThis.fetch = async url => {
    paths.push(String(url))
    setCurrentUserId(2)
    return Response.json({ items: [row], hasMore: true })
  }
  await act(async () => more().click())
  await act(async () => action()!.click())
  assert.deepEqual(paths, ['/api/calendar/trash/latest?date=2031-01-01'])
  assert.deepEqual(restored, [])
})
test('같은 일정은 차이를 확인한 뒤 취소하면 그대로 두고, 동의한 경우에만 두 건 유지', async () => {
  const dialog = () => doc.querySelector<HTMLElement>('[role="alertdialog"]')
  const answer = (action: 'cancel' | 'confirm') => act(async () => {
    dialog()!.querySelector<HTMLButtonElement>(`button[data-action="${action}"]`)!.click()
  })
  globalThis.fetch = async (url, init) => {
    if (init?.method === 'GET') return Response.json({ items: [row], hasMore: false })
    paths.push(String(url))
    if (String(url).endsWith('&keepBoth=true')) return new Response(null, { status: 204 })
    return Response.json({ code: 'DUPLICATE_SCHEDULE', message: '기존 #12 · 다른 항목: 메모' }, { status: 409 })
  }
  await act(async () => more().click())
  await act(async () => action()!.click())
  const path = '/api/calendar/trash/9/restore?revision=3'
  assert.deepEqual(paths, [path])
  assert.deepEqual(restored, [])
  assert.match(dialog()!.textContent!, /기존 #12 · 다른 항목: 메모[\s\S]*모두 유지/)
  await answer('cancel')
  assert.match(doc.querySelector('[role=status]')!.textContent, /취소/)
  await act(async () => more().click())
  await act(async () => action()!.click())
  assert.ok(dialog())
  await answer('confirm')
  assert.deepEqual(paths, [path, path, path + '&keepBoth=true'])
  assert.deepEqual(restored, [selectedDate])
  assert.equal(dialog(), null)
})
