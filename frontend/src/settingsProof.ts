const browser = (globalThis as { window?: EventTarget & { Event: typeof Event; document?: EventTarget } }).window
let grant: { token: string; until: number; timer: ReturnType<typeof setTimeout> } | undefined

export function clearSettingsProof() {
  if (grant) clearTimeout(grant.timer)
  grant = undefined
}

export function expireSettingsProof() {
  if (!grant) return
  clearSettingsProof()
  if (browser) browser.dispatchEvent(new browser.Event('settings-proof-expired'))
}

export function settingsRemaining() {
  return grant ? Math.max(0, grant.until - Date.now()) : 0
}

export function hasSettingsProof() {
  return settingsRemaining() > 0
}

export function saveSettingsProof(token: string, ttlMs: number) {
  clearSettingsProof()
  if (!token || !Number.isFinite(ttlMs) || ttlMs <= 0) return
  const ttl = Math.min(ttlMs, 600000)
  grant = { token, until: Date.now() + ttl, timer: setTimeout(expireSettingsProof, ttl) }
}

export function settingsHeader(path: string, method: string) {
  if (!grant) return
  if (!hasSettingsProof()) return expireSettingsProof()
  if (/^\/api\/settings(?:[/?]|$)/.test(path)
    || (method === 'DELETE' && path === '/api/account')
    || (method === 'POST' && /^\/api\/auth\/google\/(link(\/confirm)?|pair|unpair)$/.test(path))) {
    return grant.token
  }
}

if (browser?.addEventListener) {
  browser.addEventListener('pagehide', expireSettingsProof)
  const check = () => { if (!hasSettingsProof()) expireSettingsProof() }
  browser.addEventListener('focus', check)
  browser.document?.addEventListener('visibilitychange', check)
}
