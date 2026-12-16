// 상점이에요. 모은 보상 스푼으로 물건을 사면 보관함에 쌓여요. 사는 것과 쓰는 것은 따로예요.
// 화면은 펼친 책처럼 생겼어요. 책갈피로 물건 종류를 고르고, 물건은 책에 붙인 사진처럼 놓여요.
// 가격과 잔액, 보관함 개수는 모두 서버가 정해서 알려 줘요. 화면은 무엇을 살지만 보내요.
import { useEffect, useRef, useState } from 'react'
import { api } from './api'
import { ACCESSORY_NAMES } from './kokedamaNames'
import { pendingRequest, type PendingRequest } from './requestIds'
import BackLink from './ui/components/BackLink'
import { tr } from './i18n'
import { ItemPicture, SpoonPicture, TAB_ICONS } from './shopPictures'
import './ShopPage.css'
import type { Shop, ShopItem, SpoonStatus } from './types'

// 아래 글자도 쓰는 자리에서 tr(NAMES[item])처럼 감싸요.
const NAMES: Record<ShopItem, string> = { WATER: '물', NUTRIENT: '영양제', ...ACCESSORY_NAMES }
const ABOUT: Record<ShopItem, string> = {
  WATER: '이끼풀에 주는 물 1회분이에요.',
  NUTRIENT: '이끼풀의 색을 바꿔요. 성장에는 영향을 주지 않아요.',
  RIBBON: '기본 액세서리',
  WOOD_STAND: '기본 액세서리',
  MUSHROOM: '고급 액세서리',
  BELL: '고급 액세서리',
  LIGHTS: '특별 액세서리',
  HOUSE: '특별 액세서리',
}

// 책갈피 순서대로 적은 물건 종류. 새 물건은 여기에도 넣어야 해당 책갈피에 나와요.
type Category = keyof typeof TAB_ICONS
const CATEGORIES: { id: Category; name: string; about: string; items: ShopItem[] }[] = [
  { id: 'ALL', name: '전체', about: '', items: [] },
  { id: 'WATER', name: '물', about: '', items: ['WATER'] },
  { id: 'NUTRIENT', name: '영양제', about: '', items: ['NUTRIENT'] },
  { id: 'FURNITURE', name: '가구', about: '이끼풀 옆과 아래에 놓아 자리를 꾸며요.', items: ['WOOD_STAND', 'HOUSE'] },
  { id: 'DECOR', name: '장식', about: '이끼풀에 달거나 곁에 두어 꾸며요.', items: ['RIBBON', 'MUSHROOM', 'BELL', 'LIGHTS'] },
]

type Props = {
  onBack: () => void
  onOpenKokedama: () => void
  onSpoonsChange: (spoons: SpoonStatus) => void // 달력의 보상 스푼 칸도 같이 바꿔요
}

function ShopPage({ onBack, onOpenKokedama, onSpoonsChange }: Props) {
  const [shop, setShop] = useState<Shop | null>(null)
  const [category, setCategory] = useState<Category>('ALL')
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
    const name = tr(NAMES[item])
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
    setStatus(tr('{0} 1개를 보관함에 넣었어요.', name))
  }

  const products = shop?.products ?? []
  const owned = products.filter((product) => product.owned > 0)
  const chosen = CATEGORIES.find(({ id }) => id === category)!
  const shown = category === 'ALL' ? products : products.filter(({ item }) => chosen.items.includes(item))
  // '전체'는 두 쪽에 나눠 붙이고, 종류를 고르면 왼쪽에 물건, 오른쪽에 설명을 적어요.
  const half = Math.ceil(shown.length / 2)

  const card = ({ item, price, owned: count, complete }: Shop['products'][number]) => {
    const name = tr(NAMES[item])
    const short = price - (shop?.spoons.balance ?? 0)
    return (
      <li key={item} className="shop-card" data-item={item}>
        <div className="shop-photo">
          <ItemPicture item={item} />
          {count > 0 && <span className="shop-count">{tr('{0}개 있어요', count)}</span>}
        </div>
        <strong>{name}</strong>
        <button
          type="button"
          className="shop-price"
          aria-label={complete ? tr('{0} 이미 샀어요', name) : tr('{0} {1}스푼에 사기', name, price)}
          disabled={busy || complete || short > 0}
          onClick={() => setAsking(item)}
        >
          {complete ? tr('샀어요') : <><SpoonPicture />{price}</>}
        </button>
        {!complete && short > 0 && <p className="shop-short">{tr('스푼이 {0}개 모자라요.', short)}</p>}
        {/* 산 물건은 환불되지 않으니 한 번 더 물어봐요. 브라우저 확인 창은 막힌 곳이 있어 화면 안에서 물어요. */}
        {asking === item && (
          <div className="ask shop-ask" role="group" aria-label={tr('{0} 1개를 {1}스푼에 살까요?', name, price)}>
            <strong>{name}</strong>
            <span>{tr('{0}스푼에 살까요?', price)}</span>
            <button type="button" className="btn-primary" autoFocus onClick={() => void buy(item)}>{tr('사기')}</button>
            <button type="button" className="btn-secondary" onClick={() => setAsking(null)}>{tr('취소')}</button>
          </div>
        )}
      </li>
    )
  }

  return (
    <div className="shop">
      {/* 테두리를 손으로 그린 선처럼 살짝 흔들리게 하는 필터 */}
      <svg className="shop-filter" aria-hidden="true">
        <filter id="shop-rough">
          <feTurbulence type="fractalNoise" baseFrequency=".025" numOctaves="2" seed="7" />
          <feDisplacementMap in="SourceGraphic" scale="3" xChannelSelector="R" yChannelSelector="G" />
          <feGaussianBlur stdDeviation=".45" />
        </filter>
      </svg>
      <div className="page-head">
        <div className="page-head-stack">
          <BackLink onClick={onBack} label={tr('돌아가기')} />
          <h1>{tr('상점')}</h1>
        </div>
        <div className="shop-tools">
          {shop !== null && (
            <p className="shop-balance">
              <SpoonPicture />
              <span>{tr('보상 스푼')}</span>
              <strong>{tr('{0}개##개수', shop.spoons.balance)}</strong>
            </p>
          )}
          <button type="button" className="btn-secondary" onClick={onOpenKokedama}>
            {tr('이끼풀 보기')}
          </button>
        </div>
      </div>
      <p className="shop-lead">{tr('일정을 완료하고 모은 보상 스푼으로 이끼풀에 쓸 물건을 사요.')}</p>

      {error !== '' && (
        <p className="error" role="alert">
          {error}
        </p>
      )}
      {shop === null && error === '' && <p className="shop-lead">{tr('불러오는 중...')}</p>}

      {shop !== null && (
        <>
          <p className="status" role="status">
            {status}
          </p>
          <section className="shop-book" aria-label={tr('상점')}>
            <div className="shop-tabs" role="group" aria-label={tr('물건 종류')}>
              {CATEGORIES.map(({ id, name }) => (
                <button
                  key={id}
                  type="button"
                  data-tab={id}
                  aria-pressed={id === category}
                  onClick={() => { setCategory(id); setAsking(null) }}
                >
                  {TAB_ICONS[id]}
                  {tr(name)}
                </button>
              ))}
            </div>
            <div className="shop-cover">
              <div className="shop-page">
                <ul className={category === 'ALL' ? 'shop-cards shop-cards-all' : 'shop-cards'} data-few={shown.length === 1 ? '' : undefined}>
                  {(category === 'ALL' ? shown.slice(0, half) : shown).map(card)}
                </ul>
              </div>
              <div className="shop-page">
                {category === 'ALL' ? <ul className="shop-cards shop-cards-all">{shown.slice(half).map(card)}</ul> : (
                  <div className="shop-note">
                    <h2>{TAB_ICONS[category]}{tr(chosen.name)}</h2>
                    {chosen.about !== '' && <p>{tr(chosen.about)}</p>}
                    <ul>
                      {shown.map(({ item, owned: count }) => (
                        <li key={item}>
                          {shown.length > 1 && <strong>{tr(NAMES[item])}</strong>}
                          <p>{tr(ABOUT[item])}</p>
                          {count > 0 && <p>{tr('{0}개를 샀지만 아직 쓰지 않았어요.', count)}</p>}
                        </li>
                      ))}
                    </ul>
                  </div>
                )}
              </div>
            </div>
          </section>

          <section className="shop-storage" aria-labelledby="shop-owned-title">
            <h2 id="shop-owned-title">{tr('보관함##상점')}</h2>
            {owned.length === 0 ? (
              <p>{tr('쓰지 않은 물건이 없어요.')}</p>
            ) : (
              <ul>
                {owned.map(({ item, owned: count }) => (
                  <li key={item}>
                    <ItemPicture item={item} />
                    <span>{tr(NAMES[item])}</span>
                    <strong>{tr('{0}개##개수', count)}</strong>
                  </li>
                ))}
              </ul>
            )}
            <p>{tr('남은 스푼과 쓰지 않은 물건은 매월 1일에 사라져요.')}</p>
          </section>
        </>
      )}
    </div>
  )
}

export default ShopPage
