// 상점이에요. 모은 보상 스푼으로 물건을 사면 보관함에 쌓여요. 사는 것과 쓰는 것은 따로예요.
// 가격과 잔액, 보관함 개수는 모두 서버가 정해서 알려 줘요. 화면은 무엇을 살지만 보내요.
import { useEffect, useRef, useState } from 'react'
import { api } from './api'
import Kokedama from './Kokedama'
import { ACCESSORY_NAMES } from './kokedamaNames'
import { pendingRequest, type PendingRequest } from './requestIds'
import type { AccessoryItem, Shop, ShopItem, SpoonStatus } from './types'

const NAMES: Record<ShopItem, string> = { WATER: '물', NUTRIENT: '영양제', ...ACCESSORY_NAMES }
const ABOUT: Record<ShopItem, string> = {
  WATER: '코케다마에 주는 물 1회분이에요.',
  NUTRIENT: '코케다마의 색을 바꿔요. 성장에는 영향을 주지 않아요.',
  RIBBON: '기본 액세서리',
  WOOD_STAND: '기본 액세서리',
  MUSHROOM: '고급 액세서리',
  BELL: '고급 액세서리',
  LIGHTS: '특별 액세서리',
  HOUSE: '특별 액세서리',
}
const isAccessory = (item: ShopItem): item is AccessoryItem => item in ACCESSORY_NAMES

type Props = {
  onBack: () => void
  onOpenKokedama: () => void
  onSpoonsChange: (spoons: SpoonStatus) => void // 달력의 보상 스푼 칸도 같이 바꿔요
}

function ShopPage({ onBack, onOpenKokedama, onSpoonsChange }: Props) {
  const [shop, setShop] = useState<Shop | null>(null)
  const [asking, setAsking] = useState<ShopItem | null>(null) // 살지 묻고 있는 물건
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const [status, setStatus] = useState('')
  // 답을 받지 못한 구매예요. 같은 물건을 다시 누르면 같은 번호를 보내서 두 번 사지 않게 해요.
  const attempt = useRef<PendingRequest<ShopItem> | null>(null)

  useEffect(() => {
    let cancelled = false
    void api<Shop>('GET', '/api/spoons/shop').then((result) => {
      if (cancelled) return
      if (result.ok && result.data !== null) setShop(result.data)
      else setError(result.message)
    })
    return () => { cancelled = true }
  }, [])

  async function buy(item: ShopItem) {
    const name = NAMES[item]
    if (busy) return
    setAsking(null)
    attempt.current = pendingRequest(attempt.current, item)
    setBusy(true)
    setError('')
    setStatus('')
    const result = await api<Shop>('POST', '/api/spoons/shop', { item, requestId: attempt.current.requestId })
    setBusy(false)
    if (!result.ok || result.data === null) {
      setError(result.message)
      return
    }
    attempt.current = null
    setShop(result.data)
    onSpoonsChange(result.data.spoons)
    setStatus(`${name} 1개를 보관함에 넣었어요.`)
  }

  const owned = shop?.products.filter((product) => product.owned > 0) ?? []
  return (
    <>
      <div className="page-head">
        <div className="page-head-stack">
          <button type="button" className="back-link" onClick={onBack}>
            돌아가기
          </button>
          <h1>상점</h1>
        </div>
        <button type="button" className="btn-secondary" onClick={onOpenKokedama}>
          코케다마 보기
        </button>
      </div>
      <p className="sub">일정을 완료하고 모은 보상 스푼으로 코케다마에 쓸 물건을 사요.</p>

      {error !== '' && (
        <p className="error" role="alert">
          {error}
        </p>
      )}
      {shop === null && error === '' && <p className="sub">불러오는 중...</p>}

      {shop !== null && (
        <div className="goals">
          <p className="status" role="status">
            {status}
          </p>
          <section className="panel" aria-labelledby="shop-list-title">
            <h2 id="shop-list-title">
              보상 스푼 <span className="shop-balance">{shop.spoons.balance}개</span>
            </h2>
            <ul className="goal-list">
              {shop.products.map(({ item, price, complete }) => {
                const short = price - shop.spoons.balance
                return (
                  <li key={item}>
                    {isAccessory(item) && <span className="shop-picture"><Kokedama small accessories={[item]} /></span>}
                    <div className="shop-item">
                      <strong>{NAMES[item]}</strong>
                      <p className="sub small">{ABOUT[item]}</p>
                      {!complete && short > 0 && <p className="sub small">스푼이 {short}개 모자라요.</p>}
                    </div>
                    {/* 산 물건은 환불되지 않으니 한 번 더 물어봐요. 브라우저 확인 창은 막힌 곳이 있어 화면 안에서 물어요. */}
                    {asking === item ? (
                      <div className="ask" role="group" aria-label={`${NAMES[item]} 1개를 ${price}스푼에 살까요?`}>
                        <span>{price}스푼에 살까요?</span>
                        <button type="button" className="btn-primary" autoFocus onClick={() => void buy(item)}>사기</button>
                        <button type="button" className="btn-secondary" onClick={() => setAsking(null)}>취소</button>
                      </div>
                    ) : <button
                      type="button"
                      className="btn-secondary"
                      aria-label={complete ? `${NAMES[item]} 이미 샀어요` : `${NAMES[item]} ${price}스푼에 사기`}
                      disabled={busy || complete || short > 0}
                      onClick={() => setAsking(item)}
                    >
                      {complete ? '샀어요' : `${price}스푼`}
                    </button>}
                  </li>
                )
              })}
            </ul>
          </section>

          <section className="panel" aria-labelledby="shop-owned-title">
            <h2 id="shop-owned-title">보관함</h2>
            {owned.length === 0 ? (
              <p className="sub small">쓰지 않은 물건이 없어요.</p>
            ) : (
              <ul className="goal-list">
                {owned.map(({ item, owned: count }) => (
                  <li key={item}>
                    <span className="goal-check">{NAMES[item]}</span>
                    <span>{count}개</span>
                  </li>
                ))}
              </ul>
            )}
            <p className="sub small">남은 스푼과 쓰지 않은 물건은 매월 1일에 사라져요.</p>
          </section>
        </div>
      )}
    </>
  )
}

export default ShopPage
