// 구버전 서버에서 필드가 빠진 경우에만 시간으로 추정한다.
export function isAllDaySchedule(row: { allDay?: boolean | null; startTime: string; endTime: string | null }) {
  return row.allDay ?? (row.startTime === '00:00' && row.endTime === '23:59')
}
