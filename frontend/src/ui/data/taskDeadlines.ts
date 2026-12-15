import { todayKey } from '../../dates.ts'
import { getDDay, type DDayTone } from '../../dday.ts'
import type { TaskItem } from '../types/calendar.ts'

export type TaskAlerts = {
  userId: number
  tasks: TaskItem[]
  seen: string[]
  markSeen: (keys: string[]) => void
}

export const TASK_DEADLINE_WINDOW_DAYS = 3

export interface TaskDeadline {
  key: string
  task: TaskItem
  days: number
  label: string
  tone: DDayTone
  caption: string
}

export function taskDeadlineKey(task: TaskItem, tone: DDayTone): string {
  return `${task.id}:${task.dueDate ?? ''}:${tone}`
}

export function upcomingTaskDeadlines(
  tasks: TaskItem[],
  todayIso: string = todayKey(),
): TaskDeadline[] {
  return tasks
    .filter((task) => !task.completed && !(typeof task.archivedAt === 'number' && task.archivedAt > 0))
    .filter((task) => typeof task.dueDate === 'string' && task.dueDate !== '')
    .map((task) => {
      const info = getDDay(task.dueDate as string, todayIso)
      return {
        key: taskDeadlineKey(task, info.tone),
        task,
        days: info.days,
        label: info.label,
        tone: info.tone,
        caption: info.caption,
      }
    })
    .filter((deadline) => deadline.days <= TASK_DEADLINE_WINDOW_DAYS)
    .sort((a, b) => a.days - b.days || a.task.title.localeCompare(b.task.title, 'ko'))
}
