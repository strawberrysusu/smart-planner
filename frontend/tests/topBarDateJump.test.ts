import assert from 'node:assert/strict'
import { after, afterEach, test } from 'node:test'
import { Window, type HTMLElement, type HTMLInputElement, type HTMLSelectElement } from 'happy-dom'
import { act, createElement } from 'react'
import { createServer } from 'vite'

const win = new Window({ url: 'http://localhost/' })
const doc = win.document
Object.assign(globalThis, { window: win, document: doc, React: await import('react'), IS_REACT_ACT_ENVIRONMENT: true })
const { createRoot } = await import('react-dom/client')
const vite = await createServer({ configFile: false, server: { middlewareMode: true, hmr: false, watch: null } })
const { TopBar } = await vite.ssrLoadModule('/src/ui/components/TopBar.tsx')
const { calculateWeekSpoons } = await vite.ssrLoadModule('/src/ui/utils/calendarUtils.ts')
const week = (spoons: number) => calculateWeekSpoons([], ['2026-12-31'], 10, [{ dueDate: '2026-12-31', spoons }])
const prefs = await vite.ssrLoadModule('/src/settingsPreferences.ts')
let root: ReturnType<typeof createRoot>

async function render(activeSection = 'calendar', viewMode = 'month', mobile = false, selectedDate = '2026-12-31', calendarScope: 'personal' | 'team' = 'personal', extra: Record<string, unknown> = {}) {
  const calls: string[] = []
  const record = (value: string | number) => { calls.push(String(value)) }
  root = createRoot(doc.body.appendChild(doc.createElement('div')))
  await act(async () => root.render(createElement(TopBar, {
    mobileCalendar: mobile ? { showHolidays: true } : undefined,
    notificationSlot: createElement("button", { "aria-label": "Notifications" }),
    activeSection, viewMode, selectedDate, calendarScope, activeMembers: {}, members: [],
    growth: { activity: 1, target: 50, projectedSprouts: 40 },
    onJumpDate: record, onViewModeChange: record, onDayCountChange: record, onChangeSection: record,
    onToday: () => record('today'),
    onPrev: () => record('prev'), onNext: () => record('next'),
    ...extra,
  })))
  return calls
}

afterEach(async () => {
  await act(async () => root.unmount())
  await prefs.updatePreference('language', 'ko')
  doc.body.replaceChildren()
})
after(async () => { await vite.close(); await win.happyDOM.close() })

function find(selector: string) {
  const node = doc.querySelector<HTMLElement>(selector)
  assert.ok(node, selector)
  return node
}
const click = (node: HTMLElement) => act(async () => { node.click() })
const trigger = () => find('header button[aria-label*="날짜 이동"]')
const submit = () => find('dialog button[type="submit"]')
const year = () => doc.querySelector<HTMLInputElement>('dialog input')!
const month = () => doc.querySelectorAll<HTMLSelectElement>('dialog select')[0]
const day = () => doc.querySelectorAll<HTMLSelectElement>('dialog select')[1]
const changeYear = (value: string) => act(async () => {
  Object.getOwnPropertyDescriptor(win.HTMLInputElement.prototype, 'value')!.set!.call(year(), value)
  year().dispatchEvent(new win.Event('input', { bubbles: true }))
})
const choose = (field: HTMLSelectElement, value: string) => act(async () => {
  field.value = value
  field.dispatchEvent(new win.Event('change', { bubbles: true }))
})

test('할 일에서 월간을 선택하면 캘린더로 돌아가고 메뉴가 닫힌다', async () => {
  const calls = await render('tasks')
  assert.equal(doc.querySelector('header button[aria-label*="날짜 이동"]'), null)
  const menu = find('button[aria-label="캘린더 보기 방식"]')
  await click(menu)
  const options = [...doc.querySelectorAll<HTMLElement>('button[role="menuitemradio"]')]
  assert.equal(options.length, 4)
  assert.ok(options.some(b => b.textContent.includes('스케줄')))
  assert.ok(options.every(b => !b.textContent.includes('목록')))
  const option = options.find(b => b.textContent.includes('월간'))
  assert.ok(option)
  await click(option)
  assert.deepEqual(calls, ['month', 'calendar'])
  assert.equal(menu.getAttribute('aria-expanded'), 'false')
})

test('월간은 이전 달·다음 달로 표시하고 부모의 이동 함수를 호출한다', async () => {
  const calls = await render('calendar', 'month')
  assert.match(find('button[aria-label="캘린더 보기 방식"]').textContent, /월간/)
  await click(find('button[aria-label="이전 달"]'))
  await click(find('button[aria-label="다음 달"]'))
  assert.deepEqual(calls, ['prev', 'next'])
})

test('31일에서 짧은 달로 이동할 때 윤년과 평년을 구분하고 선택한 일자로 이동한다', async () => {
  const calls = await render()
  await click(trigger())
  await choose(month(), '4')
  assert.equal(day().value, '30')
  await choose(month(), '2')
  for (const [y, d] of [['1900', '28'], ['2000', '29'], ['2100', '28'], ['2024', '29']]) {
    await changeYear(y)
    assert.equal(day().value, d)
    assert.equal(day().options.length, Number(d))
  }
  await choose(month(), '3')
  assert.equal(day().value, '31')
  await choose(day(), '7')
  await click(submit())
  assert.deepEqual(calls, ['2024-03-07'])
  assert.ok(doc.activeElement === trigger())
})

test('1900~2999년만 허용하고 잘못된 입력은 Enter로도 제출할 수 없다', async () => {
  const calls = await render()
  await click(trigger())
  for (const value of ['', '1899', '3000', '2e03', '2024.5', '02024']) {
    await changeYear(value)
    assert.equal(year().getAttribute('aria-invalid'), 'true')
    assert.ok(submit().hasAttribute('disabled'))
    await act(async () => { find('dialog form').dispatchEvent(new win.Event('submit', { bubbles: true, cancelable: true })) })
  }
  assert.deepEqual(calls, [])
  await changeYear('1900')
  await choose(month(), '1')
  await choose(day(), '1')
  await click(submit())
  await click(trigger())
  await changeYear('2999')
  await click(submit())
  assert.deepEqual(calls, ['1900-01-01', '2999-12-31'])
})

test('열면 연도에 초점을 두고 Escape나 취소는 입력을 버리고 기존 버튼으로 돌아간다', async () => {
  const calls = await render()
  await click(find('button[aria-label="캘린더 보기 방식"]'))
  await click(trigger())
  assert.equal(find('button[aria-label="캘린더 보기 방식"]').getAttribute('aria-expanded'), 'false')
  assert.equal(find('dialog').getAttribute('aria-modal'), null)
  assert.ok(doc.activeElement === year())
  await changeYear('2032')
  await act(async () => { year().dispatchEvent(new win.KeyboardEvent('keydown', { key: 'Escape', bubbles: true })) })
  assert.equal(doc.querySelector('dialog[open]'), null)
  assert.ok(doc.activeElement === trigger())
  await click(trigger())
  assert.equal(year().value, '2026')
  await click(find('dialog button[type="button"]'))
  assert.ok(doc.activeElement === trigger())
  await click(trigger())
  await act(async () => { find('header').dispatchEvent(new win.MouseEvent('mousedown', { bubbles: true })) })
  assert.equal(doc.querySelector('dialog[open]'), null)
  assert.ok(doc.activeElement === trigger())
  assert.deepEqual(calls, [])
})

const wheelOptions = (label: string) =>
  [...doc.querySelectorAll<HTMLElement>(`dialog [role="listbox"][aria-label="${label}"] [role="option"]`)]

test('모바일 월간 상단에서 월과 검색, 프로필을 바로 사용할 수 있다', async () => {
  const calls = await render('calendar', 'month', true)
  assert.match(trigger().textContent, /^12월/)
  const spoons = find('header button[aria-haspopup="dialog"][aria-label^="오늘의 균형"]')
  assert.equal(spoons.textContent, '최대 +100')
  assert.ok(spoons.querySelector('svg'), '이슬 그림을 보여 준다')
  await click(trigger())
  assert.deepEqual([...doc.querySelectorAll('[role="listbox"]')].map(el => el.getAttribute('aria-label')), ['연도', '월'])
  const selectedMonth = () => wheelOptions('월').find(option => option.getAttribute('aria-selected') === 'true')!
  assert.equal(selectedMonth().textContent, '12월')
  await click(wheelOptions('연도').find(option => option.textContent === '2027')!)
  await click(selectedMonth().nextElementSibling as HTMLElement)
  assert.equal(selectedMonth().textContent, '1월')
  assert.deepEqual(calls, ['2027-12-31', '2028-01-31'])
  assert.ok(wheelOptions('연도').find(option => option.getAttribute('aria-selected') === 'true')?.textContent === '2028')
  assert.ok(doc.querySelector('dialog[open]'))
  await click(find('dialog'))
  assert.equal(doc.querySelector('dialog[open]'), null)
  assert.equal(doc.querySelector('button[aria-controls="planner-actions"]'), null)
  find('header button[aria-label="일정 및 할 일 검색"]')
  find('header button[aria-label="설정 및 프로필"]')
})

test('월 휠을 1월 앞으로 넘기면 전년도 12월로 이동한다', async () => {
  const calls = await render('calendar', 'month', true, '2027-01-15')
  await click(trigger())
  const selected = () => wheelOptions('월').find(option => option.getAttribute('aria-selected') === 'true')!
  assert.equal(selected().textContent, '1월')
  assert.equal(selected().previousElementSibling?.textContent, '12월')
  await click(selected().previousElementSibling as HTMLElement)
  assert.equal(selected().textContent, '12월')
  assert.deepEqual(calls, ['2026-12-15'])
  assert.ok(wheelOptions('연도').find(option => option.getAttribute('aria-selected') === 'true')?.textContent === '2026')
  await click(find('dialog'))
})

test('글자를 키워도 휠 가운데의 연도와 고른 연도가 같다', async () => {
  doc.documentElement.style.fontSize = '24px'
  try {
    const calls = await render('calendar', 'month', true)
    await click(trigger())
    const years = find('dialog [role="listbox"][aria-label="연도"]')
    assert.equal(years.scrollTop, (2026 - 1900) * 72)
    years.scrollTop += 72
    await act(async () => {
      years.dispatchEvent(new win.Event('scroll'))
      await new Promise(resolve => setTimeout(resolve, 120))
    })
    assert.deepEqual(calls, ['2027-12-31'])
  } finally {
    doc.documentElement.style.fontSize = ''
  }
})

test('영어에서는 월·연도, 일본어에서는 연도·월 순서로 휠을 보여 준다', async () => {
  await prefs.updatePreference('language', 'en')
  await render('calendar', 'month', false)
  assert.match(find('header h1 button').textContent ?? '', /^December 2026/)
  await act(async () => root.unmount())
  doc.body.replaceChildren()
  await render('calendar', 'month', true)
  await click(find('header button[aria-haspopup="dialog"]'))
  assert.deepEqual([...doc.querySelectorAll('[role="listbox"]')].map(el => el.getAttribute('aria-label')), ['Month', 'Year'])
  assert.match(doc.querySelector('[role="listbox"]')!.textContent!, /December/)
  await act(async () => root.unmount())
  doc.body.replaceChildren()
  await prefs.updatePreference('language', 'ja')
  await render('calendar', 'month', true)
  await click(find('header button[aria-haspopup="dialog"]'))
  assert.deepEqual([...doc.querySelectorAll('[role="listbox"]')].map(el => el.getAttribute('aria-label')), ['年', '月'])
})

test('모바일 다른 보기에서 월을 누르면 60dvh 미니 캘린더가 열리고 월 이름을 누르면 닫힌다', async () => {
  await render('calendar', 'week', true)
  await click(trigger())
  const dialog = find('dialog')
  assert.ok(dialog.className.includes('h-[60dvh]'))
  assert.ok(dialog.querySelector('section[aria-label$="미니 캘린더"]'))
  assert.equal(dialog.querySelector('[aria-label="닫기"]'), null)
  assert.equal(dialog.textContent?.includes('expand_less'), false)
  const heading = [...dialog.querySelectorAll('button')].find(button => button.textContent?.trim() === '12월')
  assert.ok(heading)
  await click(heading)
  assert.equal(doc.querySelector('dialog[open]'), null)
})

test('보기 메뉴 아래 일수에서 1~9일과 직접 입력한 날짜 수를 고르고 범위를 검사한다', async () => {
  const calls = await render('calendar', 'days', false, '2026-12-21', 'personal', { dayCount: 26 })
  assert.match(find('button[aria-label="캘린더 보기 방식"]').textContent, /26일/)
  await click(find('button[aria-label="캘린더 보기 방식"]'))
  const trigger = [...doc.querySelectorAll<HTMLElement>('header [role="menuitem"]')]
    .find(button => button.textContent?.includes('일수'))
  assert.ok(trigger)
  assert.equal(trigger.getAttribute('aria-expanded'), 'false')
  await click(trigger)
  assert.equal(trigger.getAttribute('aria-expanded'), 'true')
  const submenu = find('[role="menu"][aria-label="일수 선택"]')
  const choices = [...submenu.querySelectorAll<HTMLElement>('button[role="menuitemradio"]')]
  assert.equal(choices.length, 9)
  assert.deepEqual(choices.map(choice => choice.textContent?.replace(/\s+/g, ' ').trim()),
    ['1일', '2일', '3일', '4일', '5일', '6일', '7일', '8일', '9일'])
  assert.ok(choices.every(choice => choice.getAttribute('aria-checked') === 'false'))

  await click(choices[4])
  assert.deepEqual(calls, ['5'])
  assert.equal(doc.querySelector('[role="menu"][aria-label="일수 선택"]'), null)

  await click(find('button[aria-label="캘린더 보기 방식"]'))
  await click([...doc.querySelectorAll<HTMLElement>('header [role="menuitem"]')]
    .find(button => button.textContent?.includes('일수'))!)
  await click([...doc.querySelectorAll<HTMLElement>('[role="menu"][aria-label="일수 선택"] [role="menuitem"]')]
    .find(button => button.textContent?.includes('직접 입력'))!)
  const input = find('[role="menu"][aria-label="일수 선택"] input[type="number"]') as HTMLInputElement
  const type = (value: string) => act(async () => {
    Object.getOwnPropertyDescriptor(win.HTMLInputElement.prototype, 'value')!.set!.call(input, value)
    input.dispatchEvent(new win.Event('input', { bubbles: true }))
  })
  await type('32')
  await click(find('[role="menu"][aria-label="일수 선택"] button[type="submit"]'))
  assert.match(find('[role="menu"][aria-label="일수 선택"] [role="alert"]').textContent ?? '', /10~31/)
  assert.deepEqual(calls, ['5'])
  assert.equal(input.getAttribute('aria-invalid'), 'true')
  await type('26')
  assert.equal(input.getAttribute('aria-invalid'), null)
  await click(find('[role="menu"][aria-label="일수 선택"] button[type="submit"]'))
  assert.deepEqual(calls, ['5', '26'])
  assert.equal(doc.querySelector('[role="menu"][aria-label="일수 선택"]'), null)
})

test('header places search, notifications and theme before the view picker in team calendar', async () => {
  await render('calendar', 'month', false, '2026-12-31', 'team')
  const labels = Array.from(doc.querySelectorAll('header [aria-label]'), node => node.getAttribute('aria-label'))
  const expected = ['공유 캘린더 멤버', '일정 및 할 일 검색', 'Notifications', '다크 모드로 전환', '캘린더 보기 방식', '설정 및 프로필']
  assert.deepEqual(labels.filter(label => label && expected.includes(label)), expected)
})

test('개인 달력 머리글에는 공유 캘린더 멤버 토글이 없다', async () => {
  await render()
  assert.equal(doc.querySelector('header [aria-label="공유 캘린더 멤버"]'), null)
})

test('모바일 월 보기에서 날짜 선택기를 열지 않고 오늘로 이동한다', async () => {
  const calls = await render('calendar', 'month', true)
  await click(find('header button[aria-label="오늘"]'))
  assert.deepEqual(calls, ['today'])
  assert.equal(doc.querySelector('dialog[open]'), null)
})

test('주간 부하 표시와 안내는 적정 범위 양끝을 포함하고 초과분도 표시한다', async () => {
  assert.equal(week(17.4).zone, 'light')
  assert.equal(week(17.5).zone, 'balanced')
  assert.equal(week(37.5).statusText, '균형 잡힌 한 주')
  assert.equal(week(37.6).zone, 'excess')
  await render('calendar', 'week', false, undefined, 'personal', { growth: { activity: 65, target: 50, projectedSprouts: 80 } })
  const buttons = doc.querySelectorAll<HTMLElement>('button.weekly-button')
  assert.equal(buttons.length, 2)
  for (const button of buttons) {
    assert.equal(button.textContent, '최대 +100')
    assert.match(button.getAttribute('aria-label')!, /과다/)
    const balance = button.closest('.weekly-balance') as HTMLElement
    assert.equal(balance.dataset.zone, 'full')
    assert.equal(balance.style.getPropertyValue('--position'), '65%')
    assert.equal(balance.style.getPropertyValue('--low'), '37.5%')
    assert.equal(balance.style.getPropertyValue('--high'), '62.5%')
    assert.equal(button.querySelector('svg')?.getAttribute('viewBox'), '0 0 32 32')
    for (const selector of ['svg', '.weekly-track', '.weekly-meter span:last-child', '.weekly-chevron']) {
      const part = button.querySelector(selector)
      assert.ok(part)
      await act(async () => { part.dispatchEvent(new win.MouseEvent('click', { bubbles: true })) })
      assert.equal(button.getAttribute('aria-expanded'), 'true')
      await click(button)
      assert.equal(button.getAttribute('aria-expanded'), 'false')
    }
  }
  await click(buttons[1])
  const popup = find('[role="dialog"][aria-hidden="false"]')
  assert.match(popup.textContent, /과다/)
  assert.doesNotMatch(popup.textContent, /%/)
})

test('모바일 메뉴에 새 알림 수를 표시하고 화면 읽기에도 전달한다', async () => {
  await render('calendar', 'month', true, '2026-12-24', 'personal', { menuAlert: 5, menuLabel: '메뉴' })
  const badge = doc.querySelector('.bell-badge')!
  assert.equal(badge.textContent, '5')
  assert.match(badge.closest('button')!.getAttribute('aria-label')!, /안 읽은 알림 5개/)
})
