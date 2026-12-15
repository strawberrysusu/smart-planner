import type { TimeZoneId } from '../../settingsPreferences'
import { SUGGESTED_WALK_EVENT } from '../data/seedEvents'
import { displayEventInZone, storageDateForWalk } from './calendarTimeZone'

export function suggestedWalk(date: string, zone: TimeZoneId) {
  return displayEventInZone({ ...SUGGESTED_WALK_EVENT, id: 'suggestion', date: storageDateForWalk(date, zone) }, zone)
}
