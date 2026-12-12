// 이 파일 한눈에 보기: teamToolsPanel.test.ts
// 팀 약속에서 초대받은 사람의 대답과 초대를 보내는 사람의 동작을 따로 확인해요.
// 예를 들어 영희가 부재중인데 경고만 띄우고 초대를 바로 보내면 안 돼요. 확인 버튼을 눌러야 요청이 한 건 나가야 해요.
// 가상 창과 모의 서버 응답을 사용하므로 실제 팀원에게 연락이 가지 않아요.

import assert from 'node:assert/strict'
import { after, afterEach, beforeEach, test } from 'node:test'
import { Window } from 'happy-dom'
import { createServer } from 'vite'
import { act, createElement } from 'react'

// happy-dom이 가상 문서를 만들고 Vite로 실제 팀 도구 화면을 불러와요.
const win = new Window({url:'http://localhost/'})
Object.assign(globalThis,{window:win,document:win.document,IS_REACT_ACT_ENVIRONMENT:true})
const { createRoot } = await import('react-dom/client')
const server=await createServer({configFile:false, server:{middlewareMode:true,hmr:false,watch:null}})
const { TeamToolsPanel }=await server.ssrLoadModule('/src/review/TeamToolsPanel.tsx')
const doc=win.document, original=globalThis.fetch
const routes:string[]=[]
let changed=0, root:ReturnType<typeof createRoot>
let respond:(url:string,body:unknown)=>unknown
// 검사 전에는 빈 요청 목록을 준비해요. fetch가 받은 주소에서 공통 앞부분을 빼고 routes에 기록한 뒤 respond의 값을 돌려줘요.
beforeEach(()=>{
  routes.length=0; changed=0; root=createRoot(doc.body.appendChild(doc.createElement('div')))
  globalThis.fetch=async(path,init)=>{const url=String(path).replace('/api/calendar/collab',''); routes.push(url);return Response.json(respond(url,init?.body ? JSON.parse(String(init.body)) : null))}
})
// 매 검사 뒤 컴포넌트를 떼고 통신 함수를 원상복구해요. 파일이 끝나면 Vite와 창을 닫아요.
// click은 글자로 버튼을 찾고 assert.ok로 버튼이 있어야 함을 확인한 뒤 눌러요.
afterEach(async()=>{await act(async()=>root.unmount()); doc.body.replaceChildren();globalThis.fetch=original})
after(async()=>{await server.close();await win.happyDOM.close()})
const click=async(label:string)=>act(async()=>{const btn=[...doc.querySelectorAll('button')].find(b=>b.textContent===label); assert.ok(btn,label);btn.click()})
const render=async(scheduleId:number|null)=>act(async()=>root.render(createElement(TeamToolsPanel,{scheduleId,onChanged:()=>{changed++}})))
test('내 일정 선택 없이 받은 초대를 표시하고 본인 답장 API만 사용한다',async()=>{
  // 받은 초대는 42번이에요. 내 달력에서 일정을 따로 선택하지 않아도 받은 편지함의 그 번호에 미정(TENTATIVE)으로 답할 수 있어야 해요.
  respond=(url,body)=>{
    if(url==='/members')return []
    if(url==='/inbox')return [{id:42,host:'민수',date:'2026-12-12',start:'12:00',endDate:null,end:'12:30',reply:'PENDING'}]
    assert.equal(url,'/inbox/42');assert.deepEqual(body,{reply:'TENTATIVE'});return {}
  }
  await render(null);assert.match(doc.body.textContent,/민수님의 일정 초대/);await click('미정')
  assert.match(doc.body.textContent,/내 응답: 미정/);assert.equal(changed,1);assert.ok(!routes.some(p=>p.startsWith('/schedules')))
})
test('부재중 경고를 확인하기 전에는 초대를 쓰지 않는다',async()=>{
  respond=(url,body)=>{
    if(url==='/members')return [{id:7,nickname:'영희'}]
    if(url==='/inbox')return []
    if(url==='/schedules/8')return {away:false,guests:[]}
    // /check는 겹치는 시각을 확인하는 요청, /invites는 실제 초대를 만들 요청이에요. 둘을 구별해 확인 전후의 초대 횟수를 비교해요.
    assert.deepEqual(body,{memberIds:[7]});return url.endsWith('/check')?{conflict:true,awayConflict:true}:{}
  }
  await render(8);const label=[...doc.querySelectorAll('label')].find(el=>el.textContent.includes('영희'))!
  await act(async()=>label.querySelector('input')!.click());await click('선택한 팀원 초대')
  assert.match(doc.body.textContent,/부재중 일정이 겹쳐요/);assert.equal(routes.filter(p=>p.endsWith('/invites')).length,0)
  await click('충돌을 확인하고 초대 보내기');assert.equal(routes.filter(p=>p.endsWith('/invites')).length,1);assert.equal(changed,1)
})
