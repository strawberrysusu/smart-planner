import assert from 'node:assert/strict'
import { after, test } from 'node:test'
import { act, createElement } from 'react'
import { Window, type HTMLInputElement } from 'happy-dom'
import { createServer } from 'vite'

const win = new Window({ url: 'http://localhost/' })
Object.assign(globalThis, { window: win, document: win.document, IS_REACT_ACT_ENVIRONMENT: true })
const { createRoot } = await import('react-dom/client')
const vite = await createServer({ configFile: false, server: { middlewareMode: true, hmr: false, watch: null } })
const { RemindersPanel } = await vite.ssrLoadModule('/src/review/RemindersPanel.tsx')
const doc = win.document
const root = createRoot(doc.body.appendChild(doc.createElement('div')))
const realFetch = globalThis.fetch
const calls: string[] = []
let changed = 0
async function render(id: number | null) {
  await act(async () => root.render(createElement(RemindersPanel, { scheduleId: id, onChanged: () => changed++ })))
}
const boxes = () => Array.from(doc.querySelectorAll<HTMLInputElement>('input[type=checkbox]'))
after(async () => { globalThis.fetch = realFetch; await act(async () => root.unmount()); await vite.close(); await win.happyDOM.close() })

test('선택 없음, 기존 알림과 추가 알림 표시, 하루 전 추가·해제 및 실패 후 재조회', async () => {
  let extra = false; let reject = false
  globalThis.fetch = async (url, init) => {
    calls.push(`${init?.method} ${url}`)
    if (reject) return new Response(JSON.stringify({ message: '이미 지난 알림 시각이에요.' }), { status: 400 })
    if (init?.method === 'PUT') extra = true
    if (init?.method === 'DELETE') extra = false
    return new Response(JSON.stringify({ primaryMinutes: 10, extraMinutes: extra ? [1440] : [] }))
  }
  await render(null); assert.equal(calls.length, 0); assert.match(doc.body.textContent, /먼저 선택/)
  await render(12); assert.deepEqual(calls, ['GET /api/schedules/12/extra-reminders']); assert.equal(boxes().length, 5)
  assert.ok(boxes()[1].checked && boxes()[1].disabled)
  await act(async () => boxes()[4].click()); assert.equal(boxes()[4].checked, true); assert.equal(changed, 1)
  await act(async () => boxes()[4].click()); assert.equal(boxes()[4].checked, false); assert.equal(changed, 2)
  assert.deepEqual(calls.slice(-2), ['PUT /api/schedules/12/extra-reminders/1440','DELETE /api/schedules/12/extra-reminders/1440'])
  reject = true; await act(async () => boxes()[4].click()); assert.match(doc.querySelector('[role=alert]')!.textContent, /이미 지난/)
  assert.equal(changed, 2); reject = false
  await act(async () => doc.querySelector('button')!.click()); assert.equal(doc.querySelector('[role=alert]'), null)
  await render(17); assert.equal(calls.at(-1), 'GET /api/schedules/17/extra-reminders')
})

test('대상 일정을 바꾼 뒤 앞 일정의 늦은 조회가 현재 선택을 덮지 않는다', async () => {
  let finish!: (response: Response) => void
  globalThis.fetch = async url => String(url).includes('/29/') ? new Promise<Response>(done => { finish = done })
    : new Response(JSON.stringify({ primaryMinutes: 5, extraMinutes: [1440] }))
  await render(29); await render(30)
  assert.ok(boxes()[0].checked && boxes()[4].checked)
  await act(async () => finish(new Response(JSON.stringify({ primaryMinutes: 10, extraMinutes: [] }))))
  assert.ok(boxes()[0].checked && !boxes()[1].checked && boxes()[4].checked)
})

test('지난 시각은 안내하고 기존 추가만 해제하며 기본 알림은 유지한다', async () => {
  let extras = [1440, 10]
  globalThis.fetch = async (url, init) => {
    if (init?.method === 'DELETE') extras = extras.filter(n => !String(url).endsWith(`/${n}`))
    return Response.json({ primaryMinutes: 10, extraMinutes: extras, expiredMinutes: [60, 1440] })
  }
  await render(41)
  assert.ok(boxes()[3].disabled && !boxes()[4].disabled)
  assert.match(boxes()[3].parentElement!.textContent, /이미 지난 시각/)
  await act(async () => boxes()[4].click())
  assert.ok(!boxes()[4].checked && boxes()[4].disabled)
  await act(async () => boxes()[1].click())
  assert.ok(boxes()[1].checked && boxes()[1].disabled)
  assert.deepEqual(extras, [])
})

test('행을 누르면 응답 전 표시하고 저장 거절 시 원래 상태로 복구한다', async () => {
  let finish!: (response: Response) => void
  globalThis.fetch = async (_, init) => init?.method === 'PUT' ? new Promise<Response>(done => { finish = done })
    : Response.json({ primaryMinutes: null, extraMinutes: [30] })
  await render(42)
  await act(async () => doc.querySelector('label')!.click())
  assert.ok(boxes()[0].checked && boxes()[2].checked)
  assert.match(doc.querySelector('label')!.textContent, /저장 중/)
  await act(async () => finish(Response.json({ message: '거절' }, { status: 400 })))
  assert.ok(!boxes()[0].checked && boxes()[2].checked)
  assert.match(doc.querySelector('[role=alert]')!.textContent, /거절/)
})
