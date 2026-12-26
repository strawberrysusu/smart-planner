import assert from 'node:assert/strict'
import { after, afterEach, beforeEach, test } from 'node:test'
import { Window } from 'happy-dom'
import { act, createElement } from 'react'
import { createServer } from 'vite'
import { addDays, koreanDate, todayKey } from '../src/dates.ts'

const win = new Window({ url: 'http://localhost/' })
const doc = win.document
Object.assign(globalThis, { window: win, document: doc, IS_REACT_ACT_ENVIRONMENT: true })
const { createRoot } = await import('react-dom/client')
const server = await createServer({ configFile: false, server: { middlewareMode: true, hmr: false, watch: null } })
const { default: LoginPreview } = await server.ssrLoadModule('/src/LoginPreview.tsx')
const { updatePreference, resetSettingsPreferencesForTest } = await server.ssrLoadModule('/src/settingsPreferences.ts')
const { getMonthGridDates } = await server.ssrLoadModule('/src/ui/utils/calendarUtils.ts')
let root: ReturnType<typeof createRoot>
beforeEach(async t => {
  assert.ok('mock' in t && 'after' in t)
  const requests = t.mock.method(globalThis, 'fetch', async () => Response.json([]))
  const browserRequests = t.mock.method(win, 'fetch', async () => win.Response.json([]))
  t.after(() => {
    assert.equal(requests.mock.callCount(), 0)
    assert.equal(browserRequests.mock.callCount(), 0)
  })
  doc.body.replaceChildren()
  root = createRoot(doc.body.appendChild(doc.createElement('div')))
  await act(async () => root.render(createElement(LoginPreview)))
})
afterEach(async () => {
  await act(async () => root.unmount())
  resetSettingsPreferencesForTest()
})
after(async () => { await server.close(); await win.happyDOM.close() })

const button = (name: string) => [...doc.querySelectorAll('button')].find(b => (b.getAttribute('aria-label') || b.textContent) === name)!
const click = async (name: string) => act(async () => button(name).click())
const selected = () => doc.querySelector('.lp-grid button[aria-pressed="true"]')!
const task = () => doc.querySelector<import('happy-dom').HTMLInputElement>('input[type=checkbox]')!
const events = () => doc.querySelectorAll('li')

async function enterTitle(value: string) {
  const input = doc.querySelector<import('happy-dom').HTMLInputElement>('input[type=text]')!
  await act(async () => {
    Object.getOwnPropertyDescriptor(win.HTMLInputElement.prototype, 'value')!.set!.call(input, value)
    input.dispatchEvent(new win.Event('input', { bubbles: true }))
  })
}

test('미리보기: 예시 일정 두 건과 할 일 한 건, 접기 상태와 대상 연결', async () => {
  const toggle = button('예시 일정 보기')
  assert.equal(toggle.getAttribute('aria-expanded'), 'false')
  const panel = doc.getElementById(toggle.getAttribute('aria-controls')!) as import('happy-dom').HTMLElement
  await click('예시 일정 보기')
  assert.equal(panel.dataset.expanded, 'true')
  assert.equal(events().length, 2)
  assert.equal(doc.querySelectorAll('input[type=checkbox]').length, 1)
  assert.ok(task().disabled)
  await click('예시 일정 접기')
  assert.equal(panel.dataset.expanded, 'false')
})

function assertMonth(first: string, weekStartsOn: 'monday' | 'saturday', weekday: number) {
  const [year, month] = first.split('-').map(Number)
  const cells = [...doc.querySelectorAll('.month-cell')]
  const dates = cells.map(cell => cell.getAttribute('data-restore-date'))
  assert.ok(dates[0], '월간 달력 첫 칸에 data-restore-date가 있어야 한다')
  assert.equal(new Date(dates[0]).getUTCDay(), weekday)
  assert.deepEqual(dates, getMonthGridDates(year, month - 1, weekStartsOn).map(({ iso }: { iso: string }) => iso))
  return dates
}

for (const [start, weekday] of [['monday', 1], ['saturday', 6]] as const) {
  test(`비게스트: ${start} 시작 월간 달력에 앞뒤 달 날짜를 채우고 서버 요청 없이 이동한다`, async () => {
    await act(async () => updatePreference('weekStartsOn', start))
    const first = todayKey().slice(0, 8) + '01'
    const previous = addDays(first, -1).slice(0, 8) + '01'
    const next = addDays(first, 31).slice(0, 8) + '01'
    const move = async (label: string) => {
      const nav = doc.querySelector<import('happy-dom').HTMLButtonElement>(`button[aria-label="${label}"]`)
      assert.ok(nav)
      await act(async () => nav.click())
    }
    const current = assertMonth(first, start, weekday)
    await move('이전 달')
    const before = assertMonth(previous, start, weekday)
    await move('다음 달')
    assertMonth(first, start, weekday)
    await move('다음 달')
    const after = assertMonth(next, start, weekday)
    const grids = [before, current, after]
    const months = [previous, first, next]
    assert.ok(grids.some((grid, i) => grid.includes(addDays(months[i], -1))))
    assert.ok(grids.some((grid, i) => grid.includes(addDays(months[i], 31).slice(0, 8) + '01')))
  })
}

test('비게스트: 오늘의 두 칩과 하단 일정을 확인하고 날짜 선택 후 게스트로 전환한다', async () => {
  const today = todayKey()
  const other = [...doc.querySelectorAll(`.month-cell[data-restore-date^="${today.slice(0, 8)}"]`)]
    .find(cell => !cell.querySelector('.month-single'))?.getAttribute('data-restore-date')
  assert.ok(other, '이번 달에 일정이 없는 날짜가 있어야 한다')
  const day = (date: string) => doc.querySelector<import('happy-dom').HTMLButtonElement>(
    `.month-cell[data-restore-date="${date}"] button[aria-pressed]`,
  )!
  assert.ok(day(today), '월간 달력에 오늘 날짜 버튼이 있어야 한다')
  assert.equal(doc.querySelector('button[aria-current=date]'), day(today))
  assert.equal(day(today).getAttribute('aria-pressed'), 'true')
  const todayChips = () => doc.querySelectorAll(`[data-restore-date="${today}"] .month-single`)
  const chips = todayChips()
  assert.equal(chips.length, 2)
  for (const title of ['팀 주간 회의', '한강 러닝']) {
    assert.ok([...chips].some(chip => chip.textContent.includes(title)))
    assert.ok([...events()].some(event => event.textContent.includes(title)))
  }
  await act(async () => day(other).click())
  assert.equal(day(other).getAttribute('aria-pressed'), 'true')
  assert.equal(doc.querySelector('.lp-summary strong')?.textContent, koreanDate(other))
  assert.equal(events().length, 0)
  await act(async () => day(today).click())
  assert.equal(events().length, 2)
  await click('게스트로 체험하기')
  assert.equal(doc.querySelector('.month-cell'), null)
  assert.equal(doc.activeElement, selected())
  assert.equal(selected().getAttribute('aria-current'), 'date')
  assert.equal(task().disabled, false)
  await click('체험 종료')
  assert.equal(todayChips().length, 2)
  assert.ok(task().disabled)
})

test('방향키로 이동한 날짜에만 일정 추가, 월 이동 후 재조회 및 삭제', async () => {
  await click('게스트로 체험하기')
  assert.equal(doc.activeElement, selected())
  await act(async () => {
    selected().dispatchEvent(new win.KeyboardEvent('keydown', { key: 'ArrowRight', bubbles: true }))
  })
  const tomorrow = koreanDate(addDays(todayKey(), 1))
  assert.equal(selected().getAttribute('aria-label'), tomorrow)
  assert.equal(doc.activeElement, selected())
  assert.equal(events().length, 0)
  await enterTitle('   ')
  assert.ok(button('일정 추가').disabled)
  await enterTitle('  서점 방문  ')
  await click('일정 추가')
  assert.equal(events().length, 1)
  await click('다음 달')
  assert.equal(events().length, 0)
  await click('이전 달')
  await click(`${tomorrow}, 일정 1건`)
  await click('서점 방문 삭제')
  assert.equal(events().length, 0)
  assert.equal(doc.activeElement, doc.querySelector<import('happy-dom').HTMLInputElement>('input[type=text]'))
  await click('오늘')
  assert.equal(events().length, 2)
})

test('게스트 종료 시 변경한 예시 일정, 할 일 체크와 입력값을 모두 폐기', async () => {
  await click('게스트로 체험하기')
  await act(async () => task().click())
  assert.ok(task().checked)
  await click('팀 주간 회의 삭제')
  await enterTitle('임시 일정')
  await click('일정 추가')
  assert.ok(button('임시 일정 삭제'))
  await enterTitle('미완성 입력')
  await click('체험 종료')
  assert.ok(task().disabled)
  assert.equal(task().checked, false)
  assert.ok(doc.body.textContent.includes('팀 주간 회의'))
  await click('게스트로 체험하기')
  assert.equal(task().checked, false)
  assert.equal(doc.querySelector<import('happy-dom').HTMLInputElement>('input[type=text]')!.value, '')
  assert.equal(events().length, 2)
  assert.ok(!doc.body.textContent.includes('임시 일정'))
  assert.equal(win.localStorage.length, 0)
  assert.equal(win.sessionStorage.length, 0)
})

async function switchToJapanese() {
  await act(async () => {
    await updatePreference('language', 'ja')
    // App의 Session이 언어 설정을 구독하고 미리보기를 다시 렌더링한다.
    root.render(createElement(LoginPreview))
  })
}

test('일본어 미리보기와 게스트 달력의 일정, 날짜, 입력란, 접근성 문구를 확인한다', async () => {
  await switchToJapanese()
  await click('サンプルの予定を表示')
  const assertLocalized = () => {
    assert.doesNotMatch(doc.body.textContent, /[가-힣]/)
    for (const el of doc.querySelectorAll('[aria-label], [title], [placeholder]')) {
      for (const attr of ['aria-label', 'title', 'placeholder']) {
        assert.doesNotMatch(el.getAttribute(attr) ?? '', /[가-힣]/)
      }
    }
    assert.ok(doc.body.textContent.includes('チームの定例会議'))
    assert.ok(doc.body.textContent.includes('発表資料の確認'))
  }
  assertLocalized()
  await click('ゲストとして体験する')
  assertLocalized()
  assert.match(selected().getAttribute('aria-label')!, /月\d+日（.）、予定2件/)
  await enterTitle('書店に寄る')
  await click('予定を追加')
  await click('「書店に寄る」を削除')
  assert.equal(events().length, 2)
})

test('게스트 체험 중 언어를 바꿀 때 예시만 번역하고 직접 입력한 제목과 변경 내용은 보존한다', async () => {
  await click('게스트로 체험하기')
  await click('팀 주간 회의 삭제')
  await enterTitle('한강 러닝')
  await click('일정 추가')
  await act(async () => task().click())
  await enterTitle('입력 중')
  await switchToJapanese()

  assert.ok(button('「한강 러닝」を削除'))
  assert.ok(button('「漢江沿いのランニング」を削除'))
  assert.equal(events().length, 2)
  assert.ok(task().checked)
  const input = doc.querySelector<import('happy-dom').HTMLInputElement>('input[type=text]')!
  assert.equal(input.value, '입력 중')
  assert.equal(input.placeholder, '新しい予定')
  await click('「한강 러닝」を削除')
  assert.equal(events().length, 1)
  await click('体験を終了')
})

test('서울 자정과 탭 복귀 시 오늘 표시만 이동하고 예시 일정과 선택일은 보존한다', async t => {
  t.mock.timers.enable({ apis: ['Date', 'setTimeout'], now: Date.parse('2026-12-20T14:59:59Z') })
  await click('게스트로 체험하기')
  const current = () => doc.querySelector('.lp-grid button[aria-current=date]')?.getAttribute('aria-label')
  assert.equal(current(), `${koreanDate('2026-12-20')}, 일정 2건`)
  await act(async () => t.mock.timers.tick(1000))
  assert.equal(current(), koreanDate('2026-12-21'))
  assert.equal(events().length, 2)
  t.mock.timers.setTime(Date.parse('2026-12-22T00:00:00Z'))
  await act(async () => { doc.dispatchEvent(new win.Event('visibilitychange')) })
  assert.equal(current(), koreanDate('2026-12-22'))
  assert.equal(selected().getAttribute('aria-label'), `${koreanDate('2026-12-20')}, 일정 2건`)
  await click('체험 종료')
})

test('자정 알림이 지연돼도 다른 달에서 오늘을 누르면 새해 첫날을 다시 계산한다', async t => {
  t.mock.timers.enable({ apis: ['Date'], now: Date.parse('2026-12-31T14:59:59Z') })
  await click('게스트로 체험하기')
  await click('이전 달')
  t.mock.timers.setTime(Date.parse('2026-12-31T15:00:00Z'))
  await click('오늘')
  assert.equal(selected().getAttribute('aria-label'), koreanDate('2027-01-01'))
  assert.equal(selected().getAttribute('aria-current'), 'date')
  assert.equal(events().length, 0)
  await click('이전 달')
  await click(`${koreanDate('2026-12-31')}, 일정 2건`)
  assert.equal(events().length, 2)
})

test('좁은 미리보기에서도 두 시간 칩을 각각 선택하면 해당 일정이 강조된다', async () => {
  const width = win.innerWidth
  try {
    await act(async () => win.happyDOM.setInnerWidth(390))
    await click('예시 일정 보기')
    const chips = doc.querySelectorAll(`[data-restore-date="${todayKey()}"] .month-single button`)
    assert.equal(chips.length, 2)
    for (const [index, chip] of [...chips].entries()) {
      await act(async () => (chip as import('happy-dom').HTMLButtonElement).click())
      const row = events()[index]
      assert.equal(row.dataset.focused, 'true')
      assert.ok(chip.textContent.startsWith(row.querySelector('time')!.textContent))
      assert.ok(chip.textContent.includes(row.lastElementChild!.textContent))
    }
  } finally {
    await act(async () => win.happyDOM.setInnerWidth(width))
  }
})

test('시간 칩은 한 번에 하나만 선택되고 날짜를 다시 누르면 선택이 해제된다', async () => {
  const cell = doc.querySelector(`[data-restore-date="${todayKey()}"]`)!
  const chips = [...cell.querySelectorAll<import('happy-dom').HTMLButtonElement>('.month-single button')]
  const pressed = () => chips.map(chip => chip.getAttribute('aria-pressed'))
  assert.deepEqual(pressed(), ['false', 'false'])
  await act(async () => chips[0].click())
  assert.deepEqual(pressed(), ['true', 'false'])
  await act(async () => chips[1].click())
  assert.deepEqual(pressed(), ['false', 'true'])
  await act(async () => button('오늘').click())
  assert.deepEqual(pressed(), ['false', 'false'])
})
