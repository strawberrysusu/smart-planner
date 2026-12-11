import assert from 'node:assert/strict'
import { test, beforeEach, afterEach, after } from 'node:test'
import { act, createElement } from 'react'
import { Window, type HTMLButtonElement, type HTMLSelectElement } from 'happy-dom'
import { createServer } from 'vite'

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
function render(id:number|null) { return act(async()=>root.render(createElement(RepeatPanel,{scheduleId:id,onChanged:()=>{changes++}}))) }
function btn(text:string) { return [...doc.querySelectorAll<HTMLButtonElement>('button')].find(x=>x.textContent===text)! }
function click(text:string) { return act(async()=>btn(text).click()) }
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
afterEach(async()=>{await act(async()=>root.unmount()); globalThis.fetch=originalFetch})
after(async()=>{await vite.close();await win.happyDOM.close()})
test('개인 일정이 선택되기 전에는 읽거나 쓸 수 없다',async()=>{
  await render(null);assert.deepEqual(calls,[]);assert.equal(doc.querySelector('button'),null)
})
test('원본 설정은 종료일이 필요하고 매주는 요일 선택을 표시한다',async()=>{
  await render(12); assert.match(doc.body.textContent,/선택 원본/); assert.ok(btn('반복 적용').disabled)
  const freq=doc.querySelector<HTMLSelectElement>('select')!
  await act(async()=>{freq.value='WEEKLY';freq.dispatchEvent(new win.Event('change',{bubbles:true}))})
  assert.equal(doc.querySelectorAll('input[type=checkbox]').length,7);assert.ok(btn('반복 적용').disabled)
})
test('이번부터 삭제는 대상 건수와 재확인 뒤 선택한 ID로 한 번만 보낸다',async()=>{
  grouped=true; await render(27);const select=doc.querySelector<HTMLSelectElement>('select')!
  await act(async()=>{select.value='FOLLOWING';select.dispatchEvent(new win.Event('change',{bubbles:true}))})
  await click('선택 범위 삭제'); assert.equal(calls.length,1); assert.ok(btn('이번부터 2건 삭제 확인'))
  await click('취소');assert.equal(calls.length,1)
  await click('선택 범위 삭제');await click('이번부터 2건 삭제 확인')
  assert.equal(calls.length,2);const last=calls[1];assert.equal(last.method,'PUT');assert.equal(last.url,'/api/calendar/repeat/27')
  assert.equal(last.body?.scope,'FOLLOWING'); assert.equal(last.body?.action,'DELETE'); assert.equal(last.body?.version,'v');assert.equal(changes,1)
  assert.match(doc.body.textContent,/2회 삭제했습니다/)
})
