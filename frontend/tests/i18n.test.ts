import assert from 'node:assert/strict'
import { readdirSync, readFileSync } from 'node:fs'
import { join } from 'node:path'
import { afterEach, test } from 'node:test'
import { koreanDate, shortDateTime } from '../src/dates.ts'
import { COLOR_CHOICES } from '../src/labelColors.ts'
import { REMIND_CHOICES, remindText } from '../src/reminders.ts'
import { resetSettingsPreferencesForTest, updatePreference } from '../src/settingsPreferences.ts'
import { PRESETS } from '../src/translations/presets.ts'
import { SERVER } from '../src/translations/server.ts'
import { TEXTS } from '../src/translations/texts.ts'
import { seedTasks, showTask } from '../src/ui/data/seedTasks.ts'
import { hourOnClock, tr, trPreset, trServer, weekdayLabels } from '../src/i18n.ts'

import { ACCESSORY_NAMES, COLOR_NAMES, describe, STAGE_NAMES } from '../src/kokedamaNames.ts'
import { loadLanguage } from '../src/languagePacks.ts'

await Promise.all([loadLanguage('en'), loadLanguage('ja')])
afterEach(resetSettingsPreferencesForTest)

const source = join(import.meta.dirname, '..', 'src')

function texts(): { file: string; text: string }[] {
  const files = readdirSync(source, { recursive: true, encoding: 'utf8' }).filter(name => /\.tsx?$/.test(name))
  return files.flatMap(file => {
    const code = readFileSync(join(source, file), 'utf8').replace(/^\s*\/\/.*$/gm, '')
    return [...code.matchAll(/\btr(?:Rich)?\(\s*'((?:[^'\\]|\\.)*)'/g)]
      .map(([, raw]) => ({ file, text: raw.replace(/\\n/g, '\n').replace(/\\(.)/g, '$1') }))
  })
}

test('화면의 모든 글자에 영어와 일본어 번역이 있다', () => {
  const used = texts()
  assert.ok(used.length > 900, `tr을 ${used.length}곳에서만 찾았어요`)
  const missing = used.filter(({ text }) => !Object.hasOwn(TEXTS, text.trim()))
  assert.deepEqual(missing, [], '위 글자를 src/translations/texts.ts에 더해 주세요')
  for (const { text } of [...COLOR_CHOICES, ...REMIND_CHOICES]) assert.ok(Object.hasOwn(TEXTS, text), text)
})

test('번역문에는 원문과 같은 값 자리가 있고 한국어가 남아 있지 않다', () => {
  const slots = (text: string) => [...new Set([...text.matchAll(/\{(\d+)/g)].map(match => match[1]))].sort()
  for (const table of [TEXTS, SERVER, PRESETS]) {
    for (const [korean, translations] of Object.entries(table)) {
      assert.equal(translations.length, 2, korean)
      for (const text of translations) {
        assert.deepEqual(slots(text), slots(korean), `${korean} → ${text}`)
        assert.doesNotMatch(text, /[가-힣]/, korean)
      }
    }
  }
})

test('한국어는 적은 글자 그대로, 다른 언어는 번역으로 나온다', () => {
  assert.equal(tr('저장'), '저장')
  assert.equal(tr('이름이 없는 글자 {0}', 3), '이름이 없는 글자 3')
  assert.equal(tr('설정##마감일'), '설정')
  updatePreference('language', 'en')
  assert.equal(tr('저장'), 'Save')
  assert.equal(tr(' 저장 '), ' Save ')
  assert.equal(tr('설정'), 'Settings')
  assert.equal(tr('설정##마감일'), 'Set', '뜻이 다른 같은 글자는 ## 이름표로 나눈다')
  updatePreference('language', 'ja')
  assert.equal(tr('저장'), '保存')
  assert.equal(tr('이름이 없는 글자 {0}', null), '이름이 없는 글자 ', '번역이 없으면 한국어를 그대로 보여 준다')
})

test('영어는 숫자가 1일 때 단수로 적는다', () => {
  updatePreference('language', 'en')
  assert.equal(tr('팀원 {0}명', 1), '1 team member')
  assert.equal(tr('팀원 {0}명', 2), '2 team members')
})

test('날짜와 요일을 언어에 맞는 순서로 적는다', () => {
  assert.equal(koreanDate('2026-12-09'), '12월 9일 수요일')
  assert.equal(remindText(60), '1시간 전')
  updatePreference('language', 'en')
  assert.equal(tr('{0}년 {1}월', 2026, 12), 'December 2026')
  assert.equal(koreanDate('2026-12-09'), 'Wed, Dec 9')
  assert.equal(shortDateTime('2026-12-09 13:50'), 'Dec 9, 13:50')
  assert.deepEqual(weekdayLabels(true), ['Su', 'Mo', 'Tu', 'We', 'Th', 'Fr', 'Sa'])
  updatePreference('language', 'ja')
  assert.equal(koreanDate('2026-12-09'), '12月9日（水）')
  assert.equal(remindText(60), '1時間前')
})

test('자정과 정오를 일본어에서만 0시로 적는다', () => {
  assert.deepEqual([0, 9, 12, 15].map(hourOnClock), [12, 9, 12, 3])
  updatePreference('language', 'ja')
  assert.deepEqual([0, 9, 12, 15].map(hourOnClock), [0, 9, 0, 3])
})

test('서버가 한국어로 보낸 안내도 값을 옮겨 번역한다', () => {
  const duplicate = '같은 일정이 이미 있어요: 회의 (기존 #7)\n2026-12-09 · 종일\n다른 항목: 장소, 알림'
  assert.equal(trServer(duplicate), duplicate)
  updatePreference('language', 'ja')
  assert.equal(trServer(duplicate), '同じ予定がすでにあります：회의（既存 #7）\n2026-12-09 · 終日\n異なる項目：場所、通知')
  assert.equal(trServer('아직 번역이 없는 안내'), '아직 번역이 없는 안내')
})

test('서버가 넣어 준 이름만 바꾸고 사용자가 지은 이름은 그대로 둔다', () => {
  updatePreference('language', 'en')
  assert.equal(trPreset('설날'), PRESETS['설날'][0])
  assert.equal(trPreset('저장'), '저장', '화면 글자와 같은 이름을 지어도 바꾸지 않는다')
  const mine = { ...seedTasks()[0], title: '내가 쓴 할 일' }
  assert.equal(showTask(mine).title, '내가 쓴 할 일')
  assert.doesNotMatch(JSON.stringify(seedTasks().map(showTask)), /[가-힣]/)
})

test("한국어 '이끼풀'은 일본어에서 'こけだま'로 나오고, 상점·이끼풀의 이름도 모두 번역된다", () => {
  for (const text of [...Object.values(COLOR_NAMES), ...Object.values(STAGE_NAMES), ...Object.values(ACCESSORY_NAMES)]) {
    assert.ok(Object.hasOwn(TEXTS, text), text)
  }
  for (const [korean, [, japanese]] of Object.entries(TEXTS)) {
    if (korean.includes('이끼풀')) assert.match(japanese, /こけだま/, korean)
  }
  assert.equal(describe('LATE', 'TEAL', ['HOUSE']), '성인 단계, 청록 색 이끼풀, 작은 집 장식')
  updatePreference('language', 'ja')
  assert.equal(tr('이끼풀'), 'こけだま')
  assert.equal(describe('LATE', 'TEAL', ['HOUSE']), '大人、青緑のこけだま、飾り：小さな家')
  assert.equal(trServer('이슬이 3개 모자라요.'), 'しずくが3個足りません。')
  assert.equal(trServer("'과제' 활동 점수는 3~8점 사이로 정해 주세요."), '「과제」の活動ポイントは3〜8点の間で決めてください。')
})

test('서버 안내는 어느 것도 한국어가 섞이지 않고 끝까지 번역된다', () => {
  const numbers = new Set<string>()
  const waits = ['로그인 시도가 너무 많습니다.', 'Google 인증 시도가 너무 많습니다.', '내보내기 요청이 너무 많습니다.',
    '가져오기 요청이 너무 많습니다.', '현재 비밀번호를 너무 여러 번 틀렸습니다.', '초대 코드를 너무 여러 번 틀렸습니다.']
  const messages = Object.keys(SERVER).flatMap(key => {
    const whole = key.startsWith('{0} {1}분 뒤에') ? waits : ['Sample']
    return whole.map(first => key.replace(/\{(\d+)\}(?=(.?))/gs, (_, index: string, next: string) => {
      if (/[분일월개자건점]/.test(next) || (next === ')' && key.includes(`#{${index}}`))) { numbers.add(key); return '3' }
      if (key.endsWith(`다른 항목: {${index}}`)) return '장소, 알림'
      return index === '0' ? first : 'Sample'
    }))
  })
  assert.ok(numbers.size > 40)
  for (const language of ['en', 'ja'] as const) {
    updatePreference('language', language)
    for (const message of messages) {
      const shown = trServer(message)
      assert.doesNotMatch(shown, /[가-힣]/, `${language}: ${message} → ${shown}`)
      assert.doesNotMatch(shown, /[{}]/, message)
      if (language === 'en') assert.doesNotMatch(shown, /[ぁ-んァ-ヶ一-龠]/, message)
    }
  }
  assert.equal(trServer('로그인 시도가 너무 많습니다. 5분 뒤에 다시 시도해 주세요.'), 'ログインの試行回数が多すぎます。5分後にもう一度お試しください。')
  updatePreference('language', 'en')
  assert.equal(trServer('로그인 시도가 너무 많습니다. 1분 뒤에 다시 시도해 주세요.'), 'Too many sign-in attempts. Please try again in 1 minute.')
})

test('일정 제목에 들어 있는 한국어와 숫자는 알림 번역에서도 그대로 둔다', () => {
  updatePreference('language', 'ja')
  assert.equal(trServer('일정 알림 · 12월 24일 18:30 3분 스피치 연습 (10분 전 알림)'), '予定の通知 · 12月24日 18:30 3분 스피치 연습（10分前の通知）')
  assert.equal(trServer('오늘 마감: 12월 24일 5일 여행 준비'), '今日が締め切り：12月24日 5일 여행 준비')
  assert.equal(trServer('지민님이 일정에 초대했어요. 일정 도구 > 팀 약속·부재중에서 답해 주세요.'), '지민さんが予定に招待しました。予定ツール > チームの予定・不在で返信してください。')
})

test('종일 일정 알림은 종일을 시각 자리에 옮기고 제목은 그대로 둔다', () => {
  const sent = ['', ' (하루 전 알림)', ' (1시간 전 알림)', ' (10분 전 알림)'].map(lead => `일정 알림 · 12월 24일 종일 종일 회의 3일차${lead}`)
  assert.deepEqual(sent.map(trServer), sent)
  updatePreference('language', 'en')
  assert.deepEqual(sent.map(trServer), [
    'Event reminder · Dec 24, all day 종일 회의 3일차',
    'Event reminder · Dec 24, all day 종일 회의 3일차 (1 day before)',
    'Event reminder · Dec 24, all day 종일 회의 3일차 (1 hour before)',
    'Event reminder · Dec 24, all day 종일 회의 3일차 (10 min before)',
  ])
  assert.equal(trServer('일정 알림 · 12월 24일 18:30 종일 회의 (하루 전 알림)'), 'Event reminder · Dec 24, 18:30 종일 회의 (1 day before)')
  updatePreference('language', 'ja')
  assert.deepEqual(sent.map(trServer), [
    '予定の通知 · 12月24日 終日 종일 회의 3일차',
    '予定の通知 · 12月24日 終日 종일 회의 3일차（1日前の通知）',
    '予定の通知 · 12月24日 終日 종일 회의 3일차（1時間前の通知）',
    '予定の通知 · 12月24日 終日 종일 회의 3일차（10分前の通知）',
  ])
})
