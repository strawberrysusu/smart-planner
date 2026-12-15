import { api } from '../api'
import { tr } from '../i18n'
import type { Schedule } from '../types'
import type { DayCustomization } from '../dayLabelChoices'

export type OccurrenceScope = 'THIS' | 'FOLLOWING' | 'ALL'
export type SeriesView = {
  schedule: Schedule; version: string; frequency: string | null; count: number; following: number; originalDate: string
}
export type ScopePrompt = {
  view: SeriesView; deleting: boolean; memoNotice?: string; resolve: (scope: OccurrenceScope | null) => void
}
export const scopeNames = { THIS: '이 일정만', FOLLOWING: '이 일정과 이후 모든 일정', ALL: '반복 전체' } as const

export function memoNotice(schedule: Schedule, notes: string, shared: boolean) {
  if ((schedule.memo ?? '') !== notes) {
    if (!notes) return tr('선택한 일정의 메모를 지워요.')
    return shared ? tr('선택한 일정 중 공개 일정의 새 메모가 팀원에게 보여요.')
      : tr('이전에 공유한 일정도 새 메모는 나만 볼 수 있어요.')
  }
  if (Boolean(schedule.memoShared) !== shared) {
    return shared ? tr('기존 메모는 지금 편집한 한 건만 팀원에게 공개해요.')
      : tr('선택한 일정 모두 메모 공유를 꺼요.')
  }
}

export function selectedLabel(picked: boolean, calendarId?: string, other?: DayCustomization) {
  if (!picked) return undefined
  if (other) return { labelId: -1, customName: other.customName.trim(), customColor: other.customColor }
  const labelId = Number(calendarId)
  return Number.isSafeInteger(labelId) && labelId > 0 ? { labelId } : undefined
}

export async function readSeries(row: Schedule) {
  const result = await api<SeriesView>('GET', `/api/calendar/repeat/${row.id}`)
  if (!result.ok || !result.data) return { error: result.message || tr('요청을 완료하지 못했습니다.') }
  const view = result.data
  if (!view.frequency || view.schedule.id !== row.id || view.schedule.revision !== row.revision) {
    return { error: tr('일정이 바뀌었어요. 다시 불러온 뒤 범위를 확인해 주세요.') }
  }
  return { view }
}
