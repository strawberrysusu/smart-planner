import { useCallback, useSyncExternalStore } from 'react'
import type { WeekStartDay } from './weekStart.ts'
export type { WeekStartDay } from './weekStart.ts'
import { loadLanguage } from './languagePacks.ts'
import { alertDialog } from './ui/confirmDialog.ts'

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

// 저장된 언어가 없는 첫 방문에만 브라우저의 기본 언어를 따른다. 공휴일과 시간대는 별도 설정이다.
const browser = browserWindow()?.navigator
const browserLocale = browser?.language || browser?.languages?.[0]
export const DEFAULT_SETTINGS_PREFERENCES: SettingsPreferences = {
  language: /^ja(?:-|$)/i.test(browserLocale ?? '') ? 'ja' : 'ko',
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

const STORAGE_KEY = 'smart-planner:settings:v1'

function storage(): Storage | null {
  try {
    return (globalThis as { window?: { localStorage: Storage } }).window?.localStorage ?? null
  } catch {
    return null
  }
}

function isRecord(value: unknown): value is Record<string, unknown> {
  return typeof value === 'object' && value !== null && !Array.isArray(value)
}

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

function snapshot(): SettingsPreferences {
  return current
}

export function getSettingsPreferences(): SettingsPreferences {
  return current
}

export const TEXT_SIZE_PERCENT: Record<TextSize, number> = {
  small: 100,
  medium: 112.5,
  large: 125,
  xlarge: 150,
}

export type ResolvedAppearance = 'light' | 'dark'

export function resolveAppearance(appearance: AppearanceMode, systemDark: boolean): ResolvedAppearance {
  if (appearance === 'system') return systemDark ? 'dark' : 'light'
  return appearance
}

const DARK_MEDIA_QUERY = '(prefers-color-scheme: dark)'

type MediaQuery = {
  matches: boolean
  addEventListener?: (type: string, listener: () => void) => void
  addListener?: (listener: () => void) => void
}
type BrowserWindow = {
  matchMedia?: (query: string) => MediaQuery
  navigator?: { language?: string; languages?: readonly string[] }
}
type RootElement = {
  dataset: Record<string, string | undefined>
  style: { fontSize: string; colorScheme: string }
  classList: { toggle: (token: string, force?: boolean) => void }
}
type BrowserDocument = { documentElement: RootElement | null }

function browserWindow() {
  return (globalThis as { window?: BrowserWindow }).window
}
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

export function useResolvedAppearance(): ResolvedAppearance {
  const { preferences } = useSettingsPreferences()
  const deviceDark = useSystemPrefersDark()
  return resolveAppearance(preferences.appearance, deviceDark)
}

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
  }
}

applyAccessibilityPreferences(current)
watchSystemDark()

let languageRequest = 0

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
  }
  applyAccessibilityPreferences(current)
  emit()
}

export function useSettingsPreferences() {
  const preferences = useSyncExternalStore(subscribe, snapshot, snapshot)
  const update = useCallback(
    <K extends keyof SettingsPreferences>(key: K, value: SettingsPreferences[K]) => updatePreference(key, value),
    [],
  )
  return { preferences, update }
}

export function resetSettingsPreferencesForTest() {
  languageRequest++
  explicitLanguage = false
  current = DEFAULT_SETTINGS_PREFERENCES
  try {
    storage()?.removeItem(STORAGE_KEY)
  } catch {
  }
  applyAccessibilityPreferences(current)
  emit()
}
