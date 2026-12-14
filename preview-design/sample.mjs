// Synthetic records only. Never accepts an AWS URL, account or credentials.
import { randomBytes } from 'node:crypto'
import { existsSync, mkdirSync, readFileSync, writeFileSync } from 'node:fs'
import { fileURLToPath } from 'node:url'
import { todayKey, addDays } from '../frontend/src/dates.ts'
export const backend = 'http://127.0.0.1:18349'
const dataDir = new URL('../.local-preview/', import.meta.url)
mkdirSync(dataDir, { recursive: true, mode: 0o700 })
const identity = new URL('sample-identities.json', dataDir)
function newUser(name, tag) {
  return { nickname: name, email: `${tag}@pentask.example`, password: randomBytes(26).toString('base64url') }
}
if (!existsSync(identity)) writeFileSync(identity, JSON.stringify([newUser('서연','preview'), newUser('민준','teammate')]), {flag:'wx',mode:0o600})
export const people = JSON.parse(readFileSync(identity, 'utf8'))
const marker = new URL('sample-v1.ok', dataDir)
async function connect(person) {
  let session = '', id
  async function call(method, route, body, accepted=[]) {
    const r = await fetch(backend + '/api/' + route, {method,headers:{'Content-Type':'application/json','X-Requested-With':'fetch',...(session?{Cookie:session}:{}),...(id?{'X-Planner-User':String(id)}:{})}, body:body?JSON.stringify(body):undefined})
    const cookie=r.headers.getSetCookie().find(k=>k.startsWith('PENTASK_PREVIEW_SESSION=')); if(cookie) session=cookie.split(';')[0]
    const data=await r.json().catch(()=>null); if(!r.ok&&!accepted.includes(r.status)) throw new Error(`${method} ${route} (${r.status}): ${data?.message||'오류'}`)
    return data
  }
  await call('POST','auth/signup', person,[409]); const me=await call('POST','auth/login', {email:person.email,password:person.password}); id=me.id
  if(!me.situation) await call('POST','survey',{situation:'OFFICE_WORKER',useType:'TEAM'})
  return call
}
export async function seed() {
  if(existsSync(marker)) return
  const [a,b] = await Promise.all(people.map(connect)); const today=todayKey(), month=today.slice(0,7)
  const fixed=n=>`${month}-${String(n).padStart(2,'0')}`
  const primary=[
   [1,'10:00','11:00','스프린트 킥오프',2],[3,'14:00','15:00','디자인 시안 리뷰',1],[5,'09:30','10:00','다음 주 일정 정리',4],
   [7,'10:00','11:00','온보딩 화면 설계',0],[8,'13:00','14:00','사용자 인터뷰',3],[9,'09:30','10:00','프로덕트 싱크',2],
   [10,'15:00','16:00','프로토타입 다듬기',1],[14,'11:00','12:00','팀 코드 리뷰',2],[16,'15:00','16:00','접근성 점검',1],
   [18,'08:30','10:00','파트너사 현장 미팅',3],[22,'12:00','13:00','팀 점심 모임',0],[24,'15:00','16:00','다음 스프린트 계획',2],
   [28,'10:00','11:00','월간 회고',2], [null,'09:30','10:00','디자인 시스템 싱크',2], [null,'12:30','13:30','점심과 가벼운 산책',2], [null,'15:00','16:00','캘린더 동작 점검',2],
  ]; const original=await a('GET',`calendar?month=${month}`)
  for(let i=0;i<primary.length;i++){
    const [d,startTime,endTime,title,labelIndex]=primary[i], date=d?fixed(d):today
    await a('POST','schedules',{date,startTime,endTime,title,privateToMe:i===primary.length-1,remindMinutes:null,requestId:`sample-${month}-${i}`})
    const label=original.labels[labelIndex]; if(label&&!original.dayLabels.some(x=>x.date===date)){
      await a('PUT',`day-labels/${date}`,{labelId:label.id,previousLabelId:0});original.dayLabels.push({date,labelId:label.id})
    }
  }
  const t=(await a('GET','teams/me')).team || (await a('POST','teams',{name:'프로덕트 디자인팀'})).team
  if(!(await b('GET','teams/me')).team) await b('POST','teams/join',{inviteCode:t.inviteCode})
  for (const [i,title] of ['주간 디자인 리뷰','개인 일정'].entries()) await b('POST','schedules',{date:today,startTime:i?'17:00':'10:00',endTime:i?'18:00':'11:00',title,privateToMe:!!i,remindMinutes:null,requestId:`peer-${month}-${i}`})
  const gl=await a('GET','goals'); for(const [i,title] of ['캘린더 디자인 검토','팀 피드백 반영'].entries()) if(!gl.goals.some(g=>g.title===title)) await a('POST','goals',{title,targetDate:addDays(today,i*4+3)})
  writeFileSync(marker, 'Local sample initialized: '+today+'\n', {mode:0o600});console.log('로컬 예시 계정 2개, 일정·라벨·팀·목표 준비 완료')
}
if(process.argv[1]===fileURLToPath(import.meta.url)) await seed()
