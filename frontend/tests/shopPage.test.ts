import assert from 'node:assert/strict'
import { existsSync, readFileSync } from 'node:fs'
import { after, test } from 'node:test'
import { act, createElement } from 'react'
import { Window, type HTMLButtonElement } from 'happy-dom'
import { createServer } from 'vite'
import type { KokedamaView, Shop } from '../src/types.ts'

const win = new Window({ url: 'http://localhost/' })
const doc = win.document
Object.assign(globalThis, { window: win, document: doc, IS_REACT_ACT_ENVIRONMENT: true })
const { createRoot } = await import('react-dom/client')
const vite = await createServer({ configFile: false, server: { middlewareMode: true, hmr: false, watch: null } })
const { default: ShopPage } = await vite.ssrLoadModule('/src/ShopPage.tsx')
const { ANIMALS, BESIDE, DECOR, FURNITURE, GLASSES } = await vite.ssrLoadModule('/src/kokedamaNames.ts') as Record<string, string[]>
const root = createRoot(doc.body.appendChild(doc.createElement('div')))
after(async () => {
  await act(async () => root.unmount())
  await vite.close()
  await win.happyDOM.close()
})

const growth: Shop['spoons']['growth'] = {
  achievements: [], dailySprouts: 450, achievementSprouts: 0,
  activity: 10, target: 10, pendingTarget: null, activatesOn: null, mode: 'STEADY', pendingMode: null, checkedIn: false,
  projectedSprouts: 100, sprouts: 450, hydration: 70, balancedDays: 3, streak: 2, weekDays: 3, monthDays: 3,
}
const basic = { locked: false, requiredStage: 'EARLY' as const }
const shop = (balance: number, water: number): Shop => ({
  spoons: { balance, marketUnlocked: true, enrolled: true, growth },
  products: [{ ...basic, item: 'FLOWER_SEED', price: 12, owned: water, complete: false }, { locked: true, requiredStage: 'MIDDLE', item: 'NUTRIENT', price: 20, owned: 0, complete: false },
    { ...basic, item: 'RIBBON', price: 30, owned: 0, complete: true }],
})

const view = (accessories: KokedamaView['accessories']): KokedamaView => ({
  month: '2026-12', stage: 'MIDDLE', waterUsed: 3, waterLeft: 0, color: 'GREEN', ownedColors: ['GREEN'], nutrientLeft: 0, accessories,
})

test('살 수 있는 물건만 살 수 있고, 답을 못 받은 구매는 같은 번호로 다시 보내며, 산 액세서리는 그 자리에서 단다', async t => {
  const sent: { item: string; requestId: string }[] = []
  const worn: unknown[] = []
  let fail = true
  let mine = view([{ item: 'RIBBON', attached: false }])
  // 확인 창을 막는 브라우저에서도 살 수 있어야 해요.
  Object.assign(win, { confirm: () => false })
  const press = (text: string) => act(async () => [...doc.querySelectorAll<HTMLButtonElement>('button')].find(b => b.textContent === text)!.click())
  t.mock.method(globalThis, 'fetch', async (url: string, init: RequestInit) => {
    if (url === '/api/kokedama/accessory') {
      const body = JSON.parse(String(init.body))
      worn.push(body)
      mine = view([{ item: 'RIBBON', attached: body.attached }])
      return Response.json(mine)
    }
    if (url === '/api/kokedama') return Response.json(mine)
    if (init.method === 'GET') return Response.json(shop(19, 0))
    sent.push(JSON.parse(String(init.body)))
    if (fail) throw new TypeError('network')
    return Response.json(shop(7, 1))
  })
  const balances: number[] = []
  await act(async () => root.render(createElement(ShopPage, {
    onBack() {}, onOpenKokedama() {}, onSpoonsChange: (spoons: Shop['spoons']) => balances.push(spoons.balance),
  })))
  const pick = (name: string) => act(async () => doc.querySelector<HTMLButtonElement>(`button[aria-label="${name} 설명 보기"]`)!.click())
  const buy = () => [...doc.querySelectorAll<HTMLButtonElement>('.shop-buy')][0]
  assert.match(doc.querySelector('.shop-detail')!.textContent, /입혀 봐요/, '처음에는 고른 물건이 없다')
  await pick('영양제')
  assert.equal(buy().textContent, '20이슬에 사기')
  assert.equal(buy().disabled, true)
  assert.match(doc.body.textContent, /학생 단계에서 열려요./)
  const storage = () => act(async () => doc.querySelector<HTMLButtonElement>('.shop-storage-button')!.click())
  assert.equal(doc.querySelector('[aria-labelledby=shop-owned-title]'), null, '보관함은 아이콘을 눌러야 열린다')
  await storage()
  assert.match(doc.body.textContent, /쓰지 않은 물건이 없어요/)
  await storage()

  const tab = (name: string) => act(async () => [...doc.querySelectorAll<HTMLButtonElement>('.shop-tabs button')].find(b => b.textContent === name)!.click())
  const cards = () => [...doc.querySelectorAll('.shop-card')].map(card => card.getAttribute('data-item'))
  assert.deepEqual(cards(), ['FLOWER_SEED', 'NUTRIENT', 'RIBBON'], '처음에는 모두 보인다')
  await tab('장식')
  assert.deepEqual(cards(), ['RIBBON'])
  assert.equal(doc.querySelector('.shop-tabs [aria-pressed=true]')!.textContent, '장식')
  await tab('돌보기')
  assert.deepEqual(cards(), ['FLOWER_SEED', 'NUTRIENT'])
  const spoonHelp = doc.querySelector('button[aria-label="이슬 설명"]')!
  assert.match(doc.getElementById(spoonHelp.getAttribute('aria-controls')!)!.textContent, /쓰는 중이어도 매월 1일에 사라져요/, '스푼 설명은 ? 안에 들어 있다')
  await pick('랜덤 꽃씨')
  assert.equal(doc.querySelector('[data-item=WATER]'), null)
  await act(async () => buy().click())
  await tab('전체')
  assert.equal(doc.querySelector('.ask'), null, '책갈피를 바꾸면 묻던 것을 접는다')

  await act(async () => buy().click())
  assert.match(doc.querySelector('.ask')!.textContent, /12이슬에 살까요/)
  await press('취소')
  assert.equal(sent.length, 0, '취소하면 보내지 않는다')
  await act(async () => buy().click())
  await press('사기')
  assert.ok(doc.querySelector('[role=alert]')!.textContent)
  fail = false
  await act(async () => buy().click())
  await press('사기')
  assert.equal(sent.length, 2)
  assert.deepEqual(sent[0], sent[1])
  assert.equal(doc.querySelector('[role=alert]'), null)
  await storage()
  assert.match(doc.querySelector('[aria-labelledby=shop-owned-title]')!.textContent, /랜덤 꽃씨1개/)
  assert.deepEqual(balances, [7])
  assert.equal(buy().disabled, true)

  await pick('리본')
  assert.equal(buy(), undefined)
  await press('바로 달기')
  assert.deepEqual(worn, [{ item: 'RIBBON', attached: true }])
  assert.match(doc.querySelector('[role=status]')!.textContent, /리본: 달았어요/)
  assert.match(doc.querySelector('[data-item=RIBBON]')!.textContent, /달았어요/)
  await press('떼기')
  assert.deepEqual(worn.pop(), { item: 'RIBBON', attached: false })
})

test('고른 물건을 내 이끼풀에 입혀 보고, 옆 장식이 꽉 차 있으면 오른쪽 것을 바꿔 단다', async t => {
  const items = [...DECOR, ...GLASSES]
  const bought = ['BEE', 'PIG', 'RABBIT', 'STAR_GLASSES']
  let mine = view([{ item: 'STAR_GLASSES', attached: true }, { item: 'BEE', attached: true }, { item: 'PIG', attached: true }, { item: 'RABBIT', attached: false }])
  const worn: { item: string; attached: boolean }[] = []
  t.mock.method(globalThis, 'fetch', async (url: string, init: RequestInit) => {
    if (url === '/api/kokedama/accessory') {
      const body = JSON.parse(String(init.body))
      worn.push(body)
      mine = { ...mine, accessories: mine.accessories.map(each => each.item === body.item ? body : each) }
    }
    if (url.startsWith('/api/kokedama')) return Response.json(mine)
    return Response.json({ ...shop(100, 0), products: items.map(item => ({ item, price: 30, owned: 0, complete: bought.includes(item) })) })
  })
  await act(async () => root.render(createElement(ShopPage, { key: 'fit', onBack() {}, onOpenKokedama() {}, onSpoonsChange() {} })))
  const cards = () => [...doc.querySelectorAll('.shop-card')].map(card => card.getAttribute('data-item'))
  const picture = () => doc.querySelector('.shop-stage svg[role=img]')!.getAttribute('aria-label')!
  const pick = (item: string) => act(async () => doc.querySelector<HTMLButtonElement>(`[data-item=${item}] .shop-photo`)!.click())
  assert.deepEqual(cards(), items, '전체는 책장을 넘기지 않고 모두 붙인다')
  assert.match(picture(), /별 안경, 꿀벌, 돼지 장식/, '지금 단 모습이 보인다')

  await act(async () => doc.querySelector<HTMLButtonElement>('[data-tab=DECOR]')!.click())
  await act(async () => [...doc.querySelectorAll<HTMLButtonElement>('.shop-kinds button')].find(b => b.textContent.startsWith('동물'))!.click())
  assert.deepEqual(cards(), DECOR.filter(item => ANIMALS.includes(item)))
  await pick('PANDA')
  assert.match(picture(), /꿀벌, 판다 장식/, '옆이 꽉 차 있으면 오른쪽의 돼지 대신 놓아 본다')
  assert.match(doc.querySelector('[data-item=PANDA]')!.textContent, /입어 보는 중/)
  assert.equal(doc.querySelectorAll('.shop-worn li[data-new]').length, 1)
  await act(async () => [...doc.querySelectorAll<HTMLButtonElement>('button')].find(b => b.textContent === '내려놓기')!.click())
  assert.match(picture(), /꿀벌, 돼지 장식/)

  await pick('RABBIT')
  await act(async () => [...doc.querySelectorAll<HTMLButtonElement>('button')].find(b => b.textContent === '바로 달기')!.click())
  assert.deepEqual(worn, [{ item: 'PIG', attached: false }, { item: 'RABBIT', attached: true }], '돼지를 먼저 떼고 토끼를 단다')
  assert.match(picture(), /꿀벌, 토끼 장식/)

  await act(async () => doc.querySelector<HTMLButtonElement>('[data-tab=GLASSES]')!.click())
  assert.deepEqual(cards(), GLASSES)
  await pick('HEART_GLASSES')
  assert.doesNotMatch(picture(), /별 안경/, '안경은 하나만 쓴다')
})

test('테스트용 무한 이슬이면 잔액 없이도 상점 물건을 사고 ∞로 보여 준다', async t => {
  const sent: unknown[] = []
  const unlimitedShop = (owned = 0): Shop => ({
    spoons: { balance: 0, marketUnlocked: true, enrolled: true, growth, unlimited: true },
    products: [{ ...basic, item: 'FLOWER_SEED', price: 50, owned, complete: false }],
  })
  t.mock.method(globalThis, 'fetch', async (url: string, init: RequestInit) => {
    if (init.method === 'POST') {
      sent.push(JSON.parse(String(init.body)))
      return Response.json(unlimitedShop(1))
    }
    if (url === '/api/spoons/shop') return Response.json(unlimitedShop())
    return Response.json(view([]))
  })
  await act(async () => root.render(createElement(ShopPage, {
    key: 'unlimited', onBack() {}, onOpenKokedama() {}, onSpoonsChange() {},
  })))
  assert.match(doc.querySelector('.shop-balance')!.textContent!, /∞/)
  assert.doesNotMatch(doc.body.textContent!, /모자라요/)
  await act(async () => doc.querySelector<HTMLButtonElement>('[data-item=FLOWER_SEED] .shop-photo')!.click())
  const buy = doc.querySelector<HTMLButtonElement>('.shop-buy')!
  assert.equal(buy.disabled, false)
  assert.equal(buy.textContent, '50이슬에 사기')
  await act(async () => buy.click())
  await act(async () => [...doc.querySelectorAll<HTMLButtonElement>('button')].find(b => b.textContent === '사기')!.click())
  assert.equal(sent.length, 1)
  assert.match(doc.querySelector('.shop-balance')!.textContent!, /∞/)
})

// 서버가 파는 물건과 화면의 이름·종류·그림이 어긋나면 상점에 빈 칸이 생겨요.
test('서버의 모든 액세서리에 종류와 그림이 있다', () => {
  const server = readFileSync('../src/main/java/com/planner/spoon/SpoonShopItem.java', 'utf8')
  const sold = [...server.matchAll(/^ {4}([A-Z_]+)\(Slot\.([A-Z]+)\)/gm)].filter(([, , slot]) => slot !== 'NONE')
  assert.deepEqual(sold.map(([, item]) => item).sort(), [...GLASSES, ...DECOR, ...FURNITURE].sort())
  for (const [, item, slot] of sold) {
    if (slot === 'BODY') continue
    const list = { FACE: GLASSES, FLOOR: BESIDE, BASE: FURNITURE }[slot]!
    assert.ok(list.includes(item), `${item}의 자리`)
    assert.ok(existsSync(`src/assets/goods/${item.toLowerCase().replaceAll('_', '-')}.webp`), item)
  }
})

test('첫 이슬을 얻기 전에도 상품과 이슬 획득 방법이 보인다', async t => {
  const data = shop(0, 0)
  data.spoons.marketUnlocked = false
  t.mock.method(globalThis, 'fetch', async (url: string) => Response.json(url === '/api/spoons/shop' ? data : view([])))
  await act(async () => root.render(createElement(ShopPage, { key: 'first', onBack() {}, onSpoonsChange() {} })))
  assert.ok(doc.querySelector('[data-item=RIBBON]'))
  assert.match(doc.body.textContent, /3일 연속 균형/)
  assert.match(doc.querySelector('header')!.textContent, /0 이슬/)
})
