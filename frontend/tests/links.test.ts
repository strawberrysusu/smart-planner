// "단어 학습" 링크 주소 검사(src/links.ts)를 확인한다
import assert from 'node:assert/strict'
import { test } from 'node:test'
import { safeExternalUrl } from '../src/links.ts'

test('주소가 없으면 빈 글자 (메뉴에 링크를 그리지 않는다)', () => {
  assert.equal(safeExternalUrl(undefined), '')
  assert.equal(safeExternalUrl(''), '')
  assert.equal(safeExternalUrl('   '), '')
  assert.equal(safeExternalUrl(123), '')
})

test('http, https 주소만 받는다', () => {
  assert.equal(safeExternalUrl('https://example.com/words'), 'https://example.com/words')
  assert.equal(safeExternalUrl('  http://localhost:3000  '), 'http://localhost:3000/')
  assert.equal(safeExternalUrl('javascript:alert(1)'), '')
  assert.equal(safeExternalUrl('ftp://example.com'), '')
  assert.equal(safeExternalUrl('example.com'), '')
})
