import { getDDay } from '../../dday.ts'
import type { TaskItem } from '../types/calendar.ts'


export function isArchived(task: TaskItem): boolean {
  return typeof task.archivedAt === 'number' && task.archivedAt > 0
}

export function activeTasks(tasks: TaskItem[]): TaskItem[] {
  return tasks.filter((task) => !isArchived(task))
}

export function archivedTasks(tasks: TaskItem[]): TaskItem[] {
  return tasks
    .filter(isArchived)
    .sort((a, b) => (b.archivedAt ?? 0) - (a.archivedAt ?? 0))
}

export function overdueForArchive(tasks: TaskItem[], todayIso: string): TaskItem[] {
  return tasks.filter(
    (task) =>
      !isArchived(task) &&
      !task.completed &&
      task.archiveReason !== 'restored' &&
      typeof task.dueDate === 'string' &&
      task.dueDate !== '' &&
      getDDay(task.dueDate, todayIso).tone === 'overdue',
  )
}

// 보관함에서 꺼내거나 완료를 푼다. 이미 지난 마감이면 다시 자동 보관하지 않도록 표시한다.
export function unarchived(task: TaskItem, completed: boolean, todayIso: string): TaskItem {
  const overdue = !!task.dueDate && getDDay(task.dueDate, todayIso).tone === 'overdue'
  return { ...task, completed, archivedAt: undefined, archiveReason: overdue ? 'restored' : undefined }
}

export function countedForProgress(tasks: TaskItem[]): TaskItem[] {
  return tasks.filter((task) => !isArchived(task) || task.completed)
}
