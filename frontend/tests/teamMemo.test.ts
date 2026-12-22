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
