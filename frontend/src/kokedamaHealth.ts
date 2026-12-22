import type { CSSProperties } from 'react'
import { tr } from './i18n'
import type { Growth } from './types'

const labels = { rest: '부족', light: '여유', balanced: '균형', full: '과다', excess: '과다' }
export type KokedamaHealth = { tone: keyof typeof labels }

export function dailyHealth(growth?: Growth): KokedamaHealth | undefined {
  if (!growth) return undefined
  const ratio = growth.activity / growth.target
  return { tone: ratio < .65 ? 'rest' : ratio < .85 ? 'light' : ratio <= 1.15 ? 'balanced' : ratio <= 1.35 ? 'full' : 'excess' }
}

export function healthLabel({ tone }: KokedamaHealth) {
  return tr(labels[tone])
}

export function balanceStyle(growth?: Growth) {
  const ratio = growth ? growth.activity / growth.target : 0
  return {
    '--low': '42.5%',
    '--high': '57.5%',
    '--position': `${Math.min(100, ratio * 50)}%`,
  } as CSSProperties
}
