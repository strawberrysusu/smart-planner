import test, { after } from 'node:test'
import assert from 'node:assert/strict'
import { act, createElement } from 'react'
import { Window } from 'happy-dom'
import { createServer } from 'vite'
const win = new Window({url:'http://localhost/'})
const doc = win.document
Object.assign(globalThis,{window:win, document:doc, IS_REACT_ACT_ENVIRONMENT:true})
const { createRoot } = await import('react-dom/client')
const vite = await createServer({configFile:false, server:{middlewareMode:true,hmr:false,ws:false,watch:null}})
const { IcsPanel } = await vite.ssrLoadModule('/src/review/IcsPanel.tsx')
const { setCurrentUserId } = await vite.ssrLoadModule('/src/api.ts')
const root = createRoot(doc.body.appendChild(doc.createElement('main')))
const originalFetch = globalThis.fetch
const calls: {url:string; body:unknown}[] = []
globalThis.fetch = async (url, args) => {
  calls.push({url:String(url),body:JSON.parse(String(args?.body))}); return new Response('{"created":1,"skipped":0}')
}
after(async () => { globalThis.fetch=originalFetch; await act(async()=>root.unmount()); await vite.close(); await win.happyDOM.close() })
test('local inspection sends nothing; only explicit confirmation sends whitelisted fields to this app', async () => {
  let changed=0
  setCurrentUserId(12)
  await act(async()=>root.render(createElement(IcsPanel,{scheduleId:null,onChanged:()=>changed++})))
  const input=doc.querySelector('input')!
  async function pick(extra:string) {
    const text='BEGIN:VCALENDAR\r\nVERSION:2.0\r\nBEGIN:VEVENT\r\nUID:private-one\r\nSUMMARY:여행\r\nDTSTART;VALUE=DATE:20270201\r\n'+extra+'END:VEVENT\r\nEND:VCALENDAR\r\n'
    const file=new File([text], 'fixture.ics')
    Object.defineProperty(input,'files',{configurable:true,value:[file]})
    await act(async()=>{input.dispatchEvent(new win.Event('change',{bubbles:true})); await new Promise(resolve=>setTimeout(resolve,0))})
  }
  await pick('URL:https://example.invalid/private\r\n'); assert.match(doc.querySelector('[role=status]')!.textContent,/URL/); assert.equal(calls.length,0)
  await pick(''); assert.match(doc.body.textContent,/fixture.ics/); assert.equal(calls.length,0)
  const confirm=[...doc.querySelectorAll('button')].find(b=>b.textContent==='내 캘린더로 가져오기')!
  await act(async()=>confirm.click())
  assert.equal(calls.length,1); assert.equal(calls[0].url,'/api/calendar/ical'); assert.deepEqual(calls[0].body,[{uid:'private-one',title:'여행',allDay:true,date:'2027-02-01',endDate:'2027-02-01',startTime:'00:00',endTime:'23:59'}]); assert.equal(changed,1); assert.match(doc.body.textContent,/새 일정 1건 저장/)
})

test('100건이 넘는 내보내기는 나눈 파일을 하나씩 받게 한다', async (t) => {
  setCurrentUserId(12)
  await act(async()=>root.render(createElement(IcsPanel,{key:'export',scheduleId:null,onChanged:()=>{}})))
  const downloaded: string[] = []
  t.mock.method(win.HTMLAnchorElement.prototype, 'click', function(this: {download: string}) {
    downloaded.push(this.download)
  })
  const rows = Array.from({length:101},(_,i)=>({uid:'u'+i,title:'여행',date:'2027-02-01',endDate:'2027-02-01',startTime:'10:00',endTime:'11:00'}))
  globalThis.fetch = async () => new Response(JSON.stringify(rows))
  const all=[...doc.querySelectorAll('button')].find(b=>b.textContent==='내 일정 전체 .ics')!
  await act(async()=>{ all.click(); await new Promise(resolve=>setTimeout(resolve,0)) })
  assert.deepEqual([...doc.querySelectorAll('button')].map(b=>b.textContent).filter(t=>t.includes('내려받기')),
    ['my-calendar-1.ics 내려받기 (100건)','my-calendar-2.ics 내려받기 (1건)'])
  const part = [...doc.querySelectorAll('button')].find(b=>b.textContent.startsWith('my-calendar-1.ics'))!
  await act(async()=>part.click())
  setCurrentUserId(13)
  await act(async()=>part.click())
  assert.deepEqual(downloaded, ['my-calendar-1.ics'])
})
