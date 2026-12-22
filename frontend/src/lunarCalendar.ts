import type { SettingsLanguage } from './settingsPreferences.ts'

export type LunarDate = {
  month: number
  day: number
  leap: boolean
  label: string
  fullLabel: string
}

let formatter: Intl.DateTimeFormat | null | undefined
const cache = new Map<string, LunarDate | null>()

function koreanLunarCalendar(): Intl.DateTimeFormat | null {
  if (formatter !== undefined) return formatter
  formatter = null
  // 한국 음력(dangi)은 중국 음력과 초하루가 하루 어긋나는 달이 있다. 지원하지 않는 환경에서만 중국 음력을 쓴다.
  for (const calendar of ['dangi', 'chinese']) {
    try {
      const created = new Intl.DateTimeFormat(`ko-KR-u-ca-${calendar}`, {
        month: 'long',
        day: 'numeric',
        timeZone: 'UTC',
      })
      if (created.resolvedOptions().calendar === calendar) {
        formatter = created
        break
      }
    } catch {
    }
  }
  return formatter
}

export function lunarDateFor(iso: string): LunarDate | null {
  if (!/^\d{4}-\d{2}-\d{2}$/.test(iso)) return null
  if (cache.has(iso)) return cache.get(iso) ?? null

  let result: LunarDate | null = null
  const date = new Date(`${iso}T00:00:00Z`)
  const calendar = koreanLunarCalendar()
  if (calendar !== null && Number.isFinite(date.getTime()) && date.toISOString().slice(0, 10) === iso) {
    try {
      const parts = calendar.formatToParts(date)
      const monthText = parts.find((part) => part.type === 'month')?.value ?? ''
      const dayText = parts.find((part) => part.type === 'day')?.value ?? ''
      const month = Number(monthText.match(/\d+/)?.[0])
      const day = Number(dayText.match(/\d+/)?.[0])
      if (Number.isInteger(month) && month >= 1 && month <= 12 && Number.isInteger(day) && day >= 1 && day <= 30) {
        const leap = /윤|bis/i.test(monthText)
        const monthLabel = `${leap ? '윤' : ''}${month}`
        result = {
          month,
          day,
          leap,
          label: `${monthLabel}.${day}`,
          fullLabel: `음력 ${monthLabel}월 ${day}일`,
        }
      }
    } catch {
    }
  }

  cache.set(iso, result)
  return result
}

export function lunarLabel(iso: string): string | null {
  const lunar = lunarDateFor(iso)
  return lunar === null ? null : `음 ${lunar.label}`
}

export function resetLunarCacheForTest() {
  cache.clear()
  formatter = undefined
}

export function lunarDisplay(iso: string, language: SettingsLanguage) {
  const lunar = lunarDateFor(iso)
  if (!lunar) return null
  const { month, day, leap } = lunar
  const festival = !leap && ['1.1', '4.8', '8.15'].includes(lunar.label)
  const mark = festival ? 'festival' : day === 1 ? 'new' : day === 15 ? 'full' : null
  const prefix = leap ? { ko: '윤', en: 'L', ja: '閏' }[language] : ''
  const fullLabel = language === 'en' ? `Lunar ${leap ? 'leap ' : ''}month ${month}, day ${day}`
    : language === 'ja' ? `旧暦${prefix}${month}月${day}日` : lunar.fullLabel
  return { label: `${prefix}${month}.${day}`, fullLabel, mark } as const
}
