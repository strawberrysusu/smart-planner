// 이 파일 한눈에 보기: krCalendarDays.ts
// 예전 이름(getKoreanDay)을 쓰는 화면과 테스트를 위해 남겨 둔 연결 파일이에요.
// 실제 계산은 holidayStore.ts 가 해요. 서버가 접속 IP 의 나라를 알려 주면 그 나라 공휴일을 쓰고,
// 서버 답을 아직 못 받았을 때만 예전 한국 표(krHolidayData.ts)를 써요.
//
// 새 코드는 holidayStore.ts 의 getCalendarDay 를 바로 불러 주세요.

export { getCalendarDay as getKoreanDay } from './holidayStore.ts'
export type { CalendarDay as KoreanDay } from './holidayStore.ts'
