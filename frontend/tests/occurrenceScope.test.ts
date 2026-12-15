import assert from 'node:assert/strict'
import { after, test } from 'node:test'
import { Window, type HTMLInputElement } from 'happy-dom'
import { act, createElement } from 'react'
import { createServer } from 'vite'

const win = new Window({ url: 'http://localhost/' })
const doc = win.document
Object.assign(globalThis, { window: win, document: doc, IS_REACT_ACT_ENVIRONMENT: true })
const { createRoot } = await import('react-dom/client')
const vite = await createServer({ configFile: false, server: { middlewareMode: true, hmr: false, watch: null } })
const { ScopeDialog } = await vite.ssrLoadModule('/src/review/OccurrenceScope.tsx')
const { selectedLabel, readSeries, memoNotice } = await vite.ssrLoadModule('/src/review/seriesActions.ts')
const schedule = { id: 7, revision: 3, title: '월간 마감', date: '2027-02-27' }
const view = { schedule, count: 3, following: 2, originalDate: schedule.date, frequency: 'MONTHLY', version: 'v1' }
after(async () => { await vite.close(); await win.happyDOM.close() })

test('명시한 라벨은 일반 번호 또는 기타 이름과 색을 보내고 미선택이면 다른 회차의 라벨을 유지한다', () => {
  assert.equal(selectedLabel(false, '4'), undefined)
  assert.deepEqual({ ...selectedLabel(true, '4') }, { labelId: 4 })
  assert.deepEqual({ ...selectedLabel(true, '-1', { customName: ' 서류 제출 ', customColor: 'purple' }) },
    { labelId: -1, customName: '서류 제출', customColor: 'purple' })
})

test('편집 전 일정 번호·수정 판·반복 소속이 달라진 경우 범위를 확정하지 않는다', async t => {
  let answer = view
  t.mock.method(globalThis, 'fetch', async () => Response.json(answer))
  assert.equal((await readSeries(schedule)).view.version, 'v1')
  for (const changed of [{ id: 9 }, { revision: 4 }]) {
    answer = { ...view, schedule: { ...schedule, ...changed } }
    assert.ok((await readSeries(schedule)).error)
  }
  answer = { ...view, frequency: '' }
  assert.ok((await readSeries(schedule)).error)
})

for (const deleting of [false, true]) test(`${deleting ? '삭제' : '편집'} 범위는 이번 한 건이 기본이며 확인 전에는 적용하지 않는다`, async () => {
  const root = createRoot(doc.body.appendChild(doc.createElement('div')) as unknown as Element)
  const choices: unknown[] = []
  try {
    await act(async () => root.render(createElement(ScopeDialog, { prompt: { view, deleting }, onClose: (s: unknown) => choices.push(s) })))
    const dialog = doc.querySelector('dialog')!
    assert.ok(dialog.open)
    assert.equal(dialog.querySelector('input:checked')?.getAttribute('value'), 'THIS')
    assert.deepEqual([...dialog.querySelectorAll('label')].map(el => el.textContent), ['이 일정만1건', '이 일정과 이후 모든 일정2건', '반복 전체3건'])
    const [cancel, confirm] = dialog.querySelectorAll('button')
    for (const [scope, count] of [['FOLLOWING', 2], ['ALL', 3], ['THIS', 1]]) {
      await act(async () => dialog.querySelector<HTMLInputElement>(`input[value=${scope}]`)!.click())
      assert.equal(confirm.textContent, `${count}건 ${deleting ? '삭제' : '저장'}`)
    }
    assert.deepEqual(choices, [])
    await act(async () => cancel.click())
    await act(async () => confirm.click())
    assert.deepEqual(choices, [null, 'THIS'])
  } finally { await act(async () => root.unmount()); doc.body.replaceChildren() }
})

test('메모 수정은 공개 상태와 공유 범위를 구별해 안내하고 메모를 다시 노출하지 않는다', () => {
  const item = { ...schedule, memo: '기존 메모', memoShared: false }
  assert.equal(memoNotice(item, item.memo, false), undefined)
  assert.match(memoNotice(item, '비공개 내용', false), /나만/)
  assert.match(memoNotice(item, '다른 내용', true), /공개 일정/)
  assert.match(memoNotice(item, item.memo, true), /한 건만/)
  assert.match(memoNotice({ ...item, memoShared: true }, item.memo, false), /모두.*꺼요/)
  assert.match(memoNotice(item, '', false), /지워요/)
})
