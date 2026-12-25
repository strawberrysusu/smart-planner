import assert from 'node:assert/strict'
import { after, afterEach, test, type TestContext } from 'node:test'
import { Window, type HTMLElement, type HTMLInputElement } from 'happy-dom'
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
    if (url.pathname === '/api/spoons') return Response.json({ marketUnlocked: false, enrolled: true })
    if (url.pathname === '/api/teams/me') return Response.json({ team: null })
    if (url.pathname === '/api/labels' && init?.method === 'GET') {
      return Response.json({
        labels: [{ id: 7, name: '업무', color: 'blue', dayCount: 0, scheduleCount: 0, spoonReward: 2, spoonMin: 1, spoonMax: 5 }],
        other: { id: -1, name: '기타', color: 'gray', dayCount: 0, spoonReward: 2, spoonMin: 1, spoonMax: 5 },
        limit: 20, nameMax: 10,
      })
    }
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
  const expand = find('button[aria-label="일정 패널 펼치기"]')
  assert.equal(expand.getAttribute('aria-expanded'), 'false')
  await click(expand)
  const panel = find('button[aria-label="일정 패널 접기"]')
  await resize(1280)
  assert.equal(panel.getAttribute('aria-expanded'), 'true')
  await resize(916)
  assert.equal(panel.getAttribute('aria-expanded'), 'false')
  assert.equal(blocked(find('#planner-sidebar')), false)
  await click(find('main button[aria-pressed="false"][aria-label*="년 "]'))
  assert.equal(panel.getAttribute('aria-expanded'), 'true')
})

test('프로필 창은 다른 창처럼 Escape로 닫힌다', async () => {
  await render(1280)
  await click(find('header button[aria-label="설정 및 프로필"]'))
  find('[role="dialog"][aria-label="프로필과 설정"]')
  await act(async () => { win.dispatchEvent(new win.KeyboardEvent('keydown', { key: 'Escape' })) })
  assert.ok(!doc.querySelector('[role="dialog"][aria-label="프로필과 설정"]'))
})

test('768~895px 세 줄 메뉴 버튼은 덮어 여는 메뉴를 제어한다. Escape로 닫으면 그 버튼에 초점이 돌아온다', async () => {
  await render(768)
  const toggle = find('header button[aria-label="메뉴 열기"]')
  const more = find(`#planner-drawer ${moreButton}`)
  assert.equal(toggle.getAttribute('aria-expanded'), 'false')
  assert.equal(toggle.getAttribute('aria-controls'), 'planner-drawer')
  assert.equal(blocked(find(`${sidebar} button[aria-label="새 일정"]`)), false)
  const calendars = '#planner-drawer [role="group"][aria-label="캘린더"]'
  assert.ok(find(calendars).classList.contains('flex-col'))
  await resize(895)
  assert.ok(find(calendars).classList.contains('flex-col'))
  assert.equal(doc.querySelectorAll('#planner-drawer nav[aria-label="더 보기"] button').length, 9)
  assert.ok(find('#planner-sidebar [role="group"][aria-label="캘린더"]').classList.contains('flex-col'))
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

function useTouch(t: TestContext) {
  Object.defineProperty(win.navigator, 'maxTouchPoints', { value: 5, configurable: true })
  t.after(() => { Reflect.deleteProperty(win.navigator, 'maxTouchPoints') })
}

test('휴대폰에서 메뉴를 닫으면 메뉴 버튼에, 새 일정을 열면 입력창 대신 대화상자에 초점을 둔다', async t => {
  useTouch(t)
  await render(390)
  const opener = find('header button[aria-label="메뉴 열기"]')
  const more = find(`#planner-drawer ${moreButton}`)
  assert.equal(blocked(more), true)
  for (const target of ['#planner-drawer button[aria-label="메뉴 닫기"]', '#planner-drawer']) {
    await click(opener)
    assert.equal(opener.getAttribute('aria-expanded'), 'true')
    assert.equal(blocked(opener), true)
    assert.equal(blocked(find('#planner-drawer nav[aria-label="캘린더 보기 방식"]')), false)
    assert.equal(blocked(find('main')), true)
    assert.equal(blocked(more), false)
    await click(find(target))
    assert.equal(blocked(more), true)
    assert.equal(blocked(opener), false)
    assert.equal(opener.getAttribute('aria-expanded'), 'false')
    assert.ok(doc.activeElement === opener)
  }
  assert.equal(doc.querySelector('#planner-drawer .planner-sidebar-create'), null)
  await click(find('main button[aria-label="새 일정"]'))
  assert.equal(blocked(more), true)
  assert.ok(doc.activeElement === find('#event-title').closest('[role=dialog]'))
})

test('휴대폰 새 일정은 한글 조합을 유지하고 완료 키로 저장하지 않고 제목 입력을 끝낸다', async t => {
  useTouch(t)
  await render(390)
  await click(find('main button[aria-label="새 일정"]'))
  const title = find('#event-title')
  assert.equal(title.getAttribute('enterkeyhint'), 'done')
  await act(async () => {
    title.focus()
    Object.getOwnPropertyDescriptor(win.HTMLInputElement.prototype, 'value')!.set!.call(title, '팀 회의')
    title.dispatchEvent(new win.InputEvent('input', { bubbles: true }))
  })
  const enter = (isComposing: boolean, keyCode = 13) => new win.KeyboardEvent('keydown', {
    key: 'Enter', bubbles: true, cancelable: true, isComposing, keyCode,
  })
  const picking = enter(true, 229)
  title.dispatchEvent(picking)
  assert.ok(picking.defaultPrevented)
  assert.ok(doc.activeElement === title)
  for (const isComposing of [true, false]) {
    title.focus()
    const done = enter(isComposing)
    title.dispatchEvent(done)
    assert.ok(done.defaultPrevented, '막지 않으면 폼이 제출되어 일정이 바로 저장된다')
    assert.ok(doc.activeElement !== title)
  }
  assert.equal(doc.querySelector<HTMLInputElement>('#event-title')!.value, '팀 회의')
  title.focus()
  const important = find('#event-title + button[aria-pressed]')
  await click(important)
  assert.equal(important.getAttribute('aria-pressed'), 'true')
  assert.ok(doc.activeElement !== title)
})

for (const [width, opener] of [[1280, '#planner-sidebar .planner-sidebar-create button'], [640, 'main button[aria-label="새 일정"]']] as const) {
test(`PC 새 일정은 창이 ${width}px여도 제목에 자동 초점을 두고 Enter의 기존 동작을 유지한다`, async () => {
  await render(width)
  await click(find(opener))
  const title = find('#event-title')
  assert.ok(doc.activeElement === title)
  assert.equal(title.hasAttribute('enterkeyhint'), false)
  const enter = new win.KeyboardEvent('keydown', { key: 'Enter', bubbles: true, cancelable: true })
  title.dispatchEvent(enter)
  assert.equal(enter.defaultPrevented, false)
})
}

for (const width of [1280, 916, 390]) {
  test(`${width}px: 화면 크기에 맞게 달력을 배치하고 설정은 왼쪽 메뉴, 계정 설정은 사용자 아이콘에서 연다`, async (t) => {
    const logout = t.mock.fn()
    await render(width, logout)
    const menuButton = width === 390 ? find('header button[aria-label="메뉴 열기"]') : null
    if (menuButton) await click(menuButton)
    const menu = find(width === 390 ? '#planner-drawer' : '#planner-sidebar')
    const label = (el: HTMLElement) => {
      const copy = el.cloneNode(true) as HTMLElement
      copy.querySelectorAll('[aria-hidden="true"]').forEach(icon => icon.remove())
      return copy.textContent.replace(/\s+/g, ' ').trim()
    }
    if (menuButton) {
      const rows = menu.querySelectorAll('[role="group"][aria-label="캘린더"] button')
      assert.deepEqual([...rows].map(row => row.getAttribute('aria-pressed')), ['true', 'false'])
      assert.equal(rows[0].lastElementChild?.textContent, 'check')
      assert.equal(rows[1].textContent.includes('check'), false)
    }
    const items = [...menu.querySelectorAll<HTMLElement>('button, a, section[aria-label$="미니 캘린더"]')]
      .filter(el => !el.parentElement?.closest('section[aria-label$="미니 캘린더"]'))
    const start = width === 390 ? items.findIndex(el => label(el).endsWith('스케줄'))
      : items.findIndex(el => label(el).endsWith('새 일정')) + 2
    assert.ok(start >= 0)
    if (menuButton) assert.doesNotMatch(menu.textContent, /새 일정|Today/)
    else assert.match(items[start - 1].getAttribute('aria-label') ?? '', /미니 캘린더$/)
    const expected = width === 390
      ? ['스케줄', '일간', '2일', '3일', '주간', '월간', '사용자', '내 달력', '팀 달력', '할 일', '허브', '이끼풀', '상점', '진열장', '목표', '팀 관리', '추천', '설정']
      : ['내 달력', '팀 달력', '허브', '이끼풀', '상점', '진열장', '목표', '팀 관리', '추천', '설정']
    expected.forEach((name, i) => assert.ok(label(items[start + i]).endsWith(name), name))
    assert.equal(label(items[start + expected.length]), 'Google 캘린더 연결')
    assert.equal(items[start + expected.length + 1].getAttribute('aria-label'), '공휴일 표시')
    assert.equal(items[start + expected.length + 2].getAttribute('aria-label'), '라벨 보기')
    assert.doesNotMatch(menu.textContent, /면접 연습|단어 학습|자바 체험 학습|로그아웃/)

    const profile = find(`${menuButton ? '#planner-drawer' : 'header'} button[aria-label="설정 및 프로필"]`)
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
    assert.ok(accountDialog.querySelector('.settings-account'))
    assert.equal(accountDialog.querySelector('.settings-hero'), null)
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

    if (menuButton) {
      const holidays = find('.settings-menu button[aria-label="공휴일 표시"]')
      const before = holidays.getAttribute('aria-checked')
      await click(holidays)
      assert.notEqual(holidays.getAttribute('aria-checked'), before)
      find('.settings-menu section[aria-label="내 캘린더"]')
      assert.equal(doc.querySelector('.settings-menu section[aria-label="멤버 필터"]'), null)
    }
    assert.ok(!settingsMenu.querySelector('a[href^="/demo"]'))
    const photo = find('.settings-menu button[aria-haspopup="dialog"]')
    await click(photo)
    const editor = find('dialog.photo-editor')
    assert.equal(doc.querySelector('.settings-menu'), null)
    assert.ok(doc.querySelector('.month-cell'))
    const done = [...editor.querySelectorAll<HTMLElement>('button')].find(b => label(b) === '완료')!
    await click(done)
    assert.equal(doc.querySelector('dialog.photo-editor'), null)
    find('.settings-menu')
    const practice = find('.settings-menu a[href="/java-practice.html"]')
    assert.equal(practice.getAttribute('target'), '_blank')
    assert.equal(practice.getAttribute('rel'), 'noopener noreferrer')
    await click(find('.settings-menu > .settings-row'))
    assert.equal(label(find('.feature-shell h1')), '설정')
    await verifyAccount()
    assert.equal(label(find('.feature-shell h1')), '계정 및 달력 설정')
    const accountPage = find('.feature-shell .settings-account')
    assert.equal(label(find('.settings-account .settings-eyebrow')), '계정')
    assert.equal(label(find('.settings-account .settings-lead')), '프로필, 비밀번호, Google 연결, 알림을 관리해요.')
    assert.equal(label(find('.feature-shell .back-link')), '돌아가기')
    assert.ok(accountPage.querySelector('.settings-hero'))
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

    if (opener) {
      await click(find('header button[aria-label*="날짜 이동"]'))
      const selected = find('header dialog [role="listbox"][aria-label="월"] [role="option"][aria-selected="true"]')
      await click(selected.nextElementSibling as HTMLElement)
      await click(find('header dialog'))
    } else {
      await click(find(`${sidebar} section[aria-label$="미니 캘린더"] button[aria-pressed="false"]`))
    }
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
  const dialog = () => doc.querySelector<HTMLElement>('[role=alertdialog]')
  await render(1280)
  await click(find('header button[aria-label="다크 모드로 전환"]'))
  const home = find('header button[aria-label="펜타스크 홈으로 새로고침"]')
  await click(home)
  assert.ok(dialog())
  assert.match(dialog()!.textContent!, /저장하지 못한 변경 사항.*버리고 홈/)
  assert.equal(reload.mock.callCount(), 0)
  assert.ok(find('header button[aria-label="라이트 모드로 전환"]'))
  await click(dialog()!.querySelector<HTMLElement>('button[data-action="cancel"]')!)
  assert.equal(dialog(), null)
  assert.equal(reload.mock.callCount(), 0)
  await click(home)
  await click(dialog()!.querySelector<HTMLElement>('button[data-action="confirm"]')!)
  assert.equal(reload.mock.callCount(), 1)
})

for (const width of [390, 916, 1440]) {
  test(`${width}px: 다음 달에서 Today를 누르면 오늘 날짜가 다시 선택된다`, async () => {
    await render(width)
    const today = 'main button[aria-current="date"][aria-pressed="true"]'
    const start = find(today).getAttribute('aria-label')
    if (width < 768) {
      assert.equal(doc.querySelector('main button[aria-label="다음 달"]'), null)
      assert.equal(doc.querySelector('[aria-label="날짜 더보기"]'), null)
      find('header button[aria-label="일정 도구"]')
      const pickMonth = async (step: number) => {
        await click(find('header button[aria-label*="날짜 이동"]'))
        const selected = find('header dialog [role="listbox"][aria-label="월"] [role="option"][aria-selected="true"]')
        await click((step > 0 ? selected.nextElementSibling : selected.previousElementSibling) as HTMLElement)
        await click(find('header dialog'))
      }
      await pickMonth(1)
      assert.equal(doc.querySelector(today), null)
      await pickMonth(-1)
    } else {
      await click(find('header button[aria-label="다음 달"]'))
      assert.equal(doc.querySelector(today), null)
      const buttons = [...doc.querySelectorAll<HTMLElement>('header button')].filter(b => b.textContent.trim() === 'Today')
      const button = buttons.find(b => b.classList.contains('md:inline-flex'))
      assert.ok(button)
      await click(button)
    }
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
      if (width === 390) {
        await click(find('header button[aria-label="메뉴 열기"]'))
        const nav = find('#planner-drawer nav[aria-label="캘린더 보기 방식"]')
        assert.equal(nav.querySelectorAll('[aria-pressed="true"]').length, 1)
        const row = [...nav.querySelectorAll<HTMLElement>('button')].find(el => el.textContent.includes(name))
        assert.ok(row)
        await click(row)
        assert.ok(blocked(nav))
        return
      }
      await click(view)
      const option = [...doc.querySelectorAll<HTMLElement>('header [role="menuitemradio"]')].find(el => el.textContent.includes(name))
      assert.ok(option)
      await click(option)
    }
    await pick('주간')
    const week = 'main [aria-label="주간 시간표"]'
    const first = find(`${week} button[aria-pressed="true"]`).getAttribute('aria-label')
    assert.equal(doc.querySelectorAll(`${week} button[aria-pressed]`).length, 7)
    const move = async (label: string, days: number) => {
      if (width >= 768) return click(find(`header button[aria-label="${label}"]`))
      await click(find('header button[aria-label*="날짜 이동"]'))
      const cells = [...doc.querySelectorAll<HTMLElement>('header dialog button[aria-pressed]')]
      const index = cells.findIndex(b => b.getAttribute('aria-pressed') === 'true')
      const target = cells[index + days]
      if (target) return click(target)
      await click(find(`header dialog button[aria-label="${days > 0 ? '다음' : '이전'} 달"]`))
      const current = new Date(new URLSearchParams(win.location.search).get(Math.abs(days) === 7 ? 'week' : 'day')!)
      current.setUTCDate(current.getUTCDate() + days)
      await click(find(`header dialog button[aria-label^="${current.getUTCMonth() + 1}월 ${current.getUTCDate()}일"]`))
    }
    await move('다음 주', 7)
    assert.notEqual(find(`${week} button[aria-pressed="true"]`).getAttribute('aria-label'), first)
    await move('이전 주', -7)
    assert.equal(find(`${week} button[aria-pressed="true"]`).getAttribute('aria-label'), first)
    await pick('일간')
    assert.equal(doc.querySelector(week), null)
    const day = 'main [aria-label="일간 시간표"]'
    assert.equal(doc.querySelectorAll(`${day} button[aria-pressed]`).length, 1)
    assert.equal(doc.querySelectorAll(`${day} button[aria-label$="에 일정 추가"]`).length, 24)
    const initial = find(selected).getAttribute('aria-label')
    const dayTime = () => Date.parse(new URLSearchParams(win.location.search).get('day')!)
    const startTime = dayTime()
    await move('다음 날', 1)
    assert.equal(dayTime() - startTime, 86_400_000)
    assert.equal(doc.querySelector(selected), null)
    await move('이전 날', -1)
    assert.equal(find(selected).getAttribute('aria-label'), initial)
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

test('이끼풀·상점·진열장은 왼쪽 메뉴의 목표·팀 관리 위에 색 그림 아이콘으로 있고 아래쪽 바에는 없다', async () => {
  await render(1280)
  const dock = () => [...doc.querySelectorAll<HTMLElement>('main .calendar-dock button[aria-label]')].map(b => b.getAttribute('aria-label'))
  const buttons = () => [...find('#planner-sidebar nav[aria-label="더 보기"]').querySelectorAll<HTMLElement>('button')]
  const name = (button: HTMLElement) => {
    const copy = button.cloneNode(true) as HTMLElement
    copy.querySelectorAll('[aria-hidden="true"]').forEach(icon => icon.remove())
    return copy.textContent.trim()
  }
  const names = () => buttons().map(name)
  assert.equal(dock().includes('이끼풀'), false)
  assert.equal(dock().includes('상점'), false)
  assert.deepEqual(names().slice(0, 6), ['허브', '이끼풀', '상점', '진열장', '목표', '팀 관리'])
  for (const item of ['이끼풀', '상점', '진열장', '추천']) {
    const button = buttons().find(b => name(b) === item)!
    assert.ok(button.querySelector('svg'), `${item} 색 그림 아이콘`)
    assert.equal(button.querySelector('.material-symbols-outlined'), null)
  }
  await click(find('header button[aria-label="할 일"]'))
  assert.deepEqual(names().slice(0, 6), ['허브', '이끼풀', '상점', '진열장', '목표', '팀 관리'])
  await click(find('header button[aria-label="캘린더"]'))
  for (const item of ['상점', '이끼풀', '진열장']) {
    await click(find(`#planner-sidebar nav[aria-label="더 보기"] button[aria-label="${item}"]`))
    assert.match(find('.feature-shell').textContent, new RegExp(item))
    await click(find('.feature-shell .back-link, .feature-shell .feature-close'))
    assert.equal(doc.querySelector('.feature-shell'), null)
  }
})

test('허브 메뉴는 기본으로 펼쳐져 있고 화살표 버튼으로 접었다 펼 수 있다', async () => {
  await render(1280)
  const nav = find('#planner-sidebar nav[aria-label="더 보기"]')
  const toggle = [...nav.querySelectorAll<HTMLElement>('button')]
    .find(button => button.textContent.includes('허브'))!
  assert.equal(toggle.getAttribute('aria-expanded'), 'true')
  const icon = () => toggle.querySelector('.material-symbols-outlined')?.textContent
  assert.equal(icon(), 'expand_less')
  const hub = doc.getElementById(toggle.getAttribute('aria-controls')!)!
  assert.equal(hub.classList.contains('hidden'), false)
  assert.ok(hub.querySelector('button[aria-label="이끼풀"]'))
  await click(toggle)
  assert.equal(toggle.getAttribute('aria-expanded'), 'false')
  assert.equal(icon(), 'expand_more')
  assert.equal(hub.classList.contains('hidden'), true)
  await click(toggle)
  assert.equal(toggle.getAttribute('aria-expanded'), 'true')
  assert.equal(icon(), 'expand_less')
  assert.equal(hub.classList.contains('hidden'), false)
})

test('데스크톱 사이드 메뉴는 한 열로 쌓고 글자 크기를 줄이거나 자르지 않는다', async () => {
  await render(1280)
  const nav = find('#planner-sidebar nav[aria-label="더 보기"]')
  assert.ok(nav.classList.contains('grid-cols-1'))
  assert.equal(nav.classList.contains('md:grid-cols-2'), false)
  const scope = find('#planner-sidebar [role="group"][aria-label="캘린더"]')
  assert.ok(scope.classList.contains('flex-col'))
  assert.equal(scope.className.includes('grid-cols-2'), false)
  for (const button of [...nav.querySelectorAll<HTMLElement>('button'), ...scope.querySelectorAll<HTMLElement>('button')]) {
    assert.equal(/\bmd:text-(body|label)-sm\b/.test(button.className), false)
    assert.equal(button.querySelector('.truncate'), null)
  }
  assert.ok(nav.querySelector('button')!.className.includes('md:min-h-9'))
  assert.ok(nav.classList.contains('md:gap-0.5'))
})

test('달력 아래에 회복 미션 하단 바를 두지 않는다', async () => {
  await render(1280)
  assert.equal(doc.querySelector('main .calendar-dock'), null)
  assert.equal(doc.querySelector('main button[aria-label="회복 미션"]'), null)
  const add = find('main button[aria-label="새 일정"]')
  assert.ok(add.className.includes('fixed'))
})

test('휴대폰 메뉴에서 공휴일과 라벨을 전환하고 Google 캘린더를 연다', async () => {
  await render(390)
  const opener = find('header button[aria-label="메뉴 열기"]')
  await click(opener)
  const options = '#planner-drawer .planner-options'
  const holidays = find(options + ' [aria-label="공휴일 표시"]')
  const before = holidays.getAttribute('aria-checked')
  await click(holidays)
  assert.notEqual(holidays.getAttribute('aria-checked'), before)
  const labels = find(options + ' [aria-label="라벨 보기"]')
  const list = options + ' section[aria-label="내 캘린더"]'
  await click(labels)
  assert.equal(doc.querySelector(list), null)
  await click(labels)
  assert.ok(!blocked(find(list)))
  const filter = find(list + ' button[aria-pressed]')
  await click(filter)
  assert.equal(filter.getAttribute('aria-pressed'), 'false')
  assert.equal(find('#planner-sidebar section[aria-label="내 캘린더"] button').getAttribute('aria-pressed'), 'false')
  const google = find(options + ' button[aria-haspopup="dialog"]')
  await click(google)
  const dialog = find('[aria-labelledby="google-calendar-title"]')
  assert.ok(blocked(google))
  assert.ok(doc.activeElement === dialog)
  await click(find('.calendar-tools .tools-close'))
  assert.equal(doc.querySelector('#google-calendar-title'), null)
  assert.ok(doc.activeElement === opener)
})

test('휴대폰 할 일 필터는 메뉴와 설정에서 선택하고 할 일 화면으로 돌아온다', async () => {
  await render(390)
  const openMenu = () => click(find('header button[aria-label="메뉴 열기"]'))
  await openMenu()
  await click(find('#planner-drawer nav[aria-label="더 보기"] button:first-child'))
  await openMenu()
  assert.ok(!blocked(find('#planner-drawer [aria-label="할 일 목록"]')))
  await click(find('#planner-drawer [aria-label="할 일 보기"] button:last-child'))
  assert.ok(blocked(find('#planner-drawer')))
  await openMenu()
  await click(find(`#planner-drawer ${moreButton}`))
  find('.settings-menu [aria-label="할 일 목록"]')
  await click(find('.settings-menu [aria-label="할 일 보기"] button:last-child'))
  assert.equal(doc.querySelector('.settings-menu'), null)
  assert.equal(find('header button[aria-label="할 일"]').getAttribute('aria-pressed'), 'true')
})

test('휴대폰 검색은 입력란에 초점을 두고 검색어를 입력한 뒤에만 결과를 표시한다', async () => {
  await render(390)
  const opener = find('header button[aria-label="일정 및 할 일 검색"]')
  await click(opener)
  const input = find('input[type="search"]')
  assert.equal(input.getAttribute('placeholder'), 'Search')
  assert.ok(doc.activeElement === input)
  const filters = 'select[aria-label="검색 기간"]'
  assert.equal(doc.querySelector(filters), null)
  await act(async () => {
    Object.getOwnPropertyDescriptor(win.HTMLInputElement.prototype, 'value')!.set!.call(input, '회의')
    input.dispatchEvent(new win.InputEvent('input', { bubbles: true }))
  })
  find(filters)
  await click(find('button[aria-label="검색어 지우기"]'))
  assert.equal(doc.querySelector(filters), null)
  assert.ok(doc.activeElement === input)
  await click(find('button[aria-label="검색 닫기"]'))
  assert.equal(doc.querySelector('input[type="search"]'), null)
})

test('태블릿을 회전한 뒤에도 터치로 다음 달과 이전 달을 오간다', async () => {
  await render(820)
  const selected = () => find('main button[aria-pressed="true"][aria-label*="년 "]').getAttribute('aria-label')?.match(/\d+년 \d+월/)?.[0]
  const swipe = async (x: number) => {
    const target = find('main .month-with-add')
    await act(async () => {
      for (const type of ['touchstart', 'touchend']) {
        const event = new win.Event(type, { bubbles: true })
        Object.assign(event, {
          touches: type === 'touchstart' ? [{ clientX: 350, clientY: 150 }] : [],
          changedTouches: [{ clientX: x, clientY: 150 }],
        })
        target.dispatchEvent(event)
      }
    })
  }
  const before = selected()
  await swipe(200)
  assert.notEqual(selected(), before)
  await resize(1180)
  await swipe(500)
  assert.equal(selected(), before)
})

test('라벨 점수 변경은 비밀번호 확인 없이 설정의 라벨 관리로 연다', async t => {
  await render(1280)
  const requests = t.mock.method(globalThis, 'fetch', globalThis.fetch)
  const weekly = [...doc.querySelectorAll<HTMLElement>('header button')]
    .find(button => button.getAttribute('aria-label')?.startsWith('오늘의 균형'))
  assert.ok(weekly)
  await click(weekly)
  const findChange = () => [...doc.querySelectorAll<HTMLElement>('.spoon-popup-kokedama button')]
    .find(button => button.textContent.includes('라벨 점수 변경'))
  let deadline = Date.now() + 5000
  while (!findChange() && Date.now() < deadline) {
    await act(async () => { await new Promise(resolve => setTimeout(resolve, 10)) })
  }
  const change = findChange()
  assert.ok(change)
  await click(change)
  deadline = Date.now() + 5000
  while (!doc.querySelector('.settings-menu #label-settings-title') && Date.now() < deadline) {
    await act(async () => { await new Promise(resolve => setTimeout(resolve, 10)) })
  }
  find('.settings-menu')
  assert.equal(doc.querySelector('.settings-reauth'), null)
  assert.match(find('.settings-menu #label-settings-title').textContent ?? '', /라벨 관리/)
  assert.ok(find('.settings-menu select[aria-label="업무 완료 보상"]'))
  assert.ok(!requests.mock.calls.some(call => call.arguments[0] === '/api/reauth'))
  const labelRequest = requests.mock.calls.find(call => call.arguments[0] === '/api/labels')
  assert.ok(labelRequest)
  assert.equal(new Headers(labelRequest.arguments[1]?.headers).get('X-Settings-Proof'), null)
})
