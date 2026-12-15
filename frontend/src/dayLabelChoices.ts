import type { DayLabel, Label, MonthData } from './types.ts'

// 기타는 계정 라벨 20개를 소모하지 않아요. 예전 설정에서 만든 기타도 한 버튼으로 보여 주되,
// 저장·해제할 때 비교할 원래 번호는 서버에서 받은 MonthData에 그대로 남겨요.
export const OTHER_ID = -1
export type DayCustomization = { customName: string; customColor: string }

// 그 날짜에 붙은 라벨 번호 모두. 맨 앞이 대표 라벨이에요.
export function dayLabelIds(day?: Pick<DayLabel, 'labelId' | 'extraLabelIds'>): number[] {
  return day ? [day.labelId, ...(day.extraLabelIds ?? [])] : []
}

// 이미 있으면 빼고 없으면 맨 뒤에 더해요. 기타는 날짜 기록에 이름이 함께 적혀 늘 대표 자리에 둬요.
export function toggleLabel<T extends number | string>(ids: T[], id: T): T[] {
  if (ids.includes(id)) return ids.filter(each => each !== id)
  return Number(id) === OTHER_ID ? [id, ...ids] : [...ids, id]
}

export function calendarLabels(month: Pick<MonthData, 'labels' | 'dayLabels'> | null) {
  const labels = month?.labels ?? []
  const old = labels.find(l => l.name === '기타')
  const other: Label = { id: OTHER_ID, name: '기타', color: old?.color ?? 'gray' }
  return {
    // 일반 라벨은 설정 순서를 유지하고, 기존 기타도 마지막 한 칸으로 모아요.
    labels: [...labels.filter(l => l.name !== '기타'), other],
    dayLabels: (month?.dayLabels ?? []).map(d => old && d.labelId === old.id ? { ...d, labelId: OTHER_ID } : d),
  }
}

export function dayLabelChange(date: string, current: DayLabel | undefined, labelId: number | null, other?: DayCustomization, extras?: number[]) {
  const path = `/api/day-labels/${date}`
  const previousCustomRevision = current?.customRevision
  const seen = current?.extraLabelIds ?? []
  // 상세 패널에서 같은 라벨을 누르거나 '기타 해제'를 선택한 경우예요. 이름이나 색상만 바꾸면 PUT입니다.
  if (labelId === null) {
    if (!current) throw new Error('해제할 라벨이 없습니다.')
    const query = new URLSearchParams({ labelId: String(current.labelId) })
    if (seen.length) query.set('extraLabelIds', seen.join(','))
    if (previousCustomRevision) query.set('previousCustomRevision', previousCustomRevision)
    return { method: 'DELETE' as const, path: `${path}?${query}` }
  }
  return {
    method: 'PUT' as const, path,
    body: { labelId: other ? OTHER_ID : labelId, previousLabelId: current?.labelId ?? 0, previousCustomRevision, ...other,
      ...(extras && { extraLabelIds: extras, previousExtraLabelIds: seen }) },
  }
}
