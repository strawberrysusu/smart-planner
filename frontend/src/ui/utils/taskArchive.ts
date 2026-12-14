// 할 일 보관함 규칙을 모아 둔 곳.
// 다 한 할 일과 마감이 지난 할 일은 지우지 않고 보관함(archivedAt)으로 옮겨요.
// 그래야 할 일 목록이 가벼워지고, 필요하면 언제든 복원할 수 있어요.
import { getDDay } from '../../dday.ts'
import type { TaskItem } from '../types/calendar.ts'

export type ArchiveReason = 'completed' | 'overdue'

// 보관함에 들어간 할 일인지. archivedAt은 1970년부터 센 밀리초라 0보다 크면 보관한 것이에요
export function isArchived(task: TaskItem): boolean {
  return typeof task.archivedAt === 'number' && task.archivedAt > 0
}

// 아직 할 일 목록에 보여 줄 할 일 (보관하지 않은 것)
export function activeTasks(tasks: TaskItem[]): TaskItem[] {
  return tasks.filter((task) => !isArchived(task))
}

// 보관함에 있는 할 일 (최근에 보관한 것부터)
export function archivedTasks(tasks: TaskItem[]): TaskItem[] {
  return tasks
    .filter(isArchived)
    .sort((a, b) => (b.archivedAt ?? 0) - (a.archivedAt ?? 0))
}

// 마감이 지나 자동으로 보관할 할 일.
// 다 하지 않았고, 마감일이 오늘보다 이르고, 아직 보관하지 않은 것만 골라요.
export function overdueForArchive(tasks: TaskItem[], todayIso: string): TaskItem[] {
  return tasks.filter(
    (task) =>
      !isArchived(task) &&
      !task.completed &&
      typeof task.dueDate === 'string' &&
      task.dueDate !== '' &&
      getDDay(task.dueDate, todayIso).tone === 'overdue',
  )
}

// 진행률에 넣는 할 일. 보관한 '지난 마감'은 빼고, 다 한 일은 보관했어도 완료 수에 넣어요.
// 그래야 다 한 일을 보관함으로 옮겨도 완료율이 갑자기 0%로 돌아가지 않아요.
export function countedForProgress(tasks: TaskItem[]): TaskItem[] {
  return tasks.filter((task) => !isArchived(task) || task.completed)
}
