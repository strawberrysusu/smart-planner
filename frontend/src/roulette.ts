// 추천 룰렛의 계산만 모아 둔 파일. 화면과 떨어져 있어서 npm test 로 확인한다 (tests/roulette.test.ts).
// random 은 0 이상 1 미만의 수를 주는 함수다. 화면에서는 Math.random 을 넘기고, 테스트에서는 정해 둔 수를 넘긴다

// 0 이상 count 미만의 번호 하나를 고른다. 고를 것이 없으면 -1.
// avoid 를 주면, 고를 것이 두 개 이상일 때 그 번호는 빼고 고른다 (방금 나온 것이 또 나오면 안 돌아간 것처럼 보여서)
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
  // avoid 를 뺀 (count - 1)개 중에서 고른 뒤, avoid 와 같거나 뒤에 있는 번호면 한 칸 민다
  const index = Math.min(count - 2, Math.floor(random() * (count - 1)))
  return index >= avoid ? index + 1 : index
}

// 항목 목록에서 하나를 고르고, 그 항목이 목록의 몇 번째인지 돌려준다 (고를 것이 없으면 -1).
// lastId = 방금 멈춘 항목의 id (없으면 null). 고를 것이 두 개 이상이면 그 항목은 빼고 고른다.
// "방금 나온 것"을 목록 안의 자리(몇 번째)가 아니라 항목 id 로 기억하는 까닭: 앞쪽 항목을 지우거나 다른 탭에서 목록이 바뀌면
// 자리가 한 칸씩 당겨져서, 자리로 기억하면 엉뚱한 항목을 빼고 방금 나온 항목이 또 나올 수 있었다 (Codex 3차 3번)
export function pickItem(items: { id: number }[], random: () => number, lastId: number | null): number {
  const avoid = lastId === null ? -1 : items.findIndex((item) => item.id === lastId)
  return pickIndex(items.length, random, avoid >= 0 ? avoid : null)
}

// 돌아가는 동안 차례로 잠깐씩 보여 줄 번호들. 길이는 length 이고, 마지막은 언제나 final(멈추는 곳)이다.
// 바로 앞 번호와 같은 번호가 연달아 나오지 않게 해서 글자가 계속 바뀌어 보이게 한다
export function spinFrames(count: number, final: number, random: () => number, length: number): number[] {
  const frames: number[] = []
  let previous: number | null = null
  for (let i = 0; i < length - 1; i++) {
    const next = pickIndex(count, random, previous)
    frames.push(next)
    previous = next
  }
  frames.push(final)
  return frames
}
