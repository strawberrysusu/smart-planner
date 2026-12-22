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
const walk = { id: 203, title: '산책' }

function list(menu: RecommendItem[], tasks: RecommendItem[] = []): RecommendData {
  return {
    ready: true, itemLimit: 30, titleMax: 30,
    categories: [
      { id: 7, name: '할 일', items: tasks },
      { id: 12, name: '메뉴', items: menu },
    ],
  }
}

async function mountWith(t: TestContext, responses: (RecommendData | Response)[], props: {
  date?: string
  onAdd?: (title: string, spoons: number) => Promise<boolean>
  onClose?: () => void
  initialTab?: 'recovery' | null
} = {}) {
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
  await act(async () => root.render(createElement(RecommendPage, {
    date: '2026-12-14', onAdd: async () => true, ...props,
  })))
  return calls
}

function mount(t: TestContext, ...responses: (RecommendData | Response)[]) {
  return mountWith(t, responses)
}

function requestIdOf(call: [string, unknown?]) {
  const id = (call[1] as { requestId: string }).requestId
  assert.match(id, /^[a-f0-9-]{36}$/)
  return id
}

test('통신 실패 후 같은 항목을 다시 보내면 요청 번호를 유지한다', async t => {
  const calls = await mount(t, list([udon]), new Response(null, { status: 503 }), list([udon, curry]))
  await add('카레')
  await add('카레')
  assert.equal(requestIdOf(calls[1]), requestIdOf(calls[2]))
  assert.equal(input().value, '')
})

function category(name: string) {
  const radio = [...doc.querySelectorAll<HTMLInputElement>('input[type=radio]')]
    .find(input => input.closest('label')?.textContent === name)
  assert.ok(radio, name)
  return radio
}

const spin = () => doc.querySelector<HTMLButtonElement>('button[aria-label="룰렛 돌리기"]')!
const result = () => doc.querySelector('.rw-result[role=status]')?.textContent ?? ''
const input = () => doc.querySelector<HTMLInputElement>('input[aria-label="새 항목"]')!
const remove = (title: string) => doc.querySelector<HTMLButtonElement>(`button[aria-label="${title} 지우기"]`)
const use = (title: string) => doc.querySelector<HTMLButtonElement>(`button[aria-label="${title} 룰렛에 사용"]`)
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

test('처음에만 기본 목록을 요청하고 서버 순서와 관계없이 메뉴를 선택한다', async t => {
  const calls = await mount(t, { ...list([]), ready: false, categories: [] }, list([udon]))
  assert.deepEqual(calls, [['GET /api/recommend'], ['POST /api/recommend/start']])
  assert.equal(category('메뉴').checked, true)
  assert.deepEqual([...doc.querySelectorAll('.rw-tabs label')].map(label => label.textContent), ['할 일', '메뉴', '회복 미션'])
  assert.equal(doc.querySelector('.rw-items')?.getAttribute('aria-label'), '메뉴')
  assert.equal(result(), '오늘 뭐 먹지?')
  assert.equal(input().placeholder, '먹고 싶은 메뉴를 입력하세요')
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

test('비활성화된 메뉴는 목록에 남고 룰렛에서 빠지며 오른쪽 상태로 다시 켤 수 있다', async t => {
  const sushi = { id: 103, title: '초밥' }
  const off = { id: 102, title: '카레', disabled: true }
  const calls = await mount(t, list([udon, off, sushi]), list([udon, { id: 102, title: '카레', disabled: false }, sushi]))
  assert.deepEqual([...doc.querySelectorAll('.rw-items .rw-name')].map(el => el.textContent), ['우동', '카레', '초밥'])
  assert.deepEqual([...doc.querySelectorAll('.rw-caption .rw-label')].map(el => el.textContent), ['우동', '초밥'])
  assert.deepEqual([...doc.querySelectorAll('.rw-items li')].map(row => row.classList.contains('rw-off')), [false, true, false])
  const toggle = use('카레')
  assert.ok(toggle)
  assert.equal(toggle.getAttribute('role'), 'switch')
  assert.equal(toggle.getAttribute('aria-checked'), 'false')
  assert.equal(toggle.textContent, '사용 안 함')
  await click(toggle)
  assert.deepEqual([...doc.querySelectorAll('.rw-caption .rw-label')].map(el => el.textContent), ['우동', '카레', '초밥'])
  assert.equal(use('카레')?.textContent, '사용 중')
  assert.deepEqual(calls, [
    ['GET /api/recommend'],
    ['PUT /api/recommend/items/102/disabled', { disabled: false }],
  ])
})

const tenItems = () => Array.from({ length: 10 }, (_, i) => ({ id: i + 1, title: `메뉴 ${i + 1}` }))

test('룰렛 항목이 열 칸이면 글자를 가로로 둔다', async t => {
  await mount(t, list(tenItems()))
  assert.equal(doc.querySelectorAll('.rw-caption').length, 10)
  assert.equal(doc.querySelectorAll('.rw-ray').length, 0)
})

test('룰렛 항목이 열한 칸이면 두 칸 일찍 글자를 방사형으로 바꾼다', async t => {
  await mount(t, list([...tenItems(), { id: 11, title: '메뉴 11' }]))
  assert.equal(doc.querySelectorAll('.rw-caption').length, 0)
  assert.equal(doc.querySelectorAll('.rw-ray').length, 11)
  assert.equal(doc.querySelectorAll('.rw-ray-wrap').length, 11)
  assert.equal(doc.querySelectorAll('.rw-ray-flip').length, 5)
})

test('룰렛 항목이 스무 칸을 넘으면 방사형 글자를 한 줄로 줄여 겹치지 않게 한다', async t => {
  const items = Array.from({ length: 21 }, (_, i) => ({ id: i + 1, title: `메뉴 ${i + 1}` }))
  await mount(t, list(items))
  assert.equal(doc.querySelectorAll('.rw-ray').length, 21)
  assert.equal(doc.querySelectorAll('.rw-ray-wrap').length, 0)
})

test('당첨 칸은 다른 칸 뒤에 그려져 초록 테두리가 이웃 구분선에 가려지지 않는다', async t => {
  await mount(t, list([udon, curry]))
  t.mock.method(crypto, 'getRandomValues', (bytes: Uint8Array) => bytes.fill(0))
  await click(spin())
  const paths = [...doc.querySelectorAll('.rw-pie > path')]
  assert.equal(paths.length, 2)
  assert.equal(paths.at(-1)?.classList.contains('rw-winning-slice'), true)
  assert.equal(paths.filter(path => path.classList.contains('rw-winning-slice')).length, 1)
})

test('일반 모드는 회전 중에 추첨과 편집을 잠그고 회전판이 멈추면 당첨 결과를 공개한다', async t => {
  const device = win.happyDOM.settings.device
  device.prefersReducedMotion = 'no-preference'
  t.after(() => { device.prefersReducedMotion = 'reduce' })
  const calls = await mount(t, list([udon, curry]))
  await click(spin())
  assert.doesNotMatch(result(), /우동|카레/)
  assert.equal(spin().disabled, true)
  assert.equal(category('할 일').disabled, true)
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
  const calls = await mount(t, list([], [walk]))
  assert.equal(spin().disabled, true)
  await click(category('할 일'))
  assert.equal(result(), '오늘 뭐 하지?')
  assert.equal(input().placeholder, '새 항목을 입력하세요')
  assert.equal(spin().disabled, false)
  await click(spin())
  assert.match(result(), /산책/)
  await click(category('메뉴'))
  assert.doesNotMatch(result(), /산책/)
  assert.equal(spin().disabled, true)
  assert.deepEqual(calls, [['GET /api/recommend']])
})

test('선택한 목록에 항목을 추가하고 지우면 서버 응답에 맞춰 입력과 추첨 가능 여부가 바뀐다', async t => {
  const calls = await mount(t, list([udon]), list([udon], [walk]), list([udon]))
  await click(category('할 일'))
  await add('산책')
  assert.equal(input().value, '')
  assert.equal(category('할 일').checked, true)
  assert.equal(spin().disabled, false)
  const button = remove('산책')
  assert.ok(button)
  await click(button)
  assert.equal(remove('산책'), null)
  assert.equal(spin().disabled, true)
  assert.deepEqual(calls, [
    ['GET /api/recommend'],
    ['POST /api/recommend/categories/7/items', { title: '산책', requestId: requestIdOf(calls[1]) }],
    ['DELETE /api/recommend/items/203'],
  ])
})

test('중복 오류로 목록을 다시 받아도 입력한 제목과 오류 안내를 유지한다', async t => {
  const conflict = Response.json({ message: '이미 같은 항목이 있습니다.' }, { status: 409 })
  const calls = await mount(t, list([udon]), conflict, list([udon, curry]))
  await add('카레')
  assert.deepEqual(calls, [
    ['GET /api/recommend'],
    ['POST /api/recommend/categories/12/items', { title: '카레', requestId: requestIdOf(calls[1]) }],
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
  for (const selector of ['.rw-caption', '.rw-items .rw-name']) {
    const rows = [...doc.querySelectorAll(selector)]
    assert.deepEqual(rows.map(row => row.textContent.trim()), titles)
  }
  for (const row of doc.querySelectorAll('.rw-items li, .rw-caption')) {
    assert.equal(row.querySelector('img, .rw-thumb, .rw-food'), null)
  }
})

test('보존한 메뉴 31개를 모두 표시하고 29개로 줄인 뒤에만 다시 추가할 수 있다', async t => {
  const items = Array.from({ length: 31 }, (_, i) => ({ id: i + 1, title: `내 메뉴 ${i + 1}` }))
  const full = list(items.slice(0, 30))
  const calls = await mount(t, list(items), full, list(items.slice(0, 29)), full)
  const count = () => doc.querySelector('.rw-list-heading > span')?.textContent
  const notice = () => doc.querySelector('.rw-limit')?.textContent
  for (const selector of ['.rw-label', '.rw-items .rw-name']) {
    assert.deepEqual([...doc.querySelectorAll(selector)].map(el => el.textContent), items.map(item => item.title))
  }
  assert.equal(count(), '31개')
  assert.match(notice()!, /30개 미만.*2개를 지우면/)
  assert.equal(input(), null)
  assert.equal(spin().disabled, false)
  await click(remove('내 메뉴 31')!)
  assert.equal(count(), '30 / 30')
  assert.match(notice()!, /1개를 지우면/)
  assert.equal(input(), null)
  await click(remove('내 메뉴 30')!)
  assert.equal(count(), '29 / 30')
  assert.equal(notice(), undefined)
  await add('내 메뉴 30')
  assert.equal(count(), '30 / 30')
  assert.equal(input(), null)
  assert.deepEqual(calls, [
    ['GET /api/recommend'],
    ['DELETE /api/recommend/items/31'],
    ['DELETE /api/recommend/items/30'],
    ['POST /api/recommend/categories/12/items', { title: '내 메뉴 30', requestId: requestIdOf(calls[3]) }],
  ])
})

test('모바일 동작 줄이기에서도 추천 룰렛은 추첨 후에만 결과를 표시한다', async t => {
  const width = win.innerWidth
  win.happyDOM.setInnerWidth(390)
  t.after(() => win.happyDOM.setInnerWidth(width))
  await mount(t, list([udon, curry]))
  t.mock.timers.enable({ apis: ['setTimeout'] })
  await click(spin())
  assert.equal(spin().disabled, true)
  assert.doesNotMatch(result(), /우동|카레/)
  await act(async () => t.mock.timers.tick(500))
  assert.match(result(), /우동|카레/)
  assert.equal(spin().disabled, false)
})

test('회복 미션 탭에서 룰렛을 돌려 같은 날 회복 할 일로 추가한다', async t => {
  t.mock.method(crypto, 'getRandomValues', () => new Uint8Array([0]))
  t.mock.timers.enable({ apis: ['setTimeout'] })
  const added: [string, number][] = []
  let closed = 0
  const calls = await mountWith(t, [list([udon])], {
    date: '2026-12-14',
    onAdd: async (title, spoons) => { added.push([title, spoons]); return true },
    onClose: () => { closed++ },
  })
  await click(category('회복 미션'))
  assert.equal(category('회복 미션').checked, true)
  assert.equal(doc.querySelector('.rw-add input')!.getAttribute('aria-label'), '새 회복 미션')
  assert.deepEqual(
    [...doc.querySelectorAll('.rw-recovery-options .rw-name')].slice(0, 2).map(el => el.textContent),
    ['친구에게 음성 메시지 보내기', '생각을 종이에 쏟아내기'],
  )
  assert.match(doc.querySelector('.rw-recovery-date')!.textContent, /12월 14일/)
  await click(spin())
  await act(async () => t.mock.timers.tick(500))
  assert.match(result(), /음성 메시지/)
  const add = [...doc.querySelectorAll<HTMLButtonElement>('button')].find(button => button.textContent === '할 일 추가')!
  await click(add)
  assert.equal(added.length, 1)
  assert.match(added[0][0], /음성 메시지/)
  assert.equal(added[0][1], -0.5)
  assert.equal(closed, 1)
  assert.deepEqual(calls, [['GET /api/recommend']])
})

test('추천을 회복 미션 탭으로 바로 열고, 다른 탭으로 옮기면 일반 룰렛으로 돌아간다', async t => {
  await mountWith(t, [list([udon])], { initialTab: 'recovery' })
  assert.equal(category('회복 미션').checked, true)
  assert.equal(doc.querySelector('.rw-recovery-stage'), find('.rw-stage'))
  await click(category('메뉴'))
  assert.equal(category('메뉴').checked, true)
  assert.equal(doc.querySelector('.rw-recovery-stage'), null)
  assert.equal(result(), '오늘 뭐 먹지?')
})

function find(selector: string) {
  const element = doc.querySelector(selector)
  assert.ok(element, selector)
  return element
}
