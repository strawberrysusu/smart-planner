// 저장하지 않은 글(초안)을 이 브라우저 탭에 잠깐 맡겨 두는 곳 (sessionStorage). npm test 로 확인한다 (tests/drafts.test.ts).
//
// 면접 답을 쓰는 동안 로그인이 풀리면(30분 동안 서버에 요청이 없음) 로그인 화면으로 가면서 쓰던 글이 사라졌다 (Codex 3차 1번).
// 이제 글자를 칠 때마다 여기에 적어 두고, 같은 계정으로 다시 로그인해서 그 질문을 열면 다시 넣어 준다.
// - 계정마다 따로 둔다. 열쇠 이름에 회원 번호가 들어가서, 다른 계정의 화면은 남의 초안을 읽지 않는다
// - sessionStorage 는 탭 하나에만 있고 탭을 닫으면 브라우저가 지운다 (새로고침해도 남는다)
// - 저장에 성공하면 그 초안을 지우고, "로그아웃"을 누르면 이 탭의 초안을 모두 지운다
// 다른 파일을 가져오지 않는다 (Node 로 테스트를 돌리므로). 저장소(store)를 바꿔 넣어 시험할 수 있다

// sessionStorage 에서 쓰는 부분만
export type DraftStore = {
  readonly length: number
  key(index: number): string | null
  getItem(key: string): string | null
  setItem(key: string, value: string): void
  removeItem(key: string): void
}

const PREFIX = 'planner-draft:'

// 초안의 종류 이름
export const ANSWER_DRAFT = 'interview' // 면접 답 칸 (질문 번호마다 하나)
export const ORPHAN_DRAFT = 'interview-orphan' // 지워진 질문에 쓰던 글 (면접 연습 화면 위쪽 상자에 보인다)
export const SCHEDULE_DRAFT = 'schedule-add' // 내 캘린더의 "일정 추가" 칸

// 브라우저의 sessionStorage. 없거나(테스트) 브라우저 설정 때문에 쓸 수 없으면 null (그때는 맡기지 않고 화면만 쓴다)
function browserStore(): DraftStore | null {
  try {
    return typeof sessionStorage === 'undefined' ? null : sessionStorage
  } catch {
    return null
  }
}

// 열쇠 이름. 예: planner-draft:interview:124:3 (124번 회원의 3번 질문)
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
    // 저장 공간이 가득 찬 경우 등. 맡기지 못해도 화면의 글은 그대로 남는다
  }
}

export function loadDraft(kind: string, userId: number, itemId: string | number, store = browserStore()): unknown {
  return store === null ? null : readKey(store, draftKey(kind, userId, itemId))
}

export function removeDraft(kind: string, userId: number, itemId: string | number, store = browserStore()) {
  store?.removeItem(draftKey(kind, userId, itemId))
}

// 이 계정이 맡겨 둔 이 종류의 초안 전부. itemId = 열쇠 끝의 번호 (글자로)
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

// 이 탭에 맡겨 둔 초안을 모두 지운다 ("로그아웃"을 눌렀을 때. 같은 PC 를 다음에 쓰는 사람에게 남기지 않는다)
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

// 지우는 도중에 순서가 바뀌지 않게 열쇠 이름을 먼저 모두 모은다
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
