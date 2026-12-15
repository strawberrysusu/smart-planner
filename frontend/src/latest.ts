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
