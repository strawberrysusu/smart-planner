import assert from 'node:assert/strict'
import { after, afterEach, beforeEach, test } from 'node:test'
import { Window, type HTMLElement as TestElement } from 'happy-dom'
import { act, createElement } from 'react'
import { createServer } from 'vite'

const win = new Window({ url: 'http://localhost/' })
const doc = win.document
Object.assign(globalThis, { window: win, document: doc, IS_REACT_ACT_ENVIRONMENT: true })
const { createRoot } = await import('react-dom/client')
const vite = await createServer({ configFile: false, server: { middlewareMode: true, hmr: false, watch: null } })
const { EventQuickMenu } = await vite.ssrLoadModule('/src/ui/components/EventQuickMenu.tsx')
let root: ReturnType<typeof createRoot>
let actions: string[]
let closes: number
let parentClicks: number

beforeEach(() => {
  actions = []
  closes = parentClicks = 0
  doc.body.replaceChildren()
  root = createRoot(doc.body.appendChild(doc.createElement('div')))
})
afterEach(async () => { await act(async () => root.unmount()) })
after(async () => { await vite.close(); await win.happyDOM.close() })

async function open(x = 60, y = 120) {
  await act(async () => {
    root.render(createElement('div', { onClick: () => parentClicks++ }, createElement(EventQuickMenu, {
      title: '교육 수강', x, y,
      onAction: (action: string) => actions.push(action),
      onClose: () => closes++,
    })))
  })
  const menu = doc.querySelector<TestElement>('[role="menu"]')!
  const buttons = [...menu.querySelectorAll<TestElement>('[role="menuitem"]')]
  return { menu, buttons, layer: menu.parentElement as TestElement }
}

test('메뉴 이름·항목 순서와 설명을 구별하고 클릭 중 바로 부모에게 동작만 전달한다', async () => {
  const { menu, buttons } = await open()
  assert.match(menu.getAttribute('aria-label')!, /교육 수강/)
  assert.deepEqual(buttons.map(b => b.getAttribute('aria-label')), ['삭제', '편집', '공유', '복사', '텍스트 복사'])
  const descriptions = buttons.map(b => doc.getElementById(b.getAttribute('aria-describedby')!)!.textContent)
  assert.equal(new Set(descriptions).size, 5)
  assert.match(descriptions[3], /새 일정/)
  assert.match(descriptions[4], /제목과 날짜·시간/)
  const expected = ['delete', 'edit', 'share', 'duplicate', 'copyText']
  buttons.forEach((button, index) => {
    button.click()
    assert.deepEqual(actions, expected.slice(0, index + 1))
  })
  assert.equal(closes, 0)
  assert.equal(parentClicks, 0)
})

test('위아래 순환, Home과 End, Esc 및 양방향 Tab 닫기', async () => {
  const { buttons } = await open()
  const key = async (key: string, shiftKey = false) => {
    const event = new win.KeyboardEvent('keydown', { key, shiftKey, bubbles: true, cancelable: true })
    await act(async () => { doc.activeElement!.dispatchEvent(event) })
    assert.equal(event.defaultPrevented, true)
  }
  assert.equal(doc.activeElement, buttons[0])
  for (const [name, index] of [['ArrowUp', 4], ['ArrowDown', 0], ['ArrowDown', 1], ['End', 4], ['Home', 0]] as const) {
    await key(name)
    assert.equal(doc.activeElement, buttons[index])
    assert.deepEqual(buttons.map(button => button.tabIndex), buttons.map((_, i) => i === index ? 0 : -1))
  }
  await key('Escape')
  await key('Tab')
  await key('Tab', true)
  assert.equal(closes, 3)
  assert.deepEqual(actions, [])
})

test('길게 누른 뒤의 손 떼기, 취소된 터치, 배경 클릭을 실제 항목 누르기와 구별한다', async () => {
  const { buttons, layer, menu } = await open()
  const pointer = (target: TestElement, type: string) => target.dispatchEvent(new win.PointerEvent(type, {
    bubbles: true, cancelable: true, pointerType: 'touch', detail: type === 'click' ? 1 : 0,
  }))
  pointer(buttons[0], 'pointerup')
  pointer(buttons[0], 'click')
  pointer(layer, 'click')
  buttons[0].dispatchEvent(new win.MouseEvent('click', { detail: 1, bubbles: true, cancelable: true }))
  pointer(buttons[0], 'pointerdown')
  pointer(buttons[0], 'pointercancel')
  pointer(buttons[0], 'click')
  pointer(layer, 'pointerdown')
  pointer(buttons[0], 'click')
  menu.click()
  assert.deepEqual(actions, [])
  assert.equal(closes, 0)
  pointer(buttons[3], 'pointerdown')
  pointer(buttons[3], 'pointerup')
  pointer(buttons[3], 'click')
  assert.deepEqual(actions, ['duplicate'])
  pointer(layer, 'pointerdown')
  pointer(layer, 'pointerup')
  assert.equal(closes, 0)
  pointer(layer, 'click')
  assert.equal(closes, 1)
  assert.equal(parentClicks, 0)
})

test('모서리와 창 크기 변경 시 실제 메뉴 치수만큼 안쪽에 배치하고 좁은 화면에 맞춘다', async () => {
  const { menu } = await open(-50, -70)
  assert.ok(parseFloat(menu.style.left) >= 0 && parseFloat(menu.style.top) >= 0)
  // happy-dom은 레이아웃을 계산하지 않으므로 측정값만 대체해요.
  menu.getBoundingClientRect = () => new win.DOMRect(0, 0, 224, 320)
  await open(990, 710)
  assert.ok(parseFloat(menu.style.left) + 224 <= win.innerWidth)
  assert.ok(parseFloat(menu.style.top) + 320 <= win.innerHeight)
  win.happyDOM.setViewport({ width: 380, height: 520 })
  win.dispatchEvent(new win.Event('resize'))
  assert.ok(parseFloat(menu.style.left) + 224 <= 380)
  assert.ok(parseFloat(menu.style.top) + 320 <= 520)
  win.happyDOM.setViewport({ width: 210, height: 240 })
  win.dispatchEvent(new win.Event('resize'))
  assert.ok(parseFloat(menu.style.left) + parseFloat(menu.style.maxWidth) <= 210)
  assert.ok(parseFloat(menu.style.top) + parseFloat(menu.style.maxHeight) <= 240)
})

test('확대한 모바일 화면을 움직이면 현재 보이는 영역에 맞추고 닫힌 뒤에는 재배치하지 않는다', async () => {
  const viewport = Object.assign(new win.EventTarget(), { width: 320, height: 420, offsetLeft: 30, offsetTop: 60 })
  Object.defineProperty(win, 'visualViewport', { value: viewport, configurable: true })
  try {
    const { menu } = await open(0, 0)
    assert.ok(parseFloat(menu.style.left) >= 30 && parseFloat(menu.style.top) >= 60)
    viewport.offsetTop = 160
    viewport.dispatchEvent(new win.Event('scroll'))
    assert.ok(parseFloat(menu.style.top) >= 160)
    viewport.height = 220
    viewport.dispatchEvent(new win.Event('resize'))
    assert.ok(parseFloat(menu.style.maxHeight) <= 220)
    await act(async () => root.render(null))
    const top = menu.style.top
    viewport.offsetTop = 240
    viewport.dispatchEvent(new win.Event('scroll'))
    assert.equal(menu.style.top, top)
  } finally {
    Reflect.deleteProperty(win, 'visualViewport')
  }
})

test('포인터 이벤트 없이 터치만 보낼 때도 새로 누른 항목과 바깥 탭만 동작한다', async () => {
  const { buttons, layer } = await open()
  const tapStart = (target: TestElement) => target.dispatchEvent(new win.TouchEvent('touchstart', {
    bubbles: true, touches: [new win.Touch({ target, identifier: 1, clientX: 12, clientY: 40 })],
  }))
  const click = (target: TestElement) => target.dispatchEvent(new win.MouseEvent('click', { bubbles: true, cancelable: true, detail: 1 }))
  tapStart(buttons[0])
  buttons[0].dispatchEvent(new win.TouchEvent('touchcancel', { bubbles: true }))
  click(buttons[0])
  assert.deepEqual(actions, [])
  tapStart(buttons[1]); click(buttons[1])
  assert.deepEqual(actions, ['edit'])
  tapStart(layer); click(layer)
  assert.equal(closes, 1)
})
