export type RecoveryMissionOption = {
  id: string
  title: string
  minutes: number
  spoons: number
}

export const CUSTOM_RECOVERY_MINUTES = 15
export const CUSTOM_RECOVERY_SPOONS = -1
export const MAX_CUSTOM_RECOVERY_MISSIONS = 10

export function recoveryMissionsFrom(value: unknown): RecoveryMissionOption[] {
  if (!Array.isArray(value)) return []
  return value.flatMap(entry => {
    if (!entry || typeof entry !== 'object') return []
    const { id, title, minutes, spoons } = entry as Record<string, unknown>
    if (typeof id !== 'string' || typeof title !== 'string' || !title.trim()) return []
    return [{
      id,
      title: title.trim(),
      minutes: typeof minutes === 'number' && Number.isFinite(minutes) && minutes > 0 ? minutes : CUSTOM_RECOVERY_MINUTES,
      spoons: typeof spoons === 'number' && Number.isFinite(spoons) ? spoons : CUSTOM_RECOVERY_SPOONS,
    }]
  })
}
