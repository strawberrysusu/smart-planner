// 이 파일 한눈에 보기: drafts.test.ts
// 면접 답을 적다가 저장하지 못했을 때 어떻게 글을 되살릴지 확인해요. 예를 들어 다른 탭이 먼저 답을 고쳤다면
// 지금 쓰던 글과 서버에 저장된 글을 모두 보존해야 해요. 각 assert.deepEqual에서 왼쪽이 실제 결과, 오른쪽이 기대값이에요.
// 서버나 회원 계정을 만들지 않고 메모리 속 저장소와 임의로 지정한 판 번호만 써요.

// 저장하지 않은 글을 탭에 맡겨 두는 drafts.ts 를 확인한다. sessionStorage 대신 Map 으로 만든 가짜 저장소를 쓴다
import assert from 'node:assert/strict'
import { test } from 'node:test'
import { clearAllDrafts, draftKey, listDrafts, loadDraft, removeDraft, saveDraft, type DraftStore } from '../src/drafts.ts'
import { findOrphans, restoreAnswerDraft } from '../src/practice.ts'

// 브라우저에서 쓸 저장소와 같은 이름의 함수들을 만든 대역이에요. &는 DraftStore가 요구하는 동작과 검사할 map을 둘 다 갖겠다는 뜻이에요.
// Map은 글자 이름으로 값을 찾는 표예요. 실제 탭의 값을 지우지 않고도 로그인 전환과 삭제를 확인할 수 있어요.
function fakeStore(): DraftStore & { map: Map<string, string> } {
  const map = new Map<string, string>()
  return {
    map,
    // get을 붙이면 store.length를 읽는 순간 현재 개수를 계산해요. 없는 값은 ?? 오른쪽의 null로 맞춰요.
    get length() {
      return map.size
    },
    key: (i) => [...map.keys()][i] ?? null,
    getItem: (k) => map.get(k) ?? null,
    setItem: (k, v) => {
      map.set(k, v)
    },
    removeItem: (k) => {
      map.delete(k)
    },
  }
}

// 질문 번호 3은 두 회원에게 같게 두고 회원 번호만 124에서 125로 바꿔 읽어 봐요. 저장 열쇠에서 회원을 빼먹으면 실패해요.
test('Codex 3차 1번: 초안은 계정마다 따로 맡기고, 다른 계정은 읽지 못한다', () => {
  const store = fakeStore()
  saveDraft('interview', 124, 3, { text: '내 답' }, store)
  assert.deepEqual(loadDraft('interview', 124, 3, store), { text: '내 답' })
  assert.equal(loadDraft('interview', 125, 3, store), null)
  assert.deepEqual(listDrafts('interview', 125, store), [])
  assert.deepEqual(listDrafts('interview', 124, store), [{ itemId: '3', value: { text: '내 답' } }])
  assert.equal(draftKey('interview', 124, 3), 'planner-draft:interview:124:3')
})

// 면접 초안뿐 아니라 일정 초안과 다른 앱의 값도 넣어야 한 건 삭제와 전체 정리의 경계를 검사할 수 있어요.
test('저장에 성공하면 그 초안만 지우고, 로그아웃은 이 탭의 초안을 모두 지운다 (다른 앱의 값은 그대로)', () => {
  const store = fakeStore()
  store.setItem('other-app', 'x')
  saveDraft('interview', 124, 3, { text: 'a' }, store)
  saveDraft('interview', 124, 4, { text: 'b' }, store)
  saveDraft('schedule-add', 124, 'new', { title: 'c' }, store)
  removeDraft('interview', 124, 3, store)
  assert.deepEqual(
    listDrafts('interview', 124, store).map((d) => d.itemId),
    ['4'],
  )
  clearAllDrafts(store)
  assert.deepEqual([...store.map.keys()], ['other-app'])
})

// 일부러 끝나지 않은 자료를 넣어요. 복구 함수가 예외로 화면을 멈추지 않고 초안 없음으로 처리해야 해요.
test('깨진 값과 저장소가 없는 경우에도 오류 없이 넘어간다', () => {
  const store = fakeStore()
  store.setItem(draftKey('interview', 1, 1), '{깨진')
  assert.equal(loadDraft('interview', 1, 1, store), null)
  assert.deepEqual(listDrafts('interview', 1, store), [])
  saveDraft('interview', 1, 2, { text: 'x' }, null)
  assert.equal(loadDraft('interview', 1, 2, null), null)
})

// revision은 편집을 시작했을 때 보던 판 번호예요. 서버의 2와 같으면 그대로 이어 쓰고, 1이면 사이에 바뀐 것으로 판단해요.
test('맡겨 둔 면접 답: 서버의 답이 그대로면 답 칸에 다시 넣고, 그사이 바뀌었으면 "저장하지 못한 내 글"로 보낸다', () => {
  const server = { answer: '예전 답', answerRevision: 2 }
  // 맡긴 것이 없음
  assert.deepEqual(restoreAnswerDraft(null, server), { text: '예전 답', unsaved: null, restored: 'none' })
  // 같은 판에서 쓰던 글 → 답 칸에 그대로
  assert.deepEqual(restoreAnswerDraft({ text: '쓰던 글', revision: 2, question: 'q', unsaved: null }, server), {
    text: '쓰던 글',
    unsaved: null,
    restored: 'same',
  })
  // 그사이 다른 곳에서 답이 저장됨 → 최신 답을 답 칸에, 내 글은 아래 상자에
  assert.deepEqual(restoreAnswerDraft({ text: '쓰던 글', revision: 1, question: 'q', unsaved: null }, server), {
    text: '예전 답',
    unsaved: '쓰던 글',
    restored: 'changed',
  })
  // 쓰던 글이 서버의 답과 같으면 되살릴 것이 없다
  assert.deepEqual(restoreAnswerDraft({ text: '예전 답', revision: 2, question: 'q', unsaved: null }, server), {
    text: '예전 답',
    unsaved: null,
    restored: 'none',
  })
  // 모양이 틀린 값은 버린다
  assert.equal(restoreAnswerDraft({ text: 3 }, server).restored, 'none')
  // 답 칸은 고치지 않았고(저장된 옛 답 그대로) 상자의 글만 있었다 → 그 글만 상자로
  assert.deepEqual(
    restoreAnswerDraft({ text: '더 옛 답', revision: 1, question: 'q', unsaved: '상자의 글', edited: false }, server),
    { text: '예전 답', unsaved: '상자의 글', restored: 'changed' },
  )
})

test('Codex 3차 2번: 목록에 없는 질문(다른 곳에서 지움)의 초안은 "지워진 질문에 쓰던 글"로 옮긴다. 고치지 않은 저장된 답은 옮기지 않는다', () => {
  const drafts = [
    { itemId: '3', value: { text: '살아 있는 질문의 글', revision: 0, question: '살아 있음', unsaved: null, edited: true } },
    { itemId: '7', value: { text: '지워진 질문에 쓰던 글', revision: 0, question: '지워짐', unsaved: null, edited: true } },
    { itemId: '8', value: { text: '저장된 답', revision: 1, question: '지워짐2', unsaved: '상자의 글', edited: false } },
    { itemId: '9', value: '깨진 값' },
  ]
  // gone은 서버 목록에서 사라진 질문 번호 전부, orphans는 사라진 질문 중 실제로 되살릴 만한 작성 내용이에요.
  const { gone, orphans } = findOrphans(drafts, [3])
  assert.deepEqual(gone, ['7', '8', '9'])
  assert.deepEqual(orphans, [
    { question: '지워짐', text: '지워진 질문에 쓰던 글' },
    { question: '지워짐2', text: '상자의 글' },
  ])
})
