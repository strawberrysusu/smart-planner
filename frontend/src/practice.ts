// 이 파일 한눈에 보기: practice.ts
// ==========================================================================
// [면접 연습 화면의 숫자와 글을 정리해요]
// InterviewPage에서 질문을 고르면 InterviewPractice가 남은 초를 물어봐요. 발표를 마친 뒤에는
// 서버가 알려 준 연습 횟수를 기존 값과 합쳐요. 답을 쓰다가 창을 다시 열면 이 탭의 초안과
// 서버의 답을 비교해서 어느 글을 입력 칸에 보여 줄지도 정해요.
//
// [숫자 세 가지를 구별해요]
// 질문 번호(id)는 어느 질문인지, 답 판 번호(answerRevision)는 그 질문의 답을 몇 번째로
// 저장했는지, 연습 횟수(practiceCount)는 몇 번 연습했는지를 가리켜요.
// 말하기 연습을 한 번 끝내도 답을 새로 저장한 건 아니니 두 숫자를 따로 비교해요.
// ==========================================================================

// 면접 연습의 계산만 모아 둔 파일. 화면과 떨어져 있어서 npm test 로 확인한다 (tests/practice.test.ts)

// 질문 하나의 답과 연습 기록 (types.ts 의 InterviewQuestion 에 들어 있는 것과 같은 칸).
// types.ts 를 직접 가져오지 않는 까닭: 테스트를 돌리는 Node 는 확장자 없는 import(./api)를 읽지 못한다
// type은 값의 모양을 적어요. 답은 글자(string), 횟수는 숫자(number)예요. 한 번도 연습하지 않아
// 마지막 날짜가 없는 경우까지 나타내기 위해 string | null을 써요.
import { tr } from './i18n.ts'

type Progress = {
  answer: string
  answerRevision: number
  practiceCount: number
  lastPracticedOn: string | null
}

// 고를 수 있는 연습 시간 (초)
// export는 다른 파일에서 이 이름을 가져다 쓰도록 공개해요. 입력 화면도 이 목록으로 버튼을 만들어요.
export const PRACTICE_SECONDS = [60, 90, 120]

// 연습 시간을 말로. 60 -> "1분", 90 -> "1분 30초", 120 -> "2분"
export function durationText(seconds: number) {
  // 90을 60으로 나눈 값은 1.5예요. Math.floor로 소수점을 버린 1이 분이고, %로 구한 나머지 30이 초예요.
  const minutes = Math.floor(seconds / 60)
  const rest = seconds % 60
  if (minutes === 0) {
    return tr('{0}초', rest)
  }
  return rest === 0 ? tr('{0}분', minutes) : tr('{0}분 {1}초', minutes, rest)
}

// 남은 초. startedAt = 시작한 때, now = 지금 (둘 다 Date.now() 의 밀리초), total = 정한 시간(초).
// 남은 시간을 "시작한 때"에서 계산하기 때문에, 다른 탭을 보느라 타이머가 늦게 불려도 시간이 밀리지 않는다.
// 0 보다 작아지거나 total 보다 커지지 않는다
export function secondsLeft(startedAt: number, total: number, now: number) {
  // 시작한 시각에 90초라면 90000밀리초를 더한 것이 종료 시각이에요. 거기서 지금을 빼요.
  // 0.2초가 남아도 Math.ceil로 올려 1초로 보여 줘요. 0초가 되는 순간에 실제로 연습을 마치기 위해서예요.
  const left = Math.ceil((startedAt + total * 1000 - now) / 1000)
  // Math.max로 0보다 작지 않게 하고 Math.min으로 전체 시간보다 크지 않게 해요.
  return Math.min(total, Math.max(0, left))
}

// 시계 글자. 90 -> "1:30", 5 -> "0:05"
export function clockText(seconds: number) {
  const minutes = Math.floor(seconds / 60)
  const rest = seconds % 60
  // String으로 숫자를 글자로 바꿔요. padStart는 두 자리가 될 때까지 앞을 0으로 채워요.
  return `${minutes}:${String(rest).padStart(2, '0')}`
}

// 질문 목록에 보여 줄 연습 기록. (0, null) -> "아직 연습 안 함", (3, "2026-12-09") -> "연습 3번 · 마지막 12월 9일"
export function practiceSummary(count: number, lastDate: string | null) {
  if (count === 0 || lastDate === null) {
    return tr('아직 연습 안 함')
  }
  // '2026-12-09'를 '-'로 나누고 숫자로 바꾼 뒤, 첫 칸을 비워 연도를 건너뛰고 월과 일만 꺼내요.
  const [, m, d] = lastDate.split('-').map(Number)
  return tr('연습 {0}번 · 마지막 {1}월 {2}일', count, m, d)
}

// 질문 하나에 서버가 준 새 값(답 저장, 연습 기록의 답)을 합친다.
// 답은 저장 번호(answerRevision)가, 연습은 횟수(practiceCount)가 늘기만 하므로 더 큰 쪽이 더 새 값이다.
// 그래서 늦게 도착한 옛 답이 그 뒤에 받은 새 값을 덮지 않는다
// 서버가 준 질문 목록 전부(incoming)를 화면이 가진 목록(previous)과 합친다.
// 목록에는 서버가 준 질문만 남지만(지워진 질문은 빠진다), 같은 질문은 mergeQuestion 으로 더 새 값을 고른다.
// 예: 답 저장이 끝나기 직전에 서버가 읽은 목록이 저장의 답보다 늦게 도착해도, 방금 저장한 답이 옛 답으로 돌아가지 않는다
// T는 실제로 넘긴 질문의 모양이에요. Progress & { id: number }는 연습 정보와 번호가 모두
// 있어야 한다는 뜻이에요. 아직 화면에 목록이 없다면 첫 답을 그대로 쓸 수 있어요.
export function mergeList<T extends Progress & { id: number }>(previous: T[] | undefined, incoming: T[]): T[] {
  if (previous === undefined) {
    return incoming
  }
  // Map은 번호를 주면 해당 질문을 바로 꺼낼 수 있게 짝지어 둔 표예요.
  // 서버 목록을 기준으로 하나씩 보면서 기존에 알던 질문만 맨 아래 mergeQuestion으로 합쳐요.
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
  // unknown은 내용을 확인해야 쓸 수 있는 값이에요. 자바스크립트에서 typeof null도 'object'라
  // 빈 값인지 한 번 더 봐요. 값이 이상하면 null로 돌려보내 서버 답을 쓸 수 있게 해요.
  if (typeof value !== 'object' || value === null) {
    return null
  }
  // as는 TypeScript에 보는 방식을 알려 줄 뿐 실제 내용을 바꾸지 않아요. 그래서 다음 줄에서
  // 글 두 개와 저장 번호가 정말 기대한 종류인지 따로 확인해요.
  const v = value as Record<string, unknown>
  if (typeof v.text !== 'string' || typeof v.revision !== 'number' || typeof v.question !== 'string') {
    return null
  }
  // 예전 형식의 초안에는 일부 칸이 없을 수 있어요. 따로 남긴 글이 없으면 null,
  // 편집 여부를 모르면 쓰던 글이 사라지지 않게 편집한 것으로 봐요.
  const unsaved = typeof v.unsaved === 'string' ? v.unsaved : null
  const edited = typeof v.edited === 'boolean' ? v.edited : true
  return { text: v.text, revision: v.revision, question: v.question, unsaved, edited }
}

// 질문 칸을 열 때 맡겨 둔 초안과 서버의 지금 답을 보고, 답 칸과 "저장하지 못한 내 글" 상자에 무엇을 넣을지 정한다.
// - 같은 판에서 쓰기 시작한 글은 입력 칸에 넣고 복원할 변경이 있을 때만 'same'으로 알려요.
// - 판이 달라졌다면 최신 답을 칸에 넣고 따로 보관할 글이 있으면 'changed'로 알려요.
//   409 를 받았을 때와 같은 방법이다. 사람이 보고 고른다
export function restoreAnswerDraft(
  value: unknown,
  server: { answer: string; answerRevision: number },
): { text: string; unsaved: string | null; restored: 'none' | 'same' | 'changed' } {
  // 예를 들어 서버에 3판 '가'가 있고 같은 3판에서 '가나'까지 썼다면 입력 칸에 '가나'를 돌려줘요.
  // 그사이 서버가 4판 '다'가 됐다면 칸에는 '다', 별도 상자에는 '가나'를 넣어요.
  const draft = readAnswerDraft(value)
  if (draft === null) {
    return { text: server.answer, unsaved: null, restored: 'none' }
  }
  if (draft.revision === server.answerRevision) {
    // 같은 판이라도 글까지 같고 따로 남은 글도 없으면 불러왔다는 안내를 생략해요.
    const changed = draft.text !== server.answer || draft.unsaved !== null
    return { text: draft.text, unsaved: draft.unsaved, restored: changed ? 'same' : 'none' }
  }
  // 상자에 넣을 글: 쓰던 글(답과 다를 때)과 예전에 상자에 있던 글. 둘 다 있으면 빈 줄로 이어서 하나도 버리지 않는다
  const kept = [draft.unsaved, draft.edited && draft.text !== server.answer ? draft.text : null].filter(
    // text is string은 이 검사를 통과한 값은 문자열이라고 TypeScript에 알려 줘요.
    (text): text is string => text !== null && text !== '',
  )
  if (kept.length === 0) {
    return { text: server.answer, unsaved: null, restored: 'none' }
  }
  // join 사이의 \n\n은 줄을 두 번 바꿔 두 글 사이에 빈 줄 하나를 만드는 표시예요.
  return { text: server.answer, unsaved: kept.join('\n\n'), restored: 'changed' }
}

// 탭에 맡겨 둔 답 초안 중, 지금 질문 목록에 없는 질문(다른 탭·기기에서 지움)의 것을 고른다 (Codex 3차 2번).
// gone = 지울 초안의 질문 번호들, orphans = "지워진 질문에 쓰던 글"로 옮길 글들 (빈 글은 빼고, 같은 글은 한 번만)
export function findOrphans(drafts: { itemId: string; value: unknown }[], questionIds: number[]) {
  // 예를 들어 서버에 3번만 있고 탭에 '3'과 '7'의 초안이 있다면 '7'만 옮길 후보예요.
  // 탭의 번호는 글자라서 서버의 숫자도 String으로 바꿔 Set이라는 중복 없는 모음에 담아요.
  const alive = new Set(questionIds.map(String))
  const gone: string[] = []
  const orphans: { question: string; text: string }[] = []
  for (const { itemId, value } of drafts) {
    // 목록에 남아 있는 질문이면 continue로 다음 초안으로 넘어가요. 원래 초안이 그대로 필요하니까요.
    if (alive.has(itemId)) {
      continue
    }
    gone.push(itemId)
    const draft = readAnswerDraft(value)
    if (draft === null) {
      continue
    }
    // 답 칸의 글은 고친 것일 때만 옮긴다 (고치지 않았으면 저장된 답 그대로라, 질문과 함께 지워진 것이 맞다)
    // 같은 질문의 보관함과 입력 칸에 같은 글이 있다면 Set으로 한 번만 남겨요.
    // trim은 앞뒤 빈칸을 뗀 결과를 줘요. 내용 없이 빈칸만 들어간 글은 옮기지 않아요.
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

// 옮겨 둔 글을 읽을 때 질문과 답이 모두 문자열인지 검사해요. 잘못된 값 하나 때문에
// 보관 중인 다른 글까지 표시할 수 없게 되는 일을 피하기 위해서예요.
export function readOrphan(id: string, value: unknown): Orphan | null {
  if (typeof value !== 'object' || value === null) {
    return null
  }
  const v = value as Record<string, unknown>
  return typeof v.question === 'string' && typeof v.text === 'string' ? { id, question: v.question, text: v.text } : null
}

// 예를 들어 화면에는 답 4판·연습 2번, 뒤늦게 온 응답에는 답 3판·연습 3번이 있어요.
// 아래에서는 각각 비교해서 답은 기존 4판을 지키고 연습은 새로 받은 3번과 그 날짜를 써요.
export function mergeQuestion<T extends Progress>(current: T, incoming: T): T {
  const newerAnswer = incoming.answerRevision >= current.answerRevision
  const newerPractice = incoming.practiceCount >= current.practiceCount
  return {
    // ...current로 나머지 칸도 먼저 복사하고, 그 아래 네 칸만 비교 결과에 맞춰 바꿔요.
    ...current,
    answer: newerAnswer ? incoming.answer : current.answer,
    answerRevision: newerAnswer ? incoming.answerRevision : current.answerRevision,
    practiceCount: newerPractice ? incoming.practiceCount : current.practiceCount,
    lastPracticedOn: newerPractice ? incoming.lastPracticedOn : current.lastPracticedOn,
  }
}
