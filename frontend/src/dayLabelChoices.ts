import type { DayLabel, Label, MonthData } from './types.ts'
import { tr } from './i18n.ts'

// 기타는 계정 라벨 20개를 소모하지 않아요. 예전 설정에서 만든 기타도 한 버튼으로 보여 주되,
// 저장·해제할 때 비교할 원래 번호는 서버에서 받은 MonthData에 그대로 남겨요.
export const OTHER_ID = -1
export type DayCustomization = { customName: string; customColor: string }

export function calendarLabels(month: Pick<MonthData, 'labels' | 'dayLabels'> | null) {
  const labels = month?.labels ?? []
  const others = labels.filter(l => l.name === '기타')
  const otherIds = new Set(others.map(l => l.id))
  const normalizeLabelId = (id: number) => otherIds.has(id) ? OTHER_ID : id
  const other: Label = { id: OTHER_ID, name: '기타', color: others[0]?.color ?? 'gray' }
  return {
    // 일반 라벨은 설정 순서를 유지하고, 기존 기타도 마지막 한 칸으로 모아요.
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
  // 상세 패널에서 같은 라벨을 누르거나 '기타 해제'를 선택한 경우예요. 이름이나 색상만 바꾸면 PUT입니다.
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
