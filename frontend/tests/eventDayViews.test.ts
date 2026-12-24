import { readFileSync } from 'node:fs'
import assert from 'node:assert/strict'
import { after, afterEach, beforeEach, test } from 'node:test'
import { Window, type HTMLElement as TestElement } from 'happy-dom'
import { act, createElement } from 'react'
import { createServer } from 'vite'
import type { CalendarCategoryConfig, CalendarEvent } from '../src/ui/types/calendar.ts'

const win = new Window({ url: 'http://localhost/' })
Object.assign(globalThis, { window: win, document: win.document, IS_REACT_ACT_ENVIRONMENT:true })
const {createRoot} = await import('react-dom/client')
const server = await createServer({ configFile:false, server:{middlewareMode:true, hmr:false, watch:null} })
const [month,week,mobile,inspector,search,utils] = await Promise.all(['components/MonthView.tsx','components/WeekTimeGrid.tsx','components/MobileDayView.tsx','components/InspectorDrawer.tsx','components/SearchModal.tsx','utils/calendarUtils.ts'].map(p=>server.ssrLoadModule('/src/ui/'+p)))
const { labelOn, makeEvent, teamCategories, teamCategoryId, teamEvents } = await server.ssrLoadModule('/src/ui/data/serverEvents.ts')
const doc=win.document
let root: ReturnType<typeof createRoot>
beforeEach(()=>{doc.body.replaceChildren(); root=createRoot(doc.body.appendChild(doc.createElement('div')))})
afterEach(async()=>{await act(async()=>root.unmount())})
after(async()=>{await server.close(); await win.happyDOM.close()})
const ev:CalendarEvent=Object.freeze({ id:'p7', title:'여행ABC', date:'2026-12-11', endDate:'2026-12-13', startTime:'22:00', endTime:'07:00', spoons:82.5, icon:'work', layer:'focus', colorLabel:'slate-blue', notes:'https://example.test' })
const noop=()=>{}
const props={selectedDate:'2026-12-12', events:[ev], tasks:[],selectedEventId:null,dailyCapacity:10,walkAdded:true,visibleLayers:{focus:true,collab:true,recovery:true},onCreateAtSlot:noop,onCreateOnDate:noop,onAcceptSuggestedWalk:noop,onSelectDate:noop}
const render=async(component: Parameters<typeof createElement>[0], p:object)=>act(async()=>{root.render(createElement(component,p))})

test('월간 주 경계에서만 두 막대로 나누고, 중간 날짜 클릭 시 원본을 전달',async()=>{
  const holiday=Object.freeze({...ev,isAllDay:true});let selection: unknown[]=[]
  await render(month.MonthView,{...props,events:[holiday],onSelectEvent:(...args: unknown[])=>{selection=args}})
  assert.equal(doc.querySelectorAll('.calendar-band-name').length, 2)
  assert.equal(doc.querySelectorAll('.calendar-band.into-next').length, 1)
  assert.equal(doc.querySelectorAll('.calendar-band.from-previous').length, 1)
  const chips=[...doc.querySelectorAll<TestElement>('.calendar-band-day')]
  assert.equal(chips.length,3);await act(async()=>chips[1].click());assert.equal(selection[0],holiday);assert.equal(selection[1],props.selectedDate)
})

test('한 주 안의 3일 휴가는 월간과 주간에서 막대와 제목이 하나이고, 클릭한 날짜만 바뀐다', async () => {
  const holiday = Object.freeze({ ...ev, isAllDay: true, date: '2026-12-09', endDate: '2026-12-11' })
  for (const view of [month.MonthView, week.WeekTimeGrid]) {
    const selected: string[] = []
    const onSelectEvent = (source: CalendarEvent, iso: string) => {
      assert.equal(source, holiday)
      selected.push(iso)
    }
    await render(view, { ...props, events: [holiday], onSelectEvent })
    assert.equal(doc.querySelectorAll('.calendar-band').length, 1)
    assert.equal(doc.querySelectorAll('.calendar-band-name').length, 1)
    for (const target of doc.querySelectorAll<TestElement>('.calendar-band-day')) {
      assert.ok(target.getAttribute('aria-label')?.includes(holiday.title))
      await act(async () => target.click())
    }
    assert.deepEqual(selected, ['2026-12-09', '2026-12-10', '2026-12-11'])
  }
})

test('월간 기간 4건과 단일 1건이 겹치면 숨긴 두 건은 해당 날짜의 더보기에서 연다', async () => {
  const events = Array.from({length: 4}, (_, i) => ({...ev, id: String(i), isAllDay: true, endDate: props.selectedDate}))
  const single = {...ev, id: 'single', date: props.selectedDate, endDate: props.selectedDate}
  let opened = ''
  await render(month.MonthView, {...props, events: [...events, single], onSelectEvent: noop,
    onOpenScheduleForDate: (iso: string) => { opened = iso }})
  assert.equal(doc.querySelectorAll('.calendar-band').length, 3)
  const more = [...doc.querySelectorAll('button')].find(el => el.textContent === '+2개의 일정이 있습니다')
  assert.ok(more)
  await act(async () => more.click())
  assert.equal(opened, props.selectedDate)
})

test('주간 및 모바일: 중간 조각 전체 하루, 00:00 종료일 없음, 선택·스푼은 원본에 연결',async()=>{
  const endAtMidnight=Object.freeze({...ev,endTime:'00:00',spoons:65});let selection:unknown[]=[]
  const p={...props, events:[endAtMidnight],onSelectEvent:(...args:unknown[])=>{selection=args}}
  await render(week.WeekTimeGrid,p)
  const cards=[...doc.querySelectorAll<TestElement>('[role=button]')].filter(el=>el.title.startsWith(ev.title))
  assert.equal(cards.length,2);assert.match(cards[1].textContent,/00:00 ~ 24:00/);assert.match(cards[1].title,/이날 \+60 점/)
  await act(async()=>cards[1].click());assert.equal(selection[0],endAtMidnight);assert.equal(selection[1],props.selectedDate)
  await render(mobile.MobileDayView,p)
  const card=doc.querySelector<TestElement>('[role=button]')!;assert.equal(card.style.top,'0px');assert.equal(card.style.height,'1438px');assert.match(card.textContent,/00:00 ~ 24:00/)
  await render(mobile.MobileDayView,{...p,selectedDate:'2026-12-13'});assert.equal(doc.querySelector<TestElement>('[role=button]'),null)
  assert.equal(utils.calculateWeekSpoons([endAtMidnight],['2026-12-11','2026-12-12','2026-12-13'],10).totalDrain,65)
})

test('종료 미정은 자정·가짜 끝시간 없이 차트 끝에 맞추어 표시',async()=>{
  const unknown={...ev,endDate:null,sourceEndTime:null,startTime:'23:59',endTime:'23:55'}
  await render(mobile.MobileDayView,{...props,selectedDate:ev.date,events:[unknown],onSelectEvent:noop})
  const card=doc.querySelector<TestElement>('[role=button]')!;assert.match(card.title,/종료 미정/);assert.doesNotMatch(card.title,/11:55/);assert.equal(card.style.top,'1439px');assert.equal(card.style.height,'1px')
})

test('상세 원본 기간/메모, 수정은 원본, 삭제는 ID 한 건',async()=>{
  let edited:unknown,removed:unknown
  await render(inspector.InspectorDrawer,{...props,dayEvents:[ev],daySummary:utils.calculateDaySpoons([ev],props.selectedDate,10),rightPanelOpen:true,event:ev,onToggleRightPanel:noop,onSelectEvent:noop,onAddRestBuffer:noop,onEditEvent:(item:unknown)=>{edited=item},onDeleteEvent:(id:unknown)=>{removed=id},pinnedMemo:'',onSavePinnedMemo:noop})
  assert.match(doc.body.textContent,/12월 11일.*오후 10:00.*12월 13일.*오전 7:00/);assert.match(doc.body.textContent,/https:\/\/example.test/)
  await act(async()=>{doc.querySelector<TestElement>('button[aria-label="일정 수정"]')!.click();doc.querySelector<TestElement>('button[aria-label="일정 삭제"]')!.click()});assert.equal(edited,ev);assert.equal(removed,ev.id)
})

test('한국어 중간날 검색은 달력 연도 날짜를 서버에 보내고 원본 한 건의 중간날로 이동',async(t)=>{
  let chosen:unknown; const requests:URL[]=[]
  const hit={id:7,ownerId:1,title:ev.title,date:ev.date,matchDate:props.selectedDate,startTime:ev.startTime}
  t.mock.method(globalThis,'fetch',async(path:string)=>{
    const url=new URL(path,'http://localhost');requests.push(url)
    return Response.json({items:url.searchParams.get('q')===props.selectedDate?[hit]:[],hasNext:false})
  })
  await render(search.SearchModal,{activeSection:'calendar',calendarScope:'personal',calendarYear:'2026',isOpen:true,tasks:[],taskLists:[],onClose:noop,onSelectResult:(item:unknown)=>{chosen=item},onSelectTask:noop,onCreateFromQuery:noop,onCreateTaskFromQuery:noop})
  const input=doc.querySelector('input')!;await act(async()=>{Object.getOwnPropertyDescriptor(win.HTMLInputElement.prototype,'value')!.set!.call(input,'12월 12일');input.dispatchEvent(new win.Event('input',{bubbles:true}))})
  await act(async()=>{await new Promise(resolve=>setTimeout(resolve,260))})
  assert.equal(requests.at(-1)?.pathname,'/api/calendar/search');assert.equal(requests.at(-1)?.searchParams.get('q'),props.selectedDate)
  const results=[...doc.querySelectorAll('button')].filter(el=>el.textContent.includes(ev.title));assert.equal(results.length,1);await act(async()=>results[0].click());assert.deepEqual(chosen,hit)
})

test('팀 읽기 전용은 수정·삭제·휴식버퍼 없음, 종료 미정은 버퍼만 숨김',async()=>{
  const p={...props,dayEvents:[ev],daySummary:utils.calculateDaySpoons([ev],props.selectedDate,10),rightPanelOpen:true,event:ev,onToggleRightPanel:noop,onSelectEvent:noop,onAddRestBuffer:noop,onEditEvent:noop,onDeleteEvent:noop,pinnedMemo:'',onSavePinnedMemo:noop}
  await render(inspector.InspectorDrawer,{...p,readOnly:true});assert.equal(doc.querySelector('button[aria-label="일정 수정"],button[aria-label="일정 삭제"]'),null);assert.doesNotMatch(doc.body.textContent,/휴식 버퍼 추가/)
  await render(inspector.InspectorDrawer,{...p,event:{...ev,sourceEndTime:null,endDate:null}});assert.ok(doc.querySelector('button[aria-label="일정 수정"]'));assert.match(doc.body.textContent,/종료 미정/);assert.doesNotMatch(doc.body.textContent,/휴식 버퍼 추가/)
})

test('팀 상세 오른쪽 레일의 일정 아이콘은 같은 아이콘을 팀원 색으로 표시한다', async () => {
  const teamEv = { ...ev, members: ['K'] }
  const p = { ...props, dayEvents: [teamEv], daySummary: utils.calculateDaySpoons([teamEv], props.selectedDate, 10), rightPanelOpen: true, event: null, onToggleRightPanel: noop, onSelectEvent: noop, onAddRestBuffer: noop, onEditEvent: noop, onDeleteEvent: noop, pinnedMemo: '', onSavePinnedMemo: noop }
  await render(inspector.InspectorDrawer, { ...p, readOnly: true })
  const button = doc.querySelector<TestElement>('button[aria-label="여행ABC 상세 보기"]')!
  const icon = button.querySelector<TestElement>('span')!
  assert.equal(icon.textContent, 'work')
  assert.match(icon.className, /bg-amber-label/)
})

test('현재 달 모드는 서버와 합치지 않고 날짜·메모·라벨·색으로 원본 한 건을 찾는다',async(t)=>{
  const fetch=t.mock.method(globalThis,'fetch',async()=>Response.json({items:[],hasNext:false})); let chosen:unknown[]=[]
  await render(search.SearchModal,{activeSection:'calendar',calendarScope:'personal',calendarYear:'2026',isOpen:true,events:[ev],tasks:[],taskLists:[],onClose:noop,onSelectCurrent:(...args:unknown[])=>{chosen=args},onSelectResult:noop,onSelectTask:noop,onCreateFromQuery:noop,onCreateTaskFromQuery:noop})
  const period=doc.querySelector('select[aria-label="검색 기간"]')! as import('happy-dom').HTMLSelectElement
  await act(async()=>{period.value='month';period.dispatchEvent(new win.Event('change',{bubbles:true}))})
  const input=doc.querySelector('input[type=search]')!
  for(const term of [ev.title,ev.notes,utils.getCalendarLabel(ev),utils.getEventColorClasses(ev).labelName,'12월 12일']){
    await act(async()=>{Object.getOwnPropertyDescriptor(win.HTMLInputElement.prototype,'value')!.set!.call(input,term);input.dispatchEvent(new win.Event('input',{bubbles:true}))})
    const rows=[...doc.querySelectorAll('button')].filter(el=>el.textContent.includes(ev.title));assert.equal(rows.length,1)
    if(term==='12월 12일') await act(async()=>rows[0].click())
  }
  assert.equal(fetch.mock.callCount(),0);assert.deepEqual(chosen,[ev,props.selectedDate])
})

const other = { date: ev.date, labelId: -1, customName: '자격증 시험', customColor: 'green', customRevision: 'r1' }
const source = { id: 7, date: ev.date, startTime: '09:00', endTime: '10:00', title: '오전 일정', privateToMe: false }

test('날짜별 이름과 색이 기본값보다 우선하고 기타 목록이 없어도 카드 색과 필터가 유지된다', () => {
  const base = { id: -1, name: '기타', color: 'gray' }
  const label = labelOn([], [other], ev.date)
  assert.equal(label.name, other.customName)
  assert.equal(label.color, other.customColor)
  assert.deepEqual(labelOn([base], [other], ev.date), label)
  assert.equal(labelOn([base], [other], props.selectedDate), undefined)
  assert.equal(labelOn([base], [{ ...other, customName: null, customColor: null }], ev.date), base)
  const event = makeEvent(source, label, '1', {}, 's-7')
  assert.equal(event.title, source.title)
  assert.equal(event.calendarId, '-1')
  assert.equal(utils.getCalendarLabel(event, [{ id: '-1', label: '기타' }]), other.customName)
  assert.equal(event.colorLabel, 'sage-emerald')
  assert.equal(event.eventColor, undefined)
  assert.equal(event.layer, 'recovery')
  assert.equal('customRevision' in event, false)
  const overridden = makeEvent({ ...source, eventColor: 'purple' }, label, '1', {}, 's-7')
  assert.equal(overridden.colorLabel, 'lavender-label')
  assert.equal(overridden.customLabelColor, 'green')
  assert.equal(overridden.spoons, event.spoons)
  const filtered = (active: boolean) => utils.filterCalendarEvents([overridden], {
    visibleLayers: props.visibleLayers, activeMembers: { '1': true }, activeCalendars: { '-1': active }, showHolidays: true,
  })
  assert.deepEqual(filtered(true), [overridden])
  assert.deepEqual(filtered(false), [])
})

test('팀과 가려진 일정은 기타 분류만 남기고 개인 이름, 색, 분류별 부담을 노출하지 않는다', () => {
  const team = labelOn([{ id: -1, name: other.customName, color: other.customColor }], [other], ev.date, 'team')
  assert.deepEqual(team, { id: -1, name: '기타', color: 'gray' })
  const personal = labelOn([], [other], ev.date)
  for (const id of [7, null]) {
    const event = makeEvent({ ...source, id }, personal, '1', {}, `t-1-${id}`)
    assert.equal(event.calendarId, '-1')
    assert.equal(event.colorLabel, 'olive-label')
    assert.equal(event.layer, 'focus')
    assert.equal(event.customLabelName, undefined)
    assert.equal(event.customLabelColor, undefined)
    assert.equal(utils.getCalendarLabel(event, [{ id: '-1', label: '기타' }]), '기타')
  }
})

test('월간·주간 칸에는 날짜 라벨 배지를 그리지 않고 하루 상세에서만 보여 준다', async () => {
  const p = { ...props, events: [], selectedDate: ev.date, onSelectEvent: noop }
  for (const view of [month.MonthView, week.WeekTimeGrid]) {
    await render(view, { ...p, dayLabels: [other] })
    assert.equal(doc.querySelectorAll(`span[title="${other.customName}"]`).length, 0)
    assert.ok(!doc.body.textContent.includes(other.customName))
  }
  await render(mobile.MobileDayView, { ...p, dayLabels: [other] })
  const badges = doc.querySelectorAll<TestElement>(`span[title="${other.customName}"]`)
  assert.equal(badges.length, 1)
  assert.equal(badges[0].textContent, other.customName)
  assert.equal(badges[0].style.backgroundColor, '#E1F3EA')
  await render(mobile.MobileDayView, { ...p, dayLabels: [] })
  assert.ok(!doc.body.textContent.includes(other.customName))
})

test('날짜 목록 생략 시 하루 상세에서만 일정의 배지를 한 번 보충하고 다음 날과 제목에는 복사하지 않는다', async () => {
  const label = labelOn([], [other], ev.date)
  const event = makeEvent({ ...source, endDate: props.selectedDate, eventColor: 'purple' }, label, '1', {}, 's-7')
  const second = makeEvent({ ...source, id: 8 }, label, '1', {}, 's-8')
  const p = { ...props, events: [event, second], onSelectEvent: noop }
  await render(month.MonthView, p)
  assert.equal(doc.querySelectorAll(`span[title="${other.customName}"]`).length, 0)
  const cards = [...doc.querySelectorAll('button')].filter(button => button.textContent === source.title)
  assert.equal(cards.length, 3)
  assert.ok(cards.some(button => button.classList.contains('bg-[#8145cd]')))
  await render(mobile.MobileDayView, { ...p, selectedDate: ev.date })
  assert.equal(doc.querySelectorAll(`span[title="${other.customName}"]`).length, 1)
  await render(mobile.MobileDayView, { ...p, selectedDate: props.selectedDate })
  assert.equal(doc.querySelectorAll(`span[title="${other.customName}"]`).length, 0)
  await render(mobile.MobileDayView, { ...p, selectedDate: ev.date, dayLabels: [] })
  assert.ok(!doc.body.textContent.includes(other.customName))
})

test('캘린더 필터는 라벨 없음 뒤에 기타를 모으고 팀원별 라벨 번호와 기존 순서를 지킨다', async () => {
  const { calendarFilters, categoryFromLabel } = await server.ssrLoadModule('/src/ui/data/calendarConfig.ts')
  const labels = [
    { id: 42, name: '기타', color: 'blue' }, { id: 8, name: '출근', color: 'green' },
    { id: -1, name: '기타', color: 'gray' }, { id: 3, name: '출장', color: 'teal' },
  ].map(label => categoryFromLabel(label))
  const ids = (list: { id: string }[]) => list.map(c => c.id)
  assert.deepEqual(ids(calendarFilters(labels)), ['8', '3', 'none', '42', '-1'])
  assert.deepEqual(ids(labels), ['42', '8', '-1', '3'])
  assert.deepEqual(ids(calendarFilters([])), ['none'])
})

test('팀 달력은 날짜 라벨만 회원별 같은 이름으로 묶고 일정에는 개인 라벨을 붙이지 않는다', () => {
  const label = (id: number, name: string, color: string) => ({ id, name, color })
  const dayLabel = (date: string, labelId: number) => ({ date, labelId })
  const schedule = (id: number, date: string) => ({ ...source, id, date, title: '일정' + id })
  const members = [
    { userId: 1, nickname: '가', labels: [label(11, '스터디', 'green'), label(12, '수업', 'blue')],
      dayLabels: [dayLabel(ev.date, 11)], schedules: [schedule(1, ev.date)] },
    { userId: 2, nickname: '나', labels: [label(21, '스터디', 'purple'), label(22, '과제', 'orange')],
      dayLabels: [dayLabel(ev.date, 21)], schedules: [schedule(2, ev.date)] },
  ]
  const categories: CalendarCategoryConfig[] = teamCategories(members)
  assert.deepEqual(categories.map((c: CalendarCategoryConfig) => c.id), [teamCategoryId({ name: '스터디' })])
  assert.deepEqual(categories.map((c: CalendarCategoryConfig) => c.label), ['스터디'])
  assert.equal(categories[0].swatchClass, 'bg-light-tertiary-container dark:bg-dark-tertiary-container')
  const events: CalendarEvent[] = teamEvents(members)
  assert.deepEqual(events.map((e: CalendarEvent) => e.calendarId), ['none', 'none'])
  assert.equal(new Set(events.map((e: CalendarEvent) => e.colorLabel)).size, 1)
  const filtered = utils.filterCalendarEvents(events, {
    visibleLayers: props.visibleLayers, activeMembers: { '1': true, '2': true },
    activeCalendars: { none: false, [teamCategoryId({ name: '스터디' })]: true }, showHolidays: true,
  })
  assert.deepEqual(filtered, [])
  const shown = utils.filterCalendarEvents(events, {
    visibleLayers: props.visibleLayers, activeMembers: { '1': true, '2': true },
    activeCalendars: { none: true, [teamCategoryId({ name: '스터디' })]: false }, showHolidays: true,
  })
  assert.deepEqual(shown, events)
})

test('개인 월간 8건: PC 3건과 +5, 모바일 1건과 +7, 복원 날짜와 종일 표기 유지', async () => {
  const events = Array.from({ length: 8 }, (_, i) => ({ ...ev, id: String(i), date: props.selectedDate, endDate: props.selectedDate, isAllDay: true }))
  await render(month.MonthView, { ...props, events, onSelectEvent: noop })
  const cell = doc.querySelector(`[data-restore-date="${props.selectedDate}"]`)!
  assert.equal(cell.querySelectorAll('.month-single').length, 3)
  assert.ok(cell.textContent.includes('종일'))
  assert.equal(cell.querySelector('.month-more')?.textContent, '+5개의 일정이 있습니다')
  const width = win.innerWidth
  try {
    await act(async () => win.happyDOM.setInnerWidth(390))
    assert.equal(cell.querySelectorAll('.month-single').length, 1)
    assert.equal(cell.querySelector('.month-more')?.textContent, '+7개')
  } finally {
    await act(async () => win.happyDOM.setInnerWidth(width))
  }
})

test('월간 칩과 기간 막대의 오른쪽 팀원 표시를 사용자 색으로 구분한다', async () => {
  const single = { ...ev, id: 'member-single', date: props.selectedDate, endDate: props.selectedDate, startTime: '10:00', endTime: '11:00', members: ['M'] }
  await render(month.MonthView, { ...props, events: [single] })
  const badge = doc.querySelector<TestElement>('.month-single button > span:last-child')!
  assert.equal(badge.textContent, '민')
  assert.match(badge.className, /rounded-full/)
  assert.match(badge.className, /bg-light-primary-container/)
  const band = { ...single, id: 'member-band', endDate: '2026-12-13', isAllDay: true }
  await render(month.MonthView, { ...props, events: [band] })
  const bandBadge = doc.querySelector<TestElement>('.calendar-band-member')!
  assert.equal(bandBadge.textContent, '민')
  assert.match(bandBadge.className, /rounded-full/)
  assert.match(bandBadge.className, /bg-light-primary-container/)
})

test('팀 월간은 기간 일정도 팀원별로 세고 선택한 팀원만 상세로 연결한다', async () => {
  const teamMembers = ['민이', '지수'].map((name, i) => ({ id: String(i), name, shortLabel: name, badgeClass: '' }))
  const events = Array.from({ length: 5 }, (_, i) => ({ ...ev, id: String(i), title: '일정' + i, members: [i < 4 ? '0' : '1'] }))
  let selected: unknown[] = []
  await render(month.MonthView, { ...props, events, teamMembers, onSelectEvent: (...args: unknown[]) => { selected = args } })
  assert.equal(doc.querySelector('[data-restore-date], .calendar-band'), null)
  const summary = doc.querySelectorAll<TestElement>('[aria-label="민이: 4개 일정"]')
  assert.equal(summary.length, 3)
  await act(async () => summary[1].click())
  const dialog = doc.querySelector('dialog[open]')!
  assert.ok(dialog.textContent.includes('일정0'))
  assert.ok(!dialog.textContent.includes('일정4'))
  await act(async () => dialog.querySelectorAll<TestElement>('button')[1].click())
  assert.deepEqual(selected, [events[0], props.selectedDate])
})

const monthStyle = doc.createElement('style')
monthStyle.textContent = readFileSync(new URL('../src/ui/components/CalendarBands.css', import.meta.url), 'utf8')
const singleDay = (date: string, id: string) => ({ ...ev, date, endDate: date, id, isAllDay: true })
const cssValue = (element: TestElement, property: string) => win.getComputedStyle(element).getPropertyValue(property)

async function withMonthStyle(run: () => Promise<void>) {
  const width = win.innerWidth
  doc.head.append(monthStyle)
  try {
    await act(async () => win.happyDOM.setInnerWidth(390))
    await run()
  } finally {
    monthStyle.remove()
    await act(async () => win.happyDOM.setInnerWidth(width))
  }
}

test('월간 모바일: 연말 기간 막대의 2행과 +2개 목록의 3행을 분리한다', () => withMonthStyle(async () => {
  const selectedDate = '2027-01-01'
  const events = [{ ...singleDay('2026-12-31', 'range'), endDate: '2027-01-02' }, singleDay(selectedDate, 'A'), singleDay(selectedDate, 'B')]
  let opened = ''
  await render(month.MonthView, { ...props, selectedDate, events, onSelectEvent: assert.fail, onOpenScheduleForDate: (iso: string) => { opened = iso } })
  const cell = doc.querySelector<TestElement>(`[data-restore-date="${selectedDate}"]`)!
  const week = cell.parentElement as TestElement
  const more = cell.querySelector<TestElement>('.month-more')!
  assert.equal(more.textContent, '+2개')
  assert.equal(cssValue(cell, 'grid-template-rows'), cssValue(week, 'grid-template-rows'))
  assert.equal(cssValue(cell, 'grid-template-rows'), '32px calc(1 * 28px) minmax(0, 1fr) 28px')
  assert.equal(cssValue(week.querySelector<TestElement>('.calendar-bands')!, 'grid-area'), '2 / 1 / 3 / -1')
  assert.equal(cssValue(more, 'grid-row'), '3')
  assert.equal(cssValue(cell.querySelector<TestElement>('.month-load')!, 'grid-row'), '4')
  await act(async () => more.click())
  assert.equal(opened, selectedDate)
}))

test('월간 모바일·PC: 9건인 날과 1건인 날의 첫 일정은 같은 행의 첫 슬롯에 놓인다', () => withMonthStyle(async () => {
  const events = Array.from({ length: 9 }, (_, i) => singleDay('2026-12-14', String(i))).concat(singleDay('2026-12-15', 'B'))
  await render(month.MonthView, { ...props, events, onSelectEvent: noop })
  for (const width of [390, 1280]) {
    await act(async () => win.happyDOM.setInnerWidth(width))
    monthStyle.remove()
    doc.head.append(monthStyle)
    for (const date of ['2026-12-14', '2026-12-15']) {
      const cell = doc.querySelector<TestElement>(`[data-restore-date="${date}"]`)!
      assert.match(cssValue(cell, 'grid-template-rows'), width === 390 ? /^32px .* 28px$/ : /^32px .* 24px$/)
      assert.equal(cssValue(cell.querySelector<TestElement>('.month-entries')!, 'grid-row'), '2')
      assert.equal(cssValue(cell.querySelector<TestElement>('.month-single')!, 'grid-row'), '1')
    }
  }
}))

test('월간 모바일: 종일을 제목 옆에서 제거하고 50자 원문은 접근성 이름과 상세에 유지한다', () => withMonthStyle(async () => {
  const item = { ...singleDay(props.selectedDate, 'A'), title: '긴제목확인'.repeat(10) }
  let selected: unknown
  await render(month.MonthView, { ...props, events: [item], onSelectEvent: (value: unknown) => { selected = value } })
  const button = doc.querySelector<TestElement>('.month-single button')!
  assert.equal(cssValue(doc.querySelector<TestElement>('.month-day-tag')!, 'display'), 'none')
  assert.equal(cssValue(button, 'flex-direction'), 'column')
  assert.equal(cssValue(button, 'font-size'), '12px')
  assert.equal(button.getAttribute('aria-label'), `${item.title} · 종일`)
  await act(async () => button.click())
  assert.equal(selected, item)
}))

test('월간 모바일: 접두어와 건수가 같은 팀원도 구별하고 이름과 결합 문자를 보존한다', () => withMonthStyle(async () => {
  const teamMembers = ['달력점검', '달력개발', '달력점검', '가👩‍💻나'].map((name, i) => ({ id: String(i), name, shortLabel: name, badgeClass: '' }))
  const events = teamMembers.map(member => ({ ...singleDay(`2026-12-1${member.id}`, member.id), members: [member.id] }))
  await render(month.MonthView, { ...props, events, teamMembers, onSelectEvent: noop })
  const buttons = [...doc.querySelectorAll<TestElement>('.month-member')]
  assert.equal(new Set(buttons.map(b => b.textContent)).size, 4)
  assert.equal(buttons[3].textContent, '가👩‍💻:1')
  assert.equal(buttons[1].getAttribute('aria-label'), '달력개발: 1개 일정')
  await act(async () => buttons[1].click())
  assert.ok(doc.querySelector('dialog[open] h3')?.textContent.includes('달력개발'))
}))

test('월간 날짜칸은 마감일이 그날인 할 일을 체크줄로 보여주고, 체크하면 완료를 바꾸고 제목을 누르면 편집한다', async () => {
  const base = { spoons: 2, layer: 'focus', notes: '', completed: false, listId: 'l', starred: false, subtasks: [] }
  const tasks = [
    { ...base, id: 't-done', title: '끝낸 일', dueDate: props.selectedDate, completed: true, archivedAt: 1, archiveReason: 'completed' },
    { ...base, id: 't-open', title: '보고서 제출', dueDate: props.selectedDate },
    { ...base, id: 't-hidden', title: '보관한 일', dueDate: props.selectedDate, archivedAt: 1, archiveReason: 'manual' },
    { ...base, id: 't-other', title: '다른 날', dueDate: '2026-12-13' },
  ]
  const toggled: string[] = []; const edited: string[] = []
  await render(month.MonthView, { ...props, events: [], tasks, onToggleTask: (id: string) => toggled.push(id), onEditTask: (t: { id: string }) => edited.push(t.id), onSelectEvent: noop })
  const cell = doc.querySelector(`[data-restore-date="${props.selectedDate}"]`)!
  const rows = [...cell.querySelectorAll<TestElement>('.month-task')]
  assert.deepEqual(rows.map(r => r.querySelector('.month-task-title')!.textContent), ['보고서 제출', '끝낸 일'])
  assert.equal(rows[0].querySelector('[role="checkbox"]')!.getAttribute('aria-checked'), 'false')
  assert.equal(rows[1].getAttribute('data-done'), 'true')
  assert.equal(rows[1].querySelector('[role="checkbox"]')!.getAttribute('aria-checked'), 'true')
  await act(async () => rows[0].querySelector<TestElement>('[role="checkbox"]')!.click())
  await act(async () => rows[1].querySelector<TestElement>('.month-task-title')!.click())
  assert.deepEqual(toggled, ['t-open'])
  assert.deepEqual(edited, ['t-done'])
})
