import assert from 'node:assert/strict'
import { after, afterEach, test } from 'node:test'
import { Window, type HTMLButtonElement, type HTMLTextAreaElement } from 'happy-dom'
import { createServer } from 'vite'
import { act, createElement, useEffect } from 'react'

const win = new Window({ url: 'http://localhost/' })
const doc = win.document
Object.assign(globalThis, { window: win, document: doc, IS_REACT_ACT_ENVIRONMENT: true })
const { createRoot } = await import('react-dom/client')
const server = await createServer({ configFile: false, server: { middlewareMode: true, hmr: false, watch: null } })
const { useTeamMemo } = await server.ssrLoadModule('/src/useTeamMemo.ts')
const { ScheduleSplit } = await server.ssrLoadModule('/src/ui/components/ScheduleSplit.tsx')
const realFetch = globalThis.fetch
let root: ReturnType<typeof createRoot>
let memo: { edit(text: string): void; phase: string }

function View() {
  const teamMemo = useTeamMemo(1, 7, true)
  useEffect(() => { memo = teamMemo })
  return createElement(ScheduleSplit, { desktop: true, teamMemo, pinnedMemo: teamMemo.text, onSavePinnedMemo: teamMemo.edit })
}
const box = () => doc.querySelector<HTMLTextAreaElement>('textarea')!
const press = (label: string) => act(async () => [...doc.querySelectorAll<HTMLButtonElement>('button')].find(b => b.textContent === label)!.click())
const focus = () => act(async () => { win.dispatchEvent(new win.Event('focus')) })
const forbidden = () => Response.json({ message: '팀원만 메모를 볼 수 있어요.' }, { status: 403 })
async function open(respond: (method: string) => Response) {
  globalThis.fetch = async (_path, init) => respond(init?.method ?? 'GET')
  root = createRoot(doc.body.appendChild(doc.createElement('div')))
  await act(async () => root.render(createElement(View)))
}
afterEach(async () => { await act(async () => root.unmount()); doc.body.replaceChildren(); globalThis.fetch = realFetch })
after(async () => { await server.close(); await win.happyDOM.close() })

test('팀에서 빠진 뒤 저장하면 고치던 글을 남기고 팀원이 아니라고 알린다', async () => {
  let member = true
  await open(() => member ? Response.json({ text: '회의실 3층', revision: 2 }) : forbidden())
  await act(async () => memo.edit('회의실 3층\n준비물: 노트북'))
  member = false
  await press('저장')
  assert.equal(memo.phase, 'left')
  assert.equal(box().value, '회의실 3층\n준비물: 노트북')
  assert.equal(box().disabled, false)
  assert.equal(box().readOnly, true)
  assert.match(doc.body.textContent, /이제 이 팀의 팀원이 아니어서 저장할 수 없어요/)
  await focus()
  assert.equal(box().value, '회의실 3층\n준비물: 노트북', '다시 조회해도 남는다')
  member = true
  await focus()
  assert.equal(memo.phase, 'ready', '팀에 돌아오면 이어서 저장할 수 있다')
})

test('고치지 않은 팀 메모는 팀에서 빠지면 지우고, 로그인이 풀리면 고치던 글도 지운다', async () => {
  let status = 200
  await open(() => status === 200 ? Response.json({ text: '팀 비밀', revision: 1 }) : new Response(null, { status }))
  status = 403
  await focus()
  assert.equal(box().value, '')
  assert.match(doc.body.textContent, /메모를 볼 수 없어요/)
  status = 200
  await focus()
  assert.equal(box().value, '팀 비밀')
  await act(async () => memo.edit('고치던 글'))
  status = 401
  await focus()
  assert.equal(box().value, '')
  assert.equal(memo.phase, 'denied')
})

for (const [name, reload] of [['다시 연결될 때', false], ['팀 정보를 다시 읽을 때', true]] as const) {
  test(`${name} 팀 조회가 실패해도 쓰던 팀 메모를 잃지 않는다`, async () => {
    const { useCalendarData } = await server.ssrLoadModule('/src/useCalendarData.ts')
    let reachable = true
    let team: { id: number } | null | undefined
    globalThis.fetch = async input => {
      const path = new URL(String(input), win.location.href).pathname
      if (path === '/api/teams/me') return reachable ? Response.json({ team: { id: 7, name: '팀' } }) : new Response(null, { status: 503 })
      if (path === '/api/teams/7/memo') return Response.json({ text: '회의실 3층', revision: 2 })
      return new Response(null, { status: 503 })
    }
    const noop = () => {}
    function Planner({ online, team: teamReloadKey }: { online: number; team: number }) {
      const data = useCalendarData({ scope: 'team', month: '2026-12', gridDates: null, timeZone: 'Asia/Seoul', teamReloadKey, reloadTeam: noop, onlineRetryKey: online, showToast: noop })
      const teamMemo = useTeamMemo(1, data.team?.id, true)
      useEffect(() => { memo = teamMemo; team = data.team })
      return createElement('p', null, teamMemo.text)
    }
    root = createRoot(doc.body.appendChild(doc.createElement('div')))
    const show = (online: number, teamKey: number) => act(async () => {
      root.render(createElement(Planner, { online, team: teamKey }))
      await new Promise(done => setTimeout(done, 20))
    })
    await show(0, 0)
    const draft = '회의실 3층\n준비물: 노트북'
    await act(async () => memo.edit(draft))
    reachable = false
    await (reload ? show(0, 1) : show(1, 0))
    // 팀 구성이 바뀌었을 수 있을 때는 전처럼 팀 화면을 비우고, 연결만 끊겼을 때는 그대로 둔다.
    assert.equal(team?.id ?? null, reload ? null : 7)
    assert.equal(doc.querySelector('p')!.textContent, reload ? '' : draft)
    reachable = true
    await show(reload ? 0 : 2, reload ? 2 : 0)
    assert.equal(team?.id, 7)
    assert.equal(doc.querySelector('p')!.textContent, draft)
  })
}

test('다른 계정으로 바뀌었다 돌아와도 앞 계정에서 쓰던 팀 메모를 되살리지 않는다', async () => {
  globalThis.fetch = async () => Response.json({ text: '회의실 3층', revision: 2 })
  function Member({ user }: { user: number }) {
    const teamMemo = useTeamMemo(user, 7, true)
    useEffect(() => { memo = teamMemo })
    return createElement('p', null, teamMemo.text)
  }
  root = createRoot(doc.body.appendChild(doc.createElement('div')))
  const show = (user: number) => act(async () => root.render(createElement(Member, { user })))
  await show(1)
  await act(async () => memo.edit('나만 보던 초안'))
  assert.equal(doc.querySelector('p')!.textContent, '나만 보던 초안')
  await show(2)
  await show(1)
  assert.equal(doc.querySelector('p')!.textContent, '회의실 3층')
})

test('설정을 닫고 팀을 다시 읽다 실패해도 보던 팀과 쓰던 팀 메모를 비우지 않는다', async () => {
  const { useCalendarData } = await server.ssrLoadModule('/src/useCalendarData.ts')
  let reachable = true
  let name = '팀'
  let data: { team?: { id: number; name: string } | null; refreshTeam(): void }
  globalThis.fetch = async input => {
    const path = new URL(String(input), win.location.href).pathname
    if (path === '/api/teams/me') return reachable ? Response.json({ team: { id: 7, name, members: [] } }) : new Response(null, { status: 503 })
    if (path === '/api/teams/7/memo') return Response.json({ text: '회의실 3층', revision: 2 })
    return new Response(null, { status: 503 })
  }
  const noop = () => {}
  function Planner() {
    const calendar = useCalendarData({ userId: 1, scope: 'team', month: '2026-12', gridDates: null, timeZone: 'Asia/Seoul', teamReloadKey: 0, reloadTeam: noop, onlineRetryKey: 0, showToast: noop, onTeamsChanged: noop })
    const teamMemo = useTeamMemo(1, calendar.team?.id, true)
    useEffect(() => { memo = teamMemo; data = calendar })
    return createElement('p', null, teamMemo.text)
  }
  root = createRoot(doc.body.appendChild(doc.createElement('div')))
  const settle = () => act(async () => { await new Promise(done => setTimeout(done, 20)) })
  await act(async () => root.render(createElement(Planner)))
  await settle()
  await act(async () => memo.edit('회의실 3층\n준비물: 노트북'))
  const before = data!.team
  reachable = false
  await act(async () => data.refreshTeam())
  await settle()
  assert.equal(data!.team, before)
  assert.equal(doc.querySelector('p')!.textContent, '회의실 3층\n준비물: 노트북')
  reachable = true
  name = '바뀐 팀'
  await act(async () => data.refreshTeam())
  await settle()
  assert.equal(data!.team?.name, '바뀐 팀', '연결되면 새로 읽은 팀으로 바뀐다')
  assert.equal(doc.querySelector('p')!.textContent, '회의실 3층\n준비물: 노트북')
})
