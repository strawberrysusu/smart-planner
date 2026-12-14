// 할 일 마감 D-day를 종 버튼에 대신 보여 줄 때 쓰는 도구.
// 지금은 할 일도 서버에 저장되고 서버가 마감 알림을 만들지만, 서버 알림을 받지 못하는 동안에는
// 브라우저에 남아 있는 대비본으로 "곧 마감인 할 일"을 계산해서 보여 준다.
import { todayKey } from '../../dates.ts'
import { getDDay, type DDayTone } from '../../dday.ts'
import type { TaskItem } from '../types/calendar.ts'

// 할 일이 바뀌면 PlannerApp 이 이 이름으로 알려 준다. 종 버튼은 바로 다시 계산한다
export const TASKS_CHANGED_EVENT = 'pentask:tasks-changed'

// 며칠 전부터 "마감 임박"으로 알릴지 (오늘 포함 3일 전까지)
export const TASK_DEADLINE_WINDOW_DAYS = 3

// 이미 종에서 본 마감 (같은 할 일 + 같은 마감일이면 다시 알리지 않는다)
const SEEN_STORAGE_KEY = 'pentask_task_deadlines_seen_v1'

export interface TaskDeadline {
  /** 할 일 번호 + 마감일 + 마감 단계. 마감일이나 단계가 바뀌면 새 알림으로 본다 */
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

// 곧 마감인(또는 이미 지난) 할 일을 마감이 가까운 순서로 돌려준다.
// 끝난 할 일과 보관함으로 옮긴 할 일은 알리지 않는다. 마감일이 없으면 D-day를 셀 수 없으므로 넣지 않는다.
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

// 아직 종에서 보지 않은 마감 수 (종 위의 숫자에 더한다)
export function countUnseenTaskDeadlines(deadlines: TaskDeadline[]): number {
  const seen = readSeenKeys()
  return deadlines.filter((deadline) => !seen.has(deadline.key)).length
}

// 종을 열어 마감을 보여 준 것으로 표시한다. 지금 목록에 없는 예전 기록은 함께 지워
// 저장 공간이 끝없이 늘지 않게 한다.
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
    // 저장 공간이 가득 차거나 막혀 있으면 알림만 못 남긴다
  }
}
