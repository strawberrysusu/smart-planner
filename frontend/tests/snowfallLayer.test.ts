import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import { test } from 'node:test'
import { createElement } from 'react'
import { renderToStaticMarkup } from 'react-dom/server'
import { createServer } from 'vite'

test('눈은 설정·목표 패널의 콘텐츠 뒤에 놓이고 입력을 가로채지 않는다', async t => {
  const vite = await createServer({ configFile: false, server: { middlewareMode: true, hmr: false, watch: null } })
  t.after(() => vite.close())
  const { PlannerFeaturePanels } = await vite.ssrLoadModule('/src/PlannerFeaturePanels.tsx')
  t.mock.timers.enable({ apis: ['Date'], now: Date.UTC(2026, 11, 15) })
  for (const panel of ['settings', 'goals']) {
    const html = renderToStaticMarkup(createElement(PlannerFeaturePanels, { panel, featurePanel: panel }))
    assert.match(html, /class="feature-shell"[^>]*><div class="snowfall".*?<\/div><div class="feature-shell-inner"/s)
  }
  const css = readFileSync(new URL('../src/Snowfall.css', import.meta.url), 'utf8')
  const layer = css.match(/\.snowfall\s*\{([^}]+)\}/)?.[1] ?? ''
  assert.match(layer, /z-index:\s*-1\b/)
  assert.match(layer, /pointer-events:\s*none/)
})
