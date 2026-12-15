// 이 파일 한눈에 보기: settingsPreferences.ts
// 설정 화면의 "언어·달력·알림·접근성" 선택을 한곳에 모아 둔 작은 저장소예요.
// 화면 부품은 useSettingsPreferences()로 지금 값을 읽고 updatePreference()로 한 칸만 바꿔요.
// 값은 이 브라우저의 localStorage에만 저장해요. 계정 정보(닉네임·비밀번호)와는 별개라서
// 서버로 보내지 않고, 다른 기기와도 섞이지 않아요.
//
// [저장하는 모양]
// { language: 'ko', weekStartsOn: 'sunday', ... }처럼 한 덩어리로 저장해요.
// 나중에 새 설정을 더해도 예전에 저장한 값은 그대로 두고, 빠진 칸만 기본값으로 채워요.

import { useCallback, useSyncExternalStore } from 'react'
import { loadLanguage } from './languagePacks.ts'

// 고를 수 있는 값의 이름표들이에요. 화면에서 잘못된 글자가 들어오지 않게 type으로 좁혀 둬요.
export type SettingsLanguage = 'ko' | 'en' | 'ja'
export type PublicHolidayCountry = 'KR' | 'JP' | 'US'
export type WeekStartDay = 'sunday' | 'monday' | 'tuesday' | 'wednesday' | 'thursday' | 'friday' | 'saturday'
export type TimeZoneId =
  | 'Asia/Seoul'
  | 'Asia/Tokyo'
  | 'America/New_York'
  | 'America/Los_Angeles'
  | 'Europe/London'
export type MapApp = 'google' | 'apple' | 'naver' | 'kakao'
export type TextSize = 'small' | 'medium' | 'large' | 'xlarge'
export type AppearanceMode = 'system' | 'light' | 'dark'

export type SettingsPreferences = {
  language: SettingsLanguage
  publicHolidays: PublicHolidayCountry
  weekStartsOn: WeekStartDay
  weekNumbers: boolean
  lunarCalendar: boolean
  timeZone: TimeZoneId
  eventAutoComplete: boolean
  defaultMapApp: MapApp
  appNotifications: boolean
  textSize: TextSize
  appearance: AppearanceMode
  saturdayBlue: boolean
}

// 아무것도 고르지 않은 처음 모습이에요. 요청한 기본값(주 번호 꺼짐, 글자 크기 작게)을 그대로 따라요.
export const DEFAULT_SETTINGS_PREFERENCES: SettingsPreferences = {
  language: 'ko',
  publicHolidays: 'KR',
  weekStartsOn: 'sunday',
  weekNumbers: false,
  lunarCalendar: false,
  timeZone: 'Asia/Seoul',
  eventAutoComplete: true,
  defaultMapApp: 'google',
  appNotifications: true,
  textSize: 'small',
  appearance: 'system',
  saturdayBlue: false,
}

// localStorage에는 화면 이름표가 아니라 글자로 저장해요. 예전에 저장한 값이 깨졌을 때도
// 화면이 멈추지 않도록 읽기·쓰기를 모두 try/catch로 감싸요.
const STORAGE_KEY = 'smart-planner:settings:v1'

function storage(): Storage | null {
  try {
    // 이 파일은 자동 테스트(Node)도 읽어요. Node에는 window가 없어서 null이 돼요.
    return (globalThis as { window?: { localStorage: Storage } }).window?.localStorage ?? null
  } catch {
    return null
  }
}

function isRecord(value: unknown): value is Record<string, unknown> {
  return typeof value === 'object' && value !== null && !Array.isArray(value)
}

// 저장된 값 중에서 우리가 아는 선택지만 받아들여요. 예전 버전의 값이나 손상된 값이
// 드롭다운을 빈칸으로 만들지 않도록, 모르는 값은 기본값으로 남겨 둬요.
const STRING_VALUES = {
  language: ['ko', 'en', 'ja'],
  publicHolidays: ['KR', 'JP', 'US'],
  weekStartsOn: ['sunday', 'monday', 'tuesday', 'wednesday', 'thursday', 'friday', 'saturday'],
  timeZone: ['Asia/Seoul', 'Asia/Tokyo', 'America/New_York', 'America/Los_Angeles', 'Europe/London'],
  defaultMapApp: ['google', 'apple', 'naver', 'kakao'],
  textSize: ['small', 'medium', 'large', 'xlarge'],
  appearance: ['system', 'light', 'dark'],
} as const
const BOOLEAN_KEYS = [
  'weekNumbers',
  'lunarCalendar',
  'eventAutoComplete',
  'appNotifications',
  'saturdayBlue',
] as const

function clean(saved: Record<string, unknown>): SettingsPreferences {
  const next: Record<string, unknown> = { ...DEFAULT_SETTINGS_PREFERENCES }
  for (const [key, allowed] of Object.entries(STRING_VALUES)) {
    const value = saved[key]
    if (typeof value === 'string' && (allowed as readonly string[]).includes(value)) {
      next[key] = value
    }
  }
  for (const key of BOOLEAN_KEYS) {
    if (typeof saved[key] === 'boolean') {
      next[key] = saved[key]
    }
  }
  return next as SettingsPreferences
}

// 저장한 글자를 읽어 기본값 위에 덮어써요. 모르는 값이나 빠진 값은 기본값을 써요.
function read(): SettingsPreferences {
  const store = storage()
  if (store === null) return DEFAULT_SETTINGS_PREFERENCES
  try {
    const saved: unknown = JSON.parse(store.getItem(STORAGE_KEY) ?? 'null')
    if (!isRecord(saved)) return DEFAULT_SETTINGS_PREFERENCES
    const preferences = clean(saved)
    explicitLanguage = saved.language === preferences.language
    return preferences
  } catch {
    return DEFAULT_SETTINGS_PREFERENCES
  }
}

let explicitLanguage = false
let current = read()

export function selectedLanguage(): SettingsLanguage | undefined {
  return explicitLanguage ? current.language : undefined
}
const listeners = new Set<() => void>()

function emit() {
  listeners.forEach(listener => listener())
}

function subscribe(listener: () => void) {
  listeners.add(listener)
  return () => {
    listeners.delete(listener)
  }
}

// useSyncExternalStore는 이 함수가 돌려준 값이 바뀌면 화면을 다시 그려요.
function snapshot(): SettingsPreferences {
  return current
}

export function getSettingsPreferences(): SettingsPreferences {
  return current
}

let languageRequest = 0

// 한 칸만 바꿔 저장하고, 이 값을 쓰는 화면들에게 알려요.
export function updatePreference<K extends keyof SettingsPreferences>(key: K, value: SettingsPreferences[K]) {
  if (key === 'language') {
    const request = ++languageRequest
    const pending = loadLanguage(value as SettingsLanguage)
    if (pending) return pending.then(() => {
      if (request === languageRequest) commitPreference(key, value)
    }, () => {
      if (request !== languageRequest) return
      const messages = { ko: '번역을 불러오지 못했습니다.', en: 'Translation unavailable.', ja: '翻訳を読み込めませんでした。' }
      const browser = globalThis as { alert?: (message: string) => void }
      browser.alert?.(messages[current.language])
    })
  }
  commitPreference(key, value)
}

function commitPreference<K extends keyof SettingsPreferences>(key: K, value: SettingsPreferences[K]) {
  if (current[key] === value && (key !== 'language' || explicitLanguage)) return
  if (key === 'language') explicitLanguage = true
  current = { ...current, [key]: value }
  try {
    storage()?.setItem(STORAGE_KEY, JSON.stringify({ ...current, language: selectedLanguage() }))
  } catch {
    // 저장 공간이 가득 찼거나 브라우저가 막아도 화면의 선택은 그대로 유지해요.
  }
  emit()
}

// 설정 화면 부품이 쓰는 고리예요. 값과 "한 칸 바꾸기" 함수를 함께 돌려줘요.
export function useSettingsPreferences() {
  const preferences = useSyncExternalStore(subscribe, snapshot, snapshot)
  const update = useCallback(
    <K extends keyof SettingsPreferences>(key: K, value: SettingsPreferences[K]) => updatePreference(key, value),
    [],
  )
  return { preferences, update }
}

// 자동 테스트가 다음 검사를 위해 처음 값으로 되돌릴 때 써요.
export function resetSettingsPreferencesForTest() {
  languageRequest++
  explicitLanguage = false
  current = DEFAULT_SETTINGS_PREFERENCES
  try {
    storage()?.removeItem(STORAGE_KEY)
  } catch {
    // 저장소를 쓸 수 없어도 메모리의 값은 이미 되돌렸어요.
  }
  emit()
}
