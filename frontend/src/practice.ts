// 면접 연습의 계산만 모아 둔 파일. 화면과 떨어져 있어서 npm test 로 확인한다 (tests/practice.test.ts)

// 질문 하나의 답과 연습 기록 (types.ts 의 InterviewQuestion 에 들어 있는 것과 같은 칸).
// types.ts 를 직접 가져오지 않는 까닭: 테스트를 돌리는 Node 는 확장자 없는 import(./api)를 읽지 못한다
type Progress = {
  answer: string
  answerRevision: number
  practiceCount: number
  lastPracticedOn: string | null
}

// 고를 수 있는 연습 시간 (초)
export const PRACTICE_SECONDS = [60, 90, 120]

// 연습 시간을 말로. 60 -> "1분", 90 -> "1분 30초", 120 -> "2분"
export function durationText(seconds: number) {
  const minutes = Math.floor(seconds / 60)
  const rest = seconds % 60
  if (minutes === 0) {
    return `${rest}초`
  }
  return rest === 0 ? `${minutes}분` : `${minutes}분 ${rest}초`
}

// 남은 초. startedAt = 시작한 때, now = 지금 (둘 다 Date.now() 의 밀리초), total = 정한 시간(초).
// 남은 시간을 "시작한 때"에서 계산하기 때문에, 다른 탭을 보느라 타이머가 늦게 불려도 시간이 밀리지 않는다.
// 0 보다 작아지거나 total 보다 커지지 않는다
export function secondsLeft(startedAt: number, total: number, now: number) {
  const left = Math.ceil((startedAt + total * 1000 - now) / 1000)
  return Math.min(total, Math.max(0, left))
}

// 시계 글자. 90 -> "1:30", 5 -> "0:05"
export function clockText(seconds: number) {
  const minutes = Math.floor(seconds / 60)
  const rest = seconds % 60
  return `${minutes}:${String(rest).padStart(2, '0')}`
}

// 질문 목록에 보여 줄 연습 기록. (0, null) -> "아직 연습 안 함", (3, "2026-12-09") -> "연습 3번 · 마지막 12월 9일"
export function practiceSummary(count: number, lastDate: string | null) {
  if (count === 0 || lastDate === null) {
    return '아직 연습 안 함'
  }
  const [, m, d] = lastDate.split('-').map(Number)
  return `연습 ${count}번 · 마지막 ${m}월 ${d}일`
}

// 질문 하나에 서버가 준 새 값(답 저장, 연습 기록의 답)을 합친다.
// 답은 저장 번호(answerRevision)가, 연습은 횟수(practiceCount)가 늘기만 하므로 더 큰 쪽이 더 새 값이다.
// 그래서 늦게 도착한 옛 답이 그 뒤에 받은 새 값을 덮지 않는다
// 서버가 준 질문 목록 전부(incoming)를 화면이 가진 목록(previous)과 합친다.
// 목록에는 서버가 준 질문만 남지만(지워진 질문은 빠진다), 같은 질문은 mergeQuestion 으로 더 새 값을 고른다.
// 예: 답 저장이 끝나기 직전에 서버가 읽은 목록이 저장의 답보다 늦게 도착해도, 방금 저장한 답이 옛 답으로 돌아가지 않는다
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

// 탭에 맡겨 둔 면접 답 초안 (drafts.ts). text = 답 칸에 쓰던 글, revision = 그 글을 쓰기 시작할 때의 답 저장 번호,
// question = 질문 글 (질문이 지워졌을 때 무엇에 쓰던 글인지 보여 주려고), unsaved = "저장하지 못한 내 글" 상자의 글,
// edited = 답 칸의 글이 저장된 답과 다른지 (false 면 text 는 저장된 답 그대로라 "쓰던 글"이 아니다)
export type AnswerDraft = { text: string; revision: number; question: string; unsaved: string | null; edited: boolean }

// 맡겨 둔 값이 위 모양인지 본다 (탭 저장소의 값은 손으로 바뀌었을 수도 있어서 그대로 믿지 않는다)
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

// 질문 칸을 열 때 맡겨 둔 초안과 서버의 지금 답을 보고, 답 칸과 "저장하지 못한 내 글" 상자에 무엇을 넣을지 정한다.
// - 초안이 서버의 답과 같은 판(revision)에서 시작했으면 쓰던 글을 답 칸에 그대로 넣는다 (restored = 'same')
// - 그사이 다른 곳에서 답이 저장됐으면 최신 답을 답 칸에 넣고, 쓰던 글은 상자에 남긴다 (restored = 'changed').
//   409 를 받았을 때와 같은 방법이다. 사람이 보고 고른다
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
  // 상자에 넣을 글: 쓰던 글(답과 다를 때)과 예전에 상자에 있던 글. 둘 다 있으면 빈 줄로 이어서 하나도 버리지 않는다
  const kept = [draft.unsaved, draft.edited && draft.text !== server.answer ? draft.text : null].filter(
    (text): text is string => text !== null && text !== '',
  )
  if (kept.length === 0) {
    return { text: server.answer, unsaved: null, restored: 'none' }
  }
  return { text: server.answer, unsaved: kept.join('\n\n'), restored: 'changed' }
}

// 탭에 맡겨 둔 답 초안 중, 지금 질문 목록에 없는 질문(다른 탭·기기에서 지움)의 것을 고른다 (Codex 3차 2번).
// gone = 지울 초안의 질문 번호들, orphans = "지워진 질문에 쓰던 글"로 옮길 글들 (빈 글은 빼고, 같은 글은 한 번만)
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
    // 답 칸의 글은 고친 것일 때만 옮긴다 (고치지 않았으면 저장된 답 그대로라, 질문과 함께 지워진 것이 맞다)
    for (const text of new Set([draft.unsaved, draft.edited ? draft.text : null])) {
      if (text !== null && text.trim() !== '') {
        orphans.push({ question: draft.question, text })
      }
    }
  }
  return { gone, orphans }
}

// "지워진 질문에 쓰던 글" 하나 (탭에 맡긴 값의 모양). id 는 맡길 때 붙인 번호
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
