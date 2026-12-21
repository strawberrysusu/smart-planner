import assert from 'node:assert/strict'
import { test } from 'node:test'
import { act, createElement } from 'react'
import { Window, type HTMLButtonElement } from 'happy-dom'
import { createServer } from 'vite'

test('기존 사진에서 전체 보기로 전환하면 두 레이어를 쓰고 채우기로 돌아가면 확대와 위치를 복원한다', async t => {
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
  const { PhotoContext } = await vite.ssrLoadModule('/src/calendarPhoto.ts')
  const { default: DateRestore } = await vite.ssrLoadModule('/src/ui/components/DateRestore.tsx')
  const { MonthView } = await vite.ssrLoadModule('/src/ui/components/MonthView.tsx')
  const listeners = new Set<() => void>()
  const framing = { zoom: 150, x: 25, y: 70 }
  const store = {
    currentPhoto: () => 'data:image/png;base64,YQ==',
    framing,
    subscribe(fn: () => void) { listeners.add(fn); return () => { listeners.delete(fn) } },
    saveFrame(frame: typeof framing) { this.framing = frame; listeners.forEach(fn => fn()) },
  }
  const selectedDate = '2026-12-18'
  await act(async () => root.render(createElement(PhotoContext.Provider, { value: store },
    createElement(DateRestore, { selectedDate }),
    createElement(MonthView, { selectedDate, floatingAdd: true, dailyCapacity: 10, events: [] }))))
  await act(async () => doc.querySelector<HTMLButtonElement>('[aria-label="날짜 더보기"]')!.click())
  const [fill, fit] = doc.querySelectorAll<HTMLButtonElement>('[role=menuitemradio]')
  assert.equal(fill.getAttribute('aria-checked'), 'true')
  await act(async () => fit.click())
  assert.equal(fit.getAttribute('aria-checked'), 'true')
  const images = doc.querySelectorAll('.with-backdrop img')
  assert.equal(images.length, 2)
  assert.equal(images[0].getAttribute('src'), images[1].getAttribute('src'))
  assert.ok(images[1].classList.contains('object-contain'))
  assert.equal(doc.querySelectorAll('input[type=range]:disabled').length, 3)
  assert.ok(doc.querySelector('input[aria-label="투명도"]:not([disabled])'))
  await act(async () => fill.click())
  const photo = doc.querySelector('.with-backdrop img')!
  assert.match(photo.getAttribute('style')!, /scale\(1.5\)/)
  assert.match(photo.getAttribute('style')!, /25% 70%/)
})
