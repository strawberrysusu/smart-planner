// 이 파일 한눈에 보기: repeatPanel.test.ts
// 반복 일정 창에서 삭제 범위를 잘못 전송하면 한 번만 지우려던 일정이 여러 건 사라질 수 있어요.
// '이번부터'를 고르고 취소·확인을 순서대로 해 보며 어떤 요청이 몇 번 나가는지 검사해요.
// 실제 React 화면을 가상 창에 띄우고 저장은 직접 만든 응답으로 대신해요.

import assert from 'node:assert/strict'
import { test, beforeEach, afterEach, after } from 'node:test'
import { act, createElement } from 'react'
import { Window, type HTMLButtonElement, type HTMLSelectElement } from 'happy-dom'
import { createServer } from 'vite'

// happy-dom이 제공하는 문서에서 입력과 버튼을 찾을 수 있어요. Vite는 현재 RepeatPanel 코드를 읽어 와요.
const win = new Window({url:'http://localhost/'})
const doc = win.document
Object.assign(globalThis,{window:win, document:doc, IS_REACT_ACT_ENVIRONMENT:true})
const {createRoot} = await import('react-dom/client')
const vite = await createServer({configFile:false, server:{middlewareMode:true,hmr:false,watch:null}})
const {RepeatPanel} = await vite.ssrLoadModule('/src/review/RepeatPanel.tsx')
let root: ReturnType<typeof createRoot>
let changes: number
let calls: {method:string; url:string; body?: Record<string,unknown>}[]
let grouped: boolean
const originalFetch = globalThis.fetch
// render로 대상 일정을 정하고 btn으로 표시 글자가 맞는 버튼을 찾아요. act는 React가 클릭 결과를 반영할 때까지 기다리게 해요.
function render(id:number|null) { return act(async()=>root.render(createElement(RepeatPanel,{scheduleId:id,onChanged:()=>{changes++}}))) }
function btn(text:string) { return [...doc.querySelectorAll<HTMLButtonElement>('button')].find(x=>x.textContent===text)! }
function click(text:string) { return act(async()=>btn(text).click()) }
// 검사 전마다 호출 기록과 화면을 새로 준비해요. fetch를 바꿔 GET에 기존 설정을, 변경 요청에는 영향받은 건수를 돌려줘요.
beforeEach(()=>{
  doc.body.replaceChildren(); root=createRoot(doc.body.appendChild(doc.createElement('div'))); calls=[]; changes=0; grouped=false
  globalThis.fetch=async (input,init)=>{
    const url=String(input), method=init?.method||'GET'
    calls.push({url,method,body:init?.body?JSON.parse(String(init.body)):undefined})
    if (method==='GET') return Response.json({schedule:{title:'선택 원본',date:'2032-01-31',startTime:'10:00'},version:'v',frequency:grouped?'MONTHLY':null,
      until:'2032-05-31',weekdays:'',count:3,following:2,originalDate:'2032-03-31'})
    return Response.json({affected:2})
  }
})
// 이전 모의 응답이 다음 검사에 섞이지 않게 화면을 떼고 원래 fetch로 복구해요. 마지막에 Vite와 가상 창도 닫아요.
afterEach(async()=>{await act(async()=>root.unmount()); globalThis.fetch=originalFetch})
after(async()=>{await vite.close();await win.happyDOM.close()})
test('개인 일정이 선택되기 전에는 읽거나 쓸 수 없다',async()=>{
  await render(null);assert.deepEqual(calls,[]);assert.equal(doc.querySelector('button'),null)
})
// WEEKLY를 선택하면 요일 일곱 개가 보여야 해요. 종료일을 입력하지 않았으므로 적용 버튼은 아직 잠겨야 해요.
test('원본 설정은 종료일이 필요하고 매주는 요일 선택을 표시한다',async()=>{
  await render(12); assert.match(doc.body.textContent,/선택 원본/); assert.ok(btn('반복 적용').disabled)
  const freq=doc.querySelector<HTMLSelectElement>('select')!
  await act(async()=>{freq.value='WEEKLY';freq.dispatchEvent(new win.Event('change',{bubbles:true}))})
  assert.equal(doc.querySelectorAll('input[type=checkbox]').length,7);assert.ok(btn('반복 적용').disabled)
})
test('이번부터 삭제는 대상 건수와 재확인 뒤 선택한 ID로 한 번만 보낸다',async()=>{
  // grouped는 반복이 이미 걸린 예시예요. 첫 조회 한 번 뒤에 취소까지는 요청 수가 그대로이고 재확인 후에만 총 두 번이 돼요.
  // 전송 방식은 PUT이고 본문의 action이 DELETE예요. scope와 version으로 어디까지, 어느 판을 보고 요청했는지도 확인해요.
  grouped=true; await render(27);const select=doc.querySelector<HTMLSelectElement>('select')!
  await act(async()=>{select.value='FOLLOWING';select.dispatchEvent(new win.Event('change',{bubbles:true}))})
  await click('선택 범위 삭제'); assert.equal(calls.length,1); assert.ok(btn('이번부터 2건 삭제 확인'))
  await click('취소');assert.equal(calls.length,1)
  await click('선택 범위 삭제');await click('이번부터 2건 삭제 확인')
  assert.equal(calls.length,2);const last=calls[1];assert.equal(last.method,'PUT');assert.equal(last.url,'/api/calendar/repeat/27')
  assert.equal(last.body?.scope,'FOLLOWING'); assert.equal(last.body?.action,'DELETE'); assert.equal(last.body?.version,'v');assert.equal(changes,1)
  assert.match(doc.body.textContent,/2회 삭제했습니다/)
})
