const NINE_HOURS = 9 * 60 * 60 * 1000
const ONE_DAY = 24 * 60 * 60 * 1000

function pad(n: number) {
  return String(n).padStart(2, '0')
}

export function seoulParts(now: Date) {
  const shifted = new Date(now.getTime() + NINE_HOURS)
  return {
    date: `${shifted.getUTCFullYear()}-${pad(shifted.getUTCMonth() + 1)}-${pad(shifted.getUTCDate())}`,
    hour: shifted.getUTCHours(),
    minute: shifted.getUTCMinutes(),
  }
}

export function seoulToday(now: Date) {
  return seoulParts(now).date
}

export function seoulTodayNow() {
  return seoulToday(new Date())
}

export function daysBetween(from: string, to: string) {
  return Math.round((dayNumber(to) - dayNumber(from)) / ONE_DAY)
}

function dayNumber(key: string) {
  const [y, m, d] = key.split('-').map(Number)
  return Date.UTC(y, m - 1, d)
}

export function msUntilSeoulMidnight(now: Date) {
  return ONE_DAY - ((now.getTime() + NINE_HOURS) % ONE_DAY)
}
