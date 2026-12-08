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
