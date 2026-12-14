function randomByte() {
  return crypto.getRandomValues(new Uint8Array(1))[0]
}

export function pickIndex(count: number, draw = randomByte): number {
  if (!Number.isInteger(count) || count < 1 || count > 256) return -1
  if (count === 1) return 0
  // 10칸이면 0~249만 사용하고 250~255는 다시 뽑아 각 칸에 25개씩 배정한다.
  const limit = 256 - (256 % count)
  let value = draw()
  while (value >= limit) value = draw()
  return value % count
}

export function landingAngle(current: number, count: number, winner: number): number {
  if (!Number.isFinite(current)) {
    return 0
  }
  if (!Number.isInteger(count) || count <= 0 || !Number.isInteger(winner) || winner < 0 || winner >= count) {
    return current
  }

  const center = (winner * 360) / count
  const turns = Math.ceil((current + center + 180 - 1e-8) / 360) + 2
  return turns * 360 - center
}

export function shuffleItems<T>(items: readonly T[], draw = randomByte): T[] {
  const next = [...items]
  for (let i = next.length - 1; i > 0; i--) {
    const j = pickIndex(i + 1, draw)
    const tmp = next[i]
    next[i] = next[j]
    next[j] = tmp
  }
  return next
}
