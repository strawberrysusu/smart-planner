import assert from 'node:assert/strict'
import { after, afterEach, beforeEach, mock, test } from 'node:test'
import { Window, type HTMLElement } from 'happy-dom'
import { act, createElement as h } from 'react'
import { createServer } from 'vite'

process.env.TZ = 'Pacific/Honolulu'
const win = new Window()
const doc = win.document
Object.assign(globalThis, { window: win, document: doc, IS_REACT_ACT_ENVIRONMENT: true })
const { createRoot } = await import('react-dom/client')
const vite = await createServer({
  configFile: false, optimizeDeps: { noDiscovery: true },
  server: { middlewareMode: true, ws: false, hmr: false, watch: null },
})
const { MonthView } = await vite.ssrLoadModule('/src/ui/components/MonthView.tsx')
const { makeEvent } = await vite.ssrLoadModule('/src/ui/data/serverEvents.ts')
const { SidebarContent } = await vite.ssrLoadModule('/src/ui/components/SidebarContent.tsx')
const { MobileDayView } = await vite.ssrLoadModule('/src/ui/components/MobileDayView.tsx')
const { AgendaView } = await vite.ssrLoadModule('/src/ui/components/AgendaView.tsx')
const { WeekTimeGrid } = await vite.ssrLoadModule('/src/ui/components/WeekTimeGrid.tsx')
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

function checkMarkers(today: number, selected: number, { showHolidays = true } = {}) {
  for (const view of ['aside', 'section']) {
    const buttons = [...doc.querySelectorAll(`main > ${view} button[aria-pressed][aria-label*="월 "]`)]
    if (view === 'section') assert.equal(buttons.length, 1)
    const current = view === 'aside' || selected === today ? today : null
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
      for (const cls of ['bg-light-primary', 'dark:bg-dark-primary', 'text-light-on-primary', 'dark:text-dark-on-primary']) {
        assert.equal(has(cls), isToday, `${context} ${cls}`)
      }
      for (const cls of ['bg-light-tertiary-container', 'dark:bg-dark-tertiary', 'text-light-on-tertiary', 'dark:text-dark-on-tertiary']) {
        assert.equal(has(cls), isSelected && !isToday, `${context} ${cls}`)
      }
      if (!label.includes('12월 ')) continue
      const day = Number(marker.textContent)
      const red = [5, 6, 12, 13, 19, 20, 26, 27].includes(day) || (showHolidays && day === 25)
      assert.equal(has('kr-red-date'), red, context)
      assert.equal(has('kr-red-date-filled'), red && (isToday || isSelected), context)
    }
  }
}

test('서울 12일에서 13일 자정: 선택한 토요일은 녹색 원으로, 새 주의 일요일은 오늘로 표시한다', async () => {
  await render(12)
  checkMarkers(12, 12)
  await act(async () => mock.timers.tick(1))
  assert.equal(new Date().getDate(), 12)
  checkMarkers(13, 12)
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

test('작은달력은 선택일과 포커스 날짜의 음력을 요약하고 초하루와 보름에만 점을 표시한다', async () => {
  await act(async () => updatePreference('lunarCalendar', true))
  await render(15)
  const aside = doc.querySelector('aside')!
  const day = doc.querySelector('main > section')!
  assert.match(day.textContent ?? '', /음 11\.7/)

  const summary = () => aside.querySelector('[data-lunar-summary]')?.textContent ?? ''
  assert.match(summary(), /음력 11월 7일/)
  const buttons = [...aside.querySelectorAll('button[aria-pressed][aria-label*="월 "]')]
  for (const button of buttons) {
    const label = button.getAttribute('aria-label')!
    assert.match(label, /음력 (?:윤)?\d+월 \d+일/)
    assert.doesNotMatch(button.parentElement!.textContent ?? '', /음력|음\s*윤?\d+\./, label)
  }
  const marks = [...aside.querySelectorAll('[data-lunar-mark]')]
  assert.deepEqual(marks.map(mark => mark.closest('button')?.getAttribute('aria-label')?.match(/12월 \d+일/)?.[0]),
    ['12월 9일', '12월 23일'])
  const selected = buttons.find(button => button.getAttribute('aria-pressed') === 'true')
  assert.match(selected?.getAttribute('aria-label') ?? '', /12월 15일.*음력 11월 7일/)

  const next = aside.querySelector<import('happy-dom').HTMLButtonElement>('button[aria-label*="12월 16일"]')!
  await act(async () => next.focus())
  assert.match(summary(), /음력 11월 8일/)
  await act(async () => next.blur())
  assert.match(summary(), /음력 11월 7일/)

  await act(async () => updatePreference('lunarCalendar', false))
  assert.equal(aside.querySelector('[data-lunar-summary], [data-lunar-mark]'), null)
  assert.equal(aside.querySelector('button[aria-label*="음력"], [title*="음력"]'), null)
})

async function renderMonth(width = 1280, enabled = true) {
  mock.timers.setTime(Date.parse('2026-12-16T12:00:00+09:00'))
  const events = Array.from({ length: 5 }, (_, i) => makeEvent({
    id: i + 1, date: '2026-12-31', title: `연말 일정 ${i + 1}`, privateToMe: false,
    startTime: `${10 + i}:00`, endTime: `${11 + i}:00`,
  }, { id: 2, name: '업무', color: 'blue' }, '2', {}, `s-${i + 1}`))
  await act(async () => {
    win.happyDOM.setInnerWidth(width)
    updatePreference('lunarCalendar', enabled)
    root.render(h(MonthView, { selectedDate: '2026-12-09', selectedEventId: null, dailyCapacity: 10, events }))
  })
}

test('주 번호를 켜면 월간 각 주의 첫 칸에만 ISO 주차가 보이고 끄면 사라진다', async () => {
  await act(async () => updatePreference('weekNumbers', true))
  await renderMonth()
  const marks = [...doc.querySelectorAll('.month-week-number')]
  assert.deepEqual(marks.map(mark => mark.getAttribute('title')), ['49주차', '50주차', '51주차', '52주차', '53주차', '1주차'])
  assert.ok(marks.every(mark => mark.closest('.month-cell') === mark.closest('.month-week')?.firstElementChild))
  await act(async () => updatePreference('weekNumbers', false))
  assert.equal(doc.querySelector('.month-week-number'), null)
})

function cell(day: number) {
  const date = `2026-12-${String(day).padStart(2, '0')}`
  const node = doc.querySelector(`.month-cell[data-restore-date="${date}"]`)
  assert.ok(node, date)
  return node
}

function checkMeter(day: number, label: string, percent: number) {
  const meter = cell(day).querySelector('.month-load')!
  assert.equal(meter.textContent, '')
  assert.equal(meter.getAttribute('aria-label'), label)
  assert.equal(meter.querySelector<HTMLElement>('.month-load-track > div')?.style.width, `${percent}%`)
}

function checkLunar(day: number, expected: string) {
  const labels = cell(day).querySelectorAll('.month-lunar')
  assert.deepEqual([...labels].map(label => label.textContent?.trim()), [expected], `12월 ${day}일`)
}

test('오늘과 선택일을 구분하고 초하루·보름과 평일 음력을 표시한다', async () => {
  await renderMonth()
  checkLunar(9, '11.1')
  checkLunar(16, '11.8')
  checkLunar(23, '11.15')
  assert.ok(cell(9).querySelector('button[aria-pressed="true"]'))
  const today = cell(16).querySelector('button[aria-current="date"]')
  assert.equal(today?.textContent, '16')
  assert.match(today?.getAttribute('aria-label') ?? '', /음력 11월 8일/)
})

test('선택한 날짜는 녹색 원으로 표시하고 휴일 숫자 색을 유지한다', async () => {
  await renderMonth()
  const selected = cell(9).querySelector('button[aria-pressed="true"]')!
  for (const cls of ['rounded-full', 'bg-light-tertiary-container', 'dark:bg-dark-tertiary', 'text-light-on-tertiary', 'dark:text-dark-on-tertiary']) {
    assert.ok(selected.classList.contains(cls), cls)
  }
  assert.ok(!selected.classList.contains('ring-2'))

  await act(async () => root.render(h(MonthView, {
    selectedDate: '2026-12-13', selectedEventId: null, dailyCapacity: 10, events: [],
  })))
  const holiday = cell(13).querySelector('button[aria-pressed="true"]')!
  assert.ok(holiday.classList.contains('bg-light-tertiary-container'))
  assert.ok(holiday.classList.contains('kr-red-date-filled'))
})

test('음력을 켜도 일요일과 성탄절 날짜의 빨간색을 유지한다', async () => {
  await renderMonth()
  checkLunar(13, '11.5')
  checkLunar(25, '11.17')
  for (const day of [13, 25]) {
    assert.ok(cell(day).querySelector('button.kr-red-date'))
    assert.ok(cell(day).querySelector('.month-lunar.kr-red-date'))
  }
  assert.equal(cell(24).querySelector('button.kr-red-date'), null)
})

test('개인 휴무 라벨을 붙인 평일은 빨갛지 않고, 공휴일의 근무 라벨은 표시를 꺼도 남는다', async () => {
  const dayLabels = [
    { date: '2026-12-24', labelId: 1, customName: '내 휴무' },
    { date: '2026-12-25', labelId: 1, customName: '오전 근무' },
  ]
  for (const showHolidays of [true, false]) {
    await act(async () => root.render(h(MonthView, { selectedDate: '2026-12-09', selectedEventId: null,
      dailyCapacity: 10, events: [], dayLabels, showHolidays })))
    for (const [day, name, red] of [[24, '내 휴무', false], [25, '오전 근무', showHolidays]] as const) {
      const button = doc.querySelector(`.month-cell[data-restore-date="2026-12-${day}"] button[aria-pressed]`)!
      assert.match(button.getAttribute('aria-label')!, new RegExp(name))
      assert.equal(button.classList.contains('kr-red-date'), red, `${day} ${showHolidays}`)
    }
  }
})

test('말일에 일정이 많아도 음력과 일정 세 건, 더보기 두 건을 함께 표시한다', async () => {
  await renderMonth()
  checkLunar(31, '11.23')
  assert.equal(cell(31).querySelectorAll('.month-single').length, 3)
  assert.match(cell(31).querySelector('.month-more')?.textContent ?? '', /^\+2/)
})

test('음력을 끄면 데스크톱과 모바일 모두 날짜와 접근성 문구에서 음력을 뺀다', async () => {
  for (const width of [1280, 320]) {
    await renderMonth(width, false)
    assert.ok(cell(16).querySelector('button[aria-current="date"]'))
    assert.equal(doc.querySelector('.month-lunar, .month-cell [aria-label*="음력"], .month-cell [title*="음력"]'), null)
  }
})

test('좁은 모바일에서는 12월 중 초하루와 보름만 음력을 표시한다', async () => {
  await renderMonth(320)
  checkLunar(9, '11.1')
  checkLunar(23, '11.15')
  assert.equal(doc.querySelectorAll('.month-cell[data-restore-date^="2026-12-"] .month-lunar').length, 2)
  assert.equal(cell(16).querySelector('.month-lunar'), null)
  assert.equal(cell(31).querySelectorAll('.month-single').length, 1)
  assert.match(cell(31).querySelector('.month-more')?.textContent ?? '', /^\+4/)
})

test('음력과 화면 폭에 관계없이 모든 칸의 마지막 행에 스푼 막대를 둔다', async () => {
  for (const width of [1280, 390]) for (const enabled of [true, false]) {
    await renderMonth(width, enabled)
    assert.equal(doc.querySelectorAll('.month-cell > .month-load:last-child').length, 42)
    assert.equal(doc.querySelectorAll('.month-week').length, 6)
    assert.ok(doc.querySelector('.month-cell[data-restore-date="2027-01-09"]'))
    assert.equal(doc.querySelector('.month-cell > :first-child .month-load'), null)
    assert.ok(cell(31).querySelector('.month-more + .month-load'))
    checkMeter(16, '0 / 10 점', 0)
    checkMeter(31, '12.5 / 10 점', 100)
  }
})

test('미완료 할 일의 중간·가득·회복과 완료된 할 일을 구분한다', async () => {
  const tasks = [5, 10, -3, 9].map((spoons, i) => ({ dueDate: `2026-12-${15 + i}`, spoons, completed: i === 3 }))
  await act(async () => root.render(h(MonthView, {
    selectedDate: '2026-12-16', selectedEventId: null, dailyCapacity: 10, events: [], tasks,
  })))
  checkMeter(15, '5 / 10 점', 50)
  checkMeter(16, '10 / 10 점', 100)
  checkMeter(17, '-3 점', 30)
  checkMeter(18, '0 / 10 점', 0)
})

test('일간·주간·스케줄의 음력은 한국어 표기를 지키고 영어와 일본어에서는 그 말로 적는다', async () => {
  const event = makeEvent({ id: 1, date: '2026-12-24', title: 'A', startTime: '10:00', endTime: '11:00', privateToMe: false },
    { id: 2, name: 'B', color: 'blue' }, '2', {}, 's-1')
  const props = {
    selectedDate: '2026-12-24', events: [event], showHolidays: false, walkAdded: true, dailyCapacity: 10, selectedEventId: null,
    visibleLayers: { recovery: true, focus: true, collab: true }, onSelectDate() {}, onSelectEvent() {}, onCreateAtSlot() {}, onAcceptSuggestedWalk() {},
  }
  try {
    await act(async () => updatePreference('lunarCalendar', true))
    for (const [language, label, full] of [
      ['ko', '음 11.16', '음력 11월 16일'], ['en', 'Lunar 11.16', 'Lunar month 11, day 16'], ['ja', '旧暦 11.16', '旧暦11月16日'],
    ]) {
      await act(async () => { await updatePreference('language', language) })
      for (const [name, view] of [['스케줄', AgendaView], ['일간', MobileDayView], ['주간', WeekTimeGrid]]) {
        await act(async () => root.render(h(view, props)))
        const shown = [...doc.querySelectorAll('span[title]')].filter(node => node.getAttribute('title') === full)
        assert.deepEqual(shown.map(node => node.textContent), [label], `${language} ${name}`)
        assert.ok([...doc.querySelectorAll('button[aria-label]')].some(node => node.getAttribute('aria-label')!.includes(full)), `${language} ${name}`)
        if (language !== 'ko') assert.doesNotMatch(doc.body.innerHTML, /음력|음 /, `${language} ${name}`)
      }
    }
  } finally {
    await act(async () => { await updatePreference('language', 'ko') })
  }
})
