import assert from 'node:assert/strict'
import { after, afterEach, beforeEach, test } from 'node:test'
import { Window } from 'happy-dom'
import type { ReactNode } from 'react'
import { createServer } from 'vite'

const win = new Window({ url: 'http://localhost/calendar' })
const doc = win.document
Object.assign(globalThis, {
  window: win,
  document: doc,
  sessionStorage: win.sessionStorage,
  localStorage: win.localStorage,
  IS_REACT_ACT_ENVIRONMENT: true,
})
const React = await import('react')
Object.assign(globalThis, { React })
const { act, createElement } = React
const { createRoot } = await import('react-dom/client')
const vite = await createServer({ configFile: false, server: { middlewareMode: true, hmr: false, watch: null } })
const { default: ErrorBoundary } = await vite.ssrLoadModule('/src/ErrorBoundary.tsx')
const { DIAGNOSTICS_STORAGE_KEY, clearErrorDiagnostics, installErrorDiagnostics, readErrorDiagnostics } =
  await vite.ssrLoadModule('/src/errorDiagnostics.ts')
const { draftKey, loadDraft, saveDraft, clearAllDrafts } = await vite.ssrLoadModule('/src/drafts.ts')

let root: ReturnType<typeof createRoot>

function render(element: ReactNode) {
  root = createRoot(doc.body.appendChild(doc.createElement('div')))
  return act(async () => root.render(element))
}

beforeEach(() => {
  win.sessionStorage.clear()
  clearErrorDiagnostics()
})

afterEach(async () => {
  if (root) await act(async () => root.unmount())
  doc.body.replaceChildren()
})

after(async () => {
  await vite.close()
  await win.happyDOM.close()
})

test('렌더 오류는 화면을 비우지 않고 복구 화면과 진단 기록을 남긴다', async t => {
  t.mock.method(console, 'error', () => {})
  function Broken(): never {
    throw new Error('render failed')
  }
  await render(createElement(ErrorBoundary, { scope: 'unit' }, createElement(Broken)))
  const fallback = doc.querySelector('[data-error-boundary]')
  assert.ok(fallback)
  assert.equal(fallback.getAttribute('role'), 'alert')
  assert.equal(doc.querySelectorAll('[data-error-action]').length, 3)
  assert.match(doc.body.textContent ?? '', /render failed/)
  const stored = JSON.parse(win.sessionStorage.getItem(DIAGNOSTICS_STORAGE_KEY)!)
  assert.equal(stored.length, 1)
  assert.equal(stored[0].source, 'render')
  assert.equal(stored[0].scope, 'unit')
  assert.equal(stored[0].message, 'render failed')
  assert.match(stored[0].path, /\/calendar$/)
})

test('초안 지우기는 이 탭의 초안만 지우고 화면을 다시 연다', async t => {
  t.mock.method(console, 'error', () => {})
  let fail = true
  function Maybe() {
    if (fail) throw new Error('once')
    return createElement('p', null, 'recovered')
  }
  saveDraft('interview', 7, 3, { text: 'draft' })
  win.sessionStorage.setItem('other-app', 'keep')
  await render(createElement(ErrorBoundary, { scope: 'unit' }, createElement(Maybe)))
  fail = false
  const button = doc.querySelector('button[data-error-action="clear-drafts"]') as unknown as { click(): void }
  await act(async () => button.click())
  assert.equal(loadDraft('interview', 7, 3), null)
  assert.equal(win.sessionStorage.getItem('other-app'), 'keep')
  assert.equal(doc.body.textContent, 'recovered')
})

test('다시 불러오기와 홈으로는 연결한 동작을 부른다', async t => {
  t.mock.method(console, 'error', () => {})
  function Broken(): never {
    throw new Error('render failed')
  }
  let reloaded = 0
  let home = 0
  await render(createElement(
    ErrorBoundary,
    {
      scope: 'unit',
      onReload: () => { reloaded += 1 },
      onHome: () => { home += 1 },
    },
    createElement(Broken),
  ))
  await act(async () => (doc.querySelector('button[data-error-action="reload"]') as unknown as { click(): void }).click())
  await act(async () => (doc.querySelector('button[data-error-action="home"]') as unknown as { click(): void }).click())
  assert.equal(reloaded, 1)
  assert.equal(home, 1)
})

test('resetKey가 바뀌면 오류 화면을 벗어나 새 화면을 보여 준다', async t => {
  t.mock.method(console, 'error', () => {})
  let fail = true
  function Maybe() {
    if (fail) throw new Error('broken screen')
    return createElement('p', null, 'next screen')
  }
  await render(createElement(ErrorBoundary, { scope: 'unit', resetKey: 'calendar' }, createElement(Maybe)))
  fail = false
  await act(async () => root.render(createElement(ErrorBoundary, { scope: 'unit', resetKey: 'tasks' }, createElement(Maybe))))
  assert.equal(doc.body.textContent, 'next screen')
})

test('처리되지 않은 거부와 창 오류도 진단 기록에 남긴다', t => {
  t.mock.method(console, 'error', () => {})
  const cleanup = installErrorDiagnostics(win)
  try {
    const rejection = new win.Event('unhandledrejection')
    Object.assign(rejection, { reason: new Error('async failed') })
    win.dispatchEvent(rejection)
    const errorEvent = new win.Event('error')
    Object.assign(errorEvent, { error: new Error('global failed') })
    win.dispatchEvent(errorEvent)
    const entries = readErrorDiagnostics(win.sessionStorage)
    assert.equal(entries.length, 2)
    assert.equal(entries.find((entry: { source: string }) => entry.source === 'unhandledrejection').message, 'async failed')
    assert.equal(entries.find((entry: { source: string }) => entry.source === 'error').message, 'global failed')
  } finally {
    cleanup()
  }
})

test('진단 저장소가 막혀도 기록과 지우기는 예외 없이 동작한다', () => {
  const broken = {
    getItem() { throw new Error('blocked') },
    setItem() { throw new Error('blocked') },
    removeItem() { throw new Error('blocked') },
  }
  assert.deepEqual(readErrorDiagnostics(broken as unknown as Storage), [])
  clearErrorDiagnostics(broken as unknown as Storage)
  clearAllDrafts(win.sessionStorage)
  assert.equal(win.sessionStorage.getItem(draftKey('interview', 1, 1)), null)
})
