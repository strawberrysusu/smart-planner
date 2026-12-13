// 이 파일 한눈에 보기: sidebarAccess.test.ts
// 같은 메뉴라도 컴퓨터에서는 고정한 채 접고, 작은 화면에서는 달력을 덮어 열어요.
// 숨은 영역의 버튼이 Tab 순서에 남으면 어디에 초점이 있는지 보이지 않은 채 Enter를 누르게 돼요.
// happy-dom은 실제 브라우저의 Tab 이동을 재현하지 않으므로, 브라우저가 그 영역을 건너뛰게 하는
// inert 속성과 열기·닫기 직후에 초점을 받은 요소(document.activeElement)를 따로 확인해요.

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
let root: ReturnType<typeof createRoot>

// 실제 회원 정보와 일정은 읽지 않아요. 팀이 없고 일정도 비어 있는 달력으로 시작해요.
async function render(width: number) {
  win.happyDOM.setInnerWidth(width)
  globalThis.fetch = async (input) => {
    const url = new URL(String(input), win.location.href)
    if (url.pathname === '/api/teams/me') return Response.json({ team: null })
    if (url.pathname === '/api/calendar') {
      return Response.json({ month: url.searchParams.get('month'), labels: [], dayLabels: [], schedules: [] })
    }
    return new Response(null, { status: 404 })
  }
  root = createRoot(doc.body.appendChild(doc.createElement('div')))
  await act(async () => root.render(createElement(PlannerApp, {
    me: { id: 2, nickname: '사용자', email: 'test@example.org', situation: 'STUDENT', useType: 'TEAM' },
    onLogout() {}, onMeChange() {},
  })))
}

afterEach(async () => {
  await act(async () => root.unmount())
  globalThis.fetch = originalFetch
  doc.body.replaceChildren()
  win.localStorage.clear()
})
after(async () => { await vite.close(); await win.happyDOM.close() })

function find(selector: string) {
  const element = doc.querySelector<HTMLElement>(selector)
  assert.ok(element, `화면에 ${selector} 요소가 있어야 해요.`)
  return element
}

// closest는 자기 자신부터 바깥쪽 부모로 올라가며 찾아요. 상자 전체가 inert라면 안쪽 링크도 쓸 수 없어요.
const blocked = (element: HTMLElement) => element.closest('[inert]') !== null
const click = (element: HTMLElement) => act(async () => { element.click() })
const resize = (width: number) => act(async () => { win.happyDOM.setInnerWidth(width) })
const sidebar = 'aside[aria-label="캘린더 및 할 일 사이드바"]'
const practice = 'a[href="/java-practice.html"]'

test('고정 메뉴를 접을 때만 아이콘 버튼이 활성화되고 숨은 자바 체험 링크는 건너뛴다', async () => {
  await render(1280)
  const toggle = find(`${sidebar} button[aria-label="사이드바 접기"]`)
  const icon = find(`${sidebar} button[aria-label="새 일정"]`)
  const link = find(`${sidebar} ${practice}`)
  assert.equal(toggle.getAttribute('aria-expanded'), 'true')
  assert.equal(blocked(icon), true)
  assert.equal(blocked(link), false)
  assert.equal(blocked(find(`#planner-drawer ${practice}`)), true)
  await click(toggle)
  assert.equal(toggle.getAttribute('aria-label'), '사이드바 펼치기')
  assert.equal(toggle.getAttribute('aria-expanded'), 'false')
  assert.equal(blocked(icon), false)
  assert.equal(blocked(link), true)
  await click(toggle)
  assert.equal(blocked(icon), true)
  assert.equal(blocked(link), false)
})

test('768~1023px 화살표는 덮어 여는 메뉴를 제어한다. Escape로 닫으면 화살표에 초점이 돌아온다', async () => {
  await render(768)
  const toggle = find(`${sidebar} button[aria-label="사이드바 열기"]`)
  const link = find(`#planner-drawer ${practice}`)
  assert.equal(toggle.getAttribute('aria-expanded'), 'false')
  assert.equal(toggle.getAttribute('aria-controls'), 'planner-drawer')
  assert.equal(blocked(find(`${sidebar} button[aria-label="새 일정"]`)), false)
  await resize(1023)
  await click(toggle)
  assert.equal(toggle.getAttribute('aria-label'), '사이드바 닫기')
  assert.equal(toggle.getAttribute('aria-expanded'), 'true')
  assert.equal(blocked(link), false)
  assert.ok(doc.activeElement === find('#planner-drawer button[aria-label="메뉴 닫기"]'))
  await act(async () => { win.dispatchEvent(new win.KeyboardEvent('keydown', { key: 'Escape' })) })
  assert.ok(doc.activeElement === toggle)
  assert.equal(blocked(link), true)
  assert.equal(toggle.getAttribute('aria-expanded'), 'false')

  // 메뉴를 펼친 상태에서 창을 키웠다가 줄여도 예전 메뉴가 화면을 가리면 안 돼요.
  await click(toggle)
  await resize(1024)
  assert.equal(toggle.getAttribute('aria-label'), '사이드바 접기')
  assert.equal(blocked(link), true)
  assert.equal(blocked(find(`${sidebar} ${practice}`)), false)
  await resize(768)
  assert.equal(toggle.getAttribute('aria-label'), '사이드바 열기')
  assert.equal(blocked(link), true)
})

test('휴대폰은 닫기와 배경 클릭 후 메뉴 버튼에 초점을 돌려주고, 새 일정을 열면 제목 입력에 둔다', async () => {
  await render(390)
  const opener = find('header button[aria-label="메뉴 열기"]')
  const link = find(`#planner-drawer ${practice}`)
  assert.equal(blocked(link), true)
  for (const target of ['#planner-drawer button[aria-label="메뉴 닫기"]', '#planner-drawer']) {
    await click(opener)
    assert.equal(opener.getAttribute('aria-expanded'), 'true')
    assert.equal(blocked(opener), true)
    assert.equal(blocked(find('main')), true)
    assert.equal(blocked(link), false)
    assert.equal(link.getAttribute('target'), '_blank')
    assert.equal(link.getAttribute('rel'), 'noopener noreferrer')
    await click(find(target))
    assert.equal(blocked(link), true)
    assert.equal(blocked(opener), false)
    assert.equal(opener.getAttribute('aria-expanded'), 'false')
    assert.ok(doc.activeElement === opener)
  }
  await click(opener)
  const create = [...doc.querySelectorAll<HTMLElement>('#planner-drawer button')].find(b => b.textContent.includes('새 일정'))
  assert.ok(create)
  await click(create)
  assert.equal(blocked(link), true)
  assert.ok(doc.activeElement === find('#event-title'))
})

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

    // 오늘로 초기화하는 오류도 잡도록 미니 캘린더에서 다른 날을 먼저 골라요.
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
  // 이 테스트의 가상 서버는 저장 키를 주지 않으므로 테마 변경도 이 창에만 남아요.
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
