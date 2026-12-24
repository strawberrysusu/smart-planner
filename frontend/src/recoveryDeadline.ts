// 서버가 보낸 한국 시각을 기기의 시간대로 바꾸지 않고 표시한다.
export function recoveryDeadline(text: unknown): string | null {
  if (typeof text !== 'string') return null
  const match = /^(\d{4}-\d{2}-\d{2})T(\d{2}:\d{2}(?::\d{2}(?:\.\d{1,9})?)?)$/.exec(text)
  if (!match) return null
  const day = match[1]
  const time = match[2].slice(0, 8)
  const timestamp = Date.parse(day + 'T' + time + 'Z')
  if (!Number.isFinite(timestamp) || !new Date(timestamp).toISOString().startsWith(day + 'T' + time)) return null
  return day + ' ' + time
}
