import assert from 'node:assert/strict'
import { afterEach, test } from 'node:test'
import { api, setCurrentUserId } from '../src/api.ts'
import { clearSettingsProof, hasSettingsProof, saveSettingsProof, settingsHeader } from '../src/settingsProof.ts'
import { reauthError, reauthText } from '../src/SettingsReauthText.ts'

afterEach(() => {
  clearSettingsProof()
  setCurrentUserId(null)
})

test('계정 설정과 회원 탈퇴, Google 연결 변경에만 증명을 전달한다', () => {
  saveSettingsProof('test', 600000)
  for (const path of ['/api/settings', '/api/settings/nickname', '/api/auth/google/link',
    '/api/auth/google/link/confirm', '/api/auth/google/pair', '/api/auth/google/unpair']) {
    assert.equal(settingsHeader(path, 'POST'), 'test')
  }
  for (const path of ['/api/calendar', '/api/day-labels/2027-01-01', '/api/labels', '/api/labels/7?dayCount=2',
    '/api/reauth', '/api/auth/google/login', '/api/settings-other', 'https://example.invalid/api/settings']) {
    assert.equal(settingsHeader(path, 'POST'), undefined, path)
  }
  assert.equal(settingsHeader('/api/auth/google/pair', 'GET'), undefined)
  assert.equal(settingsHeader('/api/account', 'DELETE'), 'test')
  assert.equal(settingsHeader('/api/account', 'POST'), undefined)
  assert.equal(settingsHeader('/api/auth/recover', 'POST'), undefined)
  assert.equal(settingsHeader('/api/account-other', 'DELETE'), undefined)
})

test('탈퇴 요청이 401을 반환하면 로그인 상태를 확인해도 자동으로 다시 신청하지 않는다', async t => {
  setCurrentUserId(2)
  saveSettingsProof('test', 600000)
  const sent: string[] = []
  t.mock.method(globalThis, 'fetch', async (path: string) => {
    sent.push(path)
    return path === '/api/auth/me' ? Response.json({ id: 2 }) : new Response(null, { status: 401 })
  })
  const result = await api('DELETE', '/api/account')
  assert.equal(result.status, 401)
  assert.deepEqual(sent, ['/api/account', '/api/auth/me'])
})

test('재입장해도 10분을 넘겨 연장하지 않는다', t => {
  t.mock.timers.enable({ apis: ['Date', 'setTimeout'] })
  saveSettingsProof('test', 700000)
  t.mock.timers.tick(599999)
  assert.equal(settingsHeader('/api/settings', 'GET'), 'test')
  t.mock.timers.tick(1)
  assert.equal(hasSettingsProof(), false)
})

test('로그아웃과 회원 전환 시 같은 탭도 증명을 폐기한다', async t => {
  t.mock.method(globalThis, 'fetch', async () => new Response(null, { status: 204 }))
  setCurrentUserId(2)
  saveSettingsProof('test', 600000)
  setCurrentUserId(2)
  assert.ok(hasSettingsProof())
  setCurrentUserId(3)
  assert.ok(!hasSettingsProof())
  saveSettingsProof('test', 600000)
  await api('POST', '/api/auth/logout')
  assert.ok(!hasSettingsProof())
})

test('서버에서 재인증을 요구하면 로그인 재시도 없이 설정 증명만 지운다', async t => {
  setCurrentUserId(2)
  saveSettingsProof('test', 600000)
  const send = t.mock.method(globalThis, 'fetch', async (_: string, init: RequestInit) => {
    assert.equal(new Headers(init.headers).get('X-Settings-Proof'), 'test')
    return Response.json({ code: 'REAUTH_REQUIRED' }, { status: 403 })
  })
  assert.equal((await api('GET', '/api/settings')).code, 'REAUTH_REQUIRED')
  assert.equal(send.mock.callCount(), 1)
  assert.ok(!hasSettingsProof())
})

test('세 언어 모두 비밀번호·번호·잠금·재전송·메일·만료 안내를 구별한다', () => {
  for (const t of Object.values(reauthText)) {
    const errors = ['PASSWORD', 'CODE', 'LIMIT', 'SEND_LIMIT', 'MAIL', 'GOOGLE', 'REQUIRED'].map(k => reauthError(t, `REAUTH_${k}`))
    assert.equal(new Set([...errors, t.failed]).size, 8)
    assert.match(t.intro, /10/)
    assert.match(t.REAUTH_LIMIT, /5.*10/)
  }
})
