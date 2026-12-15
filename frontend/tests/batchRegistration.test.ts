import assert from 'node:assert/strict'
import { afterEach, test } from 'node:test'
import { setCurrentUserId } from '../src/api.ts'
import { registerBatch } from '../src/batchRegistration.ts'

const originalFetch = globalThis.fetch
const form = { title: '야간', memo: '인수인계', address: '본사', startTime: '00:00', endTime: '23:59',
  privateToMe: true, remindMinutes: 10, memoShared: false, meetingUrl: 'https://example.org', eventColor: 'purple' }
const [a, b, c] = ['2026-12-30', '2026-12-31', '2027-01-01']
const selection = { dates: [c, b, a, b], labelId: null }
// 완료 보상을 정하려고 등록 전에 날짜 라벨을 읽는 요청의 답. 30일은 라벨 5번, 31일은 보상이 없는 기타예요.
const dayLabels = [{ date: a, labelId: 5 }, { date: b, labelId: -1 }]
const monthOf = (url: unknown) => Response.json({ month: String(url).split('=')[1], dayLabels, schedules: [] })
const conflict = () => Response.json({ message: '변경됨' }, { status: 409 })

afterEach(() => {
  globalThis.fetch = originalFetch
  setCurrentUserId(null)
})

test('중복 날짜 제거, 폼 전체 전달, 원래 목록 재시도도 미완료 날짜에만 같은 번호 사용', async () => {
  setCurrentUserId(1)
  const sent: { date: string; requestId: string; labelIds: number[] }[] = []
  globalThis.fetch = async (url, init) => {
    if (init?.method === 'GET') {
      const month = String(url).split('=')[1]
      return Response.json({ month, dayLabels, schedules: month === '2026-12' ? [{ date: a, id: 1, revision: 0 }] : [{ date: c, id: 3, revision: 0 }] })
    }
    assert.equal(url, '/api/schedules/range')
    assert.equal(init?.method, 'POST')
    const body = JSON.parse(String(init?.body))
    sent.push(body)
    return sent.length === 2 ? conflict() : Response.json({ ...body, id: body.date === a ? 1 : 3, revision: 0 })
  }
  const first = await registerBatch(selection, form)
  assert.deepEqual(first.failed, [b])
  assert.match(first.message, /변경됨/)
  assert.equal(new Set(sent.map(item => item.requestId)).size, 3)
  assert.deepEqual(sent[0], { ...form, labelIds: [5], date: a, endDate: a, preventDuplicate: true, requestId: sent[0].requestId })
  assert.deepEqual(sent.slice(1).map(item => item.labelIds), [[], []], '기타와 라벨 없는 날')
  assert.deepEqual((await registerBatch(selection, form)).failed, [])
  assert.deepEqual(sent.map(item => item.date), [a, b, c, b])
  assert.equal(sent[1].requestId, sent[3].requestId)
  await registerBatch({ ...selection, dates: [b] }, form)
  assert.notEqual(sent[4].requestId, sent[1].requestId)
})

test('연결 끊김 뒤 미전송 날짜도 반환하고 재시도 시 요청번호 보존, 내용 변경 시 새 번호', async () => {
  setCurrentUserId(2)
  const ids: string[] = []
  globalThis.fetch = async (url, init) => {
    if (init?.method === 'GET') return monthOf(url)
    const body = JSON.parse(String(init?.body))
    ids.push(body.requestId)
    if (ids.length === 2 || ids.length === 3) throw new Error('offline')
    return Response.json({ ...body, id: body.date === a ? 1 : 3, revision: 0 })
  }
  const { failed } = await registerBatch(selection, form)
  assert.deepEqual(failed, [b, c])
  await registerBatch({ dates: failed, labelId: null }, form)
  assert.equal(ids[1], ids[2])
  await registerBatch({ dates: failed, labelId: null }, { ...form, memo: '변경' })
  assert.notEqual(ids[2], ids[3])
})

test('월별 조회 후 교체 취소 시 쓰기 없음, 승인 시 동일 라벨 건너뛰고 충돌 날짜만 반환', async () => {
  setCurrentUserId(3)
  const puts: unknown[] = []
  const reads: string[] = []
  const prompts: string[] = []
  const confirmReplace = (message: string) => prompts.push(message) > 1
  globalThis.fetch = async (url, init) => {
    if (init?.method === 'GET') {
      const month = String(url).split('=')[1]
      reads.push(month)
      return Response.json({ month, labels: [{ id: 5 }], dayLabels: month === '2026-12'
        ? [{ date: a, labelId: 5 }, { date: b, labelId: 2 }] : [] })
    }
    puts.push([init?.method, url, JSON.parse(String(init?.body))])
    return String(url).endsWith(b) ? conflict() : Response.json({ date: c, labelId: 5 })
  }
  const value = { ...selection, labelId: 5 }
  assert.deepEqual((await registerBatch(value, form, confirmReplace)).failed, [a, b, c])
  assert.deepEqual(reads, ['2026-12', '2027-01'])
  assert.deepEqual(puts, [])
  assert.ok(prompts[0].includes(b) && !prompts[0].includes(a))
  assert.deepEqual((await registerBatch(value, form, confirmReplace)).failed, [b])
  assert.deepEqual(puts, [
    ['PUT', `/api/day-labels/${b}`, { labelId: 5, previousLabelId: 2 }],
    ['PUT', `/api/day-labels/${c}`, { labelId: 5, previousLabelId: 0 }],
  ])
})

test('겹친 제출과 처리 중 계정 변경은 추가 쓰기를 막는다', async () => {
  setCurrentUserId(4)
  let calls = 0
  globalThis.fetch = async () => {
    calls++
    await Promise.resolve()
    setCurrentUserId(5)
    return Response.json({ date: a })
  }
  const first = registerBatch(selection, form)
  const second = registerBatch(selection, form)
  assert.match((await second).message, /등록 중/)
  assert.deepEqual((await first).failed, [a, b, c])
  assert.equal(calls, 1)
})

test('범위 밖이거나 존재하지 않는 날짜가 섞이면 첫 요청 전 전체 차단', async () => {
  setCurrentUserId(6)
  let calls = 0
  globalThis.fetch = async () => { calls++; return conflict() }
  for (const invalid of ['1899-12-31', '3000-01-01', '2026-02-29', '2026-1-1']) {
    const result = await registerBatch({ dates: [a, invalid], labelId: null }, form)
    assert.equal(result.failed.length, 2)
    assert.match(result.message, /올바른 날짜/)
  }
  assert.equal(calls, 0)
})

test('같은 창 재시도에서 삭제되거나 판 번호가 달라진 일정은 새 요청으로만 다시 저장', async () => {
  setCurrentUserId(7)
  const sent: { date: string; requestId: string }[] = []
  globalThis.fetch = async (url, init) => {
    if (init?.method === 'GET') {
      const month = String(url).split('=')[1]
      return Response.json({ month, dayLabels, schedules: month === '2026-12' ? [] : [{ date: c, id: 3, revision: 1 }] })
    }
    const body = JSON.parse(String(init?.body)); sent.push(body)
    return sent.length === 2 || sent.length === 6 ? conflict() : Response.json({ ...body, id: sent.length, revision: 0 })
  }
  assert.deepEqual((await registerBatch(selection, form)).failed, [b])
  const retry = await registerBatch(selection, form)
  assert.deepEqual(retry.failed, [c])
  assert.deepEqual(sent.map(item => item.date), [a, b, c, a, b, c])
  assert.notEqual(sent[0].requestId, sent[3].requestId)
  assert.equal(sent[1].requestId, sent[4].requestId)
  assert.notEqual(sent[2].requestId, sent[5].requestId)
  assert.doesNotMatch(retry.message, /등록을 완료/)
})
