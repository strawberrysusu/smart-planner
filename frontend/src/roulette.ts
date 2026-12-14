export function pickIndex(count: number, random: () => number, avoid: number | null = null): number {
  if (count <= 0) {
    return -1
  }
  if (count === 1) {
    return 0
  }
  if (avoid === null || avoid < 0 || avoid >= count) {
    return Math.min(count - 1, Math.floor(random() * count))
  }
  const index = Math.min(count - 2, Math.floor(random() * (count - 1)))
  return index >= avoid ? index + 1 : index
}

export function pickItem(items: { id: number }[], random: () => number, lastId: number | null): number {
  const avoid = lastId === null ? -1 : items.findIndex((item) => item.id === lastId)
  return pickIndex(items.length, random, avoid >= 0 ? avoid : null)
}

export function landingAngle(current: number, count: number, winner: number): number {
  if (!Number.isFinite(current)) {
    return 0
  }
  if (!Number.isInteger(count) || count <= 0 || !Number.isInteger(winner) || winner < 0 || winner >= count) {
    return current
  }

  const center = (winner * 360) / count
  const turns = Math.ceil((current + center) / 360) + 5
  return turns * 360 - center
}
