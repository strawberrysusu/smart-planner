import assert from 'node:assert/strict'
import { after, afterEach, test } from 'node:test'
import { Window, type HTMLElement } from 'happy-dom'
import { act, createElement } from 'react'
import { createServer } from 'vite'

const win = new Window({ url: 'http://localhost/team' })
const doc = win.document
const originalFetch = globalThis.fetch
Object.assign(globalThis, {
  window: win, document: doc, localStorage: win.localStorage, React: await import('react'), IS_REACT_ACT_ENVIRONMENT: true,
})
const { createRoot } = await import('react-dom/client')
const vite = await createServer({ configFile: false, server: { middlewareMode: true, hmr: false, watch: null } })
const { default: TeamPage } = await vite.ssrLoadModule('/src/TeamPage.tsx')
let root: ReturnType<typeof createRoot>
let months = 0
let removedMe = false
let posts: { path: string; body: unknown }[] = []

const members = [{ id: 1, nickname: '첫째' }, { id: 2, nickname: '둘째' }]
const find = (selector: string, text = '') => {
  const el = [...doc.querySelectorAll<HTMLElement>(selector)].find((n) => n.textContent.includes(text))
  assert.ok(el, selector + text)
  return el
}
const click = (el: HTMLElement) => act(async () => el.click())

async function open(meId: number) {
  posts = []
  months = 0
  removedMe = false
  let team = { id: 5, name: '예시팀', inviteCode: 'AAAAAA', members }
  globalThis.fetch = async (input, init) => {
    const url = new URL(String(input), win.location.href)
    if (init?.method === 'POST') {
      posts.push({ path: url.pathname, body: JSON.parse(String(init.body)) })
      team = url.pathname === '/api/teams/invite-code'
        ? { ...team, inviteCode: 'BBBBBB' }
        : { ...team, members: members.slice(0, 1) }
      return Response.json({ team })
    }
    if (url.pathname === '/api/teams/me') return Response.json({ team: removedMe ? null : team })
    if (url.pathname === '/api/teams/calendar') {
      months += 1
      return Response.json({ teamId: 5, teamName: '예시팀', month: url.searchParams.get('month'), members: team.members.map((m) => (
        { userId: m.id, nickname: m.nickname, labels: [], dayLabels: [], schedules: [] })) })
    }
    return new Response(null, { status: 404 })
  }
  root = createRoot(doc.body.appendChild(doc.createElement('div')))
  await act(async () => root.render(createElement(TeamPage, { meId, onAddEvent() {} })))
  await act(async () => { await new Promise((resolve) => setTimeout(resolve, 0)) })
  await click(find('[data-team-info-toggle]'))
}
afterEach(async () => {
  await act(async () => root.unmount())
  globalThis.fetch = originalFetch
  doc.body.replaceChildren()
})
after(async () => { await vite.close(); await win.happyDOM.close() })

const confirm = (label: string) => click(find('[role="dialog"] button, [role="alertdialog"] button', label))

test('팀을 만들거나 가입하기 전에 각 언어로 공유 범위와 팀 변경 시 설정 유지를 안내한다', async () => {
  const { updatePreference, resetSettingsPreferencesForTest } = await vite.ssrLoadModule('/src/settingsPreferences.ts')
  globalThis.fetch = async () => Response.json({ team: null })
  root = createRoot(doc.body.appendChild(doc.createElement('div')))
  try {
    for (const [language, details] of [
      ['ko', ['가입 전', '주소', '회의 링크', '메모', '나만 보기', '날짜', '시간', '팀 달력에 표시되지', '목록별로', '목표 전체', '팀을 바꿔도 공유 설정은 유지']],
      ['en', ['before', 'address', 'meeting link', 'notes', 'only me', 'date', 'time', 'hidden from the team calendar', 'task list', 'all goals', 'sharing settings carry over']],
      ['ja', ['参加前', '住所', '会議リンク', 'メモ', '自分だけ表示', '日時', 'チームカレンダーには表示されません', 'リストごと', 'すべての目標', 'チームを変えても共有設定は引き継がれます']],
    ] as const) {
      await updatePreference('language', language)
      await act(async () => root.render(createElement(TeamPage, { meId: 1, onAddEvent() {} })))
      const notice = find('.notice-box').textContent.toLowerCase()
      for (const detail of details) assert.ok(notice.includes(detail), detail)
      assert.doesNotMatch(notice, /비공개 일정|private event|非公開の予定/)
      assert.equal(doc.querySelectorAll('form').length, 2)
    }
  } finally {
    resetSettingsPreferencesForTest()
  }
})

test('방장은 초대 코드를 새로 만들고 팀원을 내보낸다', async () => {
  await open(1)
  await click(find('button', '새 코드 만들기'))
  await confirm('새 코드 만들기')
  assert.ok(doc.body.textContent.includes('BBBBBB'))
  assert.deepEqual(posts, [{ path: '/api/teams/invite-code', body: { teamId: 5 } }])
})

test('방장이 확인한 팀원만 내보낸다', async () => {
  await open(1)
  await click(find('button[aria-label="둘째 내보내기"]'))
  assert.deepEqual(posts, [])
  await confirm('내보내기')
  assert.deepEqual(posts, [{ path: '/api/teams/members/remove', body: { teamId: 5, userId: 2 } }])
  assert.ok(!doc.querySelector('button[aria-label="둘째 내보내기"]'))
  assert.equal(months, 2)
  assert.ok(!doc.body.textContent.includes('둘째'))
})

test('방장이 아니면 내보내기와 새 코드 버튼이 없다', async () => {
  await open(2)
  assert.ok(doc.body.textContent.includes('방장'))
  assert.ok(!doc.querySelector('button[aria-label$="내보내기"]'))
  assert.ok(![...doc.querySelectorAll('button')].some((button) => button.textContent.includes('새 코드 만들기')))
})

test('내보내진 뒤 팀 설정을 열면 옛 팀 화면을 치운다', async () => {
  await open(2)
  await click(find('[data-team-info-toggle]'))
  removedMe = true
  await click(find('[data-team-info-toggle]'))
  await act(async () => { await new Promise((resolve) => setTimeout(resolve, 0)) })
  assert.ok(!doc.querySelector('[data-team-info-toggle]'))
})

test('내보내기 뒤 달력을 다시 불러오지 못해도 이전 팀원은 보이지 않는다', async () => {
  await open(1)
  const fetchTeam = globalThis.fetch
  globalThis.fetch = (input, init) => String(input).includes('/api/teams/calendar')
    ? Promise.resolve(new Response(null, { status: 503 }))
    : fetchTeam(input, init)
  await click(find('button[aria-label="둘째 내보내기"]'))
  await confirm('내보내기')
  assert.equal(months, 1)
  assert.ok(!doc.body.textContent.includes('둘째'))
})

test('팀 관리를 열어 두면 30초마다 조용히 다시 읽고, 고른 일정과 실패하기 전 달력은 그대로 둔다', async () => {
  const { todayKey } = await vite.ssrLoadModule('/src/dates.ts')
  const startInterval = win.setInterval
  let tick = async () => {}
  win.setInterval = (callback, ms) => {
    if (ms === 30_000) tick = async () => { await callback() }
    return startInterval.call(win, callback, ms)
  }
  const calls: boolean[] = []
  let titles = ['주간 회의']
  let status = 200
  globalThis.fetch = async (input, init) => {
    const url = new URL(String(input), win.location.href)
    if (url.pathname === '/api/teams/me') return Response.json({ team: status === 404 ? null : { id: 5, name: '예시팀', inviteCode: 'AAAAAA', members } })
    calls.push(new Headers(init?.headers).get('X-Planner-Background') === '1')
    if (status !== 200) return Response.json({ message: '서버 점검 중' }, { status })
    return Response.json({ teamId: 5, teamName: '예시팀', month: url.searchParams.get('month'), members: members.map((m) => ({
      userId: m.id, nickname: m.nickname, labels: [], dayLabels: [],
      schedules: m.id === 1 ? [] : titles.map((title, i) => (
        { id: i + 1, date: todayKey(), title, startTime: `1${i}:00`, endTime: `1${i}:30`, privateToMe: false })),
    })) })
  }
  const panel = () => find('aside').textContent
  try {
    root = createRoot(doc.body.appendChild(doc.createElement('div')))
    await act(async () => root.render(createElement(TeamPage, { meId: 1, onAddEvent() {} })))
    await click(find('aside button', '주간 회의'))
    assert.ok(panel().includes('일정을 고치거나 지우려면 내 달력에서 그 일정을 열어 주세요.'))

    const detail = find('aside h3', '주간 회의')
    await act(tick)
    assert.deepEqual(calls, [false, true], '세션을 늘리지 않는 조회여야 한다')
    titles = ['주간 회의', '새 약속']
    await act(tick)
    assert.ok(find('aside h3', '주간 회의') === detail, '보던 일정이 닫히지 않는다')
    await click(find('aside button', '돌아가기'))
    assert.match(panel(), /주간 회의.*새 약속/)

    status = 503
    await act(tick)
    assert.equal(doc.querySelector('[role=alert]'), null)
    assert.match(panel(), /주간 회의.*새 약속/)

    calls.length = 0
    Object.defineProperty(doc, 'hidden', { configurable: true, value: true })
    await act(tick)
    assert.deepEqual(calls, [])
    Object.defineProperty(doc, 'hidden', { configurable: true, value: false })

    status = 404
    await act(tick)
    await act(async () => { await new Promise((resolve) => setTimeout(resolve, 0)) })
    assert.match(doc.body.textContent, /팀 정보가 바뀌었어요.*지금은 들어가 있는 팀이 없어요/)
  } finally {
    win.setInterval = startInterval
  }
})
