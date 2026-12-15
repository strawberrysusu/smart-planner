import { PRESETS } from './presets.ts'
import { SERVER } from './server.ts'
import { TEXTS } from './texts.ts'
import type { Translation } from '../i18n.ts'

export function project(language: 'en' | 'ja') {
  const column = language === 'en' ? 0 : 1
  const select = (table: Record<string, Translation>) => Object.fromEntries(
    Object.entries(table).map(([key, row]) => [key, row[column]]),
  )
  return { TEXTS: select(TEXTS), SERVER: select(SERVER), PRESETS: select(PRESETS) }
}
