import { createElement, Fragment, type ReactNode } from 'react'
import { getSettingsPreferences, type SettingsLanguage } from './settingsPreferences.ts'
import { languagePack } from './languagePacks.ts'

export type Translation = readonly [en: string, ja: string]
type Table = 'TEXTS' | 'PRESETS' | 'SERVER'
type Value = string | number | boolean | null | undefined

const ENGLISH_MONTHS = ['Jan', 'Feb', 'Mar', 'Apr', 'May', 'Jun', 'Jul', 'Aug', 'Sep', 'Oct', 'Nov', 'Dec']
const ENGLISH_LONG_MONTHS = ['January', 'February', 'March', 'April', 'May', 'June', 'July', 'August', 'September', 'October', 'November', 'December']
const WEEKDAYS: Record<SettingsLanguage, readonly string[]> = {
  ko: ['일', '월', '화', '수', '목', '금', '토'],
  en: ['Sun', 'Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat'],
  ja: ['日', '月', '火', '水', '木', '金', '土'],
}

export function currentLanguage(): SettingsLanguage {
  return getSettingsPreferences().language
}

export function weekdayLabel(index: number, narrow = false): string {
  const name = WEEKDAYS[currentLanguage()][index]
  return narrow ? name.slice(0, 2) : name
}

export function weekdayLabels(narrow = false): string[] {
  return WEEKDAYS.ko.map((_, index) => weekdayLabel(index, narrow))
}

export function hourOnClock(hour: number): number {
  return hour % 12 === 0 && currentLanguage() !== 'ja' ? 12 : hour % 12
}

function find(name: Table, text: string): string | undefined {
  const language = currentLanguage()
  if (language === 'ko') return text
  const core = text.trim()
  const table = languagePack(language)?.[name]
  if (!table || !Object.hasOwn(table, core)) return undefined
  const start = text.indexOf(core)
  return text.slice(0, start) + table[core] + text.slice(start + core.length)
}

function show(value: Value): string {
  return value === null || value === undefined || typeof value === 'boolean' ? '' : String(value)
}

const SLOT = /\{(\d+)(?::(\w+)|\|([^|}]*)\|([^}]*))?\}/g

function fill(template: string, values: Value[]): string {
  return template.replace(SLOT, (_, index: string, format?: string, one?: string, many?: string) => {
    const value = values[Number(index)]
    if (one !== undefined) return Number(value) === 1 ? one : many ?? ''
    if (format === 'month') return ENGLISH_MONTHS[Number(value) - 1] ?? show(value)
    if (format === 'longMonth') return ENGLISH_LONG_MONTHS[Number(value) - 1] ?? show(value)
    if (format === 'text') return trServer(show(value))
    if (format === 'list') return show(value).split(', ').map(trServer).join(currentLanguage() === 'ja' ? '、' : ', ')
    return show(value)
  })
}

export function tr(text: string, ...values: Value[]): string {
  return fill((find('TEXTS', text) ?? text).replace(/##.*$/, ''), values)
}

export function inAllLanguages(text: string): string[] {
  return text === '20분 리프레시 산책' ? [text, '20-min refresh walk', '20分のリフレッシュ散歩'] : [text]
}

export function trRich(text: string, ...nodes: ReactNode[]): ReactNode {
  const parts = (find('TEXTS', text) ?? text).split(/\{(\d+)\}/)
  return createElement(Fragment, null, ...parts.map((part, i) => (i % 2 === 0 ? part : nodes[Number(part)])))
}

export function trPreset(name: string): string {
  return find('PRESETS', name) ?? name
}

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

function patterns(): Pattern[] {
  const server = languagePack(currentLanguage())?.SERVER
  if (!server) return []
  cachedPatterns ??= Object.keys(server)
    .filter((key) => /\{\d+\}/.test(key))
    .sort((a, b) => b.replace(/\{\d+\}/g, '').length - a.replace(/\{\d+\}/g, '').length)
    .map((key) => {
      const slots: number[] = []
      // 단위 앞의 값은 숫자다. 아무 글자나 받으면 앞 문장의 일부까지 값으로 먹어 문장이 반만 번역된다.
      const source = key.split(/\{(\d+)\}/).map((part, i, parts) => {
        if (i % 2 === 0) return part.replace(/[.*+?^${}()|[\]\\]/g, '\\$&')
        slots.push(Number(part))
        return /^[분일월개자건]/.test(parts[i + 1]) ? '(\\d+)' : '(.+?)'
      }).join('')
      return { key, shape: new RegExp(`^${source}$`, 's'), slots }
    })
  return cachedPatterns
}
