import { createContext } from 'react'
import type { TaskItem, TaskList } from './ui/types/calendar.ts'
import { SEED_TASK_LISTS, seedTasks } from './ui/data/seedTasks.ts'
import { ownedTaskCopy, retireTaskCache, sameTasks, unsupportedDueYear, type OldTaskCopy } from './ui/data/serverTasks.ts'
import { tr } from './i18n.ts'

export type Recall = Readonly<Record<number, 1 | 2>>
type RecallStore = {
  read: () => Recall
  subscribe: (listen: () => void) => () => void
  mark: (id: number, level?: number) => Promise<void>
  retain: (ids: number[]) => Promise<void>
}
export const RecallContext = createContext<RecallStore | null>(null)

export type LocalPlanner = {
  interviewRecall?: Recall
  tasks: TaskItem[]
  taskLists: TaskList[]
  seenTaskDeadlines?: string[]
  recentLabelIds?: string[]
  pendingTaskUpload?: boolean
  recoveredTaskCopies?: OldTaskCopy[]
  pinnedMemo: string
  walkAdded: boolean
  dailyCapacity: number
  showHolidays: boolean
  isDark: boolean
  hideDDay: boolean
  hideCalendarList?: boolean // 사이드바의 라벨 목록을 접어 둔 경우에만 true로 남겨요.
}

export function initialPlanner(): LocalPlanner {
  return {
    tasks: seedTasks(), taskLists: SEED_TASK_LISTS, pinnedMemo: '',
    walkAdded: false, dailyCapacity: 10, showHolidays: true, isDark: false, hideDDay: false,
  }
}

function toBase64(bytes: Uint8Array) {
  let text = ''
  for (let i = 0; i < bytes.length; i += 8192) text += String.fromCharCode(...bytes.subarray(i, i + 8192))
  return btoa(text)
}

function fromBase64(text: string) {
  return Uint8Array.from(atob(text), c => c.charCodeAt(0))
}

export type KeyResponse = { userId: number; key: string }
export type PlannerStore = { initial: LocalPlanner; save: (data: LocalPlanner) => Promise<void> }

export class LocalChangeConflict extends Error {}

// DB를 새로 만들어 똑같은 회원 번호가 생겨도, 열쇠에서 계산한 지문이 다르면 별도 공간을 써요.
export async function openPlannerStore(userId: number, response: KeyResponse, storage: Storage): Promise<PlannerStore & { recall: RecallStore; background: { name: string; key: CryptoKey } }> {
  if (userId !== response.userId) throw new Error(tr('계정이 바뀌었어요.'))
  const bytes = fromBase64(response.key)
  if (bytes.length !== 32) throw new Error(tr('저장 키의 길이를 확인해 주세요.'))
  const fingerprint = await crypto.subtle.digest('SHA-256', bytes)
  const name = 'pentask_private_v1_' + userId + '_' + toBase64(new Uint8Array(fingerprint))
  const key = await crypto.subtle.importKey('raw', bytes, 'AES-GCM', false, ['encrypt', 'decrypt'])
  const encoder = new TextEncoder()
  const additionalData = encoder.encode(name)
  let previous = storage.getItem(name)
  let initial = initialPlanner()
  if (previous !== null) {
    // 앞 12바이트는 저장할 때마다 새로 뽑은 값(IV)이에요. 뒤에는 암호문과 변조 확인값이 들어 있어요.
    // 잘못된 열쇠, 깨진 암호문, 읽기 오류는 호출자에게 알려요. 기본값으로 이전 기록을 덮어쓰지 않아요.
    const saved = fromBase64(previous)
    const plain = await crypto.subtle.decrypt(
      { name: 'AES-GCM', iv: saved.slice(0, 12), additionalData }, key, saved.slice(12),
    )
    initial = JSON.parse(new TextDecoder().decode(plain))
  }

  let last = JSON.stringify(initial)
  let uploading = initial.pendingTaskUpload
  let pending = Promise.resolve()
  let oldCopy = ownedTaskCopy(storage, userId)
  // 서버·암호화본에 없는 옛 사본은 암호화해 따로 보존하되 목록에 섞거나 서버로 전송하지 않는다.
  let recovery = initial.recoveredTaskCopies ?? []
  const copy = oldCopy
  if (copy && !sameTasks(copy, initial.tasks, initial.taskLists) &&
      !recovery.some(item => item.tasks === copy.tasks && item.lists === copy.lists)) {
    recovery = [...recovery, copy]
  }
  const listeners = new Set<() => void>()
  let marks = initial.interviewRecall ?? {}
  function enqueue(data: LocalPlanner | null, change?: (previous: Recall) => Recall) {
    // 암호화 완료 순서가 바뀌어 먼저 작성한 글이 나중 글을 덮지 않게 차례로 처리해요.
    const next = pending.then(async () => {
      const updated = change ? change(marks) : marks
      if (change && updated === marks) return
      const planner: LocalPlanner = data ?? JSON.parse(last)
      const keep = recovery.filter(item => !sameTasks(item, planner.tasks, planner.taskLists))
      // 연도 제한 때문에 서버로 보내지 못한 마감일도 기존 암호화 복구 영역에 보존한다.
      if (uploading && !planner.pendingTaskUpload) {
        const previousBoard: LocalPlanner = JSON.parse(last)
        const originals = previousBoard.tasks.filter(unsupportedDueYear)
        if (originals.length) {
          const tasks = JSON.stringify(originals)
          if (!keep.some(copy => copy.tasks === tasks)) keep.push({ tasks, lists: null })
        }
      }
      const text = JSON.stringify({
        ...planner, interviewRecall: Object.keys(updated).length ? updated : undefined,
        recoveredTaskCopies: keep.length ? keep : undefined,
      })
      if (storage.getItem(name) !== previous) throw new LocalChangeConflict()
      if (last === text && (previous !== null || !oldCopy)) {
        if (oldCopy) retireTaskCache(storage, userId, oldCopy)
        oldCopy = null
        return
      }
      const iv = crypto.getRandomValues(new Uint8Array(12))
      const cipher = await crypto.subtle.encrypt({ name: 'AES-GCM', iv, additionalData }, key, encoder.encode(text))
      const output = new Uint8Array(iv.length + cipher.byteLength)
      output.set(iv)
      output.set(new Uint8Array(cipher), iv.length)
      const encoded = toBase64(output)
      const write = () => {
        if (storage.getItem(name) !== previous) throw new LocalChangeConflict()
        storage.setItem(name, encoded)
        previous = encoded
        last = text
        uploading = planner.pendingTaskUpload
        recovery = keep
        if (marks !== updated) {
          marks = updated
          listeners.forEach(listen => listen())
        }
        if (oldCopy) retireTaskCache(storage, userId, oldCopy)
        oldCopy = null
      }
      // 같은 계정을 여러 탭에서 쓸 때 비교와 기록을 한 탭씩 처리해요.
      if (globalThis.navigator?.locks) await navigator.locks.request(name, async () => write())
      else write()
    })
    pending = next.catch(() => {})
    return next
  }
  const recall: RecallStore = {
    read: () => marks,
    subscribe(listen) {
      listeners.add(listen)
      return () => listeners.delete(listen)
    },
    mark: (id, level) => enqueue(null, prev => {
      const next = { ...prev }
      const value = level ?? ((prev[id] ?? 0) + 1) % 3
      if (value === 1 || value === 2) next[id] = value
      else delete next[id]
      return next
    }),
    retain: ids => enqueue(null, prev => {
      const entries = Object.entries(prev)
      const keep = entries.filter(([id]) => ids.includes(Number(id)))
      return keep.length === entries.length ? prev : Object.fromEntries(keep)
    }),
  }
  return { initial, save: enqueue, recall, background: { name: 'background_' + name, key } }
}
