import assert from 'node:assert/strict'
import { test } from 'node:test'
import { act, createElement } from 'react'
import { Window, type HTMLButtonElement } from 'happy-dom'
import { createServer } from 'vite'

test('배경 설정에서 조절 패널을 접고 펼치며 Escape 취소로 돌아간다', async t => {
  const win = new Window({ url: 'http://localhost/' })
  const doc = win.document
  Object.assign(globalThis, { window: win, document: doc, IS_REACT_ACT_ENVIRONMENT: true })
  const { createRoot } = await import('react-dom/client')
  const vite = await createServer({ configFile: false, server: { middlewareMode: true, hmr: false, watch: null } })
  const root = createRoot(doc.body.appendChild(doc.createElement('div')))
  t.after(async () => {
    await act(async () => root.unmount())
    await vite.close()
    await win.happyDOM.close()
  })
  const { BackgroundEditor } = await vite.ssrLoadModule('/src/ui/components/BackgroundEditor.tsx')
  const done = t.mock.fn()
  await act(async () => root.render(createElement(BackgroundEditor, { onDone: done })))
  const dialog = doc.querySelector('dialog')!
  assert.ok(dialog.open)
  const toggle = dialog.querySelector<HTMLButtonElement>('[aria-expanded]')!
  await act(async () => toggle.click())
  assert.ok(dialog.querySelector('.photo-controls')!.hasAttribute('hidden'))
  await act(async () => toggle.click())
  assert.equal(toggle.getAttribute('aria-expanded'), 'true')
  assert.match(dialog.textContent, /배경 이미지 변경/)
  await act(async () => { dialog.dispatchEvent(new win.Event('cancel', { cancelable: true })) })
  assert.equal(done.mock.callCount(), 1)
})
