import { koreanHolidayOn } from './krHolidayData.ts'

export type KoreanDay = { isWeekend: boolean; holiday: string | null; isRed: boolean }

// 입력은 시각이 아니라 달력에 적힌 YYYY-MM-DD. UTC 자정을 좌표로만 사용하므로
// 기기 시간대나 서머타임이 달라도 같은 칸의 요일을 얻는다. 잘못된 입력은 표시하지 않는다.
export function getKoreanDay(iso: string, showHolidays = true): KoreanDay {
  if (iso.length === 10 && /^\d{4}-\d{2}-\d{2}$/.test(iso)) {
    const date = new Date(`${iso}T00:00:00Z`)
    // 2월 30일처럼 다음 달로 자동 보정된 날짜도 제외한다.
    if (Number.isFinite(date.getTime()) && date.toISOString().slice(0, 10) === iso) {
      const weekday = date.getUTCDay()
      const isWeekend = weekday === 0 || weekday === 6
      const holiday = showHolidays ? koreanHolidayOn(iso) : null
      return { isWeekend, holiday, isRed: isWeekend || holiday !== null }
    }
  }
  return { isWeekend: false, holiday: null, isRed: false }
}
