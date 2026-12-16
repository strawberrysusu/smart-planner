import assert from 'node:assert/strict'
import { after, afterEach, test } from 'node:test'
import { Window, type HTMLElement } from 'happy-dom'
import { act, createElement } from 'react'
import { createServer } from 'vite'

const win = new Window({ url: 'http://localhost/' })
const doc = win.document
const originalFetch = globalThis.fetch
Object.assign(globalThis, {
  window: win, document: doc, localStorage: win.localStorage, React: await import('react'), IS_REACT_ACT_ENVIRONMENT: true,
})
const { createRoot } = await import('react-dom/client')
const vite = await createServer({ configFile: false, server: { middlewareMode: true, hmr: false, watch: null } })
const { default: PlannerApp } = await vite.ssrLoadModule('/src/PlannerApp.tsx')
const proof = await vite.ssrLoadModule('/src/settingsProof.ts')
let root: ReturnType<typeof createRoot>

async function verifyAccount() {
  const password = find('.settings-reauth input[type=password]')
  assert.ok(doc.activeElement === password)
  await act(async () => {
    Object.getOwnPropertyDescriptor(win.HTMLInputElement.prototype, 'value')!.set!.call(password, 'sample')
    password.dispatchEvent(new win.InputEvent('input', { bubbles: true }))
  })
  await click(find('.settings-reauth button[type=submit]'))
}

async function render(width: number, onLogout = () => {}) {
  win.happyDOM.setInnerWidth(width)
  globalThis.fetch = async (input, init) => {
    const url = new URL(String(input), win.location.href)
    if (url.pathname === '/api/reauth') {
      if (init?.method === 'GET') return Response.json({ emailAllowed: false, mailAvailable: false })
      assert.deepEqual(JSON.parse(String(init?.body)), { password: 'sample' })
      return Response.json({ token: 'verified', ttlMs: 600000 })
    }
    if (url.pathname === '/api/teams/me') return Response.json({ team: null })
    if (url.pathname === '/api/calendar') {
      return Response.json({ month: url.searchParams.get('month'), labels: [], dayLabels: [], schedules: [] })
    }
    return new Response(null, { status: 404 })
  }
  root = createRoot(doc.body.appendChild(doc.createElement('div')))
  await act(async () => root.render(createElement(PlannerApp, {
    me: { id: 2, nickname: '사용자', email: 'test@example.org', situation: 'STUDENT', useType: 'TEAM' },
    onLogout, onMeChange() {},
  })))
}

afterEach(async () => {
  await act(async () => root.unmount())
  proof.clearSettingsProof()
  globalThis.fetch = originalFetch
  doc.body.replaceChildren()
  win.localStorage.clear()
  win.history.replaceState(null, '', '/')
})
after(async () => { await vite.close(); await win.happyDOM.close() })

function find(selector: string) {
  const element = doc.querySelector<HTMLElement>(selector)
  assert.ok(element, `화면에 ${selector} 요소가 있어야 해요.`)
  return element
}

const blocked = (element: HTMLElement) => element.closest('[inert]') !== null
async function click(element: HTMLElement) {
  await act(async () => { element.click() })
  const deadline = Date.now() + 5000
  while (doc.querySelector('[data-loading-screen]') && Date.now() < deadline) {
    await act(async () => { await new Promise(resolve => setTimeout(resolve, 10)) })
  }
}
const resize = (width: number) => act(async () => { win.happyDOM.setInnerWidth(width) })
const sidebar = 'aside[aria-label="캘린더 및 할 일 사이드바"]'
const moreButton = 'nav[aria-label="더 보기"] button:last-child'

for (const width of [916, 1280]) {
  test(`${width}px: 고정 메뉴를 접을 때만 아이콘 버튼이 활성화되고 숨은 더 보기 버튼은 건너뛴다`, async () => {
    await render(width)
    const toggle = find('header button[aria-label="사이드바 접기"]')
    const icon = find(`${sidebar} button[aria-label="새 일정"]`)
    const more = find(`${sidebar} ${moreButton}`)
    assert.equal(toggle.getAttribute('aria-expanded'), 'true')
    assert.equal(toggle.getAttribute('aria-controls'), 'planner-sidebar')
    assert.equal(blocked(find('#planner-sidebar section[aria-label$="미니 캘린더"]')), false)
    assert.equal(blocked(icon), true)
    assert.equal(blocked(more), false)
    assert.equal(blocked(find(`#planner-drawer ${moreButton}`)), true)
    await click(toggle)
    assert.equal(toggle.getAttribute('aria-label'), '사이드바 펼치기')
    assert.equal(toggle.getAttribute('aria-expanded'), 'false')
    assert.equal(blocked(icon), false)
    assert.equal(blocked(more), true)
    await click(toggle)
    assert.equal(blocked(icon), true)
    assert.equal(blocked(more), false)
  })
}

test('큰 화면에서 916px로 줄이면 왼쪽 달력은 남고 오른쪽 상세는 날짜를 눌러야 열린다', async () => {
  await render(1440)
  const panel = find('button[aria-label="일정 패널 접기"]')
  await resize(1280)
  assert.equal(panel.getAttribute('aria-expanded'), 'true')
  await resize(916)
  assert.equal(panel.getAttribute('aria-expanded'), 'false')
  assert.equal(blocked(find('#planner-sidebar')), false)
  await click(find('main button[aria-pressed="false"][aria-label*="년 "]'))
  assert.equal(panel.getAttribute('aria-expanded'), 'true')
})

test('768~895px 세 줄 메뉴 버튼은 덮어 여는 메뉴를 제어한다. Escape로 닫으면 그 버튼에 초점이 돌아온다', async () => {
  await render(768)
  const toggle = find('header button[aria-label="메뉴 열기"]')
  const more = find(`#planner-drawer ${moreButton}`)
  assert.equal(toggle.getAttribute('aria-expanded'), 'false')
  assert.equal(toggle.getAttribute('aria-controls'), 'planner-drawer')
  assert.equal(blocked(find(`${sidebar} button[aria-label="새 일정"]`)), false)
  await resize(895)
  await click(toggle)
  assert.equal(toggle.getAttribute('aria-label'), '메뉴 닫기')
  assert.equal(toggle.getAttribute('aria-expanded'), 'true')
  assert.equal(blocked(more), false)
  assert.ok(doc.activeElement === find('#planner-drawer button[aria-label="메뉴 닫기"]'))
  await act(async () => { win.dispatchEvent(new win.KeyboardEvent('keydown', { key: 'Escape' })) })
  assert.ok(doc.activeElement === toggle)
  assert.equal(blocked(more), true)
  assert.equal(toggle.getAttribute('aria-expanded'), 'false')

  await click(toggle)
  await resize(896)
  assert.equal(toggle.getAttribute('aria-label'), '사이드바 접기')
  assert.equal(blocked(more), true)
  assert.equal(blocked(find(`${sidebar} ${moreButton}`)), false)
  await resize(768)
  assert.equal(toggle.getAttribute('aria-label'), '메뉴 열기')
  assert.equal(blocked(more), true)
})

test('휴대폰은 닫기와 배경 클릭 후 메뉴 버튼에 초점을 돌려주고, 새 일정을 열면 제목 입력에 둔다', async () => {
  await render(390)
  const opener = find('header button[aria-label="메뉴 열기"]')
  const more = find(`#planner-drawer ${moreButton}`)
  assert.equal(blocked(more), true)
  for (const target of ['#planner-drawer button[aria-label="메뉴 닫기"]', '#planner-drawer']) {
    await click(opener)
    assert.equal(opener.getAttribute('aria-expanded'), 'true')
    assert.equal(blocked(opener), true)
    assert.equal(blocked(find('main')), true)
    assert.equal(blocked(more), false)
    await click(find(target))
    assert.equal(blocked(more), true)
    assert.equal(blocked(opener), false)
    assert.equal(opener.getAttribute('aria-expanded'), 'false')
    assert.ok(doc.activeElement === opener)
  }
  await click(opener)
  const create = [...doc.querySelectorAll<HTMLElement>('#planner-drawer button')].find(b => b.textContent.includes('새 일정'))
  assert.ok(create)
  await click(create)
  assert.equal(blocked(more), true)
  assert.ok(doc.activeElement === find('#event-title'))
})

for (const width of [1280, 916, 390]) {
  test(`${width}px: 새 일정 다음에 월 달력을 놓고 설정은 왼쪽 메뉴, 계정 설정은 사용자 아이콘에서 연다`, async (t) => {
    const logout = t.mock.fn()
    await render(width, logout)
    const menuButton = width === 390 ? find('header button[aria-label="메뉴 열기"]') : null
    if (menuButton) await click(menuButton)
    const menu = find(width === 390 ? '#planner-drawer' : '#planner-sidebar')
    const label = (el: HTMLElement) => el.textContent.replace(/\s+/g, ' ').trim()
    const items = [...menu.querySelectorAll<HTMLElement>('button, a, section[aria-label$="미니 캘린더"]')]
      .filter(el => !el.parentElement?.closest('section[aria-label$="미니 캘린더"]'))
    const start = items.findIndex(el => label(el).endsWith('새 일정'))
    assert.ok(start >= 0)
    assert.match(items[start + 1].getAttribute('aria-label') ?? '', /미니 캘린더$/)
    const expected = ['내 달력', '팀 달력', '목표', '팀 관리', '추천', '설정']
    expected.forEach((name, i) => assert.ok(label(items[start + 2 + i]).endsWith(name), name))
    assert.doesNotMatch(menu.textContent, /이끼풀|상점|면접 연습|단어 학습|자바 체험 학습|로그아웃/)
    if (menuButton) await click(menuButton)

    const profile = find('header button[aria-label="설정 및 프로필"]')
    await click(profile)
    const profileDialog = find('[role="dialog"][aria-label="프로필과 설정"]')
    const openAccount = [...profileDialog.querySelectorAll<HTMLElement>('button')]
      .find(button => label(button).includes('계정 설정'))
    assert.ok(openAccount)
    await click(openAccount)
    assert.equal(doc.querySelector('[role="dialog"][aria-label="계정 및 달력 설정"]'), null)
    await verifyAccount()
    const accountDialog = find('[role="dialog"][aria-label="계정 및 달력 설정"]')
    assert.equal(accountDialog.querySelector('.settings-menu'), null)
    assert.equal(blocked(find('header')), true)
    assert.equal(blocked(find('main')), true)
    assert.equal(doc.activeElement, accountDialog.querySelector('button[aria-label="닫기"]'))
    await click(accountDialog.querySelector<HTMLElement>('button[aria-label="닫기"]')!)

    proof.clearSettingsProof()
    if (menuButton) await click(menuButton)
    const opener = menu.querySelector<HTMLElement>('nav[aria-label="더 보기"] button:last-child')
    assert.ok(opener)
    opener.focus()
    await click(opener)
    const settingsMenu = find('.settings-menu')
    const back = settingsMenu.querySelector<HTMLElement>('.back-link')
    assert.ok(back)
    assert.ok(doc.activeElement === back)
    assert.equal(label(back), '돌아가기')
    assert.equal(back.classList.contains('text-button'), false)
    assert.equal(blocked(find('header')), true)
    assert.equal(blocked(find('main')), true)

    const practice = find('.settings-menu a[href="/java-practice.html"]')
    assert.equal(practice.getAttribute('target'), '_blank')
    assert.equal(practice.getAttribute('rel'), 'noopener noreferrer')
    await click(find('.settings-menu > .settings-row'))
    assert.equal(label(find('.feature-shell h1')), '설정')
    await verifyAccount()
    assert.equal(label(find('.feature-shell h1')), '계정 및 달력 설정')
    assert.equal(label(find('.feature-shell .back-link')), '돌아가기')
    await click(find('.feature-shell .back-link'))
    assert.equal(label(find('.settings-menu h1')), '설정')
    await click(find('.settings-menu nav button'))
    assert.equal(label(find('.feature-shell h1')), '면접 연습')
    const interviewBack = find('.feature-shell .page-head-stack .back-link')
    assert.equal(label(interviewBack), '돌아가기')
    await click(interviewBack)
    assert.ok(find('.settings-menu'))
    const last = find('.settings-menu > button:last-child')
    assert.ok(label(last).endsWith('로그아웃'))
    assert.equal(logout.mock.callCount(), 0)
    await click(last)
    assert.equal(logout.mock.callCount(), 1)
  })
}

for (const name of ['팀 관리', '목표']) {
  test(`${name}에서 돌아가기를 누르면 달력으로 복귀한다`, async () => {
    await render(916)
    const buttons = doc.querySelectorAll<HTMLElement>('#planner-sidebar nav[aria-label="더 보기"] button')
    const opener = [...buttons].find(button => button.textContent.trim().endsWith(name))
    assert.ok(opener)
    await click(opener)
    const back = find('.feature-shell .back-link, .feature-shell .feature-close')
    assert.equal(back.textContent.trim(), '돌아가기')
    await click(back)
    assert.equal(doc.querySelector('.feature-shell'), null)
    assert.equal(blocked(find('main')), false)
  })
}

test('일반 캘린더 탭은 다시 누르거나 할 일에서 돌아올 때도 새로고침하지 않는다', async (t) => {
  const reload = t.mock.method(win.location, 'reload', () => {})
  await render(1280)
  const calendar = 'header button[aria-label="캘린더"]'
  await click(find(calendar))
  assert.equal(reload.mock.callCount(), 0)
  await click(find('header button[aria-label="할 일"]'))
  assert.equal(find(calendar).getAttribute('aria-pressed'), 'false')
  await click(find(calendar))
  assert.equal(find(calendar).getAttribute('aria-pressed'), 'true')
  assert.equal(reload.mock.callCount(), 0)
})

for (const [width, location] of [[1280, '상단'], [390, '모바일 메뉴']] as const) {
  const logoArea = width === 390 ? '#planner-drawer' : 'header'

  test(`${location} 로고를 캘린더에서 누르면 홈으로 한 번만 새로고침한다`, async (t) => {
    const reload = t.mock.method(win.location, 'reload', () => {})
    await render(width)
    assert.equal(find('header button[aria-label="캘린더"]').getAttribute('aria-pressed'), 'true')
    if (width === 390) await click(find('header button[aria-label="메뉴 열기"]'))
    const logo = find(`${logoArea} button[aria-label="펜타스크 홈으로 새로고침"]`)
    assert.equal(blocked(logo), false)
    assert.equal(reload.mock.callCount(), 0)
    await click(logo)
    assert.equal(reload.mock.callCount(), 1)
  })

  test(`${location} 로고로 할 일에서 캘린더로 돌아오면 새로고침 없이 선택한 날짜를 유지한다`, async (t) => {
    const reload = t.mock.method(win.location, 'reload', () => {})
    await render(width)
    const opener = width === 390 ? find('header button[aria-label="메뉴 열기"]') : null
    const selectedDay = 'main button[aria-pressed="true"][aria-label*="년 "]'
    const today = find(selectedDay).getAttribute('aria-label')

    if (opener) await click(opener)
    await click(find(`${opener ? '#planner-drawer' : sidebar} section[aria-label$="미니 캘린더"] button[aria-pressed="false"]`))
    const date = find(selectedDay).getAttribute('aria-label')
    assert.notEqual(date, today)
    await click(find('header button[aria-label="할 일"]'))
    assert.equal(find('header button[aria-label="할 일"]').getAttribute('aria-pressed'), 'true')
    assert.equal(doc.querySelector(selectedDay), null)

    if (opener) await click(opener)
    const logo = find(`${logoArea} button[aria-label="펜타스크 캘린더로 돌아가기"]`)
    assert.equal(blocked(logo), false)
    await click(logo)
    assert.equal(reload.mock.callCount(), 0)
    assert.equal(find('header button[aria-label="캘린더"]').getAttribute('aria-pressed'), 'true')
    assert.equal(find(selectedDay).getAttribute('aria-label'), date)
    if (opener) {
      assert.equal(blocked(find('#planner-drawer')), true)
      assert.equal(blocked(find('main')), false)
      assert.equal(opener.getAttribute('aria-expanded'), 'false')
      assert.ok(doc.activeElement === opener)
    }
  })
}

test('기기에 저장하지 못한 변경이 있으면 홈 새로고침을 취소할 수 있다', async (t) => {
  const reload = t.mock.method(win.location, 'reload', () => {})
  const confirm = t.mock.fn(() => false)
  Object.defineProperty(win, 'confirm', { configurable: true, value: confirm })
  t.after(() => { Reflect.deleteProperty(win, 'confirm') })
  await render(1280)
  await click(find('header button[aria-label="다크 모드로 전환"]'))
  const home = find('header button[aria-label="펜타스크 홈으로 새로고침"]')
  await click(home)
  assert.equal(confirm.mock.callCount(), 1)
  assert.equal(reload.mock.callCount(), 0)
  assert.ok(find('header button[aria-label="라이트 모드로 전환"]'))
  confirm.mock.mockImplementation(() => true)
  await click(home)
  assert.equal(reload.mock.callCount(), 1)
})

for (const width of [390, 916, 1440]) {
  test(`${width}px: 다음 달에서 Today를 누르면 오늘 날짜가 다시 선택된다`, async () => {
    await render(width)
    const today = 'main button[aria-current="date"][aria-pressed="true"]'
    const start = find(today).getAttribute('aria-label')
    const area = width < 768 ? 'main' : 'header'
    await click(find(`${area} button[aria-label="다음 달"]`))
    assert.equal(doc.querySelector(today), null)
    const buttons = [...doc.querySelectorAll<HTMLElement>('header button')].filter(b => b.textContent.trim() === 'Today')
    const button = buttons.find(b => b.classList.contains(width < 768 ? 'md:hidden' : 'md:inline-flex'))
    assert.ok(button)
    await click(button)
    assert.equal(find(today).getAttribute('aria-label'), start)
  })
}

for (const width of [390, 768, 1440]) {
  test(`${width}px: 하나의 월간, 7일 주간, 일간 보기를 전환하고 주 단위로 이동한다`, async () => {
    await render(width)
    const selected = 'main button[aria-current="date"][aria-pressed="true"]'
    assert.equal(doc.querySelectorAll(selected).length, 1)
    const view = find('header button[aria-label="캘린더 보기 방식"]')
    const pick = async (name: string) => {
      await click(view)
      const option = [...doc.querySelectorAll<HTMLElement>('header [role="menuitemradio"]')].find(el => el.textContent.includes(name))
      assert.ok(option)
      await click(option)
    }
    await pick('주간')
    const week = 'main [aria-label="주간 시간표"]'
    const first = find(`${week} button[aria-pressed="true"]`).getAttribute('aria-label')
    assert.equal(doc.querySelectorAll(`${week} button[aria-pressed]`).length, 7)
    const area = width < 768 ? 'main' : 'header'
    await click(find(`${area} button[aria-label="다음 주"]`))
    assert.notEqual(find(`${week} button[aria-pressed="true"]`).getAttribute('aria-label'), first)
    await click(find(`${area} button[aria-label="이전 주"]`))
    assert.equal(find(`${week} button[aria-pressed="true"]`).getAttribute('aria-label'), first)
    await pick('일간')
    assert.equal(doc.querySelector(week), null)
    assert.equal(doc.querySelectorAll(selected).length, 1)
    await pick('월간')
    assert.equal(doc.querySelectorAll(selected).length, 1)
  })
}


test('사용자 아이콘: 취소 시 조회하지 않고, 인증 후 재입장과 만료를 구분한다', async t => {
  await render(1280)
  const requests = t.mock.method(globalThis, 'fetch', globalThis.fetch)
  const reads = () => requests.mock.calls.filter(call => String(call.arguments[0]) === '/api/settings')
  async function open() {
    await click(find('header button[aria-label="설정 및 프로필"]'))
    const button = [...find('[aria-label="프로필과 설정"]').querySelectorAll<HTMLElement>('button')]
      .find(el => el.textContent.includes('계정 설정'))
    assert.ok(button)
    await click(button)
  }
  await open()
  await act(async () => {
    find('.settings-reauth input').dispatchEvent(new win.KeyboardEvent('keydown', { key: 'Escape', bubbles: true }))
  })
  assert.equal(doc.querySelector('.settings-reauth'), null)
  assert.equal(reads().length, 0)
  await open()
  assert.equal(reads().length, 0)
  await verifyAccount()
  assert.equal(reads().length, 1)
  assert.equal(new Headers(reads()[0].arguments[1]?.headers).get('X-Settings-Proof'), 'verified')
  await click(find('[aria-label="계정 및 달력 설정"] button[aria-label="닫기"]'))
  await open()
  assert.equal(doc.querySelector('.settings-reauth'), null)
  assert.equal(reads().length, 2)
  await act(async () => proof.expireSettingsProof())
  assert.ok(find('.settings-reauth input'))
  assert.equal(doc.querySelector('[aria-label="계정 및 달력 설정"]'), null)
  assert.equal(reads().length, 2)
})

test('이끼풀과 상점은 달력에서는 아래쪽 바에, 바가 없는 할 일에서는 왼쪽 메뉴에 있다', async () => {
  await render(1280)
  const bar = () => [...doc.querySelectorAll<HTMLElement>('main article button')].map(b => b.getAttribute('aria-label'))
  const menu = () => find('#planner-sidebar nav[aria-label="더 보기"]').textContent
  assert.deepEqual(bar(), ['상점', '20분 산책 추가 (-1.5)', '이끼풀'])
  assert.match(find('main article').textContent, /0 \/ 10 스푼.*스푼을 모아 이끼풀을 키워보세요!/)
  assert.doesNotMatch(menu(), /이끼풀|상점/)
  await click(find('header button[aria-label="할 일"]'))
  assert.match(menu(), /이끼풀.*상점/)
  await click(find('header button[aria-label="캘린더"]'))
  for (const name of ['상점', '이끼풀']) {
    await click(find(`main article button[aria-label="${name}"]`))
    assert.match(find('.feature-shell').textContent, new RegExp(name))
    await click(find('.feature-shell .back-link, .feature-shell .feature-close'))
    assert.equal(doc.querySelector('.feature-shell'), null)
  }
})
