// 할 일 마감 D-day 도구(src/dday.ts)를 확인한다. 실행: frontend 폴더에서 npm test
import assert from 'node:assert/strict'
import { test } from 'node:test'
import { daysBetweenIso, getDDay } from '../src/dday.ts'
import { upcomingTaskDeadlines } from '../src/ui/data/taskDeadlines.ts'
import type { TaskItem } from '../src/ui/types/calendar.ts'

test('날짜 사이의 일 수는 달·해가 바뀌어도 정확하다', () => {
  assert.equal(daysBetweenIso('2026-12-12', '2026-12-15'), 3)
  assert.equal(daysBetweenIso('2026-12-12', '2026-12-12'), 0)
  assert.equal(daysBetweenIso('2026-12-12', '2026-12-09'), -3)
  assert.equal(daysBetweenIso('2026-12-31', '2027-01-02'), 2)
  assert.equal(daysBetweenIso('2028-02-28', '2028-03-01'), 2)
})

test('오늘 마감은 D-DAY', () => {
  assert.deepEqual(getDDay('2026-12-12', '2026-12-12'), {
    days: 0,
    label: 'D-DAY',
    tone: 'today',
    caption: '오늘 마감',
  })
})

test('3일 안은 눈에 띄게, 그 뒤는 차분하게', () => {
  assert.deepEqual(getDDay('2026-12-15', '2026-12-12'), {
    days: 3,
    label: 'D-3',
    tone: 'soon',
    caption: '3일 남음',
  })
  assert.deepEqual(getDDay('2026-12-20', '2026-12-12'), {
    days: 8,
    label: 'D-8',
    tone: 'later',
    caption: '8일 남음',
  })
})

test('지난 마감은 D+로 표시한다', () => {
  assert.deepEqual(getDDay('2026-12-09', '2026-12-12'), {
    days: -3,
    label: 'D+3',
    tone: 'overdue',
    caption: '3일 지남',
  })
})

function task(overrides: Partial<TaskItem>): TaskItem {
  return {
    id: 't-1',
    listId: 'list-1',
    title: '할 일',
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

test('마감 임박 알림은 3일 안(지난 것 포함)의 끝나지 않은 할 일만 고른다', () => {
  const deadlines = upcomingTaskDeadlines(
    [
      task({ id: 'a', title: '지남', dueDate: '2026-12-11' }),
      task({ id: 'b', title: '오늘', dueDate: '2026-12-12' }),
      task({ id: 'c', title: '3일 뒤', dueDate: '2026-12-15' }),
      task({ id: 'd', title: '4일 뒤', dueDate: '2026-12-16' }),
      task({ id: 'e', title: '끝남', dueDate: '2026-12-12', completed: true }),
      task({ id: 'f', title: '마감일 없음' }),
    ],
    '2026-12-12',
  )

  assert.deepEqual(
    deadlines.map((deadline) => deadline.task.title),
    ['지남', '오늘', '3일 뒤'],
  )
  assert.deepEqual(
    deadlines.map((deadline) => deadline.label),
    ['D+1', 'D-DAY', 'D-3'],
  )
})
