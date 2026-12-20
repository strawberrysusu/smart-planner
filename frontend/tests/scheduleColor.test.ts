import assert from 'node:assert/strict'
import { after, test } from 'node:test'
import { Window } from 'happy-dom'
import { createElement } from 'react'
import { renderToStaticMarkup } from 'react-dom/server'
import { createServer } from 'vite'
import { COLOR_CHOICES, swatches } from '../src/labelColors.ts'
import type { CalendarEvent } from '../src/ui/types/calendar.ts'

const vite = await createServer({ configFile: false, server: { middlewareMode: true, hmr: false, watch: null, ws: false } })
const { makeEvent, labelOn } = await vite.ssrLoadModule('/src/ui/data/serverEvents.ts')
const { getEventColorClasses } = await vite.ssrLoadModule('/src/ui/utils/calendarUtils.ts')
const { MonthView } = await vite.ssrLoadModule('/src/ui/components/MonthView.tsx')
const { WeekTimeGrid } = await vite.ssrLoadModule('/src/ui/components/WeekTimeGrid.tsx')
const win = new Window()
after(async () => { await vite.close(); await win.happyDOM.close() })

const date = '2026-12-09'
const day = { date, labelId: -1, customColor: 'green', customName: '휴식' }
const label = labelOn([], [day], date)
const source = { id: 1, date, title: '일정', startTime: '09:00', endTime: '10:00', privateToMe: false }
const event = (eventColor?: string | null, patch = {}): CalendarEvent =>
  makeEvent({ ...source, eventColor, ...patch }, label, '2', {}, 's-1')

function checkColor(classes: string, name: string) {
  const tokens = classes.split(/\s+/)
  assert.deepEqual(tokens.filter(c => /^(dark:)?bg-/.test(c)), [`bg-[${swatches[name]}]`])
  assert.ok(tokens.includes(['orange', 'yellow'].includes(name) ? 'text-[#171717]' : 'text-white'))
  assert.ok(!tokens.some(c => c.startsWith('dark:text-')))
}

test('서버 허용 일곱 색만 선택하고 일정 색을 지우면 기타 날짜의 견본색을 복원한다', () => {
  assert.deepEqual(COLOR_CHOICES.map(c => c.name), ['blue', 'purple', 'green', 'orange', 'teal', 'yellow', 'gray'])
  for (const value of [undefined, null, '']) checkColor(getEventColorClasses(event(value)).chip, 'green')
  const hidden = makeEvent({ ...source, id: null, eventColor: 'yellow' }, label, '2', {}, 't-2-hidden')
  assert.equal(hidden.eventColor, undefined)
  assert.equal(hidden.customLabelColor, undefined)
  assert.equal(getEventColorClasses(hidden).chip, 'bg-olive-label text-on-olive-label')
  const holiday = { ...event('yellow'), isHoliday: true, colorLabel: 'holiday-red' }
  assert.equal(getEventColorClasses(holiday).chip, 'bg-holiday-red text-on-holiday-red')
})

for (const { name, text } of COLOR_CHOICES) {
  test(`${text}: 날짜 분류를 유지하고 라이트·다크에서 단일 카드와 종일 막대를 같은 견본색으로 표시한다`, () => {
    const one = event(name)
    const allDay = event(name, { startTime: '00:00', endTime: '23:59', endDate: '2026-12-10' })
    assert.equal(allDay.isAllDay, true)
    assert.equal(one.eventColor, name)
    assert.deepEqual([one.calendarId, one.layer, one.spoons, one.customLabelColor], ['-1', 'recovery', event().spoons, 'green'])
    const classes = getEventColorClasses(one)
    assert.equal(classes.labelName, text)
    for (const style of [classes.card, classes.compactCard, classes.chip, classes.badge]) checkColor(style, name)
    const props = { selectedDate: date, selectedEventId: null, tasks: [], dailyCapacity: 10, visibleLayers: { focus: true, collab: true, recovery: true } }
    for (const View of [MonthView, WeekTimeGrid]) {
      const events = [one, { ...allDay, id: 's-2', title: '종일' }]
      win.document.body.innerHTML = renderToStaticMarkup(createElement(View, { ...props, events }))
      const card = win.document.querySelector('[title^="일정 ·"]')
      const band = win.document.querySelector('.calendar-band')
      assert.ok(card && band)
      checkColor(card.className, name)
      checkColor(band.className, name)
    }
  })
}

test('일정에 정한 라벨이 먼저이고, 지운 라벨이면 날짜 라벨을 따라간다', async () => {
  const { labelForTeam } = await vite.ssrLoadModule('/src/ui/data/serverEvents.ts')
  const labels = [{ id: 3, name: '과제', color: 'purple' }, { id: 5, name: '새 이름', color: 'blue' }]
  const show = (labelId: number, extra = {}) => makeEvent(
    { ...source, id: 1, occurrenceLabel: { labelId, customName: '옛 이름', customColor: 'teal' }, ...extra },
    labels[0], '1', {}, 's-1', undefined, labels)
  assert.deepEqual([show(5).calendarId, show(5).occurrenceLabel.customName, show(5).customLabelName], ['5', '새 이름', undefined])
  assert.deepEqual([show(99).calendarId, show(99).occurrenceLabel], ['3', null])
  assert.deepEqual([show(-1).calendarId, show(-1).customLabelName], ['-1', '옛 이름'])
  assert.equal(show(5, { recurring: true }).customLabelName, '옛 이름')
  const member = { labels, dayLabels: [{ date, labelId: 3 }] }
  const name = (labelId: number | null) => labelForTeam(member, { date, labelId })?.name
  assert.deepEqual([name(5), name(-1), name(99), name(null)], ['새 이름', '기타', '과제', '과제'])
})

for (const labelId of [-1, 7]) {
  test(`개인 회차 라벨 ${labelId}은 날짜 라벨보다 우선하고 팀 카드와 날짜 배지에 노출되지 않는다`, async () => {
    const { customLabelsByDate } = await vite.ssrLoadModule('/src/ui/data/serverEvents.ts')
    const occurrenceLabel = { labelId, customName: '회차 전용', customColor: 'purple' }
    const one = event(null, { occurrenceLabel })
    assert.deepEqual(one.occurrenceLabel, occurrenceLabel)
    assert.equal(one.calendarId, String(labelId))
    assert.equal(one.customLabelName, '회차 전용')
    assert.equal(one.customLabelColor, 'purple')
    assert.equal(customLabelsByDate([one]).size, 0)
    checkColor(getEventColorClasses(one).chip, 'purple')
    const overridden = event('orange', { occurrenceLabel })
    checkColor(getEventColorClasses(overridden).chip, 'orange')
    assert.equal(overridden.layer, one.layer)
    assert.equal(event(null, { occurrenceLabel: null }).customLabelName, '휴식')
    for (const id of [1, null]) {
      const team = makeEvent({ ...source, id, occurrenceLabel }, { id: 2, name: '업무', color: 'blue' }, '2', {}, `t-2-${id}`)
      assert.equal(team.occurrenceLabel, undefined)
      assert.equal(team.customLabelName, undefined)
      assert.equal(team.customLabelColor, undefined)
      assert.equal(team.calendarId, '2')
    }
  })
}

test('종일 여부는 서버 값이 우선이고 구버전 응답에서만 시각을 사용한다', () => {
  const times = { startTime: '00:00', endTime: '23:59' }
  assert.equal(event(null, times).isAllDay, true)
  assert.equal(event(null, { ...times, allDay: false }).isAllDay, false)
  assert.equal(event(null, { ...times, allDay: true }).isAllDay, true)
})
