import assert from 'node:assert/strict'
import { after, afterEach, test } from 'node:test'
import { Window, type HTMLButtonElement } from 'happy-dom'
import { act, createElement } from 'react'
import { createServer } from 'vite'

const win = new Window({ url: 'http://localhost/' })
const doc = win.document
Object.assign(globalThis, { window: win, document: doc, React: await import('react'), IS_REACT_ACT_ENVIRONMENT: true })
const { createRoot } = await import('react-dom/client')
const vite = await createServer({ configFile: false, server: { middlewareMode: true, hmr: false, watch: null } })
const { KokedamaTopButton } = await vite.ssrLoadModule('/src/ui/components/KokedamaTopButton.tsx')
const { resetSettingsPreferencesForTest } = await vite.ssrLoadModule('/src/settingsPreferences.ts')
let root: ReturnType<typeof createRoot>

async function render(netLoad: number, onClick = () => {}) {
  if (root) await act(async () => root.unmount())
  doc.body.replaceChildren()
  const summary = { date: '2026-12-18', drain: Math.max(netLoad, 0), recovery: 0, netLoad, percent: 0, isRestOnly: false }
  root = createRoot(doc.body.appendChild(doc.createElement('div')))
  await act(async () => root.render(createElement(KokedamaTopButton, { summary, dailyCapacity: 10, onClick })))
  return doc.querySelector('button') as unknown as HTMLButtonElement
}

afterEach(async () => {
  await act(async () => root.unmount())
  resetSettingsPreferencesForTest()
  doc.body.replaceChildren()
})
after(async () => { await vite.close(); await win.happyDOM.close() })

test('상단 이끼풀 아이콘은 적정 범위와 상태를 alt 텍스트로 알려 준다', async () => {
  const button = await render(1)
  assert.equal(button.getAttribute('aria-label'), '이끼풀 / 적정 범위 3-7 / 여유 있어요')
  assert.equal(button.getAttribute('title'), '이끼풀 / 적정 범위 3-7 / 여유 있어요')
  assert.ok(button.querySelector('svg[aria-hidden="true"][viewBox="0 24.68 240 222"]'))
})

test('부하가 범위 안이거나 넘으면 상태가 바뀌고 누르면 이끼풀을 연다', async () => {
  let opened = 0
  const button = await render(5, () => { opened++ })
  assert.equal(button.getAttribute('aria-label'), '이끼풀 / 적정 범위 3-7 / 균형 잡힌 날')
  await act(async () => { button.click() })
  assert.equal(opened, 1)
  const over = await render(9)
  assert.equal(over.getAttribute('aria-label'), '이끼풀 / 적정 범위 3-7 / 쉬어 가요')
})
