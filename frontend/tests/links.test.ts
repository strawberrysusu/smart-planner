// 이 파일 한눈에 보기: links.test.ts
// 옆 메뉴의 '단어 학습' 주소가 없거나 형식이 잘못되면 메뉴에서 연결을 생략해야 해요.
// safeExternalUrl의 반환값을 assert.equal(실제 글자, 기대한 글자)로 비교해요. 주소로 실제 접속하지는 않아요.

// "단어 학습" 링크 주소 검사(src/links.ts)를 확인한다
import assert from 'node:assert/strict'
import { test } from 'node:test'
import { safeExternalUrl } from '../src/links.ts'

// undefined는 설정 자체가 없는 경우예요. 빈 글자, 공백뿐인 글자, 숫자도 모두 같은 빈 결과여야 해요.
test('주소가 없으면 빈 글자 (메뉴에 링크를 그리지 않는다)', () => {
  assert.equal(safeExternalUrl(undefined), '')
  assert.equal(safeExternalUrl(''), '')
  assert.equal(safeExternalUrl('   '), '')
  assert.equal(safeExternalUrl(123), '')
})

// 허용한 주소는 앞뒤 공백이 사라지거나 끝에 /가 붙을 수 있어요. 허용하지 않은 방식이나 방식이 빠진 글자는 거절해요.
test('http, https 주소만 받는다', () => {
  assert.equal(safeExternalUrl('https://example.com/words'), 'https://example.com/words')
  assert.equal(safeExternalUrl('  http://localhost:3000  '), 'http://localhost:3000/')
  assert.equal(safeExternalUrl('javascript:alert(1)'), '')
  assert.equal(safeExternalUrl('ftp://example.com'), '')
  assert.equal(safeExternalUrl('example.com'), '')
})
