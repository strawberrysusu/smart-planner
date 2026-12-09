// 저장하지 않은 글을 탭에 맡겨 두는 drafts.ts 를 확인한다. sessionStorage 대신 Map 으로 만든 가짜 저장소를 쓴다
import assert from 'node:assert/strict'
import { test } from 'node:test'
import { clearAllDrafts, draftKey, listDrafts, loadDraft, removeDraft, saveDraft, type DraftStore } from '../src/drafts.ts'
import { restoreAnswerDraft } from '../src/practice.ts'

function fakeStore(): DraftStore & { map: Map<string, string> } {
  const map = new Map<string, string>()
  return {
    map,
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

test('Codex 3차 1번: 초안은 계정마다 따로 맡기고, 다른 계정은 읽지 못한다', () => {
  const store = fakeStore()
  saveDraft('interview', 124, 3, { text: '내 답' }, store)
  assert.deepEqual(loadDraft('interview', 124, 3, store), { text: '내 답' })
  assert.equal(loadDraft('interview', 125, 3, store), null)
  assert.deepEqual(listDrafts('interview', 125, store), [])
  assert.deepEqual(listDrafts('interview', 124, store), [{ itemId: '3', value: { text: '내 답' } }])
  assert.equal(draftKey('interview', 124, 3), 'planner-draft:interview:124:3')
})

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

test('깨진 값과 저장소가 없는 경우에도 오류 없이 넘어간다', () => {
  const store = fakeStore()
  store.setItem(draftKey('interview', 1, 1), '{깨진')
  assert.equal(loadDraft('interview', 1, 1, store), null)
  assert.deepEqual(listDrafts('interview', 1, store), [])
  saveDraft('interview', 1, 2, { text: 'x' }, null)
  assert.equal(loadDraft('interview', 1, 2, null), null)
})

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
})
