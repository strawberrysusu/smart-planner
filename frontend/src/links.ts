export function safeExternalUrl(raw: unknown) {
  if (typeof raw !== 'string' || raw.trim() === '') {
    return ''
  }
  try {
    const url = new URL(raw.trim())
    return url.protocol === 'https:' || url.protocol === 'http:' ? url.href : ''
  } catch {
    return ''
  }
}
