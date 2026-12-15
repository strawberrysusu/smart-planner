// 이 파일 한눈에 보기: i18n.ts
// 설정에서 고른 언어(한국어·영어·일본어)로 화면 글자를 바꿔 주는 곳이에요.
//
// [쓰는 방법]
// 화면에 글자를 적을 때 '저장' 대신 tr('저장')이라고 적어요.
// • 한국어를 골랐으면 적은 글자를 그대로 돌려줘요.
// • 영어·일본어를 골랐으면 translations 폴더의 표에서 같은 한국어를 찾아 번역을 돌려줘요.
// • 표에 없으면 한국어가 그대로 보여요. 화면이 비거나 멈추지 않아요.
//
// [값이 들어가는 문장]
// `목표 ${count}개`처럼 값이 끼는 문장은 tr('목표 {0}개', count)로 적어요. {0}에 첫째 값, {1}에 둘째 값이 들어가요.
// 언어마다 어순이 달라서, 문장을 조각내지 않고 한 문장으로 적어야 번역이 자연스러워요.
//
// [한국어는 같은데 뜻이 다를 때]
// 메뉴의 '설정'(Settings)과 마감일을 켜는 '설정'(Set)처럼 영어가 달라야 하면 tr('설정##마감일')로 적어요.
// ## 뒤는 번역표에서 구분하는 이름표라서 화면에는 보이지 않아요.
//
// [새 글자를 더할 때]
// 화면에는 tr('새 글자')로 적고, translations/texts.ts에 '새 글자': ['영어', '일본어'] 한 줄을 더해요.
// 빠뜨리면 tests/i18n.test.ts가 어떤 글자가 빠졌는지 알려 줘요.
//
// 파일 맨 위 상수처럼 화면을 그리기 전에 한 번만 만들어지는 값에는 tr을 쓰지 않아요.
// 처음 언어로 굳어 버려서, 쓰는 자리에서 tr(choice.text)처럼 감싸요.

import { createElement, Fragment, type ReactNode } from 'react'
import { getSettingsPreferences, type SettingsLanguage } from './settingsPreferences.ts'
import { languagePack } from './languagePacks.ts'

// 번역 한 줄의 모양: [영어, 일본어]
export type Translation = readonly [en: string, ja: string]
type Table = 'TEXTS' | 'PRESETS' | 'SERVER'
type Value = string | number | boolean | null | undefined

const ENGLISH_MONTHS = ['Jan', 'Feb', 'Mar', 'Apr', 'May', 'Jun', 'Jul', 'Aug', 'Sep', 'Oct', 'Nov', 'Dec']
const WEEKDAYS: Record<SettingsLanguage, readonly string[]> = {
  ko: ['일', '월', '화', '수', '목', '금', '토'],
  en: ['Sun', 'Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat'],
  ja: ['日', '月', '火', '水', '木', '金', '土'],
}

export function currentLanguage(): SettingsLanguage {
  return getSettingsPreferences().language
}

// 일요일이 0번이에요. 좁은 칸(작은 달력)에서는 영어를 두 글자로 줄여요.
export function weekdayLabel(index: number, narrow = false): string {
  const name = WEEKDAYS[currentLanguage()][index]
  return narrow ? name.slice(0, 2) : name
}

export function weekdayLabels(narrow = false): string[] {
  return WEEKDAYS.ko.map((_, index) => weekdayLabel(index, narrow))
}

// 자정과 정오를 한국어·영어는 12시로, 일본어는 0시(午前0時, 午後0時)로 읽어요.
export function hourOnClock(hour: number): number {
  return hour % 12 === 0 && currentLanguage() !== 'ja' ? 12 : hour % 12
}

// 표에서 한국어를 찾아요. 앞뒤 빈칸은 떼고 찾은 뒤 그대로 다시 붙여요.
function find(name: Table, text: string): string | undefined {
  const language = currentLanguage()
  if (language === 'ko') return text
  const core = text.trim()
  const table = languagePack(language)?.[name]
  if (!table || !Object.hasOwn(table, core)) return undefined
  const start = text.indexOf(core)
  return text.slice(0, start) + table[core] + text.slice(start + core.length)
}

// 참·거짓과 빈 값은 화면에 글자로 나오지 않게 빈 글자로 바꿔요. React가 화면에 그릴 때와 같은 규칙이에요.
function show(value: Value): string {
  return value === null || value === undefined || typeof value === 'boolean' ? '' : String(value)
}

// 번역문의 자리에 값을 넣어요. 번역문에는 이런 자리도 쓸 수 있어요.
// {0}            값을 그대로
// {0|day|days}   영어 단수·복수. 값이 1이면 앞, 아니면 뒤를 써요
// {0:month}      12를 영어 달 이름 Dec로
// {0:text}       값도 서버 문장이라 한 번 더 번역해요
// {0:list}       쉼표로 이어진 값을 하나씩 번역해요
const SLOT = /\{(\d+)(?::(\w+)|\|([^|}]*)\|([^}]*))?\}/g

function fill(template: string, values: Value[]): string {
  return template.replace(SLOT, (_, index: string, format?: string, one?: string, many?: string) => {
    const value = values[Number(index)]
    if (one !== undefined) return Number(value) === 1 ? one : many ?? ''
    if (format === 'month') return ENGLISH_MONTHS[Number(value) - 1] ?? show(value)
    if (format === 'text') return trServer(show(value))
    if (format === 'list') return show(value).split(', ').map(trServer).join(currentLanguage() === 'ja' ? '、' : ', ')
    return show(value)
  })
}

// 화면 글자 하나를 고른 언어로 바꿔요.
export function tr(text: string, ...values: Value[]): string {
  return fill((find('TEXTS', text) ?? text).replace(/##.*$/, ''), values)
}

// 한 글자의 세 언어 표현을 모두 돌려줘요. 예전에 다른 언어로 만든 '20분 리프레시 산책'도 알아볼 때 써요.
export function inAllLanguages(text: string): string[] {
  return text === '20분 리프레시 산책' ? [text, '20-min refresh walk', '20分のリフレッシュ散歩'] : [text]
}

// 문장 가운데에 굵은 글씨나 링크 같은 화면 조각이 들어갈 때 써요.
// trRich('{0}을 눌러 주세요', <strong>저장</strong>)처럼 적으면 언어마다 알맞은 자리에 조각이 놓여요.
export function trRich(text: string, ...nodes: ReactNode[]): ReactNode {
  const parts = (find('TEXTS', text) ?? text).split(/\{(\d+)\}/)
  return createElement(Fragment, null, ...parts.map((part, i) => (i % 2 === 0 ? part : nodes[Number(part)])))
}

// 서버가 처음부터 넣어 주는 이름(기본 라벨 '데이', 공휴일 '설날', 추천 메뉴 등)을 바꿔요.
// 사용자가 직접 지은 이름은 이 표에 없으므로 적은 그대로 보여요.
export function trPreset(name: string): string {
  return find('PRESETS', name) ?? name
}

// 서버가 보낸 안내 문장을 바꿔요. "목표는 50개까지 만들 수 있습니다."처럼 값이 들어간 문장은
// 표의 '목표는 {0}개까지 만들 수 있습니다.'와 모양을 맞춰 보고 값을 꺼내 번역문에 옮겨요.
export function trServer(text: string): string {
  if (currentLanguage() === 'ko' || text === '') return text
  const exact = find('SERVER', text) ?? find('TEXTS', text)
  if (exact !== undefined) return exact
  for (const { key, shape, slots } of patterns()) {
    const match = shape.exec(text)
    if (match === null) continue
    const values: string[] = []
    slots.forEach((slot, i) => { values[slot] = match[i + 1] })
    return fill(find('SERVER', key) ?? key, values)
  }
  return text
}

type Pattern = { key: string; shape: RegExp; slots: number[] }
let cachedPatterns: Pattern[] | null = null

// 값이 들어가는 서버 문장을 찾기 쉬운 모양으로 한 번만 만들어 둬요.
// 글자가 많은 문장부터 맞춰 봐야 '…마감'처럼 짧은 모양이 긴 문장을 먼저 가로채지 않아요.
function patterns(): Pattern[] {
  const server = languagePack(currentLanguage())?.SERVER
  if (!server) return []
  cachedPatterns ??= Object.keys(server)
    .filter((key) => /\{\d+\}/.test(key))
    .sort((a, b) => b.replace(/\{\d+\}/g, '').length - a.replace(/\{\d+\}/g, '').length)
    .map((key) => {
      const slots: number[] = []
      const source = key.split(/\{(\d+)\}/).map((part, i) => {
        if (i % 2 === 0) return part.replace(/[.*+?^${}()|[\]\\]/g, '\\$&')
        slots.push(Number(part))
        return '(.+?)'
      }).join('')
      return { key, shape: new RegExp(`^${source}$`, 's'), slots }
    })
  return cachedPatterns
}
