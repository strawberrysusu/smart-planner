import { todayKey } from '../../dates.ts'
import { getDDay, type DDayTone } from '../../dday.ts'
import type { TaskItem } from '../types/calendar.ts'

export const TASKS_CHANGED_EVENT = 'pentask:tasks-changed'

export const TASK_DEADLINE_WINDOW_DAYS = 3

const SEEN_STORAGE_KEY = 'pentask_task_deadlines_seen_v1'

export interface TaskDeadline {
  key: string
  task: TaskItem
  days: number
  label: string
  tone: DDayTone
  caption: string
}

function getStorage(): Storage | null {
  try {
    return typeof localStorage === 'undefined' ? null : localStorage
  } catch {
    return null
  }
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

function readSeenKeys(): Set<string> {
  const storage = getStorage()
  if (storage === null) return new Set()
  try {
    const raw = storage.getItem(SEEN_STORAGE_KEY)
    if (!raw) return new Set()
    const parsed: unknown = JSON.parse(raw)
    if (!Array.isArray(parsed)) return new Set()
    return new Set(parsed.filter((key): key is string => typeof key === 'string'))
  } catch {
    return new Set()
  }
}

export function countUnseenTaskDeadlines(deadlines: TaskDeadline[]): number {
  const seen = readSeenKeys()
  return deadlines.filter((deadline) => !seen.has(deadline.key)).length
}

export function markTaskDeadlinesSeen(deadlines: TaskDeadline[]): void {
  const storage = getStorage()
  if (storage === null) return
  try {
    const current = new Set(deadlines.map((deadline) => deadline.key))
    const next = [...readSeenKeys()].filter((key) => current.has(key))
    for (const deadline of deadlines) {
      next.push(deadline.key)
    }
    storage.setItem(SEEN_STORAGE_KEY, JSON.stringify(next.slice(-500)))
  } catch {
  }
}
