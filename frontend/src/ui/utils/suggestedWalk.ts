import type { TimeZoneId } from '../../settingsPreferences'
import { SUGGESTED_WALK_EVENT } from '../data/seedEvents'
import { displayEventInZone, storageDateForWalk } from './calendarTimeZone'
import { timeToMinutes } from './calendarUtils'

export function suggestedWalk(date: string, zone: TimeZoneId) {
  return displayEventInZone({ ...SUGGESTED_WALK_EVENT, id: 'suggestion', date: storageDateForWalk(date, zone) }, zone)
}

// 서울 15:30은 다른 시간대에서 새벽이나 밤일 수 있다. 07:00~21:00에 드는 경우만 권한다.
export function walkInDaytime(walk: ReturnType<typeof suggestedWalk>) {
  return timeToMinutes(walk.startTime) >= 420 && timeToMinutes(walk.endTime) <= 1260
}
