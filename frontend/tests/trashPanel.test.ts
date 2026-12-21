// 이 파일 한눈에 보기: trashPanel.test.ts
// 휴지통에서 고른 일정만 복원되는지, 방금 지운 일정의 실행 취소가 다른 계정에 이어지지 않는지 확인해요.
// 예를 들어 바깥에서 선택한 번호는 999여도 휴지통에서 고른 9번을 되살려야 해요.
// 브라우저 대신 happy-dom, 서버 대신 테스트용 fetch를 사용하므로 실제 일정이나 휴지통을 건드리지 않아요.

import assert from 'node:assert/strict'
import { after, test } from 'node:test'
import { act, createElement } from 'react'
import { Window, type HTMLButtonElement, type HTMLElement } from 'happy-dom'
import { createServer } from 'vite'

const win = new Window({ url: 'http://localhost/' })
const doc = win.document
Object.assign(globalThis, { window: win, document: doc, IS_REACT_ACT_ENVIRONMENT: true })
const { createRoot } = await import('react-dom/client')
// Vite에서 화면, 실행 취소 도구, 회원 번호를 기억하는 모듈을 함께 불러와요.
const vite = await createServer({ configFile: false, server: {middlewareMode:true,hmr:false,watch:null} })
const { offerTrashUndo } = await vite.ssrLoadModule('/src/review/trashUndo.ts')
const { setCurrentUserId } = await vite.ssrLoadModule('/src/api.ts')
const { TrashPanel } = await vite.ssrLoadModule('/src/review/TrashPanel.tsx')
const root = createRoot(doc.body.appendChild(doc.createElement('div')))
// 원래 통신 함수를 기억해요. after에서 이 파일의 검사가 다 끝나면 함수·화면·Vite·가상 창을 정리해요.
const realFetch = globalThis.fetch
const row = {id:9,revision:3,title:'중간 점검',startTime:'10:00',endTime:'11:00',date:'2030-12-31',endDate:'2031-01-02',expiresAt:'2031-01-31T10:00'}
after(async () => { globalThis.fetch = realFetch; await act(async () => root.unmount()); await vite.close(); await win.happyDOM.close() })

test('휴지통 패널: 기간·만료 표시, 실패 안내 후 원본 ID/삭제 판 번호로만 복원', async () => {
  const paths: string[] = []; let attempt = 0; let changed = 0
  setCurrentUserId(1)
  // 요청 순서를 paths에 적어요. 첫 복원에는 충돌(409) 안내를, 두 번째에는 성공했지만 답 본문이 없는 204를 돌려줘요.
  globalThis.fetch = async (url, init) => {
    paths.push(`${init?.method} ${url}`)
    if (init?.method === 'GET') return new Response(JSON.stringify({ items: attempt === 2 ? [] : [row], hasMore:false }))
    return ++attempt === 1 ? new Response(JSON.stringify({message:'자리가 없어요.'}), {status:409}) : new Response(null, {status:204})
  }
  // act로 실제 TrashPanel의 화면 갱신을 기다려요. assert.match는 표시한 기간·만료 문구에 필요한 내용이 있는지 봐요.
  await act(async () => root.render(createElement(TrashPanel, {scheduleId:999, onChanged:() => changed++})))
  assert.match(doc.body.textContent, /2030-12-31 ~ 2031-01-02/); assert.match(doc.body.textContent, /2031-01-31 10:00 만료/)
  const restore = doc.querySelector<HTMLButtonElement>('button[aria-label="중간 점검 · 2030-12-31 · 10:00 · #9 복원"]')!
  await act(async () => restore.click()); assert.match(doc.querySelector('[role=alert]')!.textContent, /자리가 없어요/)
  assert.equal(changed, 0); await act(async () => restore.click()); assert.equal(changed, 1)
  // deepEqual로 조회 → 복원 실패 → 재시도 → 다시 조회 순서까지 비교해요. revision=3은 삭제된 시점의 판 번호예요.
  assert.deepEqual(paths,['GET /api/calendar/trash?page=0','POST /api/calendar/trash/9/restore?revision=3','POST /api/calendar/trash/9/restore?revision=3','GET /api/calendar/trash?page=0'])
  assert.match(doc.body.textContent, /휴지통이 비었어요/)
})

test('삭제 직후 실행취소는 가장 최근 삭제만 처리하고 바뀐 계정에서는 전송하지 않는다', async () => {
  const paths: string[] = []; let changed = 0
  setCurrentUserId(1)
  globalThis.fetch = async url => { paths.push(String(url)); return new Response(null,{status:204}) }
  // 8번, 9번을 차례로 지운 상황을 만들어요. 실행 취소 안내가 하나만 남고 눌렀을 때 9번만 요청해야 해요.
  offerTrashUndo(8,1,() => changed++); offerTrashUndo(9,3,() => changed++)
  assert.equal(doc.querySelectorAll('.planner-trash-undo').length,1)
  await act(async () => doc.querySelector<HTMLButtonElement>('.planner-trash-undo button')!.click())
  assert.equal(changed,1); assert.deepEqual(paths,['/api/calendar/trash/9/restore?revision=3'])
  // 11번 삭제 후 계정이 바뀌면 눌러도 요청 수가 그대로이고 실행 취소 안내만 닫혀야 해요.
  offerTrashUndo(11,2,() => changed++); setCurrentUserId(2)
  await act(async () => doc.querySelector<HTMLButtonElement>('.planner-trash-undo button')!.click()); assert.equal(changed,1)
  assert.equal(paths.length,1); assert.equal(doc.querySelector('.planner-trash-undo'),null)
})


test('삭제 알림은 요약과 분리된 전용 행에서 날짜와 제목을 텍스트로 알린다', () => {
  const slot = doc.createElement('div')
  slot.id = 'planner-undo-slot'
  doc.body.append(slot)
  offerTrashUndo(12, 2, () => {}, { date: '2027-01-01', title: '<새해>' })
  assert.equal(slot.querySelector('[role=status]')?.textContent, '2027-01-01 · <새해> 삭제')
  slot.querySelector<HTMLButtonElement>('button:last-child')!.click()
  assert.equal(slot.childElementCount, 0)
  slot.remove()
})

test('휴지통에서 중복 복원을 취소하고 실행취소로 동의하면 해당 판 번호만 재전송한다', async () => {
  setCurrentUserId(1)
  const paths: string[] = []
  let changed = 0
  const dialog = () => doc.querySelector<HTMLElement>('[role="alertdialog"]')
  const answer = (action: 'cancel' | 'confirm') => act(async () => {
    dialog()!.querySelector<HTMLButtonElement>(`button[data-action="${action}"]`)!.click()
  })
  globalThis.fetch = async (url, init) => {
    if (init?.method === 'GET') return Response.json({ items: [row], hasMore: false })
    paths.push(String(url))
    if (String(url).endsWith('&keepBoth=true')) return new Response(null, { status: 204 })
    return Response.json({ code: 'DUPLICATE_SCHEDULE', message: '기존 #33 · 같은 일정' }, { status: 409 })
  }
  try {
    await act(async () => root.render(createElement(TrashPanel, {key:'duplicate', scheduleId:null, onChanged:() => changed++})))
    await act(async () => doc.querySelector<HTMLButtonElement>('button[aria-label="중간 점검 · 2030-12-31 · 10:00 · #9 복원"]')!.click())
    assert.equal(changed, 0)
    assert.match(dialog()!.textContent!, /기존 #33 · 같은 일정[\s\S]*모두 유지/)
    await answer('cancel')
    assert.equal(dialog(), null)
    assert.match(doc.querySelector('[role=alert]')!.textContent, /취소/)
    offerTrashUndo(row.id, row.revision, () => changed++)
    await act(async () => doc.querySelector<HTMLButtonElement>('.planner-trash-undo button')!.click())
    assert.ok(dialog())
    await answer('confirm')
    const path = '/api/calendar/trash/9/restore?revision=3'
    assert.deepEqual(paths, [path, path, path + '&keepBoth=true'])
    assert.equal(changed, 1)
    assert.equal(dialog(), null)
  } finally {
    doc.querySelector<HTMLButtonElement>('.planner-trash-undo button:last-child')?.click()
  }
})

test('같은 제목의 휴지통 일정은 날짜·시각과 종일 여부, 같은 시각도 개별 번호로 구별한다', async () => {
  const items = [row, { ...row, id: 10 }, { ...row, id: 11, date: '2031-01-01', startTime: '00:00', endTime: '23:59' }]
  globalThis.fetch = async () => Response.json({ items, hasMore: false })
  await act(async () => root.render(createElement(TrashPanel, {key:'names',scheduleId:null,onChanged() {}})))
  const names = [...doc.querySelectorAll('.planner-trash-list button')].map(el => el.getAttribute('aria-label'))
  assert.deepEqual(names, ['중간 점검 · 2030-12-31 · 10:00 · #9 복원', '중간 점검 · 2030-12-31 · 10:00 · #10 복원', '중간 점검 · 2031-01-01 · 종일 · #11 복원'])
})
