// 이 파일 한눈에 보기: lunarCalendar.ts
// 설정의 '음력 달력'을 켜면 양력 날짜 아래에 음력 날짜를 함께 보여 줘요.
// 예를 들어 2026-12-15는 음력 11월 7일이라 '음 11.7'로 표시해요.
//
// 브라우저의 Intl 이 제공하는 중국력 계산(ca-chinese)을 한국어 표기로 읽어요.
// 음력 달력은 양력처럼 규칙만으로 계산할 수 없어서 이런 표준 달력 계산을 빌려 써요.
// 아주 오래된 브라우저처럼 계산을 지원하지 않으면 null 을 돌려주고 화면에는 아무것도 덧붙이지 않아요.

import type { SettingsLanguage } from './settingsPreferences.ts'

export type LunarDate = {
  month: number
  day: number
  /** 윤달이면 true예요. 예를 들어 2025-07-25는 윤6월 1일이에요. */
  leap: boolean
  /** 달력 칸에 넣기 좋은 짧은 표기예요. 예: '11.7', '윤6.1' */
  label: string
  /** 화면 읽기 도구와 도움말에 쓰는 자세한 표기예요. 예: '음력 11월 7일' */
  fullLabel: string
}

let formatter: Intl.DateTimeFormat | null | undefined
const cache = new Map<string, LunarDate | null>()

function chineseCalendar(): Intl.DateTimeFormat | null {
  if (formatter !== undefined) return formatter
  try {
    const created = new Intl.DateTimeFormat('ko-KR-u-ca-chinese', {
      month: 'long',
      day: 'numeric',
      timeZone: 'UTC',
    })
    // 음력 계산을 모르는 브라우저가 양력으로 조용히 대신하지 않게 실제 달력을 확인해요.
    formatter = created.resolvedOptions().calendar === 'chinese' ? created : null
  } catch {
    formatter = null
  }
  return formatter
}

// "2026-12-15"처럼 양력 날짜 글자를 받아 음력 날짜로 바꿔요.
// 형식이 틀리거나 브라우저가 음력 계산을 지원하지 않으면 null 이에요.
export function lunarDateFor(iso: string): LunarDate | null {
  if (!/^\d{4}-\d{2}-\d{2}$/.test(iso)) return null
  if (cache.has(iso)) return cache.get(iso) ?? null

  let result: LunarDate | null = null
  const date = new Date(`${iso}T00:00:00Z`)
  const calendar = chineseCalendar()
  // 2월 30일처럼 다른 날짜로 자동 보정된 값은 음력으로 바꾸지 않아요.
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
      // 계산할 수 없는 날짜는 양력만 보여 줘요.
    }
  }

  cache.set(iso, result)
  return result
}

// 화면에 바로 넣는 짧은 문구예요. 예: '음 11.7'
export function lunarLabel(iso: string): string | null {
  const lunar = lunarDateFor(iso)
  return lunar === null ? null : `음 ${lunar.label}`
}

// 테스트가 계산 결과를 새로 읽게 할 때 써요. (음력은 날짜마다 변하지 않아 캐시를 비우지 않아도 되지만,
// 브라우저 기능을 흉내 내는 테스트가 섞이지 않게 해 둬요.)
export function resetLunarCacheForTest() {
  cache.clear()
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
