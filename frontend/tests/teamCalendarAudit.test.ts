import assert from 'node:assert/strict'
import { after, afterEach, test } from 'node:test'
import { Window, type HTMLElement, type HTMLInputElement } from 'happy-dom'
import { act, createElement } from 'react'
import { createServer } from 'vite'

const win = new Window({ url: 'http://localhost/calendar' })
const doc = win.document
const originalFetch = globalThis.fetch
Object.assign(globalThis, {
  window: win, document: doc, localStorage: win.localStorage, React: await import('react'), IS_REACT_ACT_ENVIRONMENT: true,
})
const { createRoot } = await import('react-dom/client')
const vite = await createServer({ configFile: false, server: { middlewareMode: true, hmr: false, watch: null } })
const { default: PlannerApp } = await vite.ssrLoadModule('/src/PlannerApp.tsx')
let root: ReturnType<typeof createRoot>

const me = { id: 2, nickname: '사용자', email: 'test@example.org', situation: 'STUDENT', useType: 'TEAM' }
const span = { id: 8, title: '연말연시기간검증', date: '2026-12-31', endDate: '2027-01-02', startTime: '00:00', endTime: '23:59', privateToMe: false, revision: 0 }
const single = { ...span, id: 9, title: '신년단일검증', date: '2027-01-01', endDate: '2027-01-01' }
const midnight = { ...span, id: 10, title: '자정종료검증', startTime: '22:00', endTime: '00:00', endDate: '2027-01-01' }
const find = (selector: string, text = '') => {
  const el = [...doc.querySelectorAll<HTMLElement>(selector)].find(n => n.textContent.includes(text))
  assert.ok(el, selector + text)
  return el
}
const click = (el: HTMLElement) => act(async () => el.click())
async function render(date = span.date, memo?: (options?: RequestInit) => Response, personal: (typeof span)[] = []) {
  win.history.replaceState(null, '', `/calendar?month=${date.slice(0,7)}&selected=${date}`)
  globalThis.fetch = async (input, options) => {
    const url = new URL(String(input), win.location.href)
    if (url.pathname === '/api/teams/1/memo' && memo) return memo(options)
    const month = url.searchParams.get('month')
    if (url.pathname === '/api/teams/me') return Response.json({ team: { id: 1, name: '예시팀', members: [me] } })
    if (url.pathname === '/api/calendar') return Response.json({ month, labels: [], dayLabels: [], schedules: personal })
    if (url.pathname === '/api/teams/calendar') return Response.json({ teamId: 1, teamName: '예시팀', month, members: [
      { userId: me.id, nickname: me.nickname, dayLabels: [], labels: [], schedules: month === '2026-12' ? [span, midnight] : [span, single] },
    ] })
    if (url.pathname === '/api/calendar/search') return Response.json({ items: [span, single].map(row => ({ ...row, ownerId: me.id, matchDate: url.searchParams.get('q') === '2027-01' ? single.date : row.date })), hasNext: false })
    return new Response(null, { status: 404 })
  }
  root = createRoot(doc.body.appendChild(doc.createElement('div')))
  await act(async () => root.render(createElement(PlannerApp, { me, onLogout() {}, onMeChange() {} })))
  await click(find('button[aria-pressed]', '팀 달력'))
}
afterEach(async () => {
  await act(async () => root.unmount())
  globalThis.fetch = originalFetch
  doc.body.replaceChildren()
  win.localStorage.clear()
})
after(async () => { await vite.close(); await win.happyDOM.close() })
const search = () => click(find('header button[aria-label="일정 및 할 일 검색"]'))
const waitResults = () => act(async () => { await new Promise(resolve => setTimeout(resolve, 270)) })
const mine = () => find('main button[aria-pressed]', '내 일정')
test('팀 날짜 라벨은 회원이 달라도 같은 이름이면 하나만 보이고 개인 라벨은 일정에 붙지 않는다', async () => {
  const date = '2026-12-15'
  win.history.replaceState(null, '', `/calendar?month=2026-12&selected=${date}`)
  const members = [
    { userId: me.id, nickname: me.nickname, labels: [{ id: 11, name: '스터디', color: 'green' }],
      dayLabels: [{ date, labelId: 11 }],
      schedules: [{ id: 1, date, startTime: '09:00', endTime: '10:00', title: '내 스터디', privateToMe: false }] },
    { userId: 3, nickname: '팀원', labels: [{ id: 21, name: '스터디', color: 'green' }],
      dayLabels: [{ date, labelId: 21 }],
      schedules: [{ id: 2, date, startTime: '11:00', endTime: '12:00', title: '팀원 스터디', privateToMe: false }] },
  ]
  globalThis.fetch = async input => {
    const url = new URL(String(input), win.location.href)
    const month = url.searchParams.get('month')
    if (url.pathname === '/api/teams/me') {
      return Response.json({ team: { id: 1, name: '예시팀', members: members.map(m => ({ id: m.userId, nickname: m.nickname })) } })
    }
    if (url.pathname === '/api/calendar') return Response.json({ month, labels: [], dayLabels: [], schedules: [] })
    if (url.pathname === '/api/teams/calendar') return Response.json({ teamId: 1, teamName: '예시팀', month, members })
    return new Response(null, { status: 404 })
  }
  root = createRoot(doc.body.appendChild(doc.createElement('div')))
  await act(async () => root.render(createElement(PlannerApp, { me, onLogout() {}, onMeChange() {} })))
  await click(find('button[aria-pressed]', '팀 달력'))
  await act(async () => { await new Promise(resolve => setTimeout(resolve, 0)) })
  const section = () => doc.querySelector<HTMLElement>('section[aria-label="팀 라벨"]')!
  const study = () => [...section().querySelectorAll<HTMLElement>('button')].filter(button => button.textContent?.includes('스터디'))
  assert.equal(study().length, 1)
  assert.equal(study()[0].getAttribute('aria-pressed'), 'true')
  assert.ok(doc.body.textContent?.includes('내 스터디'))
  assert.ok(doc.body.textContent?.includes('팀원 스터디'))
  // 팀 일정은 모두 라벨이 없어서, 끄면 전부 사라지는 '라벨 없음'은 팀 목록에 넣지 않는다.
  assert.doesNotMatch(section().textContent, /라벨 없음/)
  const dayLabels = () => [...doc.querySelectorAll<HTMLElement>('span')].find(el => el.textContent === '팀 날짜 라벨')?.parentElement?.textContent ?? ''
  assert.match(dayLabels(), /스터디/)
  await click(study()[0])
  assert.equal(study()[0].getAttribute('aria-pressed'), 'false')
  assert.doesNotMatch(dayLabels(), /스터디/)
  assert.ok(doc.body.textContent?.includes('내 스터디'))
  assert.ok(doc.body.textContent?.includes('팀원 스터디'))
  await click(study()[0])
  assert.equal(study()[0].getAttribute('aria-pressed'), 'true')
  assert.match(dayLabels(), /사용자스터디.*팀원스터디/)
  await click(find('section[aria-label="팀원 필터"] button', '팀원'))
  assert.match(dayLabels(), /사용자스터디/)
  assert.doesNotMatch(dayLabels(), /팀원스터디/)
  await click(find('section[aria-label="팀원 필터"] button', '팀원'))
  assert.ok(doc.body.textContent?.includes('내 스터디'))
  assert.ok(doc.body.textContent?.includes('팀원 스터디'))
})

test('내 달력에서 라벨 없음을 껐어도 팀 달력의 일정은 보인다', async () => {
  await render()
  assert.ok(!doc.querySelector('[aria-label="라벨 보기"], section[aria-label="팀 라벨"]'))
  await click(find('button[aria-pressed]', '내 달력'))
  await click(find('section[aria-label="내 캘린더"] button', '라벨 없음'))
  assert.equal(find('section[aria-label="내 캘린더"] button', '라벨 없음').getAttribute('aria-pressed'), 'false')
  await click(find('button[aria-pressed]', '팀 달력'))
  assert.ok(doc.body.textContent.includes(span.title))
})

test('팀 전체 기간 검색은 필터를 바꾸지 않고 고른 일정만 표시한다', async () => {
  await render()
  await click(mine())
  await search()
  await waitResults()
  await click(find('[role="dialog"] button', span.title))
  assert.equal(mine().getAttribute('aria-pressed'), 'false')
  assert.ok(doc.body.textContent.includes(span.title))
  assert.ok(!doc.body.textContent.includes(midnight.title))
  assert.ok(!doc.body.textContent.includes('예정된 일정이 없습니다'))
  await click(find('button[aria-label="일정 패널 접기"]'))
  assert.ok(!doc.body.textContent.includes(span.title))
})

test('팀의 현재 달과 전체 기간 연월 검색 모두 연말 종일과 단일을 찾고 1월 1일을 선택한다', async () => {
  await render(single.date)
  await search()
  await act(async () => {
    const input = find('input[type="search"]') as HTMLInputElement
    Object.getOwnPropertyDescriptor(win.HTMLInputElement.prototype, 'value')!.set!.call(input, '2027-01')
    input.dispatchEvent(new win.Event('input', { bubbles: true }))
  })
  await waitResults()
  const results = () => [span, single].forEach(row => find('[role="dialog"] button', row.title))
  results()
  await act(async () => {
    const sel = doc.querySelector<import('happy-dom').HTMLSelectElement>('[aria-label="검색 기간"]')!
    sel.value = 'month'
    sel.dispatchEvent(new win.Event('change', { bubbles:true }))
  })
  results()
  await click(find('[role="dialog"] button', span.title))
  assert.equal(new URLSearchParams(win.location.search).get('selected'), single.date)
})

test('팀 월간에서 주간으로 전환해도 1월 일정은 보이되 12월 건수에는 포함하지 않는다', async () => {
  await render()
  for (const mode of ['주간', '월간']) {
    assert.match(mine().textContent, /2$/)
    await click(find('header button[aria-label="캘린더 보기 방식"]'))
    await click(find('header [role="menuitemradio"]', mode))
    const deadline = Date.now() + 5000
    while (doc.querySelector('[data-loading-screen]') && Date.now() < deadline) {
      await act(async () => { await new Promise(resolve => setTimeout(resolve, 10)) })
    }
    if (mode === '주간') assert.ok(doc.body.textContent.includes(single.title))
    assert.match(mine().textContent, /2$/)
    assert.match(find('section[aria-label="일정 구분"]').textContent, /2개/)
  }
})

test('모바일 2일·3일 보기는 연말부터 다음 달 일정을 표시하고 스케줄로 돌아간다', async () => {
  win.happyDOM.setInnerWidth(390)
  try {
    await render('2026-12-31')
    const pick = async (label: string) => {
      await click(find('header button[aria-label="메뉴 열기"]'))
      await click(find('#planner-drawer nav[aria-label="캘린더 보기 방식"] button', label))
      const deadline = Date.now() + 5000
      while (doc.querySelector('[data-loading-screen]') && Date.now() < deadline) {
        await act(async () => { await new Promise(resolve => setTimeout(resolve, 10)) })
      }
    }
    for (const count of [2, 3]) {
      await pick(`${count}일`)
      const grid = find(`main [aria-label="${count}일 시간표"]`)
      const dates = [...grid.querySelectorAll('button[aria-pressed]')].map(b => b.getAttribute('aria-label'))
      assert.equal(dates.length, count)
      assert.match(dates[0]!, /^2026년 12월 31일/)
      assert.match(dates[1]!, /^2027년 1월 1일/)
      if (count === 3) assert.match(dates[2]!, /^2027년 1월 2일/)
      assert.ok(grid.textContent.includes(single.title))
      assert.ok(grid.querySelector('.calendar-bands')?.getAttribute('style')?.includes(`repeat(${count},`))
      assert.equal(win.location.search, `?${count}day=2026-12-31`)
    }
    await pick('스케줄')
    assert.ok(find('main section[aria-label*="스케줄"]').textContent.includes(span.title))
    assert.equal(win.location.search, '?schedule=2026-12-31')
  } finally {
    await act(async () => win.happyDOM.setInnerWidth(1024))
  }
})

test('팀 달력에서만 나를 포함한 팀원 필터를 보여 준다', async () => {
  win.happyDOM.setInnerWidth(1280)
  await render()
  const filter = find('section[aria-label="팀원 필터"]')
  assert.ok(filter.textContent?.includes('나'))
  await click(find('button[aria-pressed]', '내 달력'))
  assert.equal(doc.querySelector('section[aria-label="팀원 필터"]'), null)
  assert.equal(doc.querySelector('section[aria-label="멤버 필터"]'), null)
})

test('팀원 필터에서 나를 숨겨도 내 달력은 보이고 돌아오면 팀 필터는 유지된다', async () => {
  const personal = { ...span, id: 42, title: '내 개인 일정', privateToMe: true }
  await render(span.date, undefined, [personal])
  const myFilter = () => find('section[aria-label="팀원 필터"] button[aria-pressed]', '나')
  assert.ok(doc.body.textContent.includes(span.title))
  await click(myFilter())
  assert.ok(!doc.body.textContent.includes(span.title))
  await click(find('button[aria-pressed]', '내 달력'))
  assert.ok(doc.body.textContent.includes(personal.title))
  await click(find('button[aria-pressed]', '팀 달력'))
  assert.equal(myFilter().getAttribute('aria-pressed'), 'false')
  assert.ok(!doc.body.textContent.includes(span.title))
})

test('데스크톱에서 개인·팀 달력 간 이동에만 화면 전환을 적용한다', async () => {
  win.happyDOM.setInnerWidth(1280)
  let transitions = 0
  Object.defineProperty(doc, 'startViewTransition', {
    configurable: true,
    value(update: () => void) {
      transitions++
      update()
    },
  })
  try {
    await render()
    assert.ok(mine())
    await click(find('button[aria-pressed]', '내 달력'))
    assert.equal(find('button[aria-pressed]', '내 달력').getAttribute('aria-pressed'), 'true')
    await click(find('button[aria-pressed]', '내 달력'))
    assert.equal(transitions, 2)
  } finally {
    Reflect.deleteProperty(doc, 'startViewTransition')
  }
})

test('개인 메모를 팀으로 보내지 않고 저장 실패와 동시 편집에도 팀 초안을 보존한다', async () => {
  win.happyDOM.setInnerWidth(1280)
  const writes: unknown[] = []
  const input = async (text: string) => {
    const field = doc.querySelector('textarea')!
    Object.getOwnPropertyDescriptor(win.HTMLTextAreaElement.prototype, 'value')!.set!.call(field, text)
    await act(async () => { field.dispatchEvent(new win.Event('input', { bubbles: true })) })
  }
  const value = () => doc.querySelector('textarea')!.value
  const save = () => click(find('section button', '저장'))
  try {
    await render(span.date, options => {
      if (options?.method === 'PUT') {
        writes.push(JSON.parse(String(options.body)))
        if (writes.length === 1) return new Response(null, { status: 503 })
        if (writes.length === 2) return Response.json({ text: '공유 원고', revision: 2 })
        return Response.json({ message: '충돌' }, { status: 409 })
      }
      return Response.json({ text: '팀 공지', revision: 1 })
    })
    await click(find('button[aria-label="팀 고정 메모"]'))
    assert.equal(value(), '팀 공지')
    await click(find('button[aria-pressed]', '내 달력'))
    assert.equal(value(), '')
    await input('개인 원고')
    await click(find('button[aria-pressed]', '팀 달력'))
    assert.equal(value(), '팀 공지')
    await input('공유 원고')
    assert.equal(writes.length, 0)
    await save()
    assert.equal(value(), '공유 원고')
    assert.ok(doc.body.textContent.includes('저장 실패'))
    await save()
    assert.deepEqual(writes[1], { text: '공유 원고', revision: 1 })
    await input('내 수정')
    await save()
    assert.equal(value(), '내 수정')
    assert.ok(doc.body.textContent.includes('수정 충돌'))
    await click(find('button[aria-pressed]', '내 달력'))
    assert.equal(value(), '개인 원고')
    assert.ok(!JSON.stringify(writes).includes('개인 원고'))
  } finally {
    await act(async () => win.happyDOM.setInnerWidth(1024))
  }
})
