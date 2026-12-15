import { getDDay } from '../../dday.ts'
import type { TaskItem } from '../types/calendar.ts'

export type ArchiveReason = 'completed' | 'overdue'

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
      typeof task.dueDate === 'string' &&
      task.dueDate !== '' &&
      getDDay(task.dueDate, todayIso).tone === 'overdue',
  )
}

export function countedForProgress(tasks: TaskItem[]): TaskItem[] {
  return tasks.filter((task) => !isArchived(task) || task.completed)
}
