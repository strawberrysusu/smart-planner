import assert from 'node:assert/strict'
import { test } from 'node:test'
import { activeTasks, archivedTasks, countedForProgress, isArchived, overdueForArchive } from '../src/ui/utils/taskArchive.ts'
import type { TaskItem } from '../src/ui/types/calendar.ts'

const today = '2026-12-14'

function task(overrides: Partial<TaskItem> & { id: string; title: string }): TaskItem {
  return {
    listId: 'list-focus',
    notes: '',
    layer: 'focus',
    spoons: 1,
    completed: false,
    starred: false,
    subtasks: [],
    createdAt: 0,
    ...overrides,
  }
}

test('보관함 값이 있으면 보관한 할 일로 보고, 목록과 보관함을 나눈다', () => {
  const active = task({ id: 'a', title: '오늘 할 일', dueDate: today })
  const done = task({ id: 'b', title: '다 한 일', completed: true, archivedAt: 2, archiveReason: 'completed' })
  const overdue = task({ id: 'c', title: '지난 일', dueDate: '2026-12-10', archivedAt: 3, archiveReason: 'overdue' })

  assert.equal(isArchived(active), false)
  assert.equal(isArchived(done), true)
  assert.deepEqual(activeTasks([active, done, overdue]).map((t) => t.id), ['a'])
  // 최근에 보관한 것부터 보여 준다
  assert.deepEqual(archivedTasks([active, done, overdue]).map((t) => t.id), ['c', 'b'])
})

test('마감이 지난 미완료 할 일만 자동 보관 대상으로 고른다', () => {
  const overdue = task({ id: 'overdue', title: '지난 일', dueDate: '2026-12-13' })
  const tooLate = task({ id: 'late', title: '많이 지난 일', dueDate: '2026-11-01' })
  const todayTask = task({ id: 'today', title: '오늘 마감', dueDate: today })
  const future = task({ id: 'future', title: '내일 마감', dueDate: '2026-12-15' })
  const noDue = task({ id: 'none', title: '마감 없음' })
  const doneOverdue = task({ id: 'done', title: '다 한 지난 일', dueDate: '2026-12-01', completed: true })
  const alreadyArchived = task({
    id: 'archived',
    title: '이미 보관',
    dueDate: '2026-12-01',
    archivedAt: 1,
    archiveReason: 'overdue',
  })

  const picked = overdueForArchive(
    [overdue, tooLate, todayTask, future, noDue, doneOverdue, alreadyArchived],
    today,
  ).map((t) => t.id)

  assert.deepEqual(picked, ['overdue', 'late'])
})

test('완료율에는 보관한 지난 마감을 빼고, 다 한 일은 보관했어도 넣는다', () => {
  const active = task({ id: 'a', title: '남은 일' })
  const archivedDone = task({ id: 'b', title: '다 한 일', completed: true, archivedAt: 1, archiveReason: 'completed' })
  const archivedOverdue = task({ id: 'c', title: '지난 일', dueDate: '2026-12-01', archivedAt: 1, archiveReason: 'overdue' })

  const counted = countedForProgress([active, archivedDone, archivedOverdue])
  assert.deepEqual(counted.map((t) => t.id), ['a', 'b'])
  // 2개 중 1개 완료 → 다 한 일을 보관해도 50%가 유지된다
  assert.equal(Math.round((counted.filter((t) => t.completed).length / counted.length) * 100), 50)
})
