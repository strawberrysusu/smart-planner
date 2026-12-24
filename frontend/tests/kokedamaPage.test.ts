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
    month: '2026-12', stage: 'EARLY', waterUsed: 0, waterLeft: 0, color: 'GREEN',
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
  await act(async () => root.render(createElement(KokedamaPage, { onBack() {}, onOpenShop() {}, health: { tone: 'balanced' }, spoons: { marketUnlocked: true, balance: 0, growth: { sprouts: 450, target: 20, activity: 20 } } })))
  assert.match(doc.body.textContent, /450 \/ 700/)
  assert.match(doc.querySelector('.weekly-balance')!.textContent, /최대 \+100/)
  assert.equal(doc.querySelector('.weekly-balance')!.getAttribute('data-zone'), 'balanced')
  const help = doc.querySelector<HTMLButtonElement>('button[aria-label="자라는 단계 설명"]')!
  await act(async () => help.click())
  assert.equal(help.getAttribute('aria-expanded'), 'true', '? 를 누르면 단계 설명이 열린다')
  assert.deepEqual([...doc.querySelectorAll('.kokedama-help-row strong')].map(each => each.textContent), ['아이', '학생', '성인'])
  await act(async () => help.click())
  assert.equal(help.getAttribute('aria-expanded'), 'false')
  const shelf = doc.querySelector<HTMLDialogElement>('[aria-labelledby=kokedama-shelf-title]')!
  assert.equal(shelf.open, false, '선반은 아이콘을 눌러야 열린다')
  await click(b => b.getAttribute('aria-label') === '선반')
  assert.equal(shelf.open, true)
  assert.match(shelf.textContent, /2026년 11월/)
  assert.equal(shelf.querySelector('svg')!.getAttribute('aria-label'), '성인 단계, 청록 색 이끼풀, 작은 집 장식')
  assert.equal(shelf.querySelectorAll('svg')[1].getAttribute('aria-label'), '아이 단계, 분홍 색 이끼풀, 장미')
  assert.equal(shelf.querySelectorAll('svg')[1].querySelectorAll('image').length, 3, '꽃은 몸 뒤와 앞에 한 장씩 놓인다')
  assert.equal(shelf.querySelectorAll('svg')[0].querySelectorAll('image').length, 2, '꽃이 없으면 몸과 옆에 놓은 집만 그린다')
  assert.equal(shelf.querySelectorAll('svg')[2].getAttribute('aria-label'), '아무것도 하지 않은 달의 잠든 이끼풀')
  await click(b => b.getAttribute('aria-label') === '2026년 11월, 성인 단계, 청록 색 이끼풀, 작은 집 장식 크게 보기')
  assert.equal(shelf.querySelector('h2')!.textContent, '2026년 11월')
  assert.equal(shelf.querySelectorAll('svg').length, 1, '고른 이끼풀 하나만 크게 보인다')
  await click(b => b.textContent === '선반')
  assert.equal(shelf.querySelectorAll('svg').length, 3)
  await click(b => b.textContent === '닫기')
  assert.equal(shelf.open, false)

  t.mock.method(globalThis, 'fetch', async () => Response.json({ message: '실패' }, { status: 400 }), { times: 1 })
  await click(b => b.textContent.startsWith('체크인'))
  assert.equal(doc.querySelector('.moss-basin'), null)
  answer({ stage: 'EARLY', waterUsed: 1, waterLeft: 0 })
  await click(b => b.textContent.startsWith('체크인'))
  assert.deepEqual(sent.pop(), ['/api/kokedama/water', { waterUsed: 0 }])
  assert.ok(doc.querySelector('.kokedama-stage .moss-basin'))
  assert.match(doc.querySelector('[role=status]')!.textContent, /물을 줬어요/)
  assert.match(doc.querySelector('svg[role=img]')!.getAttribute('aria-label')!, /아이 단계, 초록/)
  assert.equal([...doc.querySelectorAll<HTMLButtonElement>('button')].find(b => b.textContent.startsWith('물을 줬어요'))!.disabled, true)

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
  assert.equal(doc.querySelector('.kokedama-drops'), null)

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
  assert.match(doc.querySelector('.kokedama-shelf-big')!.textContent!, /성인 단계, 청록 색 이끼풀, 작은 집 장식/)
  await act(async () => doc.querySelector<HTMLButtonElement>('.back-link')!.click())
  assert.equal(closed, true)
})

test('이끼풀 머리말은 뒤로 가기·제목·보유 이슬과 이끼풀/상점/진열장 순서의 글자 단추를 보여 준다', async t => {
  const view: KokedamaView = {
    month: '2026-12', stage: 'EARLY', waterUsed: 0, waterLeft: 0, color: 'GREEN',
    ownedColors: ['GREEN'], nutrientLeft: 0, accessories: [],
  }
  t.mock.method(globalThis, 'fetch', async (url: string) => Response.json(url.endsWith('/shelf') ? [] : view))
  const opened: string[] = []
  await act(async () => root.render(null))
  await act(async () => root.render(createElement(KokedamaPage, {
    onBack() {}, onOpenShop() { opened.push('shop') }, onOpenShowcase() { opened.push('showcase') },
    spoons: { marketUnlocked: true, balance: 12, earnedThisWeek: 0, weeklyLimit: 50, earnedThisMonth: 12, monthlyLimit: 200 },
  })))
  const header = doc.querySelector('header')!
  assert.ok(header.querySelector('.back-link'))
  assert.equal(header.querySelector('h1')!.textContent, '이끼풀')
  const nav = [...header.querySelectorAll<HTMLButtonElement>('nav button')]
  assert.deepEqual(nav.map(button => button.textContent), ['이끼풀', '상점', '진열장'])
  assert.ok(nav.every(button => button.querySelector('svg')), '글자와 함께 아이콘을 보여 준다')
  assert.equal(nav[0].getAttribute('aria-current'), 'page')
  assert.doesNotMatch(header.textContent!, /이슬/)
  await act(async () => nav[1].click())
  await act(async () => nav[2].click())
  assert.deepEqual(opened, ['shop', 'showcase'])
  await act(async () => root.render(null))
  await act(async () => root.render(createElement(ShowcasePage, {
    onBack() {}, onOpenKokedama() { opened.push('kokedama') }, onOpenShop() { opened.push('shop2') },
    spoons: { marketUnlocked: true, balance: 4, earnedThisWeek: 0, weeklyLimit: 50, earnedThisMonth: 4, monthlyLimit: 200 },
  })))
  const showcaseNav = [...doc.querySelectorAll<HTMLButtonElement>('nav button')]
  assert.deepEqual(showcaseNav.map(button => button.textContent), ['이끼풀', '상점', '진열장'])
  assert.equal(showcaseNav[2].getAttribute('aria-current'), 'page')
  assert.match(doc.querySelector('header')!.textContent!, /4 이슬/)
  await act(async () => showcaseNav[0].click())
  await act(async () => showcaseNav[1].click())
  assert.deepEqual(opened, ['shop', 'showcase', 'kokedama', 'shop2'])
  await act(async () => root.render(null))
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
  const sleeping = home.querySelector('svg[aria-label="잠자는 중"]')
  assert.ok(sleeping, '잠든 이끼풀 그림의 설명')
  assert.match(sleeping.querySelector('image')!.getAttribute('href')!, /resting/)
  assert.match(home.textContent, /잠자는 중/)
  assert.match(doc.body.textContent, /체크인하면 무료로/)
  const tap = home.querySelector('button')!
  await act(async () => tap.click())
  assert.ok(home.querySelector('image[href*="early-pink"]'))
  assert.match(tap.textContent, /눌러서 흔들기/)
  await act(async () => tap.click())
  assert.equal(home.querySelector('.kokedama-reaction')?.textContent, '♥')
  const [flex, squeeze] = doc.querySelectorAll<HTMLButtonElement>('.kokedama-play button')
  await act(async () => flex.click())
  assert.equal(home.querySelectorAll('.moss-arm').length, 2)
  assert.equal(home.querySelectorAll('.moss-squint').length, 2)
  assert.ok(home.querySelector('pattern image[href*="early-pink"]'))
  assert.equal(home.querySelector('.moss-arm')?.getAttribute('fill'), `url(#${home.querySelector('pattern')!.id})`)
  await act(async () => tap.click())
  await act(async () => squeeze.click())
  assert.ok(home.querySelector('.moss-squeeze'))
  assert.ok(home.querySelector('.moss-ripple'))
  await act(async () => tap.click())
  assert.equal(doc.querySelectorAll('.kokedama-play button').length, 2)

})

test('상단 팝업에서 이끼풀과 장식만 흔들고 동작 줄이기나 닫기에 맞춰 멈춘다', async t => {
  const { default: Popup } = await vite.ssrLoadModule('/src/SpoonPopupKokedama.tsx')
  const view: KokedamaView = {
    month: '2026-12', stage: 'LATE', waterUsed: 0, waterLeft: 0, color: 'GREEN',
    ownedColors: ['GREEN'], nutrientLeft: 0, accessories: [
      { item: 'BELL', attached: true }, { item: 'TEACUP', attached: true },
    ],
  }
  t.mock.method(globalThis, 'fetch', async () => Response.json(view))
  const motion = win.matchMedia('(prefers-reduced-motion: reduce)')
  t.mock.method(win, 'matchMedia', () => motion)
  let next: ((now: number) => void) | undefined
  t.mock.method(win, 'requestAnimationFrame', (callback: ((now: number) => void)) => { next = callback; return 1 })
  t.mock.method(win, 'cancelAnimationFrame', () => { next = undefined })
  function advance(now: number) {
    assert.ok(next)
    const callback = next
    next = undefined
    callback(now)
  }
  const open = () => act(async () => root.render(createElement(Popup, { onOpen() {}, onOpenRewardSettings() {} })))
  await open()
  const figure = doc.querySelector('.spoon-popup-kokedama svg[role="img"]')!
  const body = figure.querySelector('image[href*="late-green"]')!.parentElement!
  assert.ok(body.children.length > 1)
  assert.equal(body.querySelector('image[href*="teacup"]'), null)
  assert.ok(figure.querySelector('image[href*="teacup"]'))
  advance(0)
  advance(600)
  assert.match(body.getAttribute('transform')!, /rotate\([1-4]\./)
  advance(1700)
  assert.match(body.getAttribute('transform')!, /rotate\(-/)
  const reduce = (value: boolean) => {
    Object.defineProperty(motion, 'matches', { configurable: true, value })
    motion.dispatchEvent(new win.Event('change'))
  }
  reduce(true)
  assert.equal(body.hasAttribute('transform'), false)
  assert.equal(next, undefined)
  reduce(false)
  assert.ok(next)
  await act(async () => root.render(null))
  assert.equal(next, undefined)
  view.waterUsed = 0
  view.stage = 'EARLY'
  view.accessories = []
  await open()
  assert.ok(doc.querySelector('.spoon-popup-kokedama image[href*="resting"]'))
  assert.equal(next, undefined)
  const tap = doc.querySelector<HTMLButtonElement>('.spoon-popup-kokedama figure button')!
  assert.equal(tap.textContent?.trim(), '눌러서 깨우기')
  await act(async () => tap.click())
  const awake = doc.querySelector('.spoon-popup-kokedama image[href*="early-green"]')!.parentElement!
  assert.match(tap.textContent, /눌러서 흔들기/)
  advance(2000)
  advance(2210)
  assert.match(awake.getAttribute('transform')!, /translate\(0 -24\)/)
  advance(2500)
  await act(async () => tap.click())
  advance(2600)
  advance(2740)
  assert.match(awake.getAttribute('transform')!, /rotate\([7-9]/)
  await act(async () => tap.click())
  advance(2800)
  advance(2950)
  assert.match(awake.getAttribute('transform')!, /rotate\(-/)
  reduce(true)
  await act(async () => tap.click())
  assert.equal(next, undefined)
  assert.equal(awake.hasAttribute('transform'), false)
  await act(async () => root.render(null))
  await open()
  assert.ok(doc.querySelector('.spoon-popup-kokedama image[href*="resting"]'))
  await act(async () => root.render(null))
})

test('첫날 체크인은 무료로 물을 주고 상점은 보여 주고 이슬은 숨긴다', async t => {
  const { default: Popup } = await vite.ssrLoadModule('/src/SpoonPopupKokedama.tsx')
  const view = { month: '2026-12', stage: 'EARLY', waterUsed: 0, color: 'GREEN', accessories: [] }
  t.mock.method(globalThis, 'fetch', async (url: string, init: RequestInit) => {
    if (init.method === 'GET') return Response.json(view)
    assert.equal(url, '/api/kokedama/water')
    return Response.json({ ...view, waterUsed: 1 })
  })
  const status = { marketUnlocked: false, growth: { target: 20, mode: 'STEADY', sprouts: 0 } }
  await act(async () => root.render(createElement(Popup, { status, onChange() {} })))
  assert.match(doc.body.textContent, /상점/)
  assert.doesNotMatch(doc.body.textContent, /이슬/)
  await act(async () => [...doc.querySelectorAll<HTMLButtonElement>('button')].find(b => b.textContent.startsWith('체크인'))!.click())
  assert.ok(doc.querySelector('.moss-basin'))
  assert.match(doc.body.textContent, /물을 줬어요/)
  await act(async () => root.render(null))
})

test('오늘의 균형은 구입한 색과 장식을 유지한 채 몸에만 표시한다', async () => {
  const { dailyHealth } = await vite.ssrLoadModule('/src/kokedamaHealth.ts')
  const { default: Moss } = await vite.ssrLoadModule('/src/Kokedama.tsx')
  const health = (activity: number) => dailyHealth({ target: 100, activity })
  assert.deepEqual([64, 65, 74, 75, 125, 126, 135, 136].map(n => health(n).tone),
    ['rest', 'light', 'light', 'balanced', 'balanced', 'full', 'full', 'excess'])
  await act(async () => root.render(createElement(Moss, {
    stage: 'LATE', color: 'PINK', accessories: ['TEACUP'], flower: 'ROSE', label: '', health: health(85),
  })))
  const body = doc.querySelector('[data-health="balanced"]')!
  assert.ok(body.querySelector('image[href*="late-pink"]'))
  assert.ok(body.querySelector('image[href*="late-green"][mask]'))
  assert.equal(body.querySelector('image[clip-path]'), null)
  assert.equal(body.querySelector('image[href*="teacup"], image[href*="rose"]'), null)
  assert.ok(doc.querySelector('image[href*="teacup"]'))
  await act(async () => root.render(null))
})

test('물에 담글 때 화분이 있어도 그림 크기와 이끼풀 위치 기준은 유지한다', async () => {
  const { default: Moss } = await vite.ssrLoadModule('/src/Kokedama.tsx')
  const draw = (care?: 'dip') => act(async () => root.render(createElement(Moss, {
    stage: 'LATE', color: 'GREEN', accessories: ['TEACUP'], label: '', care,
  })))
  await draw()
  const frame = () => ['svg', 'svg > g'].map(selector => {
    const element = doc.querySelector(selector)!
    return element.getAttribute('viewBox') ?? element.getAttribute('transform')
  })
  const before = frame()
  await draw('dip')
  assert.deepEqual(frame(), before)
  assert.equal(doc.querySelectorAll('g.moss-dip-base').length, 2)
  assert.ok(doc.querySelector('.moss-basin .moss-tide'))
  assert.equal(doc.querySelectorAll('.moss-absorb .moss-relaxed-eyes').length, 2)
  assert.equal(doc.querySelectorAll('.moss-absorb .moss-sip').length, 2)
  await draw()
  assert.equal(doc.querySelectorAll('.moss-basin, .moss-absorb').length, 0)
  await act(async () => root.render(null))
})

test('다음 주 페이스를 저장하면 적용 날짜를 표시한다', async t => {
  const { default: Bar } = await vite.ssrLoadModule('/src/SpoonStatusBar.tsx')
  const growth = { activity: 10, target: 10, sprouts: 450, weekDays: 3, monthDays: 7, streak: 3 }
  const status = { balance: 15, growth }
  const pending = { ...status, growth: { ...growth, pendingMode: 'LIGHT', activatesOn: '2026-12-14' } }
  let saved = null
  t.mock.method(globalThis, 'fetch', async (url: string, init: RequestInit) => {
    assert.equal(url, '/api/spoons/target')
    assert.equal(init.method, 'POST')
    assert.deepEqual(JSON.parse(String(init.body)), { mode: 'LIGHT', when: 'NEXT_WEEK' })
    return Response.json(pending)
  })
  const onChange = (value: unknown) => { saved = value }
  await act(async () => root.render(createElement(Bar, { status, onChange })))
  assert.match(doc.body.textContent, /새싹 450/)
  assert.doesNotMatch(doc.body.textContent, /이슬/)
  assert.equal(doc.querySelector('input'), null)
  const choose = async (label: string) => act(async () => [...doc.querySelectorAll<HTMLButtonElement>('details button')].find(b => b.textContent === label)!.click())
  assert.match(doc.body.textContent, /내일부터/)
  await choose('다음 주')
  await choose('가볍게월요일부터')
  assert.deepEqual(saved, pending)
  await act(async () => root.render(createElement(Bar, { status: pending, onChange })))
  assert.equal(doc.querySelector('input'), null)
  assert.match(doc.body.textContent, /2026-12-14부터 가볍게/)
  assert.equal(doc.querySelector('details button'), null)

})

test('지난달 기록이 없어도 선반과 진열장에 업적을 보여 주고 진열장에만 이슬을 표시한다', async t => {
  const growth = {
    activity: 8, target: 10, projectedSprouts: 80, dailySprouts: 300, achievementSprouts: 15, sprouts: 315,
    achievements: [
      { id: 'FIRST_EVENT', progress: 1, goal: 1, reward: 15 },
      { id: 'TEAM', progress: 0, goal: 1, reward: 20 },
      { id: 'STREAK', progress: 2, goal: 3, reward: 25 },
      { id: 'WEEK', progress: 3, goal: 5, reward: 40 },
      { id: 'HALF_MONTH', progress: 3, goal: 15, reward: 75 },
    ],
  }
  t.mock.method(globalThis, 'fetch', async (url: string) => Response.json(url.endsWith('/shelf') ? [] : {
    month: '2026-12', stage: 'EARLY', waterUsed: 0, waterLeft: 0, color: 'GREEN', ownedColors: ['GREEN'], accessories: [],
  }))
  const props = { spoons: { marketUnlocked: true, balance: 0, growth }, onBack() {} }
  for (const page of [ShowcasePage, KokedamaPage]) {
    await act(async () => root.render(createElement(page, props)))
    if (page === KokedamaPage) {
      await act(async () => doc.querySelector<HTMLButtonElement>('button[aria-label="선반"]')!.click())
      assert.ok(doc.querySelector('dialog[open] .sprout-panel'))
    }
    const panel = doc.querySelector('.sprout-panel')!
    const history = doc.querySelector('.past-kokedamas')!
    assert.equal(history.querySelector('h3')!.textContent, '지난 이끼풀')
    assert.match(history.textContent, /매월 말.*여기에 표시돼요/)
    assert.ok(history.compareDocumentPosition(panel) & win.Node.DOCUMENT_POSITION_FOLLOWING)
    assert.doesNotMatch(panel.textContent, /새싹/)
    assert.equal(panel.textContent.includes('이슬 모으기'), page === ShowcasePage)
    assert.equal(panel.querySelectorAll('li[data-earned=true]').length, 1)
    assert.equal(panel.querySelectorAll('progress').length, 3)
    assert.match(panel.textContent, /최고 3\/15일/)
  }
})

test('월간 배지에서 조건과 지급액을 확인하고 선반으로 돌아간다', async t => {
  const growth = {
    badgeMonth: '2026-12', achievements: [], sprouts: 0, target: 20, activity: 4,
    badges: [
      { id: 'SEED', tier: 'EASY', progress: 1, goal: 1, reward: 2 },
      { id: 'HONEY', tier: 'MEDIUM', progress: 4, goal: 80, reward: 12 },
      { id: 'COMET', tier: 'HARD', progress: 0, goal: 10, reward: 40 },
    ],
  }
  t.mock.method(globalThis, 'fetch', async (url: string, init: RequestInit) => {
    assert.equal(init.method, 'GET')
    return Response.json(url.endsWith('/shelf') ? [] : {
      month: '2026-12', stage: 'EARLY', waterUsed: 0, waterLeft: 0, color: 'GREEN', ownedColors: ['GREEN'], accessories: [],
    })
  })
  const props = { spoons: { marketUnlocked: true, balance: 2, growth }, onBack() {} }
  await act(async () => root.render(createElement(KokedamaPage, props)))
  const shelf = doc.querySelector<HTMLDialogElement>('.kokedama-shelf-dialog')!
  if (!shelf.open) await act(async () => doc.querySelector<HTMLButtonElement>('button[aria-label="선반"]')!.click())
  const buttons = shelf.querySelectorAll<HTMLButtonElement>('.badge-grid button')
  assert.equal(buttons.length, 3)
  const detail = shelf.querySelector<HTMLDialogElement>('.badge-detail')!
  for (const [i, text] of [/지갑에 지급 완료/, /총 80점/, /10일 연속/].entries()) {
    await act(async () => buttons[i].click())
    assert.ok(detail.open)
    assert.match(detail.textContent, text)
    assert.ok(detail.textContent.includes('+' + growth.badges[i].reward + ' 이슬'))
    await act(async () => detail.querySelector<HTMLButtonElement>('button')!.click())
    assert.ok(!detail.open && shelf.open)
  }
})
