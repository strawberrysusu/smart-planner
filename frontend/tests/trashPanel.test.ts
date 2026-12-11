import assert from 'node:assert/strict'
import { after, test } from 'node:test'
import { act, createElement } from 'react'
import { Window, type HTMLButtonElement } from 'happy-dom'
import { createServer } from 'vite'

const win = new Window({ url: 'http://localhost/' })
const doc = win.document
Object.assign(globalThis, { window: win, document: doc, IS_REACT_ACT_ENVIRONMENT: true })
const { createRoot } = await import('react-dom/client')
const vite = await createServer({ configFile: false, server: {middlewareMode:true,hmr:false,watch:null} })
const { offerTrashUndo } = await vite.ssrLoadModule('/src/review/trashUndo.ts')
const { setCurrentUserId } = await vite.ssrLoadModule('/src/api.ts')
const { TrashPanel } = await vite.ssrLoadModule('/src/review/TrashPanel.tsx')
const root = createRoot(doc.body.appendChild(doc.createElement('div')))
const realFetch = globalThis.fetch
const row = {id:9,revision:3,title:'중간 점검',date:'2030-12-31',endDate:'2031-01-02',expiresAt:'2031-01-31T10:00'}
after(async () => { globalThis.fetch = realFetch; await act(async () => root.unmount()); await vite.close(); await win.happyDOM.close() })

test('휴지통 패널: 기간·만료 표시, 실패 안내 후 원본 ID/삭제 판 번호로만 복원', async () => {
  const paths: string[] = []; let attempt = 0; let changed = 0
  setCurrentUserId(1)
  globalThis.fetch = async (url, init) => {
    paths.push(`${init?.method} ${url}`)
    if (init?.method === 'GET') return new Response(JSON.stringify({ items: attempt === 2 ? [] : [row], hasMore:false }))
    return ++attempt === 1 ? new Response(JSON.stringify({message:'자리가 없어요.'}), {status:409}) : new Response(null, {status:204})
  }
  await act(async () => root.render(createElement(TrashPanel, {scheduleId:999, onChanged:() => changed++})))
  assert.match(doc.body.textContent, /2030-12-31 ~ 2031-01-02/); assert.match(doc.body.textContent, /2031-01-31 10:00 만료/)
  const restore = doc.querySelector<HTMLButtonElement>('button[aria-label="중간 점검 복원"]')!
  await act(async () => restore.click()); assert.match(doc.querySelector('[role=alert]')!.textContent, /자리가 없어요/)
  assert.equal(changed, 0); await act(async () => restore.click()); assert.equal(changed, 1)
  assert.deepEqual(paths,['GET /api/calendar/trash?page=0','POST /api/calendar/trash/9/restore?revision=3','POST /api/calendar/trash/9/restore?revision=3','GET /api/calendar/trash?page=0'])
  assert.match(doc.body.textContent, /휴지통이 비었어요/)
})

test('삭제 직후 실행취소는 가장 최근 삭제만 처리하고 바뀐 계정에서는 전송하지 않는다', async () => {
  const paths: string[] = []; let changed = 0
  setCurrentUserId(1)
  globalThis.fetch = async url => { paths.push(String(url)); return new Response(null,{status:204}) }
  offerTrashUndo(8,1,() => changed++); offerTrashUndo(9,3,() => changed++)
  assert.equal(doc.querySelectorAll('.planner-trash-undo').length,1)
  await act(async () => doc.querySelector<HTMLButtonElement>('.planner-trash-undo button')!.click())
  assert.equal(changed,1); assert.deepEqual(paths,['/api/calendar/trash/9/restore?revision=3'])
  offerTrashUndo(11,2,() => changed++); setCurrentUserId(2)
  await act(async () => doc.querySelector<HTMLButtonElement>('.planner-trash-undo button')!.click()); assert.equal(changed,1)
  assert.equal(paths.length,1); assert.equal(doc.querySelector('.planner-trash-undo'),null)
})
