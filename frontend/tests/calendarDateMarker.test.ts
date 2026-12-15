import assert from 'node:assert/strict'
import { after, afterEach, beforeEach, mock, test } from 'node:test'
import { Window } from 'happy-dom'
import { act, createElement as h } from 'react'
import { createServer } from 'vite'

// 기기에서는 아직 12일이어도 서울 자정부터는 13일에만 진한 원을 그려야 해요.
process.env.TZ = 'Pacific/Honolulu'
const win = new Window()
const doc = win.document
Object.assign(globalThis, { window: win, document: doc, IS_REACT_ACT_ENVIRONMENT: true })
const { createRoot } = await import('react-dom/client')
const vite = await createServer({
  configFile: false, optimizeDeps: { noDiscovery: true },
  server: { middlewareMode: true, ws: false, hmr: false, watch: null },
})
const { SidebarContent } = await vite.ssrLoadModule('/src/ui/components/SidebarContent.tsx')
const { MobileDayView } = await vite.ssrLoadModule('/src/ui/components/MobileDayView.tsx')
const { resetSettingsPreferencesForTest, updatePreference } = await vite.ssrLoadModule('/src/settingsPreferences.ts')
let root: ReturnType<typeof createRoot>
beforeEach(() => {
  mock.timers.enable({ apis: ['Date', 'setTimeout'], now: Date.parse('2026-12-12T23:59:59.999+09:00') })
  root = createRoot(doc.body.appendChild(doc.createElement('div')))
})
afterEach(async () => {
  await act(async () => root.unmount())
  mock.timers.reset()
  resetSettingsPreferencesForTest()
  doc.body.replaceChildren()
})
after(async () => { await vite.close(); await win.happyDOM.close() })

async function render(selected: number, showHolidays = true) {
  const props = { selectedDate: `2026-12-${selected}`, events: [], showHolidays, walkAdded: true }
  await act(async () => root.render(h('main', null,
    h('aside', null, h(SidebarContent, { ...props, activeSection: 'calendar', tasks: [], taskLists: [],
      categories: [], members: [], activeMembers: {}, activeCalendars: {} })),
    h('section', null, h(MobileDayView, { ...props, dailyCapacity: 10, selectedEventId: null,
      visibleLayers: { recovery: true, focus: true, collab: true } })),
  )))
}

// 미니 달력은 버튼 자체, 일간은 버튼 안의 날짜 숫자에 원을 그려요.
function checkMarkers(today: number, selected: number, { inDayWeek = true, showHolidays = true } = {}) {
  for (const view of ['aside', 'section']) {
    const buttons = [...doc.querySelectorAll(`main > ${view} button[aria-pressed][aria-label*="월 "]`)]
    const current = view === 'aside' || inDayWeek ? today : null
    assert.equal(buttons.filter(b => b.hasAttribute('aria-current')).length, current === null ? 0 : 1)
    assert.equal(buttons.filter(b => b.getAttribute('aria-pressed') === 'true').length, 1)
    for (const button of buttons) {
      const label = button.getAttribute('aria-label')!
      const isToday = current !== null && label.includes(`12월 ${current}일`)
      const isSelected = label.includes(`12월 ${selected}일`)
      const marker = view === 'aside' ? button : button.querySelector('span.tabular-nums')!
      const has = (cls: string) => marker.classList.contains(cls)
      const context = `${view}: ${label}`
      assert.equal(button.getAttribute('aria-current'), isToday ? 'date' : null, context)
      assert.equal(button.getAttribute('aria-pressed'), String(isSelected), context)
      assert.ok(has('rounded-full'), context)
      for (const cls of ['bg-light-ink', 'dark:bg-dark-ink', 'text-light-on-ink', 'dark:text-dark-on-ink']) {
        assert.equal(has(cls), isToday, `${context} ${cls}`)
      }
      for (const cls of ['ring-2', 'ring-inset', 'ring-light-tertiary', 'dark:ring-dark-tertiary']) {
        assert.equal(has(cls), isSelected && !isToday, `${context} ${cls}`)
      }
      if (!label.includes('12월 ')) continue
      const day = Number(marker.textContent)
      const red = [5, 6, 12, 13, 19, 20, 26, 27].includes(day) || (showHolidays && day === 25)
      assert.equal(has('kr-red-date'), red, context)
      assert.equal(has('kr-red-date-filled'), red && isToday, context)
      if (isSelected && !isToday && !red) {
        assert.ok(has('text-light-on-surface') && has('dark:text-dark-on-surface'), context)
      }
    }
  }
}

test('서울 12일에서 13일 자정: 선택한 토요일은 테두리만, 새 주의 일요일은 오늘로 표시한다', async () => {
  await render(12)
  checkMarkers(12, 12)
  await act(async () => mock.timers.tick(1))
  assert.equal(new Date().getDate(), 12)
  checkMarkers(13, 12, { inDayWeek: false }) // 일간은 선택한 6~12일만 보여 주므로 진한 원이 없어야 한다.
  await render(14)
  checkMarkers(13, 14)
  await render(13)
  checkMarkers(13, 13)
})

test('토요일 파란색 설정을 켜면 토요일 날짜만 파란색으로 바뀐다', async () => {
  await act(async () => updatePreference('saturdayBlue', true))
  await render(12)

  const saturdays = new Set([5, 12, 19, 26])
  const sundays = new Set([6, 13, 20, 27])
  for (const view of ['aside', 'section']) {
    const buttons = [...doc.querySelectorAll(`main > ${view} button[aria-pressed][aria-label*="월 "]`)]
    for (const button of buttons) {
      const label = button.getAttribute('aria-label')!
      const day = Number(label.match(/12월 (\d+)일/)?.[1])
      if (!Number.isFinite(day)) continue
      const marker = view === 'aside' ? button : button.querySelector('span.tabular-nums')!
      const weekdayLabel = button.querySelector('span.font-label')
      if (saturdays.has(day)) {
        assert.ok(marker.classList.contains('kr-blue-date'), label)
        assert.ok(!marker.classList.contains('kr-red-date'), label)
        if (view === 'section') assert.ok(weekdayLabel?.classList.contains('kr-blue-date'), label)
      } else if (day === 25) {
        assert.ok(marker.classList.contains('kr-red-date'), label)
        assert.ok(!marker.classList.contains('kr-blue-date'), label)
      } else if (sundays.has(day)) {
        assert.ok(marker.classList.contains('kr-red-date'), label)
        assert.ok(!marker.classList.contains('kr-blue-date'), label)
        if (view === 'section') assert.ok(weekdayLabel?.classList.contains('kr-red-date'), label)
      }
    }
  }

  const headers = [...doc.querySelectorAll('main > aside .grid.grid-cols-7 > span')]
  assert.equal(headers.length, 7)
  assert.ok(headers[6]?.classList.contains('kr-blue-date'))
  assert.ok(headers[0]?.classList.contains('kr-red-date'))
})

test('재접속과 같은 주의 자정에도 오늘만 이동하고 선택한 일요일은 빨간색으로 남는다', async () => {
  mock.timers.setTime(Date.parse('2026-12-13T08:00:00+09:00'))
  await render(13, false)
  checkMarkers(13, 13, { showHolidays: false })
  mock.timers.setTime(Date.parse('2026-12-14T23:59:59+09:00'))
  await act(async () => { win.dispatchEvent(new win.Event('online')) })
  checkMarkers(14, 13, { showHolidays: false })
  await act(async () => mock.timers.tick(1000))
  checkMarkers(15, 13, { showHolidays: false })
})

test('선택한 성탄절은 공휴일 설정에 따라 글자색만 바뀌고 오늘의 진한 원은 유지된다', async () => {
  mock.timers.setTime(Date.parse('2026-12-24T09:00:00+09:00'))
  await render(25)
  checkMarkers(24, 25)
  await render(25, false)
  checkMarkers(24, 25, { showHolidays: false })
})

test('음력 달력 설정을 켜면 날짜 아래에 음력 날짜를 함께 보여 준다', async () => {
  await act(async () => updatePreference('lunarCalendar', true))
  await render(15)
  const aside = doc.querySelector('aside')!
  const day = doc.querySelector('section')!
  // 2026년 12월 15일은 음력 11월 7일이에요.
  assert.match(aside.textContent ?? '', /음 11\.7/)
  assert.match(day.textContent ?? '', /음 11\.7/)
  const selected = [...doc.querySelectorAll('button[aria-label]')]
    .find(button => button.getAttribute('aria-label')?.includes('12월 15일'))
  assert.match(selected?.getAttribute('aria-label') ?? '', /음력 11월 7일/)
})
