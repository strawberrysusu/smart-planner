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
import type { WeekStartDay } from './weekStart.ts'
export type { WeekStartDay } from './weekStart.ts'
import { loadLanguage } from './languagePacks.ts'
import { alertDialog } from './ui/confirmDialog.ts'

// 고를 수 있는 값의 이름표들이에요. 화면에서 잘못된 글자가 들어오지 않게 type으로 좁혀 둬요.
export type SettingsLanguage = 'ko' | 'en' | 'ja'
export type PublicHolidayCountry = 'KR' | 'JP' | 'US'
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
  showPracticeScript: boolean
  winterBackground: boolean
  photoShade: number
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
  showPracticeScript: false,
  winterBackground: true,
  photoShade: 60,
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
  'showPracticeScript',
  'winterBackground',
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
  const shade = saved.photoShade
  if (typeof shade === 'number' && shade >= 0 && shade <= 100) next.photoShade = shade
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

// ---------- 접근성 설정을 실제 화면에 적용하기 ----------
// 글자 크기는 문서 맨 바깥(html)의 기준 글자 크기를 바꿔요. Tailwind의 rem 글자와
// rem으로 적어 둔 CSS 글자가 모두 이 값을 기준으로 커지거나 작아져요.
export const TEXT_SIZE_PERCENT: Record<TextSize, number> = {
  small: 100,
  medium: 112.5,
  large: 125,
  xlarge: 150,
}

export type ResolvedAppearance = 'light' | 'dark'

// appearance가 'system'이면 기기의 다크 모드 설정을 따르고, 아니면 고른 모드를 써요.
export function resolveAppearance(appearance: AppearanceMode, systemDark: boolean): ResolvedAppearance {
  if (appearance === 'system') return systemDark ? 'dark' : 'light'
  return appearance
}

const DARK_MEDIA_QUERY = '(prefers-color-scheme: dark)'

// 이 파일은 Node 테스트에서도 불러와요. 그래서 DOM 타입을 쓰지 않고, 브라우저가 있을 때만
// 필요한 모양만 골라 읽어요. happy-dom 같은 테스트 환경도 같은 모양을 갖고 있어요.
type MediaQuery = {
  matches: boolean
  addEventListener?: (type: string, listener: () => void) => void
  addListener?: (listener: () => void) => void
}
type BrowserWindow = { matchMedia?: (query: string) => MediaQuery }
type RootElement = {
  dataset: Record<string, string | undefined>
  style: { fontSize: string; colorScheme: string }
  classList: { toggle: (token: string, force?: boolean) => void }
}
type BrowserDocument = { documentElement: RootElement | null }

const browserWindow = () => (globalThis as { window?: BrowserWindow }).window
const browserDocument = () => (globalThis as { document?: BrowserDocument }).document

function prefersDarkNow(): boolean {
  const win = browserWindow()
  if (!win || typeof win.matchMedia !== 'function') return false
  try {
    return win.matchMedia(DARK_MEDIA_QUERY).matches
  } catch {
    return false
  }
}

let systemDark = prefersDarkNow()
const systemListeners = new Set<() => void>()

function setSystemDark(next: boolean) {
  if (systemDark === next) return
  systemDark = next
  systemListeners.forEach(listener => listener())
  applyAccessibilityPreferences()
}

function subscribeSystemDark(listener: () => void) {
  systemListeners.add(listener)
  return () => {
    systemListeners.delete(listener)
  }
}

function snapshotSystemDark() {
  return systemDark
}

export function useSystemPrefersDark() {
  return useSyncExternalStore(subscribeSystemDark, snapshotSystemDark, () => false)
}

// 설정 화면이나 앱 어디서든 지금 화면이 어두운 모드인지 읽을 때 써요.
export function useResolvedAppearance(): ResolvedAppearance {
  const { preferences } = useSettingsPreferences()
  const deviceDark = useSystemPrefersDark()
  return resolveAppearance(preferences.appearance, deviceDark)
}

// html에 dark 클래스와 글자 크기 표시를 붙여요. 설정 화면의 미리보기뿐 아니라
// 로그인 화면과 달력 화면에도 같은 값이 적용돼요.
export function applyAccessibilityPreferences(preferences: SettingsPreferences = current) {
  const doc = browserDocument()
  const root = doc?.documentElement
  if (!root) return
  const dark = resolveAppearance(preferences.appearance, systemDark) === 'dark'
  root.dataset.textSize = preferences.textSize
  root.dataset.appearance = dark ? 'dark' : 'light'
  root.style.fontSize = `${TEXT_SIZE_PERCENT[preferences.textSize]}%`
  root.classList.toggle('dark', dark)
  root.style.colorScheme = dark ? 'dark' : 'light'
}

// 기기 설정이 바뀌면 '기기 설정 사용'을 고른 사람의 화면도 바로 따라 바뀌게 해요.
let watchingSystemDark = false
function watchSystemDark() {
  const win = browserWindow()
  if (watchingSystemDark || !win || typeof win.matchMedia !== 'function') return
  watchingSystemDark = true
  try {
    const media = win.matchMedia(DARK_MEDIA_QUERY)
    const onChange = () => setSystemDark(media.matches)
    if (typeof media.addEventListener === 'function') media.addEventListener('change', onChange)
    else if (typeof media.addListener === 'function') media.addListener(onChange)
  } catch {
    // 기기 설정을 감지하지 못해도 한 번 적용한 값은 그대로 쓸 수 있어요.
  }
}

applyAccessibilityPreferences(current)
watchSystemDark()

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
      void alertDialog(messages[current.language])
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
  applyAccessibilityPreferences(current)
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
  applyAccessibilityPreferences(current)
  emit()
}
