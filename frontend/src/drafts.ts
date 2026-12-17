export type DraftStore = {
  readonly length: number
  key(index: number): string | null
  getItem(key: string): string | null
  setItem(key: string, value: string): void
  removeItem(key: string): void
}

const PREFIX = 'planner-draft:'

export const ANSWER_DRAFT = 'interview'
export const ORPHAN_DRAFT = 'interview-orphan'
export const SCHEDULE_DRAFT = 'schedule-add'

function browserStore(): DraftStore | null {
  try {
    if (typeof sessionStorage !== 'undefined') return sessionStorage
    const win = (globalThis as { window?: { sessionStorage?: DraftStore } }).window
    return win?.sessionStorage ?? null
  } catch {
    return null
  }
}

export function draftKey(kind: string, userId: number, itemId: string | number) {
  return `${PREFIX}${kind}:${userId}:${itemId}`
}

export function saveDraft(kind: string, userId: number, itemId: string | number, value: unknown, store = browserStore()) {
  if (store === null) {
    return
  }
  try {
    store.setItem(draftKey(kind, userId, itemId), JSON.stringify(value))
  } catch {
  }
}

export function loadDraft(kind: string, userId: number, itemId: string | number, store = browserStore()): unknown {
  return store === null ? null : readKey(store, draftKey(kind, userId, itemId))
}

export function removeDraft(kind: string, userId: number, itemId: string | number, store = browserStore()) {
  store?.removeItem(draftKey(kind, userId, itemId))
}

export function listDrafts(kind: string, userId: number, store = browserStore()): { itemId: string; value: unknown }[] {
  if (store === null) {
    return []
  }
  const prefix = `${PREFIX}${kind}:${userId}:`
  const found: { itemId: string; value: unknown }[] = []
  for (const key of keysOf(store)) {
    if (key.startsWith(prefix)) {
      const value = readKey(store, key)
      if (value !== null) {
        found.push({ itemId: key.slice(prefix.length), value })
      }
    }
  }
  return found
}

export function clearAllDrafts(store = browserStore()) {
  if (store === null) {
    return
  }
  for (const key of keysOf(store)) {
    if (key.startsWith(PREFIX)) {
      store.removeItem(key)
    }
  }
}

function keysOf(store: DraftStore) {
  const keys: string[] = []
  for (let i = 0; i < store.length; i++) {
    const key = store.key(i)
    if (key !== null) {
      keys.push(key)
    }
  }
  return keys
}

function readKey(store: DraftStore, key: string): unknown {
  const text = store.getItem(key)
  if (text === null) {
    return null
  }
  try {
    return JSON.parse(text)
  } catch {
    return null
  }
}
