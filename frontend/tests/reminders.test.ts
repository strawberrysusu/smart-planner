// 이 파일 한눈에 보기: reminders.test.ts
// 일정 알림을 고르는 메뉴의 값과 표시 글자를 검사해요. '하루 전'은 시간 단위로 24, 분 단위로는 1,440이에요.
// 여기서는 미리 정한 목록과 비교해요. 실제 자바 서버의 설정 조회나 알림 발송은 하지 않아요.

// 알림 고르기 값(src/reminders.ts)을 확인한다. 서버의 Schedule.REMIND_CHOICES 와 같아야 한다
import assert from 'node:assert/strict'
import { test } from 'node:test'
import { REMIND_CHOICES, remindText } from '../src/reminders.ts'

test('고를 수 있는 값은 서버와 같다 (없음, 5, 10, 30, 60, 1440)', () => {
  // map은 선택지에서 분 숫자만 꺼내요. null은 '알림 없음'이에요. deepEqual로 값과 순서를 함께 비교해요.
  assert.deepEqual(
    REMIND_CHOICES.map((choice) => choice.minutes),
    [null, 5, 10, 30, 60, 1440],
  )
})

// 7분은 현재 메뉴에 없는 값이에요. 이 숫자를 넣었을 때에도 표시 함수가 읽을 수 있는 문구를 돌려주는지 봐요.
test('분을 말로', () => {
  assert.equal(remindText(10), '10분 전')
  assert.equal(remindText(1440), '하루 전')
  assert.equal(remindText(7), '7분 전')
})
