// 늦게 온 답이 더 새 답을 덮지 않게 하는 순서표.
// 요청을 보낼 때 next() 로 번호를 받고, 답이 오면 apply(번호) 가 true 일 때만 화면에 반영한다.
// 나중에 보낸 요청의 답이 이미 반영됐으면, 먼저 보낸 요청의 답은 늦게 와도 버린다.
// 예: 종 버튼의 1분 조회(안 읽음 3)가 늦게 와서, 그사이 읽음 처리로 0 이 된 숫자를 다시 3 으로 되돌리던 일 (독립 리뷰 C13)
export function createLatest() {
  let started = 0
  let applied = 0
  return {
    next() {
      started += 1
      return started
    },
    apply(seq: number) {
      if (seq <= applied) {
        return false
      }
      applied = seq
      return true
    },
  }
}
