import type { DayLabel, Label, MonthData } from './types.ts'
import { tr } from './i18n.ts'

export const OTHER_ID = -1
export type DayCustomization = { customName: string; customColor: string }

export function calendarLabels(month: Pick<MonthData, 'labels' | 'dayLabels'> | null) {
  const labels = month?.labels ?? []
  const others = labels.filter(l => l.name === '기타')
  const otherIds = new Set(others.map(l => l.id))
  const normalizeLabelId = (id: number) => otherIds.has(id) ? OTHER_ID : id
  const other: Label = { id: OTHER_ID, name: '기타', color: others[0]?.color ?? 'gray' }
  return {
    labels: [...labels.filter(l => l.name !== '기타'), other],
    normalizeLabelId,
    dayLabels: (month?.dayLabels ?? []).map(d => {
      const labelId = normalizeLabelId(d.labelId)
      return labelId === d.labelId ? d : { ...d, labelId }
    }),
  }
}

export function dayLabelChange(date: string, current: DayLabel | undefined, labelId: number | null, other?: DayCustomization) {
  const path = `/api/day-labels/${date}`
  const previousCustomRevision = current?.customRevision
  if (labelId === null) {
    if (!current) throw new Error(tr('해제할 라벨이 없습니다.'))
    const query = new URLSearchParams({ labelId: String(current.labelId) })
    if (previousCustomRevision) query.set('previousCustomRevision', previousCustomRevision)
    return { method: 'DELETE' as const, path: `${path}?${query}` }
  }
  return {
    method: 'PUT' as const, path,
    body: { labelId: other ? OTHER_ID : labelId, previousLabelId: current?.labelId ?? 0, previousCustomRevision, ...other },
  }
}
