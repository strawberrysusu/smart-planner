import { Component, type ErrorInfo, type ReactNode } from 'react'
import { clearAllDrafts } from './drafts'
import { recordErrorDiagnostic } from './errorDiagnostics'
import { tr } from './i18n'
import './ErrorBoundary.css'

export type ErrorBoundaryProps = {
  children: ReactNode
  /** A stable name for diagnostics, such as "login" or "calendar". */
  scope?: string
  /** Changing this value clears the error and mounts the children again. */
  resetKey?: unknown
  title?: string
  /** Renders the fallback as a centered overlay for dialogs and modals. */
  overlay?: boolean
  onError?: (error: Error, info: ErrorInfo) => void
  onReset?: () => void
  onReload?: () => void
  onHome?: () => void
  onClearDrafts?: () => void
}

type State = {
  error: Error | null
  resetKey: unknown
}

function asError(value: unknown): Error {
  if (value instanceof Error) return value
  if (typeof value === 'string') return new Error(value)
  try {
    return new Error(`Non-error thrown: ${String(value)}`)
  } catch {
    return new Error('Unknown error')
  }
}

function reloadPage() {
  if (typeof window !== 'undefined') window.location.reload()
}

function goHome() {
  if (typeof window !== 'undefined') window.location.assign('/')
}

export function ErrorFallback(props: {
  error: Error
  scope?: string
  title?: string
  overlay?: boolean
  onReload: () => void
  onHome: () => void
  onClearDrafts: () => void
}) {
  return (
    <section className={`error-boundary${props.overlay ? ' error-boundary-overlay' : ''}`} role="alert" aria-live="assertive" data-error-boundary>
      <div className="error-boundary-card">
        <span className="error-boundary-icon" aria-hidden="true">
          <span className="material-symbols-outlined">error</span>
        </span>
        <h1>{props.title ?? tr('화면을 표시하지 못했어요')}</h1>
        <p className="error-boundary-message">{tr('저장된 자료는 그대로예요. 다시 불러오거나 홈으로 돌아가세요.')}</p>
        <div className="error-boundary-actions">
          <button type="button" data-error-action="reload" onClick={props.onReload}>
            {tr('다시 불러오기')}
          </button>
          <button type="button" data-error-action="home" onClick={props.onHome}>
            {tr('홈으로')}
          </button>
          <button type="button" data-error-action="clear-drafts" onClick={props.onClearDrafts}>
            {tr('초안 지우기')}
          </button>
        </div>
        <details className="error-boundary-details">
          <summary>
            <span className="material-symbols-outlined error-boundary-chevron" aria-hidden="true">expand_more</span>
            {tr('오류 정보')}
          </summary>
          <div className="error-boundary-details-body">
            <p>{props.error.name}: {props.error.message}</p>
            {props.scope && <p>{tr('화면: {0}', props.scope)}</p>}
          </div>
        </details>
      </div>
    </section>
  )
}

export class ErrorBoundary extends Component<ErrorBoundaryProps, State> {
  state: State = { error: null, resetKey: this.props.resetKey }

  static getDerivedStateFromError(error: unknown): Partial<State> {
    return { error: asError(error) }
  }

  static getDerivedStateFromProps(props: ErrorBoundaryProps, state: State): Partial<State> | null {
    if (Object.is(props.resetKey, state.resetKey)) return null
    return { error: null, resetKey: props.resetKey }
  }

  componentDidCatch(error: unknown, info: ErrorInfo) {
    const normalized = asError(error)
    recordErrorDiagnostic({
      source: 'render',
      scope: this.props.scope,
      error: normalized,
      componentStack: info.componentStack,
    })
    try {
      this.props.onError?.(normalized, info)
    } catch {
      // Diagnostics must never replace the original render failure.
    }
  }

  private reset = () => {
    this.setState({ error: null, resetKey: this.props.resetKey })
    try {
      this.props.onReset?.()
    } catch {
    }
  }

  private reload = () => {
    if (this.props.onReload) {
      this.props.onReload()
      return
    }
    reloadPage()
  }

  private home = () => {
    if (this.props.onHome) {
      this.props.onHome()
      return
    }
    goHome()
  }

  private clearDrafts = () => {
    if (this.props.onClearDrafts) {
      this.props.onClearDrafts()
      return
    }
    try {
      clearAllDrafts()
    } catch {
      // The screen can still be recovered when storage is blocked.
    }
    this.reset()
  }

  render() {
    if (this.state.error !== null) {
      return (
        <ErrorFallback
          error={this.state.error}
          scope={this.props.scope}
          title={this.props.title}
          overlay={this.props.overlay}
          onReload={this.reload}
          onHome={this.home}
          onClearDrafts={this.clearDrafts}
        />
      )
    }
    return this.props.children
  }
}

export default ErrorBoundary
