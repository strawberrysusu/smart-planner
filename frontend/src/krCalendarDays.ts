// 이 파일 한눈에 보기: krCalendarDays.ts
// 달력에서 날짜 하나를 주말이나 공휴일로 표시할지 계산해요. 현재 월·주·모바일 보기와 작은 달력,
// 기존 MonthGrid 가 이 결과를 써요. 예를 들어 공휴일 표시를 꺼도 일요일은 계속 주말로 표시해요.
// 주말은 날짜로 직접 계산하고 공휴일 이름은 krHolidayData.ts 의 표에서 찾아요.

// import 로 다른 파일의 날짜별 공휴일 찾기 함수를 가져와요.
import { koreanHolidayOn } from './krHolidayData.ts'

// KoreanDay 는 결과 한 건의 모양이에요. boolean 은 참·거짓, string | null 은 글자 또는 값 없음이에요.
export type KoreanDay = { isWeekend: boolean; holiday: string | null; isRed: boolean }

// showHolidays 를 생략하면 true 가 기본이에요. 예를 들어 입력은 "2026-12-12"처럼 날짜만 써요.
// 입력은 시각이 아니라 달력에 적힌 YYYY-MM-DD. UTC 자정을 좌표로만 사용하므로
// 기기 시간대나 서머타임이 달라도 같은 칸의 요일을 얻는다. 잘못된 입력은 표시하지 않는다.
export function getKoreanDay(iso: string, showHolidays = true): KoreanDay {
  // / 사이의 정규식으로 숫자 네 자리, 두 자리, 두 자리와 붙임표의 위치까지 확인해요.
  if (iso.length === 10 && /^\d{4}-\d{2}-\d{2}$/.test(iso)) {
    // Z 는 UTC(세계 기준 시각)를 뜻해요. 같은 날짜를 같은 요일로 계산하기 위한 기준점이에요.
    const date = new Date(`${iso}T00:00:00Z`)
    // 2월 30일처럼 다음 달로 자동 보정된 날짜도 제외한다.
    if (Number.isFinite(date.getTime()) && date.toISOString().slice(0, 10) === iso) {
      // 일요일은 0, 토요일은 6이에요. || 는 두 조건 중 하나라도 맞으면 참이에요.
      const weekday = date.getUTCDay()
      const isWeekend = weekday === 0 || weekday === 6
      // 설정이 켜졌을 때만 이름을 찾아요. 주말이거나 이름이 있다면 빨간 날짜라는 뜻의 isRed 를 켜요.
      const holiday = showHolidays ? koreanHolidayOn(iso) : null
      return { isWeekend, holiday, isRed: isWeekend || holiday !== null }
    }
  }
  // 잘못된 날짜라도 세 칸을 모두 채워 돌려줘요. 호출한 화면이 없는 정보를 읽다가 멈추지 않게 해요.
  return { isWeekend: false, holiday: null, isRed: false }
}
