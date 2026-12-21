// 이 파일 한눈에 보기: icsPanel.test.ts
// 일정 도구에서 .ics 파일을 고르는 것만으로는 서버에 파일이나 개인 정보가 전송되지 않아야 해요.
// 미리보기 중의 요청은 0건, 가져오기를 직접 누른 다음에는 허용된 내용만 1건이어야 해요.
// 가상 창에서 만든 파일과 모의 응답을 쓰므로 실제 달력에 일정이 추가되지는 않아요.

import test, { after } from 'node:test'
import assert from 'node:assert/strict'
import { act, createElement } from 'react'
import { Window } from 'happy-dom'
import { createServer } from 'vite'
// happy-dom으로 빈 문서를 만들고 Vite로 IcsPanel과 회원 번호 설정 함수를 가져와요.
const win = new Window({url:'http://localhost/'})
const doc = win.document
Object.assign(globalThis,{window:win, document:doc, IS_REACT_ACT_ENVIRONMENT:true})
const { createRoot } = await import('react-dom/client')
const vite = await createServer({configFile:false, server:{middlewareMode:true,hmr:false,ws:false,watch:null}})
const { IcsPanel } = await vite.ssrLoadModule('/src/review/IcsPanel.tsx')
const { setCurrentUserId } = await vite.ssrLoadModule('/src/api.ts')
const root = createRoot(doc.body.appendChild(doc.createElement('main')))
// 실제 fetch를 따로 보관하고 요청 주소와 내용을 기록하는 함수로 바꿔요. after에서 원래 함수로 돌려놓고 창과 Vite를 닫아요.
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
  // pick은 일정 하나를 담은 File 객체를 메모리에서 만들어요. 입력 칸의 files에 넣고 change를 발생시켜 파일 선택을 흉내 내요.
  async function pick(extra:string) {
    const text='BEGIN:VCALENDAR\r\nVERSION:2.0\r\nBEGIN:VEVENT\r\nUID:private-one\r\nSUMMARY:여행\r\nDTSTART;VALUE=DATE:20270201\r\n'+extra+'END:VEVENT\r\nEND:VCALENDAR\r\n'
    const file=new File([text], 'fixture.ics')
    Object.defineProperty(input,'files',{configurable:true,value:[file]})
    await act(async()=>{input.dispatchEvent(new win.Event('change',{bubbles:true})); await new Promise(resolve=>setTimeout(resolve,0))})
  }
  // 먼저 URL이 든 파일로 안내 문구를 확인하고 일반 파일로 바꿔요. assert.equal로 두 경우 모두 보낸 요청이 없는지 봐요.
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
