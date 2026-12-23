import assert from 'node:assert/strict'
import { test } from 'node:test'
import { REMIND_CHOICES, remindText } from '../src/reminders.ts'

test('고를 수 있는 값은 서버와 같다 (없음, 5, 10, 30, 60, 1440, -1)', () => {
  assert.deepEqual(
    REMIND_CHOICES.map((choice) => choice.minutes),
    [null, 5, 10, 30, 60, 1440, -1],
  )
})

test('분을 말로', () => {
  assert.equal(remindText(10), '10분 전')
  assert.equal(remindText(1440), '24시간 전')
  assert.equal(remindText(-1), '당일 0시 (한국 시간)')
  assert.equal(remindText(7), '7분 전')
})
