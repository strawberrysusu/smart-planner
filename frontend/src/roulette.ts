// 이 파일 한눈에 보기: roulette.ts
// ==========================================================================
// [추천 목록에서 오늘 저녁 메뉴를 고르는 순서]
// RecommendPage에서 돌리기를 누르면 pickItem으로 멈출 자리를 먼저 고르고 spinFrames로
// 회전하는 동안 잠깐 보여 줄 자리들을 만들어요. 화면은 그 번호로 목록에서 제목을 꺼내요.
// 여기서는 서버 요청이나 일정 저장을 하지 않아요.
//
// 목록이 [김밥, 우동, 카레]라면 자리는 0, 1, 2예요. 방금 우동이 나왔다면 우동의 고유 번호로
// 다시 그 자리를 찾아서 빼고 김밥이나 카레를 골라요. 목록에서 지운 항목은 제외할 필요가 없어요.
// ==========================================================================

// 추천 룰렛의 계산만 모아 둔 파일. 화면과 떨어져 있어서 npm test 로 확인한다 (tests/roulette.test.ts).
// random 은 0 이상 1 미만의 수를 주는 함수다. 화면에서는 Math.random 을 넘기고, 테스트에서는 정해 둔 수를 넘긴다

// 0 이상 count 미만의 번호 하나를 고른다. 고를 것이 없으면 -1.
// avoid 를 주면, 고를 것이 두 개 이상일 때 그 번호는 빼고 고른다 (방금 나온 것이 또 나오면 안 돌아간 것처럼 보여서)
// random: () => number는 호출하면 숫자를 하나 주는 함수예요. 무작위 값 자체를 미리 넘기지 않아요.
// avoid는 뺄 자리예요. 따로 적지 않으면 = null이 쓰여서 모든 자리가 후보가 돼요.
export function pickIndex(count: number, random: () => number, avoid: number | null = null): number {
  // 빈 목록에는 0번도 없어서 -1로 알려요. 하나라면 같은 항목을 피할 방법이 없어 0번만 써요.
  if (count <= 0) {
    return -1
  }
  if (count === 1) {
    return 0
  }
  if (avoid === null || avoid < 0 || avoid >= count) {
    // 3개 중 고를 때 0.6이 나오면 0.6 × 3 = 1.8이에요. Math.floor가 소수점을 버려 1번이에요.
    // Math.min으로 마지막 자리보다 커지지 않도록 한 번 더 제한해요.
    return Math.min(count - 1, Math.floor(random() * count))
  }
  // avoid 를 뺀 (count - 1)개 중에서 고른 뒤, avoid 와 같거나 뒤에 있는 번호면 한 칸 민다
  // 3개 중 1번을 빼려면 우선 두 자리 0과 1 중에 뽑고, 1 이상이면 하나 밀어 0이나 2로 바꿔요.
  const index = Math.min(count - 2, Math.floor(random() * (count - 1)))
  return index >= avoid ? index + 1 : index
}

// 항목 목록에서 하나를 고르고, 그 항목이 목록의 몇 번째인지 돌려준다 (고를 것이 없으면 -1).
// lastId = 방금 멈춘 항목의 id (없으면 null). 고를 것이 두 개 이상이면 그 항목은 빼고 고른다.
// "방금 나온 것"을 목록 안의 자리(몇 번째)가 아니라 항목 id 로 기억하는 까닭: 앞쪽 항목을 지우거나 다른 탭에서 목록이 바뀌면
// 자리가 한 칸씩 당겨져서, 자리로 기억하면 엉뚱한 항목을 빼고 방금 나온 항목이 또 나올 수 있었다 (Codex 3차 3번)
export function pickItem(items: { id: number }[], random: () => number, lastId: number | null): number {
  // findIndex는 조건을 만족한 첫 자리, 없으면 -1이에요. 예전 항목이 사라졌다면 null을 넘겨요.
  const avoid = lastId === null ? -1 : items.findIndex((item) => item.id === lastId)
  return pickIndex(items.length, random, avoid >= 0 ? avoid : null)
}

// 돌아가는 동안 차례로 잠깐씩 보여 줄 번호들. 길이는 length 이고, 마지막은 언제나 final(멈추는 곳)이다.
// 중간 번호를 뽑을 때는 항목이 2개 이상이면 바로 전 번호를 피해 글자가 계속 바뀌게 해요.
export function spinFrames(count: number, final: number, random: () => number, length: number): number[] {
  // number[]는 숫자를 순서대로 담는 배열이에요. push가 맨 뒤에 하나씩 보태요.
  const frames: number[] = []
  let previous: number | null = null
  for (let i = 0; i < length - 1; i++) {
    const next = pickIndex(count, random, previous)
    frames.push(next)
    previous = next
  }
  // 마지막 자리는 미리 고른 결과로 고정해요. 앞의 반복에서 length보다 하나 덜 만든 이유예요.
  // 중간 번호는 바로 앞 번호를 피하지만 이 마지막 결과가 직전 번호와 같을 수는 있어요.
  frames.push(final)
  return frames
}
