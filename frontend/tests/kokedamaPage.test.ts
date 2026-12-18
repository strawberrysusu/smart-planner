// 코케다마 화면이 서버가 준 모습을 그리고, 새 색에만 영양제를 쓴다고 물어보는지 확인해요.
import assert from 'node:assert/strict'
import { after, test } from 'node:test'
import { act, createElement } from 'react'
import { Window, type HTMLButtonElement, type HTMLDialogElement } from 'happy-dom'
import { createServer } from 'vite'
import type { KokedamaView } from '../src/types.ts'

const win = new Window({ url: 'http://localhost/' })
const doc = win.document
Object.assign(globalThis, { window: win, document: doc, IS_REACT_ACT_ENVIRONMENT: true })
const { createRoot } = await import('react-dom/client')
const vite = await createServer({ configFile: false, server: { middlewareMode: true, hmr: false, watch: null } })
const { default: KokedamaPage, ShowcasePage } = await vite.ssrLoadModule('/src/KokedamaPage.tsx')
const root = createRoot(doc.body.appendChild(doc.createElement('div')))
after(async () => {
  await act(async () => root.unmount())
  await vite.close()
  await win.happyDOM.close()
})

test('물 주기는 알고 있는 횟수를 보내고, 얻은 색은 묻지 않고 새 색만 영양제를 쓸지 묻는다', async t => {
  let view: KokedamaView = {
    month: '2026-12', stage: 'EARLY', waterUsed: 2, waterLeft: 1, color: 'GREEN',
    ownedColors: ['GREEN', 'PINK'], nutrientLeft: 1, accessories: [{ item: 'BELL', attached: false }],
  }
  const sent: unknown[] = []
  Object.assign(win, { confirm: () => false })
  const answer = (patch: Partial<KokedamaView>) => { view = { ...view, ...patch } }
  t.mock.method(globalThis, 'fetch', async (url: string, init: RequestInit) => {
    if (init.method !== 'GET') sent.push([url, JSON.parse(String(init.body))])
    if (url.endsWith('/shelf')) return Response.json([{ month: '2026-11', stage: 'LATE', color: 'TEAL', accessories: ['HOUSE'] },
      { month: '2026-09', stage: 'EARLY', color: 'PINK', accessories: [], flower: 'ROSE' },
      { month: '2026-10', stage: 'RESTING', color: 'GREEN', accessories: [] }])
    return Response.json(view)
  })
  const click = (find: (b: HTMLButtonElement) => boolean) => act(async () => {
    const button = [...doc.querySelectorAll<HTMLButtonElement>('button')].find(find)
    assert.ok(button); button.click()
  })
  await act(async () => root.render(createElement(KokedamaPage, { onBack() {}, onOpenShop() {} })))
  assert.match(doc.body.textContent, /물을 1번 더 주면 새싹이 나요/)
  const help = doc.querySelector<HTMLButtonElement>('button[aria-label="자라는 단계 설명"]')!
  await act(async () => help.click())
  assert.equal(help.getAttribute('aria-expanded'), 'true', '? 를 누르면 단계 설명이 열린다')
  assert.deepEqual([...doc.querySelectorAll('.kokedama-help-row strong')].map(each => each.textContent), ['잠자는 중', '초기', '중기', '후기'])
  await act(async () => help.click())
  assert.equal(help.getAttribute('aria-expanded'), 'false')
  const shelf = doc.querySelector<HTMLDialogElement>('[aria-labelledby=kokedama-shelf-title]')!
  assert.equal(shelf.open, false, '선반은 아이콘을 눌러야 열린다')
  await click(b => b.getAttribute('aria-label') === '선반')
  assert.equal(shelf.open, true)
  assert.match(shelf.textContent, /2026년 11월/)
  assert.equal(shelf.querySelector('svg')!.getAttribute('aria-label'), '후기 단계, 청록 색 이끼풀, 작은 집 장식')
  assert.equal(shelf.querySelectorAll('svg')[1].getAttribute('aria-label'), '초기 단계, 분홍 색 이끼풀, 장미')
  assert.equal(shelf.querySelectorAll('svg')[1].querySelectorAll('image').length, 3, '꽃은 몸 뒤와 앞에 한 장씩 놓인다')
  assert.equal(shelf.querySelectorAll('svg')[0].querySelectorAll('image').length, 2, '꽃이 없으면 몸과 옆에 놓은 집만 그린다')
  assert.equal(shelf.querySelectorAll('svg')[2].getAttribute('aria-label'), '아무것도 하지 않은 달의 잠든 이끼풀')
  await click(b => b.getAttribute('aria-label') === '2026년 11월, 후기 단계, 청록 색 이끼풀, 작은 집 장식 크게 보기')
  assert.equal(shelf.querySelector('h2')!.textContent, '2026년 11월')
  assert.equal(shelf.querySelectorAll('svg').length, 1, '고른 이끼풀 하나만 크게 보인다')
  await click(b => b.textContent === '선반')
  assert.equal(shelf.querySelectorAll('svg').length, 3)
  await click(b => b.textContent === '닫기')
  assert.equal(shelf.open, false)

  answer({ stage: 'MIDDLE', waterUsed: 3, waterLeft: 0 })
  await click(b => b.textContent.startsWith('물 주기'))
  assert.deepEqual(sent.pop(), ['/api/kokedama/water', { waterUsed: 2 }])
  assert.match(doc.querySelector('[role=status]')!.textContent, /자랐어요/)
  assert.match(doc.querySelector('svg[role=img]')!.getAttribute('aria-label')!, /중기 단계, 초록/)
  assert.equal([...doc.querySelectorAll<HTMLButtonElement>('button')].find(b => b.textContent.startsWith('물 주기'))!.disabled, true)

  answer({ color: 'PINK' })
  await click(b => b.getAttribute('aria-label') === '분홍')
  assert.equal(doc.querySelector('.ask'), null)
  assert.deepEqual(sent.pop(), ['/api/kokedama/color', { color: 'PINK' }])

  await click(b => b.getAttribute('aria-label') === '보라, 영양제 필요')
  assert.match(doc.querySelector('.ask')!.textContent, /영양제 1개를 써서 보라 색을/)
  await click(b => b.textContent === '취소')
  assert.deepEqual([doc.querySelector('.ask'), sent.length], [null, 0], '취소하면 영양제를 쓰지 않는다')
  answer({ color: 'PURPLE', ownedColors: ['GREEN', 'PINK', 'PURPLE'], nutrientLeft: 0 })
  await click(b => b.getAttribute('aria-label') === '보라, 영양제 필요')
  await click(b => b.textContent === '얻기')
  assert.deepEqual(sent.pop(), ['/api/kokedama/color', { color: 'PURPLE' }])

  // 색 말고는 책갈피를 넘겨야 보여요. 그 자리의 산 것만 나오고, 상점으로 가는 칸이 끝에 붙어요.
  assert.equal([...doc.querySelectorAll('button')].some(b => b.textContent.includes('방울')), false)
  await click(b => b.textContent === '안경')
  assert.deepEqual([...doc.querySelectorAll('.kokedama-choices button')].map(b => b.textContent), ['상점에서 더 보기'])
  await click(b => b.textContent === '장식')
  assert.match(doc.querySelector('.kokedama-rule')!.textContent, /옆에 놓는 장식 0 \/ 2/, '몸에 다는 방울은 옆 장식으로 세지 않는다')
  answer({ accessories: [{ item: 'BELL', attached: true }] })
  await click(b => b.textContent.includes('방울'))
  assert.deepEqual(sent.pop(), ['/api/kokedama/accessory', { item: 'BELL', attached: true }])
  assert.match(doc.querySelector('svg[role=img]')!.getAttribute('aria-label')!, /방울 장식/)
  assert.ok(doc.querySelector('.kokedama-choices [aria-pressed=true] .kokedama-check'), '단 것에는 체크 표시가 붙는다')
  assert.equal(doc.querySelectorAll('.kokedama-drops li[data-full]').length, 3, '준 물만큼 칸이 찬다')

  // 랜덤 꽃씨는 있을 때만 버튼이 보이고, 지금까지 쓴 수를 보내요. 바뀐 꽃은 그림과 설명에 바로 나와요.
  assert.equal([...doc.querySelectorAll('button')].some(b => b.textContent.includes('랜덤 꽃 바꾸기')), false)
  answer({ seedUsed: 0, seedLeft: 1, flower: null })
  await click(b => b.textContent === '색')
  await click(b => b.getAttribute('aria-label') === '분홍')
  answer({ seedUsed: 1, seedLeft: 0, flower: 'SUNFLOWER' })
  await click(b => b.textContent.includes('랜덤 꽃 바꾸기 (1개 남음)'))
  assert.deepEqual(sent.pop(), ['/api/kokedama/flower', { seedUsed: 0 }])
  assert.match(doc.querySelector('svg[role=img]')!.getAttribute('aria-label')!, /해바라기/)
  assert.match(doc.querySelector('.status')!.textContent, /꽃이 바뀌었어요: 해바라기/)
  assert.equal([...doc.querySelectorAll('button')].some(b => b.textContent.includes('랜덤 꽃 바꾸기')), false, '다 쓰면 버튼이 사라진다')
})

test('진열장은 지난달 이끼풀을 보여 주고 고른 달을 크게 연다', async t => {
  t.mock.method(globalThis, 'fetch', async (url: string) => Response.json(url.endsWith('/shelf') ? [
    { month: '2026-11', stage: 'LATE', color: 'TEAL', accessories: ['HOUSE'] },
    { month: '2026-10', stage: 'RESTING', color: 'GREEN', accessories: [] },
  ] : null))
  let closed = false
  await act(async () => root.render(null))
  await act(async () => root.render(createElement(ShowcasePage, { onBack: () => { closed = true } })))
  assert.equal(doc.querySelector('h1')!.textContent, '진열장')
  assert.equal(doc.querySelectorAll('.kokedama-shelf li').length, 2)
  await act(async () => doc.querySelector<HTMLButtonElement>('.kokedama-shelf button')!.click())
  assert.equal(doc.querySelector('.kokedama-shelf-big h2, .kokedama-shelf-head h2')!.textContent, '2026년 11월')
  assert.match(doc.querySelector('.kokedama-shelf-big')!.textContent!, /후기 단계, 청록 색 이끼풀, 작은 집 장식/)
  await act(async () => doc.querySelector<HTMLButtonElement>('.back-link')!.click())
  assert.equal(closed, true)
})

test('이번 달에 물을 한 번도 주지 않았으면 잠든 갈색 이끼풀을 그린다', async t => {
  const view: KokedamaView = {
    month: '2026-12', stage: 'EARLY', waterUsed: 0, waterLeft: 1, color: 'PINK',
    ownedColors: ['GREEN', 'PINK'], nutrientLeft: 0, accessories: [],
  }
  t.mock.method(globalThis, 'fetch', async (url: string) => Response.json(url.endsWith('/shelf') ? [] : view))
  await act(async () => root.render(null))
  await act(async () => root.render(createElement(KokedamaPage, { onBack() {}, onOpenShop() {} })))
  const home = doc.querySelector('.kokedama-stage')!
  const sleeping = home.querySelector('svg[aria-label="아직 물을 주지 않아 잠든 이끼풀"]')
  assert.ok(sleeping, '잠든 이끼풀 그림의 설명')
  assert.match(sleeping.querySelector('image')!.getAttribute('href')!, /resting/)
  assert.match(home.textContent, /잠자는 중/)
  assert.match(doc.body.textContent, /물을 주면 이끼풀이 깨어나요/)
})
