// 상점이에요. 모은 보상 스푼으로 물건을 사면 보관함에 쌓여요.
// 화면은 펼친 책처럼 생겼어요. 왼쪽 쪽에서 물건을 누르면 오른쪽 창가의 내 이끼풀에 먼저 입혀 보고, 산 다음에는 그 자리에서 바로 달아요.
// 가격과 잔액, 보관함 개수, 단 액세서리는 모두 서버가 정해서 알려 줘요. 화면은 무엇을 살지, 무엇을 달지만 보내요.
import { useEffect, useRef, useState } from 'react'
import { api } from './api'
import HelpTip from './HelpTip'
import Kokedama from './Kokedama'
import MossScene from './MossScene'
import { ACCESSORY_NAMES, ANIMALS, BESIDE, BODY, describe, DECOR, FURNITURE, GLASSES, POTS, STANDS } from './kokedamaNames'
import { pendingRequest, type PendingRequest } from './requestIds'
import BackLink from './ui/components/BackLink'
import { MossPicture } from './ui/components/MossPicture'
import { tr } from './i18n'
import { CalendarPicture, ChestPicture, ItemPicture, SpoonPicture, TAB_ICONS } from './shopPictures'
import './ShopPage.css'
import type { AccessoryItem, KokedamaColor, KokedamaView, Shop, ShopItem, SpoonStatus } from './types'

// 아래 글자도 쓰는 자리에서 tr(NAMES[item])처럼 감싸요.
const NAMES: Record<ShopItem, string> = { WATER: '물', NUTRIENT: '영양제', FLOWER_SEED: '랜덤 꽃씨', ...ACCESSORY_NAMES }
const ABOUT: Partial<Record<ShopItem, string>> = {
  WATER: '이끼풀에 주는 물 1회분이에요.',
  NUTRIENT: '이끼풀의 색을 바꿔요. 성장에는 영향을 주지 않아요.',
  FLOWER_SEED: '쓰면 이끼풀 머리의 꽃이 25가지 가운데 하나로 무작위로 바뀌어요. 이끼풀 화면에서 써요.',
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
  { id: 'CARE', name: '돌보기', items: ['WATER', 'NUTRIENT', 'FLOWER_SEED'] },
  { id: 'GLASSES', name: '안경', items: GLASSES },
  { id: 'DECOR', name: '장식', items: DECOR },
  { id: 'STAND', name: '받침', items: STANDS },
  { id: 'POT', name: '화분', items: POTS },
]
// 장식은 많아서 한 번 더 나눠요
const DECOR_KINDS: { name: string; items: ShopItem[] }[] = [
  { name: '모두', items: DECOR },
  { name: '동물', items: ANIMALS },
  { name: '꽂이·소품', items: BESIDE.filter((item) => !ANIMALS.includes(item)) },
  { name: '몸에 다는 것', items: BODY },
]

// 고른 물건을 지금 단 것에 더해 본 모습이에요. 자리가 겹치면 서버처럼 먼저 단 것을 빼요.
// 옆에 놓는 장식은 두 개까지라, 꽉 차 있으면 오른쪽 것을 빼고 그 자리에 놓아 봐요.
function tryOn(worn: AccessoryItem[], item: AccessoryItem) {
  if (worn.includes(item)) return { worn, removed: [] }
  const same = [GLASSES, FURNITURE, BESIDE].find((list) => list.includes(item)) ?? []
  const there = worn.filter((each) => same.includes(each))
  const removed = there.length >= (same === BESIDE ? 2 : 1) ? there.slice(-1) : []
  return { worn: [...worn.filter((each) => !removed.includes(each)), item], removed }
}

type Props = {
  onBack: () => void
  onOpenKokedama: () => void
  onOpenCalendar: () => void
  onSpoonsChange: (spoons: SpoonStatus) => void // 달력의 보상 스푼 칸도 같이 바꿔요
}

function ShopPage({ onBack, onOpenKokedama, onOpenCalendar, onSpoonsChange }: Props) {
  const [shop, setShop] = useState<Shop | null>(null)
  const [view, setView] = useState<KokedamaView | null>(null) // 입혀 볼 내 이끼풀
  const [category, setCategory] = useState<Category>('ALL')
  const [kind, setKind] = useState(0) // 장식 책갈피 안에서 고른 묶음
  const [picked, setPicked] = useState<ShopItem | null>(null) // 입혀 보거나 설명을 보는 물건
  const [storageOpen, setStorageOpen] = useState(false)
  const storage = useRef<HTMLDivElement>(null)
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
    // 이끼풀을 못 읽어도 살 수는 있게, 그때는 기본 이끼풀에 입혀 봐요.
    void api<KokedamaView>('GET', '/api/kokedama').then((result) => {
      if (!cancelled && result.ok) setView(result.data)
    })
    return () => { cancelled = true }
  }, [])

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
  const listed = category === 'ALL' ? null : category === 'DECOR' ? DECOR_KINDS[kind].items
    : CATEGORIES.find((each) => each.id === category)!.items
  const items = listed === null ? products : products.filter(({ item }) => listed.includes(item))
  const owned = products.filter((product) => product.owned > 0)
  const ownedCount = owned.reduce((sum, product) => sum + product.owned, 0)
  const bought = (item: ShopItem) => products.some((product) => product.item === item && product.complete)

  // 내 이끼풀에 지금 단 것과, 고른 물건을 입혀 본 모습
  const attached = view?.accessories.filter((each) => each.attached).map((each) => each.item) ?? []
  const fitting = picked !== null && isAccessory(picked) ? tryOn(attached, picked) : { worn: attached, removed: [] }
  const stage = view?.stage ?? 'MIDDLE'
  const color = view?.color ?? 'GREEN'
  // 물과 영양제는 입혀 볼 것이 없어서, 쓰면 어떻게 되는지 예시 장면을 보여 줘요.
  // 물은 초기부터 후기까지 자라는 모습, 영양제는 지금 색과 다른 색 두 가지예요.
  const colors = [color, ...(['PINK', 'PURPLE', 'YELLOW', 'TEAL'] as KokedamaColor[]).filter((each) => each !== color)].slice(0, 3)
  const example = picked === 'WATER' ? (['EARLY', 'MIDDLE', 'LATE'] as const).map((each) => (
    <Kokedama key={each} stage={each} color={color} accessories={[]} label={describe(each, color, [])} fit="xMidYMax meet" />
  )) : picked === 'NUTRIENT' ? colors.map((each) => (
    <Kokedama key={each} stage={stage} color={each} accessories={[]} label={describe(stage, each, [])} fit="xMidYMax meet" />
  )) : picked === 'FLOWER_SEED' ? (['SUNFLOWER', 'LAVENDER', 'HYDRANGEA'] as const).map((each) => (
    <Kokedama key={each} stage={stage} color={color} accessories={[]} flower={each} label={describe(stage, color, [], each)} fit="xMidYMax meet" />
  )) : undefined

  function openCategory(next: Category) {
    setCategory(next)
    setKind(0)
    setAsking(null)
  }

  function pick(item: ShopItem) {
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
    if (!result.ok || result.data === null) {
      setBusy(false)
      setError(result.message)
      return
    }
    attempt.current = null
    setShop(result.data)
    onSpoonsChange(result.data.spoons)
    setStatus(tr('{0} 1개를 보관함에 넣었어요.', name))
    // 산 액세서리는 이끼풀의 보관함에 들어가서, 바로 달 수 있게 이끼풀을 다시 읽어요.
    if (isAccessory(item)) {
      const next = await api<KokedamaView>('GET', '/api/kokedama')
      if (next.ok && next.data !== null) setView(next.data)
    }
    setBusy(false)
  }

  // 달기와 떼기. 옆 장식이 꽉 차 있으면 입혀 본 모습처럼 오른쪽 것을 먼저 떼고 달아요.
  async function wear(item: AccessoryItem, on: boolean) {
    if (busy) return
    setBusy(true)
    setAsking(null)
    setError('')
    setStatus('')
    const steps = on ? [...fitting.removed.filter((each) => BESIDE.includes(each)).map((each) => ({ item: each, attached: false })), { item, attached: true }]
      : [{ item, attached: false }]
    for (const body of steps) {
      const result = await api<KokedamaView>('PUT', '/api/kokedama/accessory', body)
      if (!result.ok || result.data === null) {
        setBusy(false)
        setError(result.message)
        return
      }
      setView(result.data)
    }
    setBusy(false)
    const name = tr(ACCESSORY_NAMES[item])
    setStatus(on ? tr('{0}: 달았어요.', name) : tr('{0}: 떼어서 보관함에 넣었어요.', name))
  }

  const card = ({ item, price, owned: count, complete }: Shop['products'][number]) => {
    const name = tr(NAMES[item])
    const on = isAccessory(item) && attached.includes(item)
    return (
      <li key={item} className="shop-card" data-item={item}>
        <button
          type="button"
          className="shop-photo"
          aria-label={tr('{0} 설명 보기', name)}
          aria-pressed={picked === item}
          onClick={() => pick(item)}
        >
          <ItemPicture item={item} />
          {count > 0 && <span className="shop-count">{tr('{0}개 있어요', count)}</span>}
        </button>
        {on ? <span className="shop-tag shop-tag-on">{tr('달았어요')}</span>
          : picked === item && isAccessory(item) && !complete && <span className="shop-tag">{tr('입어 보는 중')}</span>}
        <strong>{name}</strong>
        <span className="shop-price">{complete ? tr('샀어요') : <><SpoonPicture />{price}</>}</span>
      </li>
    )
  }

  const product = products.find((each) => each.item === picked)
  const detail = () => {
    if (picked === null || product === undefined) return <p className="shop-hint">{tr('물건을 누르면 내 이끼풀에 입혀 봐요.')}</p>
    const name = tr(NAMES[picked])
    const short = product.price - (shop?.spoons.balance ?? 0)
    const accessory = isAccessory(picked)
    return (
      <>
        <div className="shop-detail-head">
          <div className="shop-detail-text">
            <h2>{name}</h2>
            <p>{tr(about(picked))}</p>
          </div>
          <div className="shop-actions">
            {accessory && !product.complete && (
              <button type="button" className="btn-secondary" onClick={() => setPicked(null)}>{tr('내려놓기')}</button>
            )}
            {!product.complete && (
              <button type="button" className="btn-primary shop-buy" disabled={busy || short > 0} onClick={() => setAsking(picked)}>
                <SpoonPicture />
                {tr('{0}스푼에 사기', product.price)}
              </button>
            )}
            {accessory && product.complete && view !== null && (attached.includes(picked)
              ? <button type="button" className="btn-secondary" disabled={busy} onClick={() => void wear(picked, false)}>{tr('떼기')}</button>
              : <button type="button" className="btn-primary" disabled={busy} onClick={() => void wear(picked, true)}>{tr('바로 달기')}</button>)}
          </div>
        </div>
        {!product.complete && short > 0 && <p className="shop-short">{tr('스푼이 {0}개 모자라요.', short)}</p>}
        {/* 산 물건은 환불되지 않으니 한 번 더 물어봐요. 브라우저 확인 창은 막힌 곳이 있어 화면 안에서 물어요. */}
        {asking === picked && (
          <div className="ask shop-ask" role="group" aria-label={tr('{0} 1개를 {1}스푼에 살까요?', name, product.price)}>
            <span>{tr('{0}스푼에 살까요?', product.price)}</span>
            <button type="button" className="btn-primary" autoFocus onClick={() => void buy(picked)}>{tr('사기')}</button>
            <button type="button" className="btn-secondary" onClick={() => setAsking(null)}>{tr('취소')}</button>
          </div>
        )}
      </>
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
                <HelpTip label={tr('스푼 설명')} below>
                  <span className="help-tip-line">{tr('이번 달에는 테스트로 기본 스푼 50개를 넣어 두었어요.')}</span>
                  <span className="help-tip-line">{tr('일정을 완료하면 스푼을 더 받아요. 한 주에 {0}개, 한 달에 {1}개까지예요.', shop.spoons.weeklyLimit, shop.spoons.monthlyLimit)}</span>
                  <span className="help-tip-line">{tr('남은 스푼과 쓰지 않은 물건은 매월 1일에 사라져요.')}</span>
                </HelpTip>
              </p>
            </>
          )}
        </div>
        <div className="shop-links">
          <button type="button" className="shop-icon-button" aria-label={tr('이끼풀')} title={tr('이끼풀')} onClick={onOpenKokedama}>
            <MossPicture />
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
              <div className="shop-page shop-shelf">
                {category === 'DECOR' && (
                  <div className="shop-kinds" role="group" aria-label={tr('장식')}>
                    {DECOR_KINDS.map(({ name, items: those }, i) => (
                      <button key={name} type="button" aria-pressed={i === kind} onClick={() => setKind(i)}>
                        {tr(name)} <span>{products.filter(({ item }) => those.includes(item)).length}</span>
                      </button>
                    ))}
                  </div>
                )}
                <ul className="shop-cards">{items.map(card)}</ul>
              </div>
              <div className="shop-page shop-fitting">
                <figure className="shop-stage">
                  <MossScene row={example}>
                    <Kokedama stage={stage} color={color} accessories={fitting.worn} label={describe(stage, color, fitting.worn)} fit="xMidYMax meet" />
                  </MossScene>
                  {view !== null && <figcaption>{tr('{0}월의 이끼풀', Number(view.month.slice(5)))}</figcaption>}
                </figure>
                <div className="shop-detail" aria-live="polite">
                  {detail()}
                  {fitting.worn.length > 0 && !example && (
                    <div className="shop-worn">
                      <ul aria-hidden="true">
                        {fitting.worn.map((item) => <li key={item} data-new={bought(item) ? undefined : ''}><ItemPicture item={item} /></li>)}
                      </ul>
                      {fitting.worn.some((item) => !bought(item)) && <p>{tr('점선은 아직 사지 않은 물건이에요.')}</p>}
                    </div>
                  )}
                </div>
              </div>
            </div>
          </section>

        </>
      )}
    </div>
  )
}

export default ShopPage
