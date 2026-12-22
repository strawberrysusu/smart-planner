// 가격과 잔액, 보유 수량은 서버 응답을 기준으로 표시한다.
import { useEffect, useRef, useState } from 'react'
import { api } from './api'
import HelpTip from './HelpTip'
import Kokedama from './Kokedama'
import MossScene from './MossScene'
import { ACCESSORY_NAMES, ANIMALS, BESIDE, BODY, describe, DECOR, FURNITURE, GLASSES, POTS, STANDS } from './kokedamaNames'
import { pendingRequest, type PendingRequest } from './requestIds'
import KokedamaHeader from './ui/components/KokedamaHeader'
import { tr } from './i18n'
import { ChestPicture, ItemPicture, SpoonPicture, TAB_ICONS } from './shopPictures'
import './ShopPage.css'
import type { AccessoryItem, KokedamaColor, KokedamaView, Shop, ShopItem, SpoonStatus } from './types'

const NAMES: Record<ShopItem, string> = { NUTRIENT: '영양제', FLOWER_SEED: '랜덤 꽃씨', ...ACCESSORY_NAMES }
const ABOUT: Partial<Record<ShopItem, string>> = {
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

// 새 상품은 책갈피 목록에도 등록해야 노출된다.
type Category = keyof typeof TAB_ICONS
const CATEGORIES: { id: Category; name: string; items: ShopItem[] }[] = [
  { id: 'ALL', name: '전체', items: [] },
  { id: 'CARE', name: '돌보기', items: ['NUTRIENT', 'FLOWER_SEED'] },
  { id: 'GLASSES', name: '안경', items: GLASSES },
  { id: 'DECOR', name: '장식', items: DECOR },
  { id: 'STAND', name: '받침', items: STANDS },
  { id: 'POT', name: '화분', items: POTS },
]
const DECOR_KINDS: { name: string; items: ShopItem[] }[] = [
  { name: '모두', items: DECOR },
  { name: '동물', items: ANIMALS },
  { name: '꽂이·소품', items: BESIDE.filter((item) => !ANIMALS.includes(item)) },
  { name: '몸에 다는 것', items: BODY },
]

// 실제 착용과 미리보기가 일치하도록 옆 장식 두 자리가 차면 오른쪽을 교체한다.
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
  onOpenShowcase?: () => void
  onOpenCalendar: () => void
  onSpoonsChange: (spoons: SpoonStatus) => void
  spoons?: SpoonStatus | null
}

function ShopPage({ onBack, onOpenKokedama, onOpenShowcase, onOpenCalendar, onSpoonsChange, spoons }: Props) {
  const [shop, setShop] = useState<Shop | null>(null)
  const [view, setView] = useState<KokedamaView | null>(null)
  const [category, setCategory] = useState<Category>('ALL')
  const [kind, setKind] = useState(0)
  const [picked, setPicked] = useState<ShopItem | null>(null)
  const [storageOpen, setStorageOpen] = useState(false)
  const storage = useRef<HTMLDivElement>(null)
  const [asking, setAsking] = useState<ShopItem | null>(null)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const [status, setStatus] = useState('')
  // 구매 응답이 유실되면 같은 요청 번호로 재시도해 중복 구매를 막는다.
  const attempt = useRef<PendingRequest<ShopItem> | null>(null)

  useEffect(() => {
    let cancelled = false
    void api<Shop>('GET', '/api/spoons/shop').then((result) => {
      if (cancelled) return
      if (result.ok && result.data !== null) setShop(result.data)
      else setError(result.message)
    })
    // 이끼풀 조회 실패가 구매를 막지 않도록 기본 모습으로 미리 본다.
    void api<KokedamaView>('GET', '/api/kokedama').then((result) => {
      if (!cancelled && result.ok) setView(result.data)
    })
    return () => { cancelled = true }
  }, [])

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

  const attached = view?.accessories.filter((each) => each.attached).map((each) => each.item) ?? []
  const fitting = picked !== null && isAccessory(picked) ? tryOn(attached, picked) : { worn: attached, removed: [] }
  const stage = view?.stage ?? 'MIDDLE'
  const color = view?.color ?? 'GREEN'
  const colors = [color, ...(['PINK', 'PURPLE', 'YELLOW', 'TEAL'] as KokedamaColor[]).filter((each) => each !== color)].slice(0, 3)
  const example = picked === 'NUTRIENT' ? colors.map((each) => (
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
    // 구매 직후 착용할 수 있도록 보관함을 갱신한다.
    if (isAccessory(item)) {
      const next = await api<KokedamaView>('GET', '/api/kokedama')
      if (next.ok && next.data !== null) setView(next.data)
    }
    setBusy(false)
  }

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
    const short = shop?.spoons.unlimited ? 0 : product.price - (shop?.spoons.balance ?? 0)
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
              <button type="button" className="btn-primary shop-buy" disabled={busy || product.locked || short > 0} onClick={() => setAsking(picked)}>
                <SpoonPicture />
                {tr('{0}이슬에 사기', product.price)}
              </button>
            )}
            {accessory && product.complete && view !== null && (attached.includes(picked)
              ? <button type="button" className="btn-secondary" disabled={busy} onClick={() => void wear(picked, false)}>{tr('떼기')}</button>
              : <button type="button" className="btn-primary" disabled={busy} onClick={() => void wear(picked, true)}>{tr('바로 달기')}</button>)}
          </div>
        </div>
        {product.locked && !product.complete && shop && (
          <div className="flex items-center gap-2 text-sm">
            <span className="size-12 opacity-50 brightness-0 dark:invert" aria-hidden="true">
              <Kokedama stage={product.requiredStage} color="GREEN" accessories={[]} label="" />
            </span>
            {tr('{0} 단계에서 열려요.', tr(product.requiredStage === 'MIDDLE' ? '학생' : '성인'))}
          </div>
        )}
        {!product.complete && !product.locked && short > 0 && <p className="shop-short">{tr('이슬이 {0}개 모자라요.', short)}</p>}
        {/* 환불이 불가능하고 브라우저 확인 창이 차단될 수 있어 화면 안에서 확인한다. */}
        {asking === picked && (
          <div className="ask shop-ask" role="group" aria-label={tr('{0} 1개를 {1}이슬에 살까요?', name, product.price)}>
            <span>{tr('{0}이슬에 살까요?', product.price)}</span>
            <button type="button" className="btn-primary" autoFocus onClick={() => void buy(picked)}>{tr('사기')}</button>
            <button type="button" className="btn-secondary" onClick={() => setAsking(null)}>{tr('취소')}</button>
          </div>
        )}
      </>
    )
  }

  if (!(shop?.spoons ?? spoons)?.marketUnlocked) return (
    <div className="shop">
      <KokedamaHeader section="shop" title={tr('상점')} onBack={onBack} />
      <p role="status">{error || (shop ? tr('첫 이정표를 달성하면 상점이 열려요.') : tr('불러오는 중...'))}</p>
    </div>
  )
  return (
    <div className="shop">
      {/* 글자가 흐려지지 않도록 테두리에만 필터를 적용한다. */}
      <svg className="shop-filter" aria-hidden="true">
        <filter id="shop-rough">
          <feTurbulence type="fractalNoise" baseFrequency=".025" numOctaves="2" seed="7" />
          <feDisplacementMap in="SourceGraphic" scale="3" xChannelSelector="R" yChannelSelector="G" />
          <feGaussianBlur stdDeviation=".45" />
        </filter>
      </svg>
      <KokedamaHeader
        section="shop"
        title={tr('상점')}
        onBack={onBack}
        onOpen={(target) => {
          if (target === 'kokedama') onOpenKokedama()
          else if (target === 'showcase') onOpenShowcase?.()
        }}
        onOpenCalendar={onOpenCalendar}
        spoons={shop?.spoons ?? spoons}
        dewClassName="shop-balance"
        dewHelp={shop !== null ? (
          <HelpTip label={tr('이슬 설명')} below>
            {shop.spoons.unlimited && <span className="help-tip-line">{tr('테스트용으로 이슬이 무한이에요.')}</span>}
            <span className="help-tip-line">{tr('균형을 연속 3일마다 +15, 한 주에 5일이면 +40, 한 달에 20일이면 +100 이슬을 받아요.')}</span>
            <span className="help-tip-line">{tr('학생이 되면 +50, 성인이 되면 +150 이슬을 받아요.')}</span>
            <span className="help-tip-line">{tr('이슬은 유지되고 쓰지 않은 물건은 매월 1일에 사라져요.')}</span>
          </HelpTip>
        ) : undefined}
        topRight={shop !== null && (
          <div className="shop-storage" ref={storage}>
            <button
              type="button"
              className="shop-storage-button relative inline-flex size-11 items-center justify-center rounded-xl border border-light-outline-variant bg-light-surface-container-lowest text-light-on-surface hover:bg-light-surface-container-high dark:border-dark-outline-variant dark:bg-dark-surface-container-lowest dark:text-dark-on-surface dark:hover:bg-dark-surface-container-high"
              aria-label={tr('보관함 열기 ({0}개)', ownedCount)}
              title={tr('보관함##상점')}
              aria-expanded={storageOpen}
              onClick={() => setStorageOpen(!storageOpen)}
            >
              <ChestPicture />
              {ownedCount > 0 && (
                <span className="absolute -right-2 -top-2 min-w-5 rounded-full border border-light-surface-container-lowest bg-light-primary px-1.5 text-center font-mono text-[11px] font-semibold leading-5 text-light-on-primary dark:border-dark-surface-container-lowest dark:bg-dark-primary dark:text-dark-on-primary">
                  {ownedCount}
                </span>
              )}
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
        )}
      />
      <details className="shop-lead">
        <summary className="cursor-pointer">{tr('상점 둘러보기')}</summary>
        <p>{tr('장식을 눌러 입어 보고 마음에 들면 이슬로 사세요.')}</p>
        <p>{tr('이슬은 유지되고 쓰지 않은 물건은 매월 1일에 사라져요.')}</p>
      </details>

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
