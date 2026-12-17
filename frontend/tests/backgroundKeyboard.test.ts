import assert from 'node:assert/strict'
import { test } from 'node:test'
import { act, createElement } from 'react'
import { Window, type HTMLButtonElement } from 'happy-dom'
import { createServer } from 'vite'

test('날짜 메뉴에서 화살표와 Home으로 사진 변경·복원을 이동하고 Escape로 초점을 돌려준다', async t => {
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
  const { default: DateRestore } = await vite.ssrLoadModule('/src/ui/components/DateRestore.tsx')
  await act(async () => root.render(createElement(DateRestore, { selectedDate: '2026-12-17', onRestored() {} })))
  const more = doc.querySelector<HTMLButtonElement>('[aria-label="날짜 더보기"]')!
  await act(async () => more.click())
  const press = (key: string) => act(async () => {
    doc.activeElement!.dispatchEvent(new win.KeyboardEvent('keydown', { key, bubbles: true, cancelable: true }))
  })
  await press('ArrowDown')
  assert.match(doc.activeElement!.textContent!, /배경 이미지 변경/)
  await press('Home')
  assert.match(doc.activeElement!.textContent!, /삭제한 일정 복원/)
  await press('Escape')
  assert.equal(doc.activeElement, more)
  assert.equal(more.getAttribute('aria-expanded'), 'false')
})
