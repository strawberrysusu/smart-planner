// 성장 단계와 잔여 수량은 서버 응답을 기준으로 표시한다.
import { useEffect, useRef, useState } from 'react'
import { api } from './api'
import './ui/components/WeeklyBalance.css'
import { balanceStyle, healthLabel, type KokedamaHealth } from './kokedamaHealth'
import HelpTip from './HelpTip'
import AchievementPanel from './AchievementPanel'
import Kokedama, { AccessoryPicture, RestingKokedama, type Care } from './Kokedama'
import { SproutPicture } from './ui/components/GrowthPictures'
import { STAGE_NAMES, ACCESSORY_NAMES, BODY, COLOR_NAMES, DECOR, GLASSES, MOSS, POTS, STANDS, describe, FLOWER_NAMES } from './kokedamaNames'
import InteractiveKokedama from './InteractiveKokedama'
import { ShelfPicture, StorePicture, TAB_ICONS } from './shopPictures'
import KokedamaHeader from './ui/components/KokedamaHeader'
import { PIC } from './ui/components/picturePalette'
import { tr } from './i18n'
import type { KokedamaColor, KokedamaStage, KokedamaView, ShelvedKokedama, SpoonStatus } from './types'
import './KokedamaPage.css'

const KINDS = [
  { id: 'COLOR', name: '색', items: [] },
  { id: 'GLASSES', name: '안경', items: GLASSES },
  { id: 'DECOR', name: '장식', items: DECOR },
  { id: 'STAND', name: '받침', items: STANDS },
  { id: 'POT', name: '화분', items: POTS },
] as const
type Kind = (typeof KINDS)[number]['id']

const COLOR_ICON = (
  <svg viewBox="0 0 24 24" aria-hidden="true">
    <circle cx="8" cy="8" r="5.5" fill={PIC.green} />
    <circle cx="16.5" cy="10" r="5" fill={PIC.redLight} />
    <circle cx="11" cy="17" r="5" fill={PIC.amberLight} />
  </svg>
)

const CHECK = (
  <svg className="kokedama-check" viewBox="0 0 24 24" aria-hidden="true">
    <circle cx="12" cy="12" r="12" fill={PIC.green} />
    <path d="M6.5 12.5l3.5 3.5 7.5-8" fill="none" stroke={PIC.paper} strokeWidth="3" strokeLinecap="round" strokeLinejoin="round" />
  </svg>
)

type Props = {
  health?: KokedamaHealth
  onBack: () => void
  onOpenShop: () => void
  onOpenShowcase?: () => void
  onOpenCalendar?: () => void
  spoons?: SpoonStatus | null
}

const STAGES: [KokedamaStage, number][] = [['EARLY', 0], ['MIDDLE', 700], ['LATE', 2100]]

function StageHelp({ color }: { color: KokedamaColor }) {
  return (
    <HelpTip label={tr('자라는 단계 설명')}>
      {STAGES.map(([stage, threshold]) => (
        <span key={stage} className="kokedama-help-row">
          <Kokedama stage={stage} color={color} accessories={[]} label="" />
          <span><strong>{tr(STAGE_NAMES[stage])}</strong>{tr('새싹 {0}', threshold)}</span>
        </span>
      ))}
      <span className="kokedama-help-foot">{tr('체크인하면 무료로 물을 줘요.')}</span>
    </HelpTip>
  )
}

const shelvedText = ({ stage, color, accessories, flower }: ShelvedKokedama) =>
  stage === 'RESTING' ? tr('아무것도 하지 않은 달의 잠든 이끼풀') : describe(stage, color, accessories, flower ?? undefined)

const shelvedMonth = ({ month }: ShelvedKokedama) => tr('{0}년 {1}월', month.slice(0, 4), Number(month.slice(5)))

const ShelvedPicture = ({ past }: { past: ShelvedKokedama }) => past.stage === 'RESTING'
  ? <RestingKokedama label={shelvedText(past)} />
  : <Kokedama stage={past.stage} color={past.color} accessories={past.accessories} flower={past.flower ?? undefined} label={shelvedText(past)} />

function KokedamaPage({ health, onBack, onOpenShop, onOpenShowcase, onOpenCalendar, spoons }: Props) {
  const growth = spoons?.growth
  const [care, setCare] = useState<Care>()
  useEffect(() => {
    if (!care) return
    const timer = window.setTimeout(() => setCare(undefined), care === 'flex' ? 3250 : care === 'dip' ? 4200 : 2600)
    return () => window.clearTimeout(timer)
  }, [care])
  const [view, setView] = useState<KokedamaView | null>(null)
  const [shelf, setShelf] = useState<ShelvedKokedama[] | null>(null)
  const [asking, setAsking] = useState<KokedamaColor | null>(null)
  const [kind, setKind] = useState<Kind>('COLOR')
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const [status, setStatus] = useState('')
  // 확대 보기를 닫으면 선택했던 달로 초점을 돌려준다.
  const [picked, setPicked] = useState<{ month: string; big: boolean } | null>(null)
  const shelfDialog = useRef<HTMLDialogElement>(null)

  useEffect(() => {
    let cancelled = false
    void api<KokedamaView>('GET', '/api/kokedama').then((result) => {
      if (cancelled) return
      if (result.ok && result.data !== null) setView(result.data)
      else setError(result.message)
    })
    // 선반 조회가 실패해도 이번 달 이끼풀은 돌볼 수 있어야 한다.
    void api<ShelvedKokedama[]>('GET', '/api/kokedama/shelf').then((result) => {
      if (!cancelled && result.ok) setShelf(result.data)
    })
    return () => { cancelled = true }
  }, [])

  async function change(method: 'POST' | 'PUT', path: string, body: unknown, done: (next: KokedamaView) => string) {
    if (busy) return
    setBusy(true)
    setAsking(null)
    setError('')
    setStatus('')
    const result = await api<KokedamaView>(method, `/api/kokedama/${path}`, body)
    setBusy(false)
    if (!result.ok || result.data === null) {
      setError(result.message)
      return
    }
    setView(result.data)
    setStatus(done(result.data))
  }

  function water(current: KokedamaView) {
    void change('POST', 'water', { waterUsed: current.waterUsed }, () => {
      setCare('dip')
      return tr('물을 줬어요.')
    })
  }

  function changeFlower(current: KokedamaView) {
    void change('POST', 'flower', { seedUsed: current.seedUsed ?? 0 }, (next) =>
      next.flower ? tr('꽃이 바뀌었어요: {0}', tr(FLOWER_NAMES[next.flower])) : '')
  }

  function pickColor(color: KokedamaColor) {
    void change('PUT', 'color', { color }, () => tr('{0} 색으로 바꿨어요.', tr(COLOR_NAMES[color])))
  }

  const attached = view?.accessories.filter((each) => each.attached).map((each) => each.item) ?? []
  const big = picked?.big ? shelf?.find((past) => past.month === picked.month) : undefined
  return (
    <div className="kokedama-page">
      <KokedamaHeader
        section="kokedama"
        title={tr('이끼풀')}
        onBack={onBack}
        onOpen={(target) => {
          if (target === 'shop') onOpenShop()
          else if (target === 'showcase') onOpenShowcase?.()
        }}
        onOpenCalendar={onOpenCalendar}
        spoons={spoons}
      />

      {error !== '' && (
        <p className="error" role="alert">
          {error}
        </p>
      )}
      {view === null && error === '' && <p className="sub">{tr('불러오는 중...')}</p>}

      {view !== null && (
        <div className="kokedama-layout">
          <section className="panel kokedama-home" aria-labelledby="kokedama-title">
            <figure className="kokedama-stage @container">
              <InteractiveKokedama
                hydrated={!!growth?.checkedIn || !!view.waterUsed}
                key={view.month}
                view={view}
                health={health}
                care={care}
                onTap={() => setCare(undefined)}
                title={<h2 id="kokedama-title">{tr('{0}월의 이끼풀', Number(view.month.slice(5)))}</h2>}
              />
              {shelf !== null && (
                <button
                  type="button"
                  className="absolute right-2.5 top-2.5 @max-[12.5rem]:top-12 z-10 inline-flex min-h-9 items-center gap-1 rounded-full border border-light-outline-variant bg-light-surface-container-lowest/95 px-2.5 font-label text-label-md text-light-on-surface shadow-sm dark:border-dark-outline-variant dark:bg-dark-surface-container/95 dark:text-dark-on-surface"
                  aria-haspopup="dialog"
                  aria-label={tr('선반')}
                  title={tr('선반')}
                  onClick={() => shelfDialog.current?.showModal()}
                >
                  <ShelfPicture className="size-5 shrink-0" />
                  <span className="@max-[18.25rem]:hidden">{tr('선반 보기')}</span>
                </button>
              )}
            </figure>
            <div className="kokedama-play">
              <button type="button" className="btn-secondary" disabled={busy || !!care} onClick={() => setCare('flex')}>{tr('근육 자랑')}</button>
              <button type="button" className="btn-secondary" disabled={busy || !!care} onClick={() => setCare('squeeze')}>{tr('물기 짜기')}</button>
            </div>
            <div className="kokedama-water">
              {health && growth && (
                <div className="weekly-balance mb-4 flex flex-col gap-2" data-zone={health.tone} style={balanceStyle(growth)}>
                  <div className="flex items-center gap-1 text-sm text-light-on-surface dark:text-dark-on-surface">
                    <strong>{healthLabel(health)}</strong>
                    <HelpTip label={tr('오늘의 균형')}>
                      {tr('라벨 일정을 완료하고 가운데에 머물면 자정에 새싹을 가장 많이 받아요.')}
                    </HelpTip>
                    <span className="ml-auto inline-flex items-center gap-1 text-xs font-semibold"><SproutPicture className="size-4" />{tr('최대 +100')}</span>
                  </div>
                  <span aria-hidden="true" className="weekly-track" />
                </div>
              )}
              <p>
                <strong className="inline-flex items-center gap-1"><SproutPicture />{tr(STAGE_NAMES[view.stage])}{' '}
                  {growth && (view.stage === 'LATE' ? tr('새싹 {0}', growth.sprouts) : `${growth.sprouts} / ${view.stage === 'EARLY' ? 700 : 2100}`)}
                </strong>
                <StageHelp color={view.color} />
              </p>
              <button type="button" className="btn-primary" disabled={busy || !!care || !!view.waterUsed || growth?.checkedIn} onClick={() => water(view)}>
                {view.waterUsed || growth?.checkedIn ? tr('물을 줬어요.') : tr('체크인하면 무료로 물을 줘요.')}
              </button>
              {(view.seedLeft ?? 0) > 0 && (
                <button type="button" className="btn-secondary kokedama-seed" disabled={busy} onClick={() => changeFlower(view)}>
                  {tr('랜덤 꽃 바꾸기 ({0}개 남음)', view.seedLeft ?? 0)}
                </button>
              )}
            </div>
            <p className="status" role="status">
              {status}
            </p>
          </section>

          {spoons?.marketUnlocked && <section className="panel kokedama-side" aria-label={tr('이끼풀 꾸미기')}>
            <div className="kokedama-tabs" role="group" aria-label={tr('물건 종류')}>
              {KINDS.map(({ id, name }) => (
                <button key={id} type="button" aria-pressed={id === kind} onClick={() => { setKind(id); setAsking(null) }}>
                  {id === 'COLOR' ? COLOR_ICON : TAB_ICONS[id]}
                  {tr(name)}
                </button>
              ))}
            </div>
            {kind === 'COLOR' ? (
              <>
                <p className="sub small">
                  {tr('새 색은 영양제 1개로 얻어요. 얻은 색은 이번 달 동안 자유롭게 바꿀 수 있어요. 영양제 {0}개 남음', view.nutrientLeft)}
                </p>
                <div className="kokedama-choices">
                  {(Object.keys(COLOR_NAMES) as KokedamaColor[]).map((color) => {
                    const owned = view.ownedColors.includes(color)
                    return (
                      <button
                        key={color}
                        type="button"
                        aria-pressed={view.color === color}
                        aria-label={owned ? tr(COLOR_NAMES[color]) : tr('{0}, 영양제 필요', tr(COLOR_NAMES[color]))}
                        disabled={busy || view.color === color || (!owned && view.nutrientLeft === 0)}
                        // 새 색을 얻으면 영양제 사용을 취소할 수 없어 확인을 받는다.
                        onClick={() => owned ? pickColor(color) : setAsking(color)}
                      >
                        <span className="kokedama-swatch" style={{ backgroundColor: MOSS[color] }} aria-hidden="true" />
                        {tr(COLOR_NAMES[color])}
                        <span className="sub small">{view.color === color ? tr('사용 중') : owned ? tr('얻음') : tr('영양제 1개')}</span>
                      </button>
                    )
                  })}
                </div>
                {asking !== null && (
                  <div className="ask" role="group" aria-label={tr('새 색 얻기')}>
                    <span>{tr('영양제 1개를 써서 {0} 색을 얻을까요?', tr(COLOR_NAMES[asking]))}</span>
                    <button key={asking} type="button" className="btn-primary" autoFocus disabled={busy} onClick={() => pickColor(asking)}>{tr('얻기')}</button>
                    <button type="button" className="btn-secondary" onClick={() => setAsking(null)}>{tr('취소')}</button>
                  </div>
                )}
              </>
            ) : (
              <>
                <p className="kokedama-rule">
                  {kind === 'DECOR' && <strong>{tr('옆에 놓는 장식 {0} / 2', attached.filter((item) => DECOR.includes(item) && !BODY.includes(item)).length)}</strong>}
                  <span className="sub small">{tr('누르면 달고, 다시 누르면 떼요.')}</span>
                </p>
                <div className="kokedama-choices">
                  {view.accessories.filter(({ item }) => (KINDS.find((each) => each.id === kind)!.items as readonly string[]).includes(item)).map(({ item, attached: on }) => (
                    <button
                      key={item}
                      type="button"
                      aria-pressed={on}
                      disabled={busy}
                      onClick={() => void change('PUT', 'accessory', { item, attached: !on }, () =>
                        on ? tr('{0}: 떼어서 보관함에 넣었어요.', tr(ACCESSORY_NAMES[item])) : tr('{0}: 달았어요.', tr(ACCESSORY_NAMES[item])))}
                    >
                      {on && CHECK}
                      <AccessoryPicture item={item} />
                      {tr(ACCESSORY_NAMES[item])}
                    </button>
                  ))}
                  <button type="button" className="kokedama-more" onClick={onOpenShop}>
                    <StorePicture />
                    {tr('상점에서 더 보기')}
                  </button>
                </div>
              </>
            )}
          </section>}
        </div>
      )}

      {shelf !== null && (
        // 내용 전체가 .kokedama-shelf-body 안에 있어 배경을 누른 경우에만 대상이 dialog다.
        <dialog ref={shelfDialog} className="kokedama-shelf-dialog" aria-labelledby="kokedama-shelf-title" onClose={() => setPicked(null)} onClick={(e) => { if (e.target === e.currentTarget) e.currentTarget.close() }}>
          <div className="kokedama-shelf-body">
            <div className="kokedama-shelf-head">
              {big && (
                <button type="button" className="btn-secondary" autoFocus onClick={() => setPicked({ month: big.month, big: false })}>
                  {tr('선반')}
                </button>
              )}
              <h2 id="kokedama-shelf-title" className={big && 'kokedama-shelf-month'}>{big ? shelvedMonth(big) : tr('선반')}</h2>
              <button type="button" className="btn-secondary" onClick={() => shelfDialog.current?.close()}>{tr('닫기')}</button>
            </div>
            {!big && growth?.achievements && <AchievementPanel growth={growth} />}
            {big ? (
              <div className="kokedama-shelf-big">
                <ShelvedPicture past={big} />
                <p>{shelvedText(big)}</p>
              </div>
            ) : (
              <p className="sub small">
                {shelf.length === 0
                  ? tr('내 이끼풀의 매월 마지막 모습이 여기에 남아요.')
                  : tr('지난달까지 키운 이끼풀이에요. 누르면 크게 볼 수 있어요.')}
              </p>
            )}
            {!big && shelf.length > 0 && (
              <ul className="kokedama-shelf">
                {shelf.map((past) => (
                  <li key={past.month}>
                    <button
                      type="button"
                      aria-label={tr('{0} 크게 보기', `${shelvedMonth(past)}, ${shelvedText(past)}`)}
                      autoFocus={past.month === picked?.month}
                      onClick={() => setPicked({ month: past.month, big: true })}
                    >
                      <ShelvedPicture past={past} />
                      <span>{shelvedMonth(past)}</span>
                    </button>
                  </li>
                ))}
              </ul>
            )}
          </div>
        </dialog>
      )}
    </div>
  )
}

type ShowcaseProps = {
  onBack: () => void
  onOpenKokedama?: () => void
  onOpenShop?: () => void
  onOpenCalendar?: () => void
  spoons?: SpoonStatus | null
}

export function ShowcasePage({ onBack, onOpenKokedama, onOpenShop, onOpenCalendar, spoons }: ShowcaseProps) {
  const [shelf, setShelf] = useState<ShelvedKokedama[] | null>(null)
  const [error, setError] = useState('')
  const [picked, setPicked] = useState<string | null>(null)

  useEffect(() => {
    let cancelled = false
    void api<ShelvedKokedama[]>('GET', '/api/kokedama/shelf').then((result) => {
      if (cancelled) return
      if (result.ok && result.data !== null) setShelf(result.data)
      else setError(result.message)
    })
    return () => { cancelled = true }
  }, [])

  const big = picked ? shelf?.find((past) => past.month === picked) : undefined
  return (
    <div className="kokedama-page">
      <KokedamaHeader
        section="showcase"
        title={tr('진열장')}
        onBack={onBack}
        onOpen={(target) => {
          if (target === 'kokedama') onOpenKokedama?.()
          else if (target === 'shop') onOpenShop?.()
        }}
        onOpenCalendar={onOpenCalendar}
        spoons={spoons}
      />
      {!big && spoons?.growth?.achievements && <AchievementPanel marketUnlocked={spoons.marketUnlocked} growth={spoons.growth} />}
      {error !== '' && <p className="error" role="alert">{error}</p>}
      {shelf === null && error === '' && <p className="sub">{tr('불러오는 중...')}</p>}
      {shelf !== null && (
        <section className="panel kokedama-showcase" aria-label={tr('진열장')}>
          {big ? (
            <>
              <div className="kokedama-shelf-head">
                <button type="button" className="btn-secondary" onClick={() => setPicked(null)}>{tr('진열장')}</button>
                <h2 className="kokedama-shelf-month">{shelvedMonth(big)}</h2>
              </div>
              <div className="kokedama-shelf-big">
                <ShelvedPicture past={big} />
                <p>{shelvedText(big)}</p>
              </div>
            </>
          ) : (
            <>
              <p className="sub small">
                {shelf.length === 0
                  ? tr('내 이끼풀의 매월 마지막 모습이 여기에 남아요.')
                  : tr('지난달까지 키운 이끼풀이에요. 누르면 크게 볼 수 있어요.')}
              </p>
              {shelf.length > 0 && (
                <ul className="kokedama-shelf">
                  {shelf.map((past) => (
                    <li key={past.month}>
                      <button
                        type="button"
                        aria-label={tr('{0} 크게 보기', `${shelvedMonth(past)}, ${shelvedText(past)}`)}
                        onClick={() => setPicked(past.month)}
                      >
                        <ShelvedPicture past={past} />
                        <span>{shelvedMonth(past)}</span>
                      </button>
                    </li>
                  ))}
                </ul>
              )}
            </>
          )}
        </section>
      )}
    </div>
  )
}

export default KokedamaPage
