import type { openSync } from 'fontkit'

export function scan(file: string, source: string, aliases?: Iterable<string>): {
  names: Set<string>; sites: number; dynamic: number
}
export function audit(fontPath?: string): {
  files: number; sites: number; dynamic: number; listed: number
  names: string[]; missing: string[]; unlisted: string[]
}
export function shapes(font: ReturnType<typeof openSync>, name: string): boolean
