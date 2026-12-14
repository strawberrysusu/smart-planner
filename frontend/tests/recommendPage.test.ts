import assert from 'node:assert/strict'
import { after, test, type TestContext } from 'node:test'
import { Window, type HTMLButtonElement, type HTMLInputElement } from 'happy-dom'
import { act, createElement } from 'react'
import { createServer } from 'vite'
import type { RecommendData, RecommendItem } from '../src/types.ts'

const win = new Window({ url: 'http://localhost/', settings: { device: { prefersReducedMotion: 'reduce' } } })
const doc = win.document
Object.assign(globalThis, { window: win, document: doc, IS_REACT_ACT_ENVIRONMENT: true })
const { createRoot } = await import('react-dom/client')
const vite = await createServer({ configFile: false, server: { middlewareMode: true, hmr: false, watch: null } })
const { default: RecommendPage } = await vite.ssrLoadModule('/src/RecommendPage.tsx')
after(async () => {
  await vite.close()
  await win.happyDOM.close()
})

const udon = { id: 101, title: '우동' }
const curry = { id: 102, title: '카레' }
const gimbap = { id: 203, title: '김밥' }

function list(popular: RecommendItem[], snacks: RecommendItem[] = []): RecommendData {
  return {
    ready: true, itemLimit: 30, titleMax: 30,
    categories: [
      { id: 7, name: '분식', items: snacks },
      { id: 12, name: '인기 메뉴', items: popular },
    ],
  }
}

async function mount(t: TestContext, ...responses: (RecommendData | Response)[]) {
  const calls: [string, unknown?][] = []
  t.mock.method(globalThis, 'fetch', async (path: string, init: RequestInit) => {
    const request = `${init.method} ${path}`
    calls.push(init.body ? [request, JSON.parse(String(init.body))] : [request])
    const response = responses.shift()
    if (!response) return new Response(null, { status: 500 })
    return response instanceof Response ? response : Response.json(response)
  })
  const host = doc.createElement('div')
  doc.body.appendChild(host)
  const root = createRoot(host)
  t.after(async () => {
    await act(async () => root.unmount())
    host.remove()
  })
  await act(async () => root.render(createElement(RecommendPage)))
  return calls
}

function category(name: string) {
  const radio = [...doc.querySelectorAll<HTMLInputElement>('input[type=radio]')]
    .find(input => input.closest('label')?.textContent.includes(name))
  assert.ok(radio, name)
  return radio
}

const spin = () => doc.querySelector<HTMLButtonElement>('button[aria-label="룰렛 돌리기"]')!
const result = () => doc.querySelector('.rw-result[role=status]')?.textContent ?? ''
const input = () => doc.querySelector<HTMLInputElement>('input[aria-label="새 항목"]')!
const remove = (title: string) => doc.querySelector<HTMLButtonElement>(`button[aria-label="${title} 지우기"]`)
const click = (element: HTMLButtonElement | HTMLInputElement) => act(async () => { element.click() })
const setValue = Object.getOwnPropertyDescriptor(win.HTMLInputElement.prototype, 'value')!.set!

async function add(title: string) {
  await act(async () => {
    const box = input()
    setValue.call(box, title)
    box.dispatchEvent(new win.InputEvent('input', { bubbles: true, inputType: 'insertText' }))
  })
  const button = [...doc.querySelectorAll('button')].find(b => b.textContent.trim() === '추가')
  assert.ok(button)
  await click(button)
}

test('처음에만 기본 목록을 요청하고 서버 순서와 관계없이 인기 메뉴를 선택한다', async t => {
  const calls = await mount(t, { ...list([]), ready: false, categories: [] }, list([udon]))
  assert.deepEqual(calls, [['GET /api/recommend'], ['POST /api/recommend/start']])
  assert.equal(category('인기 메뉴').checked, true)
  assert.ok(remove('우동'))
})

test('동작 줄이기에서는 즉시 당첨되고 같은 메뉴도 연속으로 뽑힌다. 일정 UI와 추가 요청은 없다', async t => {
  const calls = await mount(t, list([udon, curry]))
  t.mock.method(crypto, 'getRandomValues', (bytes: Uint8Array) => bytes.fill(0))
  await click(spin())
  assert.match(result(), /우동/)
  await click(spin())
  assert.match(result(), /우동/)
  assert.doesNotMatch(doc.body.textContent, /일정/)
  assert.equal(doc.querySelector('input[type=time]'), null)
  assert.deepEqual(calls, [['GET /api/recommend']])
})

test('일반 모드는 회전 중에 추첨과 편집을 잠그고 회전판이 멈추면 당첨 결과를 공개한다', async t => {
  const device = win.happyDOM.settings.device
  device.prefersReducedMotion = 'no-preference'
  t.after(() => { device.prefersReducedMotion = 'reduce' })
  const calls = await mount(t, list([udon, curry]))
  await click(spin())
  assert.doesNotMatch(result(), /우동|카레/)
  assert.equal(spin().disabled, true)
  assert.equal(category('분식').disabled, true)
  assert.equal(input().disabled, true)
  assert.equal(remove('우동')?.disabled, true)
  await act(async () => {
    const event = new win.Event('transitionend', { bubbles: true })
    doc.querySelector('.rw-disc')!.dispatchEvent(Object.assign(event, { propertyName: 'transform' }))
  })
  assert.match(result(), /우동|카레/)
  assert.equal(spin().disabled, false)
  assert.equal(input().disabled, false)
  assert.deepEqual(calls, [['GET /api/recommend']])
})

test('빈 목록은 다시 초기화하지 않고, 항목 하나인 목록을 고르면 해당 항목만 뽑힌다', async t => {
  const calls = await mount(t, list([], [gimbap]))
  assert.equal(spin().disabled, true)
  await click(category('분식'))
  assert.equal(spin().disabled, false)
  await click(spin())
  assert.match(result(), /김밥/)
  await click(category('인기 메뉴'))
  assert.doesNotMatch(result(), /김밥/)
  assert.equal(spin().disabled, true)
  assert.deepEqual(calls, [['GET /api/recommend']])
})

test('선택한 목록에 항목을 추가하고 지우면 서버 응답에 맞춰 입력과 추첨 가능 여부가 바뀐다', async t => {
  const calls = await mount(t, list([udon]), list([udon], [gimbap]), list([udon]))
  await click(category('분식'))
  await add('김밥')
  assert.equal(input().value, '')
  assert.equal(category('분식').checked, true)
  assert.equal(spin().disabled, false)
  const button = remove('김밥')
  assert.ok(button)
  await click(button)
  assert.equal(remove('김밥'), null)
  assert.equal(spin().disabled, true)
  assert.deepEqual(calls, [
    ['GET /api/recommend'],
    ['POST /api/recommend/categories/7/items', { title: '김밥' }],
    ['DELETE /api/recommend/items/203'],
  ])
})

test('중복 오류로 목록을 다시 받아도 입력한 제목과 오류 안내를 유지한다', async t => {
  const conflict = Response.json({ message: '이미 같은 항목이 있습니다.' }, { status: 409 })
  const calls = await mount(t, list([udon]), conflict, list([udon, curry]))
  await add('카레')
  assert.deepEqual(calls, [
    ['GET /api/recommend'],
    ['POST /api/recommend/categories/12/items', { title: '카레' }],
    ['GET /api/recommend'],
  ])
  assert.ok(remove('카레'))
  assert.equal(input().value, '카레')
  assert.equal(input().disabled, false)
  assert.match(doc.querySelector('[role=alert]')!.textContent, /이미 같은 항목이 있습니다/)
})

test('기본 음식과 직접 입력한 항목 모두 그림이나 번호 없이 이름만 표시한다', async t => {
  const titles = ['김치찌개', '바질 크림 파스타']
  await mount(t, list(titles.map((title, id) => ({ id: id + 1, title }))))
  for (const selector of ['.rw-caption', '.rw-items li']) {
    const rows = [...doc.querySelectorAll(selector)]
    assert.deepEqual(rows.map(row => row.textContent.trim()), titles)
    for (const row of rows) assert.equal(row.querySelector('img, .rw-thumb, .rw-food'), null)
  }
})
