import type { GoogleRow } from './googleCalendar.ts'
import { MAX_ICS_BYTES, MAX_ICS_EVENTS } from './ics.ts'

// 같은 가져오기 API를 쓰므로 건수뿐 아니라 메모와 주소를 포함한 JSON의 UTF-8 크기도 맞춘다.
export function googleImportBatches(rows: GoogleRow[], reminders: boolean) {
  const batches: GoogleRow[][] = []
  const encoder = new TextEncoder()
  let batch: GoogleRow[] = []
  let bytes = 2
  for (const row of rows) {
    const item = { ...row }
    if (!reminders) delete item.remindMinutes
    const size = encoder.encode(JSON.stringify(item)).length
    if (batch.length >= MAX_ICS_EVENTS || bytes + size + 1 > MAX_ICS_BYTES) {
      batches.push(batch)
      batch = []
      bytes = 2
    }
    bytes += size + (batch.length ? 1 : 0)
    batch.push(item)
  }
  if (batch.length) batches.push(batch)
  return batches
}
