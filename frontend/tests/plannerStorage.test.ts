import assert from 'node:assert/strict'
import test, { after, beforeEach } from 'node:test'
import { Window } from 'happy-dom'
import { initialPlanner, LocalChangeConflict, openPlannerStore } from '../src/plannerStorage.ts'

const win = new Window({ url: 'http://localhost/' })
const storage = win.localStorage
beforeEach(() => storage.clear())
after(() => win.happyDOM.close())

const account = (userId: number) => ({
  userId, key: btoa(String.fromCharCode(...crypto.getRandomValues(new Uint8Array(32)))),
})
const first = account(1)
const other = account(2)
const data = {
  ...initialPlanner(), pinnedMemo: '나만 볼 고정 메모 한글 🌙', dailyCapacity: 13,
  tasks: [{ ...initialPlanner().tasks[0], title: '내 개인 할 일' }],
  taskLists: [{ ...initialPlanner().taskLists[0], title: '내 개인 목록' }],
  recentLabelIds: ['981234567', '42', '17'],
  walkAdded: true, showHolidays: false, isDark: true,
}

test('로그인 계정만 내 자료를 다시 열고, 작성자 없는 예전 자료는 읽거나 지우지 않는다', async () => {
  storage.setItem('pentask_pinned_memo_v6', '이전 글')
  storage.setItem('pentask_tasks_v7', JSON.stringify([{ title: '예전 일정' }]))
  storage.setItem('pentask_schedule_notes_v1', JSON.stringify({ 'personal:1': '예전 설명' }))
  const a = await openPlannerStore(1, first, storage)
  assert.deepEqual(a.initial, initialPlanner())
  await a.save(a.initial)
  assert.equal(storage.length, 3)
  await a.save(data)
  assert.equal(storage.length, 4)
  const raw = storage.getItem(storage.key(3)!)!
  for (const text of [first.key, data.recentLabelIds[0], data.pinnedMemo, data.tasks[0].title, data.taskLists[0].title]) {
    assert.ok(!raw.includes(text))
  }
  const b = await openPlannerStore(2, other, storage)
  assert.deepEqual(b.initial, initialPlanner())
  await b.save({ ...b.initial, tasks: [], recentLabelIds: ['23'], pinnedMemo: '다른 계정의 메모' })
  assert.deepEqual((await openPlannerStore(1, first, storage)).initial, data)
  const reopened = await openPlannerStore(2, other, storage)
  assert.deepEqual(reopened.initial.tasks, [])
  assert.deepEqual(reopened.initial.recentLabelIds, ['23'])
  assert.equal(storage.getItem('pentask_pinned_memo_v6'), '이전 글')
  assert.equal(storage.getItem('pentask_tasks_v7'), JSON.stringify([{ title: '예전 일정' }]))
  assert.equal(storage.getItem('pentask_schedule_notes_v1'), JSON.stringify({ 'personal:1': '예전 설명' }))
})

test('다른 탭의 늦은 응답을 거부하고, DB 재생성으로 번호가 같아져도 열쇠가 다르면 구분한다', async () => {
  await assert.rejects(openPlannerStore(1, other, storage))
  await assert.rejects(openPlannerStore(1, { userId: 1, key: '' }, storage))
  await (await openPlannerStore(1, first, storage)).save(data)
  assert.deepEqual((await openPlannerStore(1, account(1), storage)).initial, initialPlanner())
})

test('연속 저장은 마지막 입력을 남기고, 다른 탭의 오래된 변경으로 덮어쓰지 않는다', async () => {
  const a = await openPlannerStore(1, first, storage)
  const stale = await openPlannerStore(1, first, storage)
  const cleared = { ...data, pinnedMemo: '', tasks: [] }
  await Promise.all([a.save(data), a.save({ ...data, pinnedMemo: '가'.repeat(15000) }), a.save(cleared)])
  await assert.rejects(stale.save(data), LocalChangeConflict)
  assert.deepEqual((await openPlannerStore(1, first, storage)).initial, cleared)
})

test('손상된 자료를 덮지 않고, 읽기 금지나 저장 공간 부족을 성공으로 처리하지 않는다', async () => {
  await (await openPlannerStore(1, first, storage)).save(data)
  const key = storage.key(0)!
  const raw = storage.getItem(key)!
  const corrupted = (raw.startsWith('A') ? 'B' : 'A') + raw.slice(1)
  storage.setItem(key, corrupted)
  await assert.rejects(openPlannerStore(1, first, storage))
  assert.equal(storage.getItem(key), corrupted)
  const blocked = { getItem() { throw Error('읽기 금지') } } as unknown as Storage
  await assert.rejects(openPlannerStore(1, first, blocked), /읽기 금지/)
  const full = { getItem: () => null, setItem() { throw Error('용량 부족') } } as unknown as Storage
  await assert.rejects((await openPlannerStore(1, first, full)).save(data), /용량 부족/)
})

test('이전 도중 저장소가 가득 차거나 다른 탭이 회원을 바꿔도 원본을 지우지 않는다', async () => {
  const tasksKey = 'pentask_tasks_v7'
  const ownerKey = 'pentask_tasks_owner_v1'
  const otherTasks = JSON.stringify([{ title: '다른 탭의 새 기록' }])
  const old = JSON.stringify(data.tasks)
  storage.setItem(ownerKey, '1')
  storage.setItem(tasksKey, old)
  const blocked = {
    getItem: storage.getItem.bind(storage), removeItem: storage.removeItem.bind(storage),
    setItem() { throw Error('용량 부족') },
  } as unknown as Storage
  const failed = await openPlannerStore(1, first, blocked)
  await assert.rejects(failed.save(failed.initial), /용량 부족/)
  assert.equal(storage.getItem(tasksKey), old)
  assert.equal(storage.getItem(ownerKey), '1')

  const opened = await openPlannerStore(1, first, storage)
  const pending = opened.save(opened.initial)
  storage.setItem(ownerKey, '2')
  storage.setItem(tasksKey, otherTasks)
  await pending
  assert.equal(storage.getItem(tasksKey), otherTasks)
  assert.equal(storage.getItem(ownerKey), '2')
  const current = (await openPlannerStore(1, first, storage)).initial
  assert.equal(current.recoveredTaskCopies?.[0].tasks, old)
  assert.deepEqual(current.tasks, initialPlanner().tasks)
  const foreign = (await openPlannerStore(2, other, storage)).initial
  assert.equal(foreign.recoveredTaskCopies, undefined)
  assert.deepEqual(foreign.tasks, initialPlanner().tasks)
})

test('이전 중 다른 탭이 완료한 뒤에는 오래된 탭이 같은 상태로 전송을 다시 시작하지 못한다', async () => {
  const planner = await openPlannerStore(1, first, storage)
  await planner.save({ ...data, pendingTaskUpload: true })
  const stale = await openPlannerStore(1, first, storage)
  await planner.save({ ...data, tasks: [] })
  await assert.rejects(stale.save(stale.initial), LocalChangeConflict)
  assert.deepEqual((await openPlannerStore(1, first, storage)).initial.tasks, [])
})

test('구버전 탭이 다시 쓴 사본도 다음 접속에 암호화하고 중복은 남기지 않는다', async () => {
  const one = JSON.stringify(data.tasks)
  const two = JSON.stringify([{ ...data.tasks[0], dueDate: '2027-12-27' }])
  for (const copy of [one, two, one]) {
    storage.setItem('pentask_tasks_owner_v1', '1')
    storage.setItem('pentask_tasks_v7', copy)
    const planner = await openPlannerStore(1, first, storage)
    await planner.save(planner.initial)
    assert.equal(storage.getItem('pentask_tasks_v7'), null)
    assert.equal(storage.getItem('pentask_tasks_owner_v1'), null)
  }
  const planner = await openPlannerStore(1, first, storage)
  assert.deepEqual(planner.initial.recoveredTaskCopies?.map(item => item.tasks), [one, two])
  await planner.save(data)
  const current = await openPlannerStore(1, first, storage)
  assert.deepEqual(current.initial.recoveredTaskCopies?.map(item => item.tasks), [two])
})

test('legacy energy and tasks survive adding a private wallet, and stale tabs cannot overwrite it', async () => {
  const { startGarden, settle } = await import('../src/garden/garden.ts')
  const old = await openPlannerStore(1, first, storage)
  await old.save(data)
  const tab = await openPlannerStore(1, first, storage)
  const garden = startGarden('2026-12-01', tab.initial.dailyCapacity)
  const earned = settle(garden, garden.next, '2026-12-02', [5], tab.initial.dailyCapacity)
  await tab.save({ ...tab.initial, garden: earned })
  await assert.rejects(old.save(data), LocalChangeConflict)
  const reopened = await openPlannerStore(1, first, storage)
  assert.equal(reopened.initial.dailyCapacity, 13)
  assert.equal(reopened.initial.garden?.dew, 10)
  assert.deepEqual(reopened.initial.tasks, data.tasks)
  assert.equal((await openPlannerStore(2, other, storage)).initial.garden, undefined)
  assert.ok(!storage.getItem(storage.key(0)!)!.includes('2026-12-01'))
})
