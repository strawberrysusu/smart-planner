// 이 파일 한눈에 보기: i18n.test.ts
// 설정에서 영어·일본어를 골랐을 때 화면 글자가 제대로 바뀌는지 확인해요.
// 첫 검사는 src의 모든 파일에서 tr('…')을 찾아 번역표에 빠진 글자가 없는지 봐요.
// 여기서 실패하면 안내에 나온 한국어를 src/translations/texts.ts에 ['영어', '일본어']와 함께 더해 주세요.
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
import { SEED_TASKS, showTask } from '../src/ui/data/seedTasks.ts'
import { hourOnClock, tr, trPreset, trServer, weekdayLabels } from '../src/i18n.ts'

import { ACCESSORY_NAMES, COLOR_NAMES, describe, STAGE_NAMES } from '../src/kokedamaNames.ts'
import { loadLanguage } from '../src/languagePacks.ts'

await Promise.all([loadLanguage('en'), loadLanguage('ja')])
afterEach(resetSettingsPreferencesForTest)

const source = join(import.meta.dirname, '..', 'src')

function texts(): { file: string; text: string }[] {
  const files = readdirSync(source, { recursive: true, encoding: 'utf8' }).filter(name => /\.tsx?$/.test(name))
  return files.flatMap(file => {
    // 설명 줄에 예로 적은 tr('…')은 빼고 실제 코드만 봐요.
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
  const mine = { ...SEED_TASKS[0], title: '내가 쓴 할 일' }
  assert.equal(showTask(mine).title, '내가 쓴 할 일')
  assert.doesNotMatch(JSON.stringify(SEED_TASKS.map(showTask)), /[가-힣]/)
})

test("한국어 '이끼풀'은 일본어에서 'こけだま'로 나오고, 상점·이끼풀의 이름도 모두 번역된다", () => {
  for (const text of [...Object.values(COLOR_NAMES), ...Object.values(STAGE_NAMES), ...Object.values(ACCESSORY_NAMES)]) {
    assert.ok(Object.hasOwn(TEXTS, text), text)
  }
  for (const [korean, [, japanese]] of Object.entries(TEXTS)) {
    if (korean.includes('이끼풀')) assert.match(japanese, /こけだま/, korean)
  }
  assert.equal(describe('LATE', 'TEAL', ['HOUSE']), '후기 단계, 청록 색 이끼풀, 작은 집 장식')
  updatePreference('language', 'ja')
  assert.equal(tr('이끼풀'), 'こけだま')
  assert.equal(describe('LATE', 'TEAL', ['HOUSE']), '後期、青緑のこけだま、飾り：小さな家')
  assert.equal(trServer('스푼이 3개 모자라요.'), 'スプーンが3個足りません。')
  assert.equal(trServer("'과제' 보상은 3~8스푼 사이로 정해 주세요."), '「과제」のごほうびは3〜8スプーンの間で決めてください。')
})
