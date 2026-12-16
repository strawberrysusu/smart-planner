import { tr } from './i18n.ts'

type Progress = {
  answer: string
  answerRevision: number
  practiceCount: number
  lastPracticedOn: string | null
}

export const PRACTICE_SECONDS = [60, 90, 120]

export function durationText(seconds: number) {
  const minutes = Math.floor(seconds / 60)
  const rest = seconds % 60
  if (minutes === 0) {
    return tr('{0}초', rest)
  }
  return rest === 0 ? tr('{0}분', minutes) : tr('{0}분 {1}초', minutes, rest)
}

export function secondsLeft(startedAt: number, total: number, now: number) {
  const left = Math.ceil((startedAt + total * 1000 - now) / 1000)
  return Math.min(total, Math.max(0, left))
}

export function clockText(seconds: number) {
  const minutes = Math.floor(seconds / 60)
  const rest = seconds % 60
  return `${minutes}:${String(rest).padStart(2, '0')}`
}

export function practiceSummary(count: number, lastDate: string | null) {
  if (count === 0 || lastDate === null) {
    return tr('아직 연습 안 함')
  }
  const [, m, d] = lastDate.split('-').map(Number)
  return tr('연습 {0}번 · 마지막 {1}월 {2}일', count, m, d)
}

export function mergeList<T extends Progress & { id: number }>(previous: T[] | undefined, incoming: T[]): T[] {
  if (previous === undefined) {
    return incoming
  }
  const byId = new Map(previous.map((q) => [q.id, q]))
  return incoming.map((q) => {
    const old = byId.get(q.id)
    return old === undefined ? q : mergeQuestion(old, q)
  })
}

export type AnswerDraft = { text: string; revision: number; question: string; unsaved: string | null; edited: boolean }

export function readAnswerDraft(value: unknown): AnswerDraft | null {
  if (typeof value !== 'object' || value === null) {
    return null
  }
  const v = value as Record<string, unknown>
  if (typeof v.text !== 'string' || typeof v.revision !== 'number' || typeof v.question !== 'string') {
    return null
  }
  const unsaved = typeof v.unsaved === 'string' ? v.unsaved : null
  const edited = typeof v.edited === 'boolean' ? v.edited : true
  return { text: v.text, revision: v.revision, question: v.question, unsaved, edited }
}

export function restoreAnswerDraft(
  value: unknown,
  server: { answer: string; answerRevision: number },
): { text: string; unsaved: string | null; restored: 'none' | 'same' | 'changed' } {
  const draft = readAnswerDraft(value)
  if (draft === null) {
    return { text: server.answer, unsaved: null, restored: 'none' }
  }
  if (draft.revision === server.answerRevision) {
    const changed = draft.text !== server.answer || draft.unsaved !== null
    return { text: draft.text, unsaved: draft.unsaved, restored: changed ? 'same' : 'none' }
  }
  const kept = [draft.unsaved, draft.edited && draft.text !== server.answer ? draft.text : null].filter(
    (text): text is string => text !== null && text !== '',
  )
  if (kept.length === 0) {
    return { text: server.answer, unsaved: null, restored: 'none' }
  }
  return { text: server.answer, unsaved: kept.join('\n\n'), restored: 'changed' }
}

export function findOrphans(drafts: { itemId: string; value: unknown }[], questionIds: number[]) {
  const alive = new Set(questionIds.map(String))
  const gone: string[] = []
  const orphans: { question: string; text: string }[] = []
  for (const { itemId, value } of drafts) {
    if (alive.has(itemId)) {
      continue
    }
    gone.push(itemId)
    const draft = readAnswerDraft(value)
    if (draft === null) {
      continue
    }
    for (const text of new Set([draft.unsaved, draft.edited ? draft.text : null])) {
      if (text !== null && text.trim() !== '') {
        orphans.push({ question: draft.question, text })
      }
    }
  }
  return { gone, orphans }
}

export type Orphan = { id: string; question: string; text: string }

export function readOrphan(id: string, value: unknown): Orphan | null {
  if (typeof value !== 'object' || value === null) {
    return null
  }
  const v = value as Record<string, unknown>
  return typeof v.question === 'string' && typeof v.text === 'string' ? { id, question: v.question, text: v.text } : null
}

export function mergeQuestion<T extends Progress>(current: T, incoming: T): T {
  const newerAnswer = incoming.answerRevision >= current.answerRevision
  const newerPractice = incoming.practiceCount >= current.practiceCount
  return {
    ...current,
    answer: newerAnswer ? incoming.answer : current.answer,
    answerRevision: newerAnswer ? incoming.answerRevision : current.answerRevision,
    practiceCount: newerPractice ? incoming.practiceCount : current.practiceCount,
    lastPracticedOn: newerPractice ? incoming.lastPracticedOn : current.lastPracticedOn,
  }
}
