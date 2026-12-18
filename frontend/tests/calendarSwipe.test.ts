import assert from 'node:assert/strict'
import { after, test } from 'node:test'
import { Window } from 'happy-dom'
import { createServer } from 'vite'

const vite = await createServer({ configFile: false, server: { middlewareMode: true, hmr: false, watch: null } })
const { createCalendarSwipe } = await vite.ssrLoadModule('/src/calendarSwipe.ts')
after(async () => { await vite.close(); await window.happyDOM.close() })

const window = new Window()
Object.assign(globalThis, { window, Element: window.Element })

function gesture(scrollLeft = 0, width = 360) {
  const grid = window.document.createElement('div')
  grid.setAttribute('data-time-grid', '')
  Object.defineProperties(grid, {
    scrollLeft: { value: scrollLeft }, clientWidth: { value: 360 }, scrollWidth: { value: width },
  })
  const moves: number[] = []
  const handlers = createCalendarSwipe()((direction: number) => moves.push(direction))
  const point = (clientX: number, clientY = 100) => ({ clientX, clientY })
  handlers.onTouchStartCapture({ target: grid, currentTarget: grid, touches: [point(180)], timeStamp: 0 })
  return {
    moves,
    vertical: () => handlers.onTouchMoveCapture({ touches: [point(180, 160)] }),
    cancel: handlers.onTouchCancelCapture,
    end: (x: number, y = 100, timeStamp = 200) =>
      handlers.onTouchEndCapture({ touches: [], changedTouches: [point(x, y)], timeStamp }),
  }
}

test('swipe changes one period only when the grid cannot scroll further', () => {
  for (const [left, width, x, expected] of [
    [0, 360, 80, [1]], [0, 360, 280, [-1]], [0, 680, 80, []],
    [320, 680, 80, [1]], [0, 680, 280, [-1]], [160, 680, 280, []],
  ] as const) {
    const swipe = gesture(left, width)
    swipe.end(x)
    swipe.end(x)
    assert.deepEqual(swipe.moves, expected)
  }
})

test('taps, diagonal moves, holds, vertical scrolling and cancellations stay put', () => {
  for (const action of ['tap', 'diagonal', 'hold', 'vertical', 'cancel']) {
    const swipe = gesture()
    if (action === 'vertical') swipe.vertical()
    if (action === 'cancel') swipe.cancel()
    swipe.end(action === 'tap' ? 175 : 80, action === 'diagonal' ? 180 : 100, action === 'hold' ? 500 : 200)
    assert.deepEqual(swipe.moves, [])
  }
})
