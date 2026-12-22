import assert from 'node:assert/strict'
import { after, afterEach, beforeEach, test } from 'node:test'
import { Window } from 'happy-dom'
import { createServer } from 'vite'
import { act, createElement } from 'react'

const win = new Window({url:'http://localhost/'})
Object.assign(globalThis,{window:win,document:win.document,IS_REACT_ACT_ENVIRONMENT:true})
const { createRoot } = await import('react-dom/client')
const server=await createServer({configFile:false, server:{middlewareMode:true,hmr:false,watch:null}})
const { TeamToolsPanel }=await server.ssrLoadModule('/src/review/TeamToolsPanel.tsx')
const doc=win.document, original=globalThis.fetch
const routes:string[]=[]
let changed=0, root:ReturnType<typeof createRoot>
let respond:(url:string,body:unknown)=>unknown
beforeEach(()=>{
  routes.length=0; changed=0; root=createRoot(doc.body.appendChild(doc.createElement('div')))
  globalThis.fetch=async(path,init)=>{const url=String(path).replace('/api/calendar/collab',''); routes.push(url);return Response.json(respond(url,init?.body ? JSON.parse(String(init.body)) : null))}
})
afterEach(async()=>{await act(async()=>root.unmount()); doc.body.replaceChildren();globalThis.fetch=original})
after(async()=>{await server.close();await win.happyDOM.close()})
const click=async(label:string)=>act(async()=>{const btn=[...doc.querySelectorAll('button')].find(b=>b.textContent===label); assert.ok(btn,label);btn.click()})
const render=async(scheduleId:number|null)=>act(async()=>root.render(createElement(TeamToolsPanel,{scheduleId,onChanged:()=>{changed++}})))
test('내 일정 선택 없이 받은 초대를 표시하고 본인 답장 API만 사용한다',async()=>{
  respond=(url,body)=>{
    if(url==='/members')return []
    if(url==='/inbox')return [{id:42,host:'민수',date:'2026-12-12',start:'12:00',endDate:null,end:'12:30',reply:'PENDING'}]
    assert.equal(url,'/inbox/42');assert.deepEqual(body,{reply:'TENTATIVE',seen:{date:'2026-12-12',start:'12:00',endDate:null,end:'12:30'}});return {}
  }
  await render(null);assert.match(doc.body.textContent,/민수님의 일정 초대/);await click('미정')
  assert.match(doc.body.textContent,/내 응답: 미정/);assert.equal(changed,1);assert.ok(!routes.some(p=>p.startsWith('/schedules')))
})
test('부재중 경고를 확인하기 전에는 초대를 쓰지 않는다',async()=>{
  respond=(url,body)=>{
    if(url==='/members')return [{id:7,nickname:'영희'}]
    if(url==='/inbox')return []
    if(url==='/schedules/8')return {away:false,guests:[]}
    assert.deepEqual(body,{memberIds:[7]});return url.endsWith('/check')?{conflict:true,awayConflict:true}:{}
  }
  await render(8);assert.match(doc.body.textContent,/‘나만 보기’ 일정은 반영되지 않아요/);const label=[...doc.querySelectorAll('label')].find(el=>el.textContent.includes('영희'))!
  await act(async()=>label.querySelector('input')!.click());await click('선택한 팀원 초대')
  assert.match(doc.body.textContent,/부재중 일정이 겹쳐요/);assert.equal(routes.filter(p=>p.endsWith('/invites')).length,0)
  await click('충돌을 확인하고 초대 보내기');assert.equal(routes.filter(p=>p.endsWith('/invites')).length,1);assert.equal(changed,1)
})
test('주최자는 보낸 초대를 취소할 수 있다',async()=>{
  respond=url=>url==='/schedules/8'?{away:false,guests:[{userId:7,nickname:'영희',reply:'ACCEPTED'}]}:url==='/schedules/8/invites/7'?{}:[]
  await render(8);assert.match(doc.body.textContent,/영희/);await click('초대 취소')
  assert.ok(routes.includes('/schedules/8/invites/7'));assert.equal(doc.querySelector('.collab-guests'),null);assert.equal(changed,1)
})

test('답장 중 계정이 바뀌면 새 계정으로 초대 목록을 다시 조회하지 않는다', async () => {
  const { setCurrentUserId } = await server.ssrLoadModule('/src/api.ts')
  setCurrentUserId(1)
  try {
    respond = url => {
      if (url === '/inbox/42') { setCurrentUserId(2); return {} }
      if (url === '/inbox') return [{ id: 42, host: '민수', date: '2026-12-12', start: '12:00', end: null, endDate: null, reply: 'PENDING' }]
      return []
    }
    await render(null)
    await click('참석')
    assert.equal(routes.filter(path => path === '/inbox').length, 1)
    assert.equal(changed, 0)
  } finally {
    setCurrentUserId(null)
  }
})

test('시간이 바뀐 초대에 답장하면 지금 시간을 다시 보여 준다', async () => {
  let start = '12:00'
  globalThis.fetch = async path => {
    if (String(path).endsWith('/inbox/42')) {
      start = '15:00'
      return new Response(null, { status: 409 })
    }
    if (String(path).endsWith('/inbox')) return Response.json([
      { id: 42, host: '민수', date: '2026-12-12', start, end: null, endDate: null, reply: 'PENDING' },
    ])
    return Response.json([])
  }
  await render(null)
  await click('참석')
  assert.match(doc.body.textContent, /15:00/)
  assert.equal(changed, 0)
})
