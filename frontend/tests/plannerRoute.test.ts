import assert from 'node:assert/strict'
import { test } from 'node:test'
import { defaultPlannerRoute, parsePlannerRoute, plannerUrl } from '../src/plannerRoute.ts'

const today = '2026-12-14'

test('기본 달력 주소는 /calendar 이고 오늘·월간 보기로 읽는다', () => {
  assert.deepEqual(parsePlannerRoute('/calendar', today), defaultPlannerRoute(today))
  assert.equal(plannerUrl(parsePlannerRoute('/calendar', today), today), '/calendar')
  assert.deepEqual(parsePlannerRoute('/', today), defaultPlannerRoute(today))
})

test('날짜별 보기를 복원하고 기존 목록 링크는 스케줄로 연결한다', () => {
  assert.deepEqual(parsePlannerRoute('/calendar?month=2026-11', today), {
    section: 'calendar', view: 'month', date: '2026-11-14', search: null,
  })
  assert.equal(plannerUrl(parsePlannerRoute('/calendar?month=2026-11', today), today), '/calendar?month=2026-11&selected=2026-11-14')

  for (const mode of ['week', 'day', '2day', '3day', 'schedule'] as const) {
    const route = parsePlannerRoute(`/calendar?${mode}=2026-11-03`, today)
    assert.deepEqual(route, { section: 'calendar', view: mode, date: '2026-11-03', search: null })
    assert.equal(plannerUrl(route, today), `/calendar?${mode}=2026-11-03`)
  }

  const agenda = parsePlannerRoute('/calendar?agenda=2027-01', today)
  assert.deepEqual(agenda, { section: 'calendar', view: 'schedule', date: '2027-01-14', search: null })
  assert.equal(plannerUrl(agenda, today), '/calendar?schedule=2027-01-14')
})

test('일수 보기는 날짜와 1~31 범위의 일수를 주소에 남긴다', () => {
  const route = parsePlannerRoute('/calendar?days=2026-11-03&count=26', today)
  assert.deepEqual(route, {
    section: 'calendar', view: 'days', date: '2026-11-03', search: null, dayCount: 26,
  })
  assert.equal(plannerUrl(route, today), '/calendar?days=2026-11-03&count=26')

  for (const [query, expected] of [
    ['count=1', 1], ['count=9', 9], ['count=31', 31], ['count=02', 2],
    ['count=0', 7], ['count=32', 7], ['count=abc', 7],
  ] as const) {
    const parsed = parsePlannerRoute(`/calendar?days=2026-11-03&${query}`, today)
    assert.equal(parsed.view, 'days')
    assert.equal(parsed.dayCount, expected, query)
  }
  assert.equal(parsePlannerRoute('/calendar?days=2026-11-03', today).dayCount, 7)
})

test('오늘 월간 보기는 ?month= 없이 /calendar 로 줄인다', () => {
  const thisMonth = parsePlannerRoute('/calendar?month=2026-12', today)
  assert.equal(thisMonth.date, today)
  assert.equal(plannerUrl(thisMonth, today), '/calendar')
})

test('할 일 화면은 /task/ 주소를 쓴다', () => {
  assert.deepEqual(parsePlannerRoute('/task/', today), {
    section: 'tasks', view: 'month', date: today, search: null,
  })
  assert.equal(plannerUrl(parsePlannerRoute('/task', today), today), '/task/')
})

test('검색은 ?search= 로 열림과 검색어를 함께 남긴다', () => {
  const empty = parsePlannerRoute('/calendar?search=', today)
  assert.equal(empty.search, '')
  assert.equal(plannerUrl(empty, today), '/calendar?search=')

  const korean = parsePlannerRoute('/calendar?search=' + encodeURIComponent('면접'), today)
  assert.equal(korean.search, '면접')
  assert.equal(plannerUrl(korean, today), '/calendar?search=' + encodeURIComponent('면접'))

  const task = parsePlannerRoute('/task/?search=보고서', today)
  assert.equal(task.section, 'tasks')
  assert.equal(task.search, '보고서')
  assert.equal(plannerUrl(task, today), '/task/?search=' + encodeURIComponent('보고서'))
})

test('없는 날짜·달은 오늘로 되돌리고, 달만 있으면 오늘의 일을 그 달에 맞춘다', () => {
  assert.equal(parsePlannerRoute('/calendar?month=2026-13', today).date, today)
  assert.equal(parsePlannerRoute('/calendar?day=2026-02-30', today).date, today)
  assert.equal(plannerUrl(parsePlannerRoute('/calendar?month=2026-13', today), today), '/calendar')
  assert.equal(parsePlannerRoute('/calendar?month=2024-02', '2026-01-31').date, '2024-02-29')
})

test('사이드 메뉴에서 쓰는 값을 주소에 넣지 않는다', () => {
  const route = parsePlannerRoute('/calendar?month=2026-11&scope=team&settings=1', today)
  assert.deepEqual(route, { section: 'calendar', view: 'month', date: '2026-11-14', search: null })
  assert.equal(plannerUrl(route, today), '/calendar?month=2026-11&selected=2026-11-14')
})

test('월간 검색 결과와 이번 달 선택일은 다음 날 새로고침해도 유지된다', () => {
  for (const date of ['2027-01-01', '2026-12-01', '2028-02-29']) {
    const route = { ...defaultPlannerRoute(today), date }
    const url = plannerUrl(route, today)
    assert.equal(url, `/calendar?month=${date.slice(0, 7)}&selected=${date}`)
    assert.deepEqual(parsePlannerRoute(url, '2026-12-15'), route)
    const search = { ...route, search: '면접' }
    assert.deepEqual(parsePlannerRoute(plannerUrl(search, today), today), search)
    assert.equal(plannerUrl({ ...route, date: today }, today), '/calendar')
  }
})

test('이끼풀·상점·진열장은 각자 주소를 쓰고 예전 이끼풀 주소도 받는다', () => {
  for (const [page, path] of [['kokedama', '/kokedama'], ['shop', '/shop'], ['showcase', '/showcase']] as const) {
    const route = parsePlannerRoute(path, today)
    assert.equal(route.page, page)
    assert.equal(plannerUrl(route, today), path)
    assert.equal(parsePlannerRoute(path + '/', today).page, page)
  }
  assert.equal(parsePlannerRoute('/moss-ball', today).page, 'kokedama')
  assert.equal(plannerUrl(parsePlannerRoute('/moss-ball', today), today), '/kokedama')
})

test('다른 달 또는 잘못된 선택일은 무시하고 월간 외 보기에는 적용하지 않는다', () => {
  for (const selected of ['2027-01-01', '2027-02-29', 'bad']) {
    assert.equal(parsePlannerRoute(`/calendar?month=2027-02&selected=${selected}`, today).date, '2027-02-14')
  }
  assert.equal(parsePlannerRoute('/calendar?week=2027-01-02&selected=2027-01-01', today).date, '2027-01-02')
  assert.equal(parsePlannerRoute('/calendar?month=2027-01-01', today).date, '2027-01-01')
})
