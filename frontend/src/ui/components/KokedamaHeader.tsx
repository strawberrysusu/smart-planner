// 이끼풀·상점·진열장 화면의 공통 머리말. 뒤로 가기와 제목, 보유 이슬, 화면 이동 단추를 같은 자리에 둔다.
import type { ReactNode } from 'react'
import { tr } from '../../i18n'
import { CalendarPicture } from '../../shopPictures'
import type { SpoonStatus } from '../../types'
import BackLink from './BackLink'
import { SproutPicture } from './GrowthPictures'
import { DropPicture } from './DropPicture'
import { MossPicture } from './MossPicture'
import { ShelfPicture } from './ShelfPicture'
import { StorePicture } from './StorePicture'

export type KokedamaSection = 'kokedama' | 'shop' | 'showcase'

const SECTIONS = [
  { id: 'kokedama', label: '이끼풀', Picture: MossPicture },
  { id: 'shop', label: '상점', Picture: StorePicture },
  { id: 'showcase', label: '진열장', Picture: ShelfPicture },
] as const

type Props = {
  section: KokedamaSection
  title: string
  onBack: () => void
  onOpen?: (section: KokedamaSection) => void
  onOpenCalendar?: () => void
  spoons?: Pick<SpoonStatus, 'balance' | 'unlimited' | 'growth' | 'marketUnlocked'> | null
  topRight?: ReactNode
  dewHelp?: ReactNode
  dewClassName?: string
}

const NAV_BUTTON = 'inline-flex min-h-10 items-center justify-center gap-1.5 rounded-full border px-3 font-label text-label-md whitespace-nowrap transition-colors sm:px-4'

export default function KokedamaHeader({ section, title, onBack, onOpen, onOpenCalendar, spoons, topRight, dewHelp, dewClassName = '' }: Props) {
  const amount = spoons?.unlimited ? '∞' : spoons?.balance
  return (
    <header className="grid grid-cols-[minmax(0,1fr)_auto] items-center gap-2 lg:flex lg:gap-4 text-light-on-surface dark:text-dark-on-surface">
      <div className="flex min-w-0 items-center gap-2 lg:gap-3">
        <BackLink className="max-sm:size-11 max-sm:min-w-0! max-sm:shrink-0 max-sm:px-0! max-sm:text-[0px]! max-sm:gap-0!" onClick={onBack} label={tr('돌아가기')} />
        <h1 className="m-0 truncate font-headline text-headline-md text-light-on-surface dark:text-dark-on-surface sm:text-headline-lg">
          {title}
        </h1>
      </div>
      <nav aria-label={tr('이끼풀 메뉴')} className="order-last col-span-full grid grid-cols-3 gap-2 lg:order-none lg:flex lg:flex-1 lg:justify-center">
        {SECTIONS.map(({ id, label, Picture }) => {
          const active = id === section
          return (
            <button
              key={id}
              type="button"
              aria-current={active ? 'page' : undefined}
              onClick={() => { if (!active) onOpen?.(id) }}
              className={`${NAV_BUTTON} max-lg:min-h-11 max-lg:px-1! max-sm:gap-1! max-[400px]:flex-col max-[400px]:py-1 ${
                active
                  ? 'border-light-primary bg-light-primary text-light-on-primary font-semibold dark:border-dark-primary dark:bg-dark-primary dark:text-dark-on-primary'
                  : 'border-light-outline-variant bg-light-surface-container-lowest text-light-on-surface hover:bg-light-surface-container-high dark:border-dark-outline-variant dark:bg-dark-surface-container-low dark:text-dark-on-surface dark:hover:bg-dark-surface-container-high'
              }`}
            >
              <Picture className="size-6 shrink-0" />
              <span>{tr(label)}</span>
            </button>
          )
        })}
      </nav>
      <div className="flex items-center gap-1 lg:gap-2">
        {onOpenCalendar && (
          <button
            type="button"
            onClick={onOpenCalendar}
            className={`${NAV_BUTTON} max-sm:size-11 max-sm:p-0! border-transparent bg-transparent text-light-on-surface-variant hover:bg-light-surface-container-high dark:text-dark-on-surface-variant dark:hover:bg-dark-surface-container-high`}
          >
            <CalendarPicture className="size-6 shrink-0" />
            <span className="max-sm:sr-only">{tr('캘린더')}</span>
          </button>
        )}
        {topRight}
        {section === 'kokedama' && spoons?.growth && <span className="inline-flex items-center gap-1 text-sm font-semibold tabular-nums">
          <SproutPicture />{tr('새싹 {0}', spoons.growth.sprouts)}
        </span>}
        {(section === 'shop' || (section === 'showcase' && spoons?.marketUnlocked)) && amount !== undefined && (
          <div className={`${dewClassName} inline-flex min-h-9 items-center gap-1.5 rounded-full border border-light-outline-variant bg-light-surface-container-lowest px-3 text-light-on-surface dark:border-dark-outline-variant dark:bg-dark-surface-container-low dark:text-dark-on-surface`.trim()}>
            <DropPicture className="size-5 shrink-0" />
            <span className="font-mono text-mono-md font-semibold tabular-nums">{tr('{0} 이슬', amount)}</span>
            {dewHelp}
          </div>
        )}
      </div>
    </header>
  )
}
