// 상점이에요. 모은 보상 스푼으로 물건을 사면 보관함에 쌓여요. 사는 것과 쓰는 것은 따로예요.
// 화면은 펼친 책처럼 생겼어요. 책갈피로 물건 종류를 고르고, 물건 사진을 누르면 오른쪽에 설명이 나와요.
// 가격과 잔액, 보관함 개수는 모두 서버가 정해서 알려 줘요. 화면은 무엇을 살지만 보내요.
import { useEffect, useRef, useState } from 'react'
import { api } from './api'
import Kokedama from './Kokedama'
import { ACCESSORY_NAMES, describe, DECOR, FURNITURE, GLASSES, STANDS } from './kokedamaNames'
import { pendingRequest, type PendingRequest } from './requestIds'
import BackLink from './ui/components/BackLink'
import { MossIcon } from './ui/components/MossIcon'
import { tr } from './i18n'
import { CalendarPicture, ChestPicture, ItemPicture, SpoonPicture, TAB_ICONS } from './shopPictures'
import './ShopPage.css'
import type { AccessoryItem, Shop, ShopItem, SpoonStatus } from './types'

// 아래 글자도 쓰는 자리에서 tr(NAMES[item])처럼 감싸요.
const NAMES: Record<ShopItem, string> = { WATER: '물', NUTRIENT: '영양제', ...ACCESSORY_NAMES }
const ABOUT: Partial<Record<ShopItem, string>> = {
  WATER: '이끼풀에 주는 물 1회분이에요.',
  NUTRIENT: '이끼풀의 색을 바꿔요. 성장에는 영향을 주지 않아요.',
  RIBBON: '이끼풀 머리 위에 다는 분홍 리본이에요.',
  BELL: '이끼풀 목에 거는 빨간 줄과 금색 방울이에요.',
  LIGHTS: '이끼풀 몸에 둘러 감는 알록달록한 전구예요.',
}
const about = (item: ShopItem) => ABOUT[item] ?? (
  GLASSES.includes(item as AccessoryItem) ? '이끼풀 얼굴에 씌우는 안경이에요. 한 번에 하나만 쓸 수 있어요.'
    : DECOR.includes(item as AccessoryItem) ? '이끼풀 옆에 놓는 장식이에요. 옆에는 두 개까지 놓을 수 있어요.'
      : STANDS.includes(item as AccessoryItem) ? '이끼풀 아래에 놓는 받침이에요. 받침과 화분 가운데 하나만 쓸 수 있어요.'
        : '이끼풀을 앉히는 화분이에요. 받침과 화분 가운데 하나만 쓸 수 있어요.')
const isAccessory = (item: ShopItem): item is AccessoryItem => item in ACCESSORY_NAMES

// 책갈피 순서대로 적은 물건 종류. 새 물건은 여기에도 넣어야 해당 책갈피에 나와요.
type Category = keyof typeof TAB_ICONS
const CATEGORIES: { id: Category; name: string; items: ShopItem[] }[] = [
  { id: 'ALL', name: '전체', items: [] },
  { id: 'WATER', name: '물', items: ['WATER'] },
  { id: 'NUTRIENT', name: '영양제', items: ['NUTRIENT'] },
  { id: 'GLASSES', name: '안경', items: GLASSES },
  { id: 'FURNITURE', name: '가구', items: FURNITURE },
  { id: 'DECOR', name: '장식', items: DECOR },
]

// 책 한 쪽에 붙이는 물건 수. 넘치면 다음 장으로 넘어가요.
const PER_PAGE = 6

type Props = {
  onBack: () => void
  onOpenKokedama: () => void
  onOpenCalendar: () => void
  onSpoonsChange: (spoons: SpoonStatus) => void // 달력의 보상 스푼 칸도 같이 바꿔요
}

function ShopPage({ onBack, onOpenKokedama, onOpenCalendar, onSpoonsChange }: Props) {
  const [shop, setShop] = useState<Shop | null>(null)
  const [category, setCategory] = useState<Category>('ALL')
  const [sheet, setSheet] = useState(0) // 펼친 장. 0이 첫 장이에요
  const [picked, setPicked] = useState<ShopItem | null>(null) // 설명을 보고 있는 물건
  const [storageOpen, setStorageOpen] = useState(false)
  const storage = useRef<HTMLDivElement>(null)
  const note = useRef<HTMLDivElement>(null)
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

  // 좁은 화면에서는 설명이 물건 아래에 있어서, 누르면 보이는 곳까지 내려가요.
  useEffect(() => {
    if (picked !== null) note.current?.scrollIntoView({ block: 'nearest', behavior: 'smooth' })
  }, [picked])

  // 보관함은 바깥을 누르거나 Esc를 누르면 닫혀요.
  useEffect(() => {
    if (!storageOpen) return
    const onPointer = (event: PointerEvent) => {
      if (!storage.current?.contains(event.target as Node)) setStorageOpen(false)
    }
    const onKey = (event: KeyboardEvent) => {
      if (event.key === 'Escape') setStorageOpen(false)
    }
    document.addEventListener('pointerdown', onPointer)
    document.addEventListener('keydown', onKey)
    return () => {
      document.removeEventListener('pointerdown', onPointer)
      document.removeEventListener('keydown', onKey)
    }
  }, [storageOpen])

  const products = shop?.products ?? []
  const itemsOf = (id: Category) => id === 'ALL' ? products
    : products.filter(({ item }) => CATEGORIES.find((each) => each.id === id)!.items.includes(item))

  function openCategory(next: Category, item: ShopItem | null = null) {
    setCategory(next)
    // 고른 물건이 붙어 있는 장을 펼쳐요
    const at = item === null ? 0 : itemsOf(next).findIndex((product) => product.item === item)
    setSheet(Math.max(0, Math.floor(at / PER_PAGE)))
    setPicked(item)
    setAsking(null)
  }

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

  const owned = products.filter((product) => product.owned > 0)
  const items = itemsOf(category)
  // '전체'는 두 쪽에 물건을 붙이니 한 장에 두 배로 들어가요
  const perSheet = category === 'ALL' ? PER_PAGE * 2 : PER_PAGE
  const sheets = Math.ceil(items.length / perSheet)
  const shown = items.slice(sheet * perSheet, (sheet + 1) * perSheet)
  const ownedCount = owned.reduce((sum, product) => sum + product.owned, 0)
  // 물과 영양제처럼 물건이 하나뿐인 종류는 누르지 않아도 설명을 보여 줘요.
  const detail = items.length === 1 ? items[0].item : picked
  // '전체'는 두 쪽에 나눠 붙이고, 종류를 고르면 왼쪽에 물건, 오른쪽에 고른 물건의 설명을 적어요.
  const half = sheets > 1 ? PER_PAGE : Math.ceil(shown.length / 2)

  function turn(step: number) {
    setSheet(sheet + step)
    setPicked(null)
    setAsking(null)
  }

  const card = ({ item, price, owned: count, complete }: Shop['products'][number]) => {
    const name = tr(NAMES[item])
    const short = price - (shop?.spoons.balance ?? 0)
    return (
      <li key={item} className="shop-card" data-item={item}>
        {/* '전체'에서 누르면 그 물건의 책갈피로 넘어가서 설명을 보여 줘요. */}
        <button
          type="button"
          className="shop-photo"
          aria-label={tr('{0} 설명 보기', name)}
          aria-pressed={category !== 'ALL' && detail === item}
          onClick={() => openCategory(CATEGORIES.find(({ items }) => items.includes(item))?.id ?? category, item)}
        >
          <ItemPicture item={item} />
          {count > 0 && <span className="shop-count">{tr('{0}개 있어요', count)}</span>}
        </button>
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
        <h1>{tr('상점')}</h1>
        <div className="shop-wallet">
          <BackLink onClick={onBack} label={tr('돌아가기')} />
          {shop !== null && (
            <>
              <div className="shop-storage" ref={storage}>
                <button
                  type="button"
                  className="shop-icon-button shop-storage-button"
                  aria-label={tr('보관함 열기 ({0}개)', ownedCount)}
                  title={tr('보관함##상점')}
                  aria-expanded={storageOpen}
                  onClick={() => setStorageOpen(!storageOpen)}
                >
                  <ChestPicture />
                  {ownedCount > 0 && <span>{ownedCount}</span>}
                </button>
                {storageOpen && (
                  <section className="shop-storage-panel" aria-labelledby="shop-owned-title">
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
                  </section>
                )}
              </div>
              <p className="shop-balance">
                <SpoonPicture />
                <span>{tr('스푼##상점')}</span>
                <strong>{tr('{0}개##개수', shop.spoons.balance)}</strong>
              </p>
            </>
          )}
        </div>
        <div className="shop-links">
          <button type="button" className="shop-icon-button" aria-label={tr('이끼풀')} title={tr('이끼풀')} onClick={onOpenKokedama}>
            <MossIcon />
          </button>
          <button type="button" className="shop-icon-button" aria-label={tr('캘린더')} title={tr('캘린더')} onClick={onOpenCalendar}>
            <CalendarPicture />
          </button>
        </div>
      </div>
      <p className="shop-lead">{tr('일정을 완료하고 모은 스푼으로 이끼풀에 쓸 물건을 사요.')}</p>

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
                  onClick={() => openCategory(id)}
                >
                  {TAB_ICONS[id]}
                  {tr(name)}
                </button>
              ))}
            </div>
            <div className="shop-cover">
              <div className="shop-page">
                <ul className={category === 'ALL' ? 'shop-cards shop-cards-all' : 'shop-cards'} data-few={items.length === 1 ? '' : undefined}>
                  {(category === 'ALL' ? shown.slice(0, half) : shown).map(card)}
                </ul>
              </div>
              <div className="shop-page">
                {category === 'ALL' ? <ul className="shop-cards shop-cards-all">{shown.slice(half).map(card)}</ul> : (
                  <div className="shop-note" ref={note} aria-live="polite">
                    {detail === null ? <p className="shop-hint">{tr('물건을 누르면 설명이 나와요.')}</p> : (
                      <>
                        <h2>{tr(NAMES[detail])}</h2>
                        <p>{tr(about(detail))}</p>
                        {isAccessory(detail) && (
                          <figure>
                            <Kokedama stage="MIDDLE" color="GREEN" accessories={[detail]} label={describe('MIDDLE', 'GREEN', [detail])} />
                            <figcaption>{tr('이끼풀을 꾸민 모습')}</figcaption>
                          </figure>
                        )}
                      </>
                    )}
                  </div>
                )}
              </div>
              {sheets > 1 && (
                <div className="shop-turn" role="group" aria-label={tr('책장 넘기기')}>
                  <button type="button" disabled={sheet === 0} onClick={() => turn(-1)}>{tr('이전 장')}</button>
                  <span aria-live="polite">{sheet + 1} / {sheets}</span>
                  <button type="button" disabled={sheet === sheets - 1} onClick={() => turn(1)}>{tr('다음 장')}</button>
                </div>
              )}
            </div>
          </section>

          <p className="shop-lead shop-expiry">{tr('남은 스푼과 쓰지 않은 물건은 매월 1일에 사라져요.')}</p>
        </>
      )}
    </div>
  )
}

export default ShopPage
