// "일정 추가" 한 번에 붙이는 요청 번호를 만든다. npm test 로 확인한다 (tests/requestIds.test.ts).
// 서버는 같은 회원이 같은 번호로 다시 보내면 새 일정을 만들지 않고 먼저 만든 일정을 돌려준다 (독립 리뷰 C3).
// 그래서 답을 받지 못해 다시 누를 때는 같은 번호를, 내용을 바꿔서 보낼 때는 새 번호를 쓴다 (pendingRequest)

// 무작위 번호 (예: "3f2b8c1e-...", 36자). https 나 127.0.0.1 에서는 브라우저의 crypto.randomUUID 를 쓰고,
// 그것이 없는 곳(같은 와이파이의 휴대폰에서 http 로 열 때)은 crypto.getRandomValues 로 같은 모양을 만든다
export function newRequestId(): string {
  const c = globalThis.crypto
  if (typeof c?.randomUUID === 'function') {
    return c.randomUUID()
  }
  const bytes = new Uint8Array(16)
  c.getRandomValues(bytes)
  bytes[6] = (bytes[6] & 0x0f) | 0x40
  bytes[8] = (bytes[8] & 0x3f) | 0x80
  const hex = [...bytes].map((b) => b.toString(16).padStart(2, '0')).join('')
  return `${hex.slice(0, 8)}-${hex.slice(8, 12)}-${hex.slice(12, 16)}-${hex.slice(16, 20)}-${hex.slice(20)}`
}

// 아직 성공을 확인하지 못한 "일정 추가": 보낸 요청 번호와 그때 보낸 내용
export type PendingRequest<T> = { requestId: string; sent: T }

// 이번에 보낼 요청 번호. 앞서 보냈는데 답을 받지 못한 것과 내용이 똑같으면 그 번호를 다시 쓰고, 아니면 새 번호
export function pendingRequest<T>(previous: PendingRequest<T> | null, values: T): PendingRequest<T> {
  if (previous !== null && sameValues(previous.sent, values)) {
    return previous
  }
  return { requestId: newRequestId(), sent: values }
}

function sameValues(a: unknown, b: unknown) {
  return JSON.stringify(a) === JSON.stringify(b)
}
