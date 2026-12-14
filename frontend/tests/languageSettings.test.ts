import assert from 'node:assert/strict'
import { after, beforeEach, test, type TestContext } from 'node:test'
import { Window, type HTMLButtonElement, type HTMLElement } from 'happy-dom'
import { act, createElement } from 'react'
import { createServer } from 'vite'

const win = new Window({ url: 'http://localhost/' })
const doc = win.document
Object.assign(globalThis, { window: win, document: doc, IS_REACT_ACT_ENVIRONMENT: true })
const { createRoot } = await import('react-dom/client')
const vite = await createServer({ configFile: false, server: { middlewareMode: true, hmr: false, watch: null } })
const { default: LanguageSettings } = await vite.ssrLoadModule('/src/LanguageSettings.tsx')
after(async () => {
  await vite.close()
  await win.happyDOM.close()
})
beforeEach(() => win.localStorage.clear())

const KEY = 'pentask_language'

async function mount(t: TestContext) {
  const host = doc.createElement('div')
  doc.body.appendChild(host)
  const root = createRoot(host)
  t.after(async () => {
    await act(async () => root.unmount())
    host.remove()
  })
  await act(async () => root.render(createElement(LanguageSettings)))
  const trigger = host.querySelector<HTMLButtonElement>('[role=combobox]')!
  const list = host.querySelector<HTMLElement>('[role=listbox]')!
  const options = [...host.querySelectorAll<HTMLElement>('[role=option]')]
  const click = (el: HTMLElement) => act(async () => { el.click() })
  const press = (key: string) => act(async () => {
    trigger.dispatchEvent(new win.KeyboardEvent('keydown', { key, bubbles: true, cancelable: true }))
  })
  const value = () => host.querySelector('#language-value')!.textContent
  return { host, trigger, list, options, click, press, value }
}

test('언어: 누르면 국기가 붙은 한국어·일본어·영어가 펼쳐지고 다시 누르면 닫힌다', async t => {
  const { trigger, list, options, click, value } = await mount(t)
  assert.equal(value(), '한국어')
  assert.ok(list.hidden)
  await click(trigger)
  assert.ok(!list.hidden)
  assert.equal(trigger.getAttribute('aria-expanded'), 'true')
  assert.deepEqual(options.map(option => option.id), ['language-ko', 'language-ja', 'language-en'])
  for (const option of options) assert.ok(option.querySelector('svg.flag'))
  assert.ok(trigger.querySelector('svg.flag'))
  await click(trigger)
  assert.ok(list.hidden)
})

test('언어: 고르면 닫히고 브라우저에 기억하며, 번역 준비 중임을 알린다', async t => {
  const { host, trigger, list, options, click, value } = await mount(t)
  assert.equal(host.querySelector('.notice-box'), null)
  await click(trigger)
  await click(options[1])
  assert.ok(list.hidden)
  assert.equal(value(), '日本語')
  assert.equal(win.localStorage.getItem(KEY), 'ja')
  assert.equal(options[1].getAttribute('aria-selected'), 'true')
  assert.match(host.querySelector('.notice-box')!.textContent, /일본어 번역은 아직 준비 중/)
  await click(trigger)
  await click(options[0])
  assert.equal(win.localStorage.getItem(KEY), 'ko')
  assert.equal(host.querySelector('.notice-box'), null)
})

test('언어: 화살표와 Enter로 고르고 Escape는 바꾸지 않고 닫는다', async t => {
  const { trigger, list, press, value } = await mount(t)
  await press('ArrowDown')
  assert.ok(!list.hidden)
  await press('End')
  assert.equal(trigger.getAttribute('aria-activedescendant'), 'language-en')
  await press('Escape')
  assert.ok(list.hidden)
  assert.equal(value(), '한국어')
  assert.equal(win.localStorage.getItem(KEY), null)
  await press('ArrowDown')
  await press('ArrowDown')
  await press('ArrowDown')
  await press('Enter')
  assert.equal(value(), 'English')
  assert.equal(win.localStorage.getItem(KEY), 'en')
})

test('언어: 저장된 값을 다시 보여 주고 모르는 값이면 한국어로 시작한다', async t => {
  win.localStorage.setItem(KEY, 'en')
  assert.equal((await mount(t)).value(), 'English')
  win.localStorage.setItem(KEY, 'xx')
  assert.equal((await mount(t)).value(), '한국어')
})

test('언어: 브라우저가 저장을 막으면 고른 것처럼 보이지 않고 실패를 알린다', async t => {
  const { host, trigger, options, click, value } = await mount(t)
  const original = Object.getOwnPropertyDescriptor(win, 'localStorage')
  Object.defineProperty(win, 'localStorage', { configurable: true, get() { throw new Error('blocked') } })
  t.after(() => {
    if (original) Object.defineProperty(win, 'localStorage', original)
    else delete (win as unknown as Record<string, unknown>).localStorage
  })
  await click(trigger)
  await click(options[2])
  assert.equal(value(), '한국어')
  assert.match(host.querySelector('[role=alert]')!.textContent, /저장하지 못했어요/)
})
