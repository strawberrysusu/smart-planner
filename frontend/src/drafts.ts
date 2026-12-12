// 이 파일 한눈에 보기: drafts.ts
// ==========================================================================
// [면접 답변을 쓰다가 새로고침했다면]
// '초안'은 아직 서버에 저장을 끝내지 않은 글이에요. InterviewPractice가 입력 중인 답을
// 이 탭의 sessionStorage에 맡기면 다시 열 때 읽을 수 있어요. 로그인한 회원과 질문 번호를
// 구분해요. 질문이 지워졌을 때 글을 따로 보여 주는 판단은 InterviewPage와 practice.ts가 해요.
//
// [어디까지 남나요?]
// 이 파일의 저장소는 브라우저 탭에 있어요. 서버의 DB에 저장하려면 화면에서 저장 요청이
// 성공해야 해요. 예전 CalendarPage도 일정 입력에 이 도구를 썼어요. 현재 PlannerApp의
// 새 일정 창이 여기로 초안을 보내는 것은 아니에요.
// ==========================================================================

// 저장하지 않은 글(초안)을 이 브라우저 탭에 잠깐 맡겨 두는 곳 (sessionStorage). npm test 로 확인한다 (tests/drafts.test.ts).
//
// 예전에는 면접 답을 쓰다가 로그인 화면으로 가면 쓰던 글이 사라졌어요(Codex 3차 1번).
// 이제 글자를 칠 때마다 여기에 적어 두고, 같은 계정으로 다시 로그인해서 그 질문을 열면 다시 넣어 준다.
// - 계정마다 따로 둔다. 열쇠 이름에 회원 번호가 들어가서, 다른 계정의 화면은 남의 초안을 읽지 않는다
// - sessionStorage 는 탭 하나에만 있고 탭을 닫으면 브라우저가 지운다 (새로고침해도 남는다)
// - 저장에 성공하면 그 초안을 지우고, "로그아웃"을 누르면 이 탭의 초안을 모두 지운다
// 다른 파일을 가져오지 않는다 (Node 로 테스트를 돌리므로). 저장소(store)를 바꿔 넣어 시험할 수 있다

// sessionStorage 에서 쓰는 부분만
// type은 어떤 값과 기능이 있어야 하는지 적은 약속이에요. readonly는 읽을 수만 있는 칸,
// string | null은 '글자가 있거나, 찾지 못했거나', void는 결과를 돌려주지 않는다는 표시예요.
export type DraftStore = {
  readonly length: number
  key(index: number): string | null
  getItem(key: string): string | null
  setItem(key: string, value: string): void
  removeItem(key: string): void
}

// 우리 초안은 모두 같은 글자로 시작해요. 로그아웃 때 이 표시를 보고 다른 기능의 저장값은 남겨요.
const PREFIX = 'planner-draft:'

// 초안의 종류 이름
export const ANSWER_DRAFT = 'interview' // 면접 답 칸 (질문 번호마다 하나)
export const ORPHAN_DRAFT = 'interview-orphan' // 지워진 질문에 쓰던 글 (면접 연습 화면 위쪽 상자에 보인다)
export const SCHEDULE_DRAFT = 'schedule-add' // 내 캘린더의 "일정 추가" 칸

// 브라우저의 sessionStorage. 없거나(테스트) 브라우저 설정 때문에 쓸 수 없으면 null (그때는 맡기지 않고 화면만 쓴다)
function browserStore(): DraftStore | null {
  // 브라우저 밖에서는 sessionStorage 자체가 없을 수 있고, 브라우저 설정 때문에 접근할 때 예외가
  // 날 수도 있어요. typeof로 첫 경우를, try와 catch로 두 번째 경우를 처리해요.
  try {
    return typeof sessionStorage === 'undefined' ? null : sessionStorage
  } catch {
    return null
  }
}

// 열쇠 이름. 예: planner-draft:interview:124:3 (124번 회원의 3번 질문)
export function draftKey(kind: string, userId: number, itemId: string | number) {
  // ${...} 위치에 값을 넣어 이름 하나를 만들어요. 회원 124와 12를 구분하도록 사이마다 :를 넣어요.
  return `${PREFIX}${kind}:${userId}:${itemId}`
}

// 입력할 때마다 호출해요. value는 질문마다 모양이 다를 수 있어 unknown으로 받아요.
// store를 생략하면 기본값인 browserStore()를 불러요. 테스트에서는 작은 대역을 넣을 수 있어요.
export function saveDraft(kind: string, userId: number, itemId: string | number, value: unknown, store = browserStore()) {
  if (store === null) {
    return
  }
  try {
    // 저장소는 글자만 받으니 JSON.stringify로 답과 관련 정보를 글자 한 덩어리로 바꿔요.
    store.setItem(draftKey(kind, userId, itemId), JSON.stringify(value))
  } catch {
    // 저장 공간이 가득 찬 경우 등. 맡기지 못해도 화면의 글은 그대로 남는다
  }
}

// 같은 종류·회원·질문 번호로 딱 한 건을 읽어요. unknown은 꺼내기만 한 값의 내용이 올바른지
// 아직 모른다는 뜻이에요. 면접 답의 모양 확인은 practice.ts의 restoreAnswerDraft가 해요.
export function loadDraft(kind: string, userId: number, itemId: string | number, store = browserStore()): unknown {
  return store === null ? null : readKey(store, draftKey(kind, userId, itemId))
}

// 서버에 저장했거나 사용자가 해당 글을 버렸을 때 불러요. ?.는 저장소가 없으면 호출을 건너뛰어요.
export function removeDraft(kind: string, userId: number, itemId: string | number, store = browserStore()) {
  store?.removeItem(draftKey(kind, userId, itemId))
}

// 이 계정이 맡겨 둔 이 종류의 초안 전부. itemId = 열쇠 끝의 번호 (글자로)
export function listDrafts(kind: string, userId: number, store = browserStore()): { itemId: string; value: unknown }[] {
  if (store === null) {
    return []
  }
  // 예를 들어 'planner-draft:interview:124:'로 시작하는 것만 모아요. 마지막 ':'까지 비교해야
  // 124번 회원과 1240번 회원의 초안이 섞이지 않아요.
  const prefix = `${PREFIX}${kind}:${userId}:`
  const found: { itemId: string; value: unknown }[] = []
  for (const key of keysOf(store)) {
    if (key.startsWith(prefix)) {
      const value = readKey(store, key)
      if (value !== null) {
        // 앞부분을 잘라 남은 질문 번호와 실제 초안 값을 한 쌍으로 만들어 목록 끝에 붙여요.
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
  // 회원이나 종류를 한정하지 않고 이 탭에서 우리 초안 표시가 붙은 값만 없애요. 서버에 저장한 답은 남아요.
  for (const key of keysOf(store)) {
    if (key.startsWith(PREFIX)) {
      store.removeItem(key)
    }
  }
}

// 지우는 도중에 순서가 바뀌지 않게 열쇠 이름을 먼저 모두 모은다
function keysOf(store: DraftStore) {
  const keys: string[] = []
  // 저장된 이름은 0번부터 읽어요. 배열을 먼저 만들지 않고 읽으면서 지우면 뒤 번호가 앞으로 당겨져
  // 하나씩 건너뛸 수 있어요. i++는 한 번 읽을 때마다 다음 번호로 넘어가요.
  for (let i = 0; i < store.length; i++) {
    const key = store.key(i)
    if (key !== null) {
      keys.push(key)
    }
  }
  return keys
}

// 저장 때 한 작업을 거꾸로 해요. 키가 없거나 JSON.parse로 읽을 수 없는 글이면 null을 줘요.
// 한 개의 잘못된 초안 때문에 다른 질문 목록까지 열 수 없게 되는 일을 막아요.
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
