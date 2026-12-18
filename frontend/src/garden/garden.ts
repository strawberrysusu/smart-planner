import { addDays } from '../dates.ts'

export const groups = {
  color: ['이끼 색', 'Moss', '苔の色'],
  knot: ['매듭', 'Knots', '結び目'],
  glasses: ['안경', 'Glasses', '眼鏡'],
  base: ['받침', 'Bases', '器'],
  decor: ['장식', 'Decor', '飾り'],
  friend: ['친구', 'Friends', '仲間'],
}
type Slot = keyof typeof groups
export const catalog = [
  ['fern', 'color', 0, '초록', 'Fern', '緑'],
  ['lime', 'color', 10, '연두', 'Lime', '黄緑'],
  ['sea', 'color', 15, '청록', 'Lagoon', '青緑'],
  ['rose', 'color', 15, '분홍', 'Rose', '桃色'],
  ['iris', 'color', 20, '보라', 'Iris', '紫'],
  ['sun', 'color', 20, '노랑', 'Honey', '黄色'],
  ['twine', 'knot', 0, '실매듭', 'Twine', '麻ひも'],
  ['bow', 'knot', 10, '리본', 'Ribbon', 'リボン'],
  ['bell', 'knot', 15, '방울', 'Bell', '鈴'],
  ['shades', 'glasses', 10, '선글라스', 'Shades', 'サングラス'],
  ['round', 'glasses', 15, '동글이', 'Readers', '丸眼鏡'],
  ['dish', 'base', 0, '백자 접시', 'Porcelain', '白磁の皿'],
  ['wood', 'base', 10, '나무 받침', 'Oak stand', '木の台'],
  ['pot', 'base', 20, '토분', 'Clay pot', '植木鉢'],
  ['mushroom', 'decor', 0, '버섯', 'Mushroom', 'きのこ'],
  ['house', 'decor', 20, '작은 집', 'Cottage', '小さな家'],
  ['bee', 'friend', 10, '꿀벌', 'Bee', 'ミツバチ'],
  ['cat', 'friend', 30, '고양이', 'Kitten', '子猫'],
] as const satisfies readonly [string, Slot, number, string, string, string][]
export type Item = (typeof catalog)[number]
export type Look = Partial<Record<Slot, Item[0]>>
export type Range = { low: number; high: number }
type Day = Range & { date: string; load: number; limit: number; zone: 'under' | 'ideal' | 'over'; reward: number }
type Month = {
  month: string
  days: Day[]
  legacyDays?: number
  balanced: number
  over: number
  earned: number
  look: Look
  milestones: number[]
}
export function milestones(month: string) {
  const d = new Date(month + '-01T00:00:00Z')
  let weekdays = 0
  for (const m = d.getUTCMonth(); d.getUTCMonth() === m; d.setUTCDate(d.getUTCDate() + 1)) {
    if (d.getUTCDay() !== 0 && d.getUTCDay() !== 6) weekdays++
  }
  return [0, Math.ceil(weekdays / 3), Math.ceil((2 * weekdays) / 3)]
}
export function resizeRange({ low, high }: Range, limit: number) {
  return { low: Math.min(low, limit - 1), high: Math.min(high, limit) }
}
export function validRange({ low, high }: Range, limit: number) {
  return Number.isInteger(low) && Number.isInteger(high) && low > 0 && low < high && high <= limit
}

export type Garden = {
  next: string
  low: number
  high: number
  dew: number
  owned: Item[0][]
  current: Month
  shelf: Month[]
}
const fresh = (date: string): Month => ({
  month: date.slice(0, 7),
  days: [],
  milestones: milestones(date.slice(0, 7)),
  balanced: 0,
  over: 0,
  earned: 0,
  look: { color: 'fern', base: 'dish', knot: 'twine' },
})
export function startGarden(today: string, limit: number): Garden {
  return {
    next: today,
    low: Math.round(limit * 0.3),
    high: Math.round(limit * 0.7),
    dew: 0,
    owned: catalog.filter((item) => !item[2]).map((item) => item[0]),
    current: fresh(today),
    shelf: [],
  }
}
type LegacyMonth = Pick<Month, 'month' | 'look' | 'balanced'> & { days: number }
type SavedGarden = Omit<Garden, 'current' | 'shelf'> & {
  current: Month | LegacyMonth
  shelf: (Month | LegacyMonth)[]
}

function restoreMonth(saved: Month | LegacyMonth, archived: boolean): Month {
  if (typeof saved.days !== 'number') return saved as Month
  // The original version kept totals only. Preserve those without inventing daily records.
  return {
    ...saved,
    days: [],
    legacyDays: saved.days,
    milestones: archived ? [0, 7, 14] : milestones(saved.month),
    over: 0,
    earned: saved.balanced * 10,
  }
}

export function restoreGarden(saved: SavedGarden): Garden {
  return {
    ...saved,
    current: restoreMonth(saved.current, false),
    shelf: saved.shelf.map((m) => restoreMonth(m, true)),
  }
}

export const trackedDays = (m: Month) => (m.legacyDays ?? 0) + m.days.length

export const stage = (m: Month) => (m.balanced >= m.milestones[2] ? 2 : m.balanced >= m.milestones[1] ? 1 : 0)
export const zoneFor = ({ low, high }: Range, load: number) =>
  load < low ? 'under' : load > high ? 'over' : 'ideal'
export function recordFor(g: Garden, date: string) {
  const m = date.startsWith(g.current.month) ? g.current : g.shelf.find((m) => date.startsWith(m.month))
  return m?.days.find((day) => day.date === date)
}

// Only settle consecutive completed days. A repeated response cannot spend or award twice.
export function settle(garden: Garden, from: string, today: string, loads: number[], limit: number): Garden {
  if (from !== garden.next || !validRange(garden, limit)) return garden
  let result = garden
  for (const load of loads) {
    if (result.next >= today || !Number.isFinite(load)) break
    const { low, high, current: m } = result
    const zone = zoneFor(result, load)
    const reward = zone === 'ideal' ? 10 : zone === 'over' ? 5 : 0
    const day: Day = { date: result.next, load, zone, reward, low, high, limit }
    const current = {
      ...m,
      days: [...m.days, day],
      balanced: m.balanced + Number(zone === 'ideal'),
      over: m.over + Number(zone === 'over'),
      earned: m.earned + reward,
    }
    const next = addDays(result.next, 1)
    result = { ...result, next, current, dew: result.dew + reward }
    if (!next.startsWith(current.month))
      result = { ...result, current: fresh(next), shelf: [current, ...result.shelf] }
  }
  return result
}

export function buy(garden: Garden, [id, , cost]: Item): Garden {
  if (garden.owned.includes(id) || garden.dew < cost) return garden
  return { ...garden, dew: garden.dew - cost, owned: [...garden.owned, id] }
}
export function wear(garden: Garden, [id, slot]: Item): Garden {
  if (!garden.owned.includes(id)) return garden
  const look = { ...garden.current.look }
  if (look[slot] === id && slot !== 'color') delete look[slot]
  else look[slot] = id
  return { ...garden, current: { ...garden.current, look } }
}
