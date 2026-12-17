// 상점 화면이 서버가 준 가격과 개수를 보여 주고, 답을 못 받은 구매를 두 번 보내지 않는지 확인해요.
import assert from 'node:assert/strict'
import { existsSync, readFileSync } from 'node:fs'
import { after, test } from 'node:test'
import { act, createElement } from 'react'
import { Window, type HTMLButtonElement } from 'happy-dom'
import { createServer } from 'vite'
import type { Shop } from '../src/types.ts'

const win = new Window({ url: 'http://localhost/' })
const doc = win.document
Object.assign(globalThis, { window: win, document: doc, IS_REACT_ACT_ENVIRONMENT: true })
const { createRoot } = await import('react-dom/client')
const vite = await createServer({ configFile: false, server: { middlewareMode: true, hmr: false, watch: null } })
const { default: ShopPage } = await vite.ssrLoadModule('/src/ShopPage.tsx')
const { BESIDE, DECOR, FURNITURE, GLASSES } = await vite.ssrLoadModule('/src/kokedamaNames.ts') as Record<string, string[]>
const root = createRoot(doc.body.appendChild(doc.createElement('div')))
after(async () => {
  await act(async () => root.unmount())
  await vite.close()
  await win.happyDOM.close()
})

const shop = (balance: number, water: number): Shop => ({
  spoons: { balance, earnedThisWeek: 20, weeklyLimit: 50, earnedThisMonth: 20, monthlyLimit: 200 },
  products: [{ item: 'WATER', price: 12, owned: water, complete: false }, { item: 'NUTRIENT', price: 20, owned: 0, complete: false },
    { item: 'RIBBON', price: 30, owned: 0, complete: true }],
})

test('살 수 있는 물건만 누를 수 있고, 답을 못 받은 구매는 같은 번호로 다시 보낸다', async t => {
  const sent: { item: string; requestId: string }[] = []
  let fail = true
  // 확인 창을 막는 브라우저에서도 살 수 있어야 해요.
  Object.assign(win, { confirm: () => false })
  const press = (text: string) => act(async () => [...doc.querySelectorAll<HTMLButtonElement>('.ask button')].find(b => b.textContent === text)!.click())
  t.mock.method(globalThis, 'fetch', async (_url: string, init: RequestInit) => {
    if (init.method === 'GET') return Response.json(shop(19, 0))
    sent.push(JSON.parse(String(init.body)))
    if (fail) throw new TypeError('network')
    return Response.json(shop(7, 1))
  })
  const balances: number[] = []
  await act(async () => root.render(createElement(ShopPage, {
    onBack() {}, onOpenKokedama() {}, onSpoonsChange: (spoons: Shop['spoons']) => balances.push(spoons.balance),
  })))
  const water = () => doc.querySelector<HTMLButtonElement>('button[aria-label="물 12스푼에 사기"]')!
  assert.equal(doc.querySelector<HTMLButtonElement>('button[aria-label="영양제 20스푼에 사기"]')!.disabled, true)
  assert.match(doc.body.textContent, /1개 모자라요/)
  const storage = () => act(async () => doc.querySelector<HTMLButtonElement>('.shop-storage-button')!.click())
  assert.equal(doc.querySelector('[aria-labelledby=shop-owned-title]'), null, '보관함은 아이콘을 눌러야 열린다')
  await storage()
  assert.match(doc.body.textContent, /쓰지 않은 물건이 없어요/)
  await storage()
  assert.equal(doc.querySelector<HTMLButtonElement>('button[aria-label="리본 이미 샀어요"]')!.disabled, true)

  const tab = (name: string) => act(async () => [...doc.querySelectorAll<HTMLButtonElement>('.shop-tabs button')].find(b => b.textContent === name)!.click())
  const cards = () => [...doc.querySelectorAll('.shop-card')].map(card => card.getAttribute('data-item'))
  assert.deepEqual(cards(), ['WATER', 'NUTRIENT', 'RIBBON'], '처음에는 모두 보인다')
  await tab('장식')
  assert.deepEqual(cards(), ['RIBBON'])
  assert.equal(doc.querySelector('.shop-tabs [aria-pressed=true]')!.textContent, '장식')
  await tab('전체')
  await act(async () => doc.querySelector<HTMLButtonElement>('button[aria-label="리본 설명 보기"]')!.click())
  assert.equal(doc.querySelector('.shop-tabs [aria-pressed=true]')!.textContent, '장식', '전체에서 누르면 그 종류로 넘어간다')
  assert.match(doc.querySelector('.shop-note')!.textContent, /분홍 리본이에요/)
  await tab('물')
  assert.deepEqual(cards(), ['WATER'])
  await act(async () => water().click())
  await tab('전체')
  assert.equal(doc.querySelector('.ask'), null, '책갈피를 바꾸면 묻던 것을 접는다')

  await act(async () => water().click())
  assert.match(doc.querySelector('.ask')!.textContent, /12스푼에 살까요/)
  await press('취소')
  assert.equal(sent.length, 0, '취소하면 보내지 않는다')
  await act(async () => water().click())
  await press('사기')
  assert.ok(doc.querySelector('[role=alert]')!.textContent)
  fail = false
  await act(async () => water().click())
  await press('사기')
  assert.equal(sent.length, 2)
  assert.deepEqual(sent[0], sent[1])
  assert.equal(doc.querySelector('[role=alert]'), null)
  await storage()
  assert.match(doc.querySelector('[aria-labelledby=shop-owned-title]')!.textContent, /물1개/)
  assert.deepEqual(balances, [7])
  assert.equal(water().disabled, true)
})

test('물건이 많으면 여러 장으로 나누고, 전체에서 누른 물건이 있는 장을 펼친다', async t => {
  const items = [...DECOR, ...GLASSES]
  t.mock.method(globalThis, 'fetch', async () => Response.json({
    ...shop(19, 0), products: items.map(item => ({ item, price: 30, owned: 0, complete: false })),
  }))
  await act(async () => root.render(createElement(ShopPage, { key: 'pages', onBack() {}, onOpenKokedama() {}, onSpoonsChange() {} })))
  const cards = () => [...doc.querySelectorAll('.shop-card')].map(card => card.getAttribute('data-item'))
  const turn = (name: string) => [...doc.querySelectorAll<HTMLButtonElement>('.shop-turn button')].find(b => b.textContent === name)!
  assert.deepEqual(cards(), items.slice(0, 12))
  assert.equal(turn('이전 장').disabled, true)
  await act(async () => turn('다음 장').click())
  assert.deepEqual(cards(), items.slice(12, 24))
  await act(async () => doc.querySelector<HTMLButtonElement>(`[data-item=${items[20]}] .shop-photo`)!.click())
  assert.deepEqual(cards(), DECOR.slice(18, 24), '장식의 네 번째 장')
  assert.match(doc.querySelector('.shop-note')!.textContent, /옆에는 두 개까지/)
  await act(async () => doc.querySelector<HTMLButtonElement>('[data-tab=GLASSES]')!.click())
  assert.deepEqual(cards(), GLASSES.slice(0, 6), '책갈피를 바꾸면 첫 장부터 보인다')
})

// 서버가 파는 물건과 화면의 이름·종류·그림이 어긋나면 상점에 빈 칸이 생겨요.
test('서버의 모든 액세서리에 종류와 그림이 있다', () => {
  const server = readFileSync('../src/main/java/com/planner/spoon/SpoonShopItem.java', 'utf8')
  const sold = [...server.matchAll(/^ {4}([A-Z_]+)\(\d+, Slot\.([A-Z]+)\)/gm)].filter(([, , slot]) => slot !== 'NONE')
  assert.deepEqual(sold.map(([, item]) => item).sort(), [...GLASSES, ...DECOR, ...FURNITURE].sort())
  for (const [, item, slot] of sold) {
    if (slot === 'BODY') continue
    const list = { FACE: GLASSES, FLOOR: BESIDE, BASE: FURNITURE }[slot]!
    assert.ok(list.includes(item), `${item}의 자리`)
    assert.ok(existsSync(`src/assets/goods/${item.toLowerCase().replaceAll('_', '-')}.webp`), item)
  }
})
