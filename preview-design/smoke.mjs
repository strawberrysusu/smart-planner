// Exercise the isolated preview only. Always remove the temporary appointment.
import assert from 'node:assert/strict'
import { randomUUID } from 'node:crypto'
import { people, backend } from './sample.mjs'
import { todayKey, addDays } from '../frontend/src/dates.ts'
async function login({email,password}) {
  const h={'Content-Type':'application/json','X-Requested-With':'fetch'}
  const r=await fetch(backend+'/api/auth/login',{method:'POST',headers:h,body:JSON.stringify({email,password})}); assert.equal(r.status,200)
  const cookie=r.headers.getSetCookie().find(k=>k.startsWith('PENTASK_PREVIEW_SESSION=')).split(';')[0]
  const id=(await r.json()).id
  return async (method,path,body)=>{
    const result=await fetch(backend+'/api/'+path,{method, headers:{...h,Cookie:cookie,'X-Planner-User':String(id)}, body:body?JSON.stringify(body):undefined});assert.ok(result.ok,`${method} ${path}: ${result.status}`)
    return result.status===204?null:result.json()
  }
}
const [author,peer]=await Promise.all(people.map(login));const id=randomUUID(),date=addDays(todayKey(),3),next=addDays(date,1);const params={date,startTime:'23:40',endTime:'00:20',title:'로컬 QA 야간 일정',privateToMe:true,remindMinutes:10};let saved
try {
  saved=await author('POST','schedules',{...params,requestId:id});const month=await author('GET',`calendar?month=${date.slice(0,7)}`);assert.ok(month.schedules.some(x=>x.id===saved.id&&x.privateToMe&&x.endTime==='00:20'&&x.remindMinutes===10));
  const replay=await author('POST','schedules',{...params,requestId:id});assert.equal(replay.id,saved.id)
  const view=await peer('GET',`teams/calendar?month=${date.slice(0,7)}`);const privateCopy=view.members.flatMap(m=>m.schedules).find(x=>x.date===date&&x.startTime==='23:40'&&x.privateToMe);assert.ok(privateCopy);assert.equal(privateCopy.title,'비공개 일정');assert.equal(privateCopy.id,null)
  saved=await author('PUT',`schedules/${saved.id}`,{...params,date:next,title:'로컬 QA 변경 확인',revision:saved.revision,privateToMe:false});assert.equal(saved.date,next);assert.ok(saved.revision>0)
  const again=await peer('GET',`teams/calendar?month=${next.slice(0,7)}`);assert.ok(again.members.flatMap(m=>m.schedules).some(x=>x.id===saved.id&&x.title==='로컬 QA 변경 확인'))
}finally{if(saved)await author('DELETE',`schedules/${saved.id}?revision=${saved.revision}`)}
const after=await author('GET',`calendar?month=${next.slice(0,7)}`);assert.ok(!after.schedules.some(x=>x.id===saved.id));
for(const p of ['goals','settings','notifications','recommend','interview','teams/me']) assert.ok(await author('GET',p)); console.log('PASS: 일정 저장·야간 시간·알림 값, 중복 추가 방지, 팀 비공개 제목 가림, 날짜 이동·공개 전환·삭제, 부가 기능 API 6종. 검증 일정 제거 완료.')
