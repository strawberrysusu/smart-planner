// 이 파일 한눈에 보기: plannerStorage.ts
// 같은 브라우저에서는 다른 계정으로 로그인해도 localStorage에 적힌 글자가 남아요.
// 그래서 할 일과 고정 메모는 계정마다 다른 이름으로 저장하고, 내용도 암호화해요.
// 서버에서는 로그인한 사람의 열쇠만 받아요. 열쇠는 메모리에만 두고 할 일 원문은 서버로 보내지 않아요.
// 예전 pentask_tasks_v7 등의 내용은 작성자 정보가 없어서 자동으로 읽거나 삭제하지 않아요.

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
  /** D-DAY 배지와 마감 임박 요약을 숨길지 (마감일 날짜 글자는 남겨요) */
  hideDDay: boolean
  hideCalendarList?: boolean
}

export function initialPlanner(): LocalPlanner {
  return {
    tasks: seedTasks(), taskLists: SEED_TASK_LISTS, pinnedMemo: '',
    walkAdded: false, dailyCapacity: 10, showHolidays: true, isDark: false, hideDDay: false,
  }
}

// Base64는 바이너리(숫자 바이트들)를 글자로 옮기는 표기법이에요. 암호화는 아래 AES-GCM이 맡아요.
function toBase64(bytes: Uint8Array) {
  let text = ''
  // 긴 메모를 한 번에 함수 인수로 펼치면 브라우저의 개수 제한에 걸릴 수 있어요.
  for (let i = 0; i < bytes.length; i += 8192) text += String.fromCharCode(...bytes.subarray(i, i + 8192))
  return btoa(text)
}

function fromBase64(text: string) {
  return Uint8Array.from(atob(text), c => c.charCodeAt(0))
}

export type KeyResponse = { userId: number; key: string }
export type PlannerStore = { initial: LocalPlanner; save: (data: LocalPlanner) => Promise<void> }

export class LocalChangeConflict extends Error {}

// DB 재생성으로 회원 번호가 재사용돼도 저장 공간이 겹치지 않도록 키 지문을 포함한다.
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
    // 저장 형식은 IV 12바이트, 암호문, 인증 태그 순이다.
    // 읽기나 복호화 실패 시 기본값으로 원본을 덮지 않도록 오류를 전파한다.
    // 앞 12바이트는 저장할 때마다 새로 뽑은 값(IV)이에요. 뒤에는 암호문과 변조 확인값이 들어 있어요.
    // 잘못된 열쇠, 깨진 암호문, 읽기 오류는 호출자에게 알려요. 기본값으로 이전 기록을 덮어쓰지 않아요.
    const saved = fromBase64(previous)
    const plain = await crypto.subtle.decrypt(
      { name: 'AES-GCM', iv: saved.slice(0, 12), additionalData }, key, saved.slice(12),
    )
    initial = JSON.parse(new TextDecoder().decode(plain))
  }

  // 화면을 여는 것만으로는 다시 저장하지 않아요. 빈 할 일 목록이나 지운 메모도 그대로 둬요.
  let last = JSON.stringify(initial)
  let uploading = initial.pendingTaskUpload
  let pending = Promise.resolve()
  let oldCopy = ownedTaskCopy(storage, userId)
  // 현재 보드와 다른 옛 사본은 서버에 올리지 않고 암호화한 복구본으로만 보관한다.
  let recovery = initial.recoveredTaskCopies ?? []
  const copy = oldCopy
  if (copy && !sameTasks(copy, initial.tasks, initial.taskLists) &&
      !recovery.some(item => item.tasks === copy.tasks && item.lists === copy.lists)) {
    recovery = [...recovery, copy]
  }
  const listeners = new Set<() => void>()
  let marks = initial.interviewRecall ?? {}
  function enqueue(data: LocalPlanner | null, change?: (previous: Recall) => Recall) {
    // 암호화가 늦게 끝난 이전 입력이 최신 입력을 덮지 않도록 저장 순서를 지킨다.
    const next = pending.then(async () => {
      const updated = change ? change(marks) : marks
      if (change && updated === marks) return
      const planner: LocalPlanner = data ?? JSON.parse(last)
      const keep = recovery.filter(item => !sameTasks(item, planner.tasks, planner.taskLists))
      // 서버에 보낼 수 없는 마감일은 이전 직전의 원본과 함께 복구본에 남긴다.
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
      // 여러 탭이 같은 이전 값을 보고 동시에 덮어쓰지 않도록 비교와 기록을 함께 잠근다.
      // 같은 계정을 여러 탭에서 쓸 때 비교와 기록을 한 탭씩 처리해요.
      if (globalThis.navigator?.locks) await navigator.locks.request(name, async () => write())
      else write()
    })
    // 한 번 실패해도 그다음에 저장할 수 있도록 해요. 호출자는 next로 이번 실패를 확인해요.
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
