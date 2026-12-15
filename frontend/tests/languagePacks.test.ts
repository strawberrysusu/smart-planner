import assert from 'node:assert/strict'
import { test } from 'node:test'
import { inAllLanguages, tr } from '../src/i18n.ts'
import { languagePack, loadLanguage } from '../src/languagePacks.ts'
import { updatePreference } from '../src/settingsPreferences.ts'
import { TEXTS } from '../src/translations/texts.ts'

test('한국어 초기 진입은 번역표를 읽지 않고 이전 언어 산책도 인식한다', async () => {
  await loadLanguage('ko')
  assert.equal(languagePack('en'), undefined)
  assert.equal(languagePack('ja'), undefined)
  const walk = '20분 리프레시 산책'
  assert.deepEqual(inAllLanguages(walk), [walk, ...TEXTS[walk]])
})

test('언어 전환은 선택한 표만 로드하고 늦은 응답이 마지막 선택을 바꾸지 않는다', async () => {
  await updatePreference('language', 'en')
  assert.equal(tr('저장'), 'Save')
  assert.equal(languagePack('ja'), undefined)
  const pending = updatePreference('language', 'ja')
  updatePreference('language', 'ko')
  await pending
  assert.equal(tr('저장'), '저장')
  await updatePreference('language', 'ja')
  assert.equal(tr('저장'), '保存')
})

test('팀 범위와 관리 메뉴는 한국어·영어·일본어에서 구별된다', async () => {
  for (const [language, calendar, manage] of [['en','Team calendar','Manage team'],['ja','チームカレンダー','チーム管理'],['ko','팀 달력','팀 관리']] as const) {
    await updatePreference('language', language)
    assert.deepEqual([tr('팀 달력'), tr('팀 관리')], [calendar, manage])
  }
})
