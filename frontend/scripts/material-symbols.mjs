import { readFileSync, readdirSync } from 'node:fs'
import { dirname, resolve, relative } from 'node:path'
import { fileURLToPath } from 'node:url'
import { parseSync } from 'vite'
import { openSync } from 'fontkit'

const here = dirname(fileURLToPath(import.meta.url))
const frontend = resolve(here, '..')
const marker = /material-symbols-outlined|Material Symbols Outlined|\bSETTINGS_ROW_ICON\b/
const iconKey = /^(?:icon|iconName|[a-zA-Z]+Icon)$/
const key = n => n?.name ?? n?.value

function walk(node, visit) {
  if (!node?.type) return
  visit(node)
  for (const child of Object.values(node)) {
    if (Array.isArray(child)) child.forEach(item => walk(item, visit))
    else if (child?.type) walk(child, visit)
  }
}

export function scan(file, source, aliases = []) {
  const names = new Set()
  let sites = 0, dynamic = 0
  const text = n => source.slice(n.start, n.end)
  const fail = n => { throw Error(`${file}:${source.slice(0, n.start).split('\n').length}: unresolved Material Symbol: ${text(n)}`) }
  function add(value) {
    if (!value) return
    if (!/^[a-z0-9_]+$/.test(value)) throw Error(`${file}: invalid Material Symbol: ${value}`)
    names.add(value)
  }

  if (/\.[jt]sx?$/.test(file)) {
    const { program, errors } = parseSync(file, source)
    if (errors.length) throw Error(`${file}: ${errors[0].message}`)
    const bindings = new Map()
    const classes = new Set(aliases)
    walk(program, n => {
      if (n.type !== 'VariableDeclarator' || !n.id.name || !n.init) return
      bindings.set(n.id.name, n.init)
      if (['Literal', 'TemplateLiteral'].includes(n.init.type) && marker.test(text(n.init))) classes.add(n.id.name)
    })
    function collect(n, depth = 0) {
      if (!n || depth > 20) throw Error(`${file}: unresolved icon binding`)
      const next = child => collect(child, depth + 1)
      switch (n.type) {
        case 'JSXText': return add(n.value.trim())
        case 'Literal': return add(n.value)
        case 'ParenthesizedExpression': case 'TSAsExpression': case 'TSSatisfiesExpression': case 'JSXExpressionContainer': case 'ChainExpression': return next(n.expression)
        case 'ConditionalExpression': next(n.consequent); return next(n.alternate)
        case 'LogicalExpression': if (n.operator !== '&&') next(n.left); return next(n.right)
        case 'TemplateLiteral': if (!n.expressions.length) return add(n.quasis[0].value.cooked); break
        case 'Identifier':
          if (bindings.has(n.name)) return next(bindings.get(n.name))
          if (n.name === 'icon') return // JSX props, object fields and tuple columns are scanned below.
          break
        case 'MemberExpression':
          if (iconKey.test(key(n.property))) return
          if (n.computed && bindings.has(n.object.name)) return next(bindings.get(n.object.name))
          break
        case 'ArrayExpression': return n.elements.forEach(next)
        case 'ObjectExpression': return n.properties.forEach(p => next(p.value))
        case 'CallExpression':
          if (n.callee.name === 'labelIcon') return // calendarConfig maps server colours to .icon fields.
      }
      fail(n)
    }
    walk(program, n => {
      if (n.type === 'JSXElement') {
        const attrs = n.openingElement.attributes.filter(a => ['className', 'class', 'style'].includes(a.name?.name))
        if (!attrs.some(a => marker.test(text(a)) || text(a).split(/\W+/).some(word => classes.has(word)))) return
        sites++
        if (n.children.some(c => c.type === 'JSXExpressionContainer')) dynamic++
        n.children.forEach(c => collect(c))
      }
      if (n.type === 'JSXAttribute' && iconKey.test(key(n.name))) collect(n.value)
      if (n.type === 'Property' && iconKey.test(key(n.key)) && !n.shorthand) collect(n.value)
      if (n.type === 'VariableDeclarator' && n.init && iconKey.test(n.id.name) && !classes.has(n.id.name)) collect(n.init)
      if (n.type === 'AssignmentExpression' && iconKey.test(key(n.left.property ?? n.left))) collect(n.right)
      if (n.type === 'CallExpression' && n.callee.property?.name === 'map') {
        const param = n.arguments[0]?.params?.[0]
        if (param?.name === 'icon') {
          const source = n.callee.object
          const list = source.type === 'Identifier' ? bindings.get(source.name) : source
          if (list?.type !== 'ArrayExpression') fail(source)
          for (const item of list.elements) {
            if (item?.type !== 'SpreadElement') { collect(item); continue }
            const map = item.argument
            const callback = map.arguments?.[0]
            const column = callback?.params?.[0]?.elements?.find(e => e?.name === 'icon')
            if (map.callee?.property?.name !== 'map' || !column || callback.body.name !== 'icon') fail(item)
          }
        }
        if (param?.type !== 'ArrayPattern') return
        const index = param.elements.findIndex(e => iconKey.test(e?.name))
        if (index === -1) return
        let rows = n.callee.object
        if (rows.type === 'Identifier') rows = bindings.get(rows.name) ?? rows
        while (['ParenthesizedExpression', 'TSAsExpression', 'TSSatisfiesExpression'].includes(rows.type)) rows = rows.expression
        if (rows.type !== 'ArrayExpression') fail(rows)
        for (const row of rows.elements) collect(row.elements?.[index])
      }
    })
  } else if (file.endsWith('.html')) {
    for (const match of source.matchAll(/<[^>]*(?:material-symbols-outlined|Material Symbols Outlined)[^>]*>([^<]*)</gi)) add(match[1].trim())
  } else if (file.endsWith('.css')) {
    for (const rule of source.matchAll(/([^{}]*)\{([^{}]*)\}/g)) {
      if (marker.test(rule[0])) for (const m of rule[2].matchAll(/content\s*:\s*['"]([^'"]+)['"]/g)) add(m[1])
    }
  } else {
    for (const m of source.matchAll(/\b(?:\w*Icon|icon|iconName)\b["']?\s*[:=,]\s*["']([a-z0-9_]+)["']/g)) add(m[1])
    if (file.endsWith('.java') && /\bString\s+(?:icon|iconName|\w+Icon)\b/.test(source)) {
      throw Error(`${file}: declare a finite server icon mapping before accepting icon strings`)
    }
  }
  return { names, sites, dynamic }
}

export function audit(fontPath = resolve(frontend, 'src/assets/fonts/material-symbols-outlined.woff2')) {
  const font = openSync(fontPath)
  const keep = readFileSync(resolve(here, 'material-symbols.txt'), 'utf8').trim().split(/\s+/)
  const used = new Set()
  let sites = 0, dynamic = 0, files = 0
  const paths = ['src', 'public', '../src/main'].flatMap(dir => {
    const root = resolve(frontend, dir)
    return readdirSync(root, { recursive: true }).map(f => resolve(root, f))
  })
  paths.push(...readdirSync(frontend).filter(f => /\.(?:[jt]sx?|html|css)$/.test(f)).map(f => resolve(frontend, f)))
  const aliases = new Set()
  for (const file of paths.filter(f => /\.[jt]sx?$/.test(f))) {
    const source = readFileSync(file, 'utf8')
    for (const m of source.matchAll(/\bconst\s+(\w+)\s*=\s*['"`][^'"`\n]*material-symbols-outlined/g)) aliases.add(m[1])
  }
  for (const file of paths.filter(f => /\.(?:[jt]sx?|html|css|java|json|properties|sql|ya?ml)$/.test(f))) {
    const result = scan(relative(frontend, file), readFileSync(file, 'utf8'), aliases)
    files++
    sites += result.sites
    dynamic += result.dynamic
    result.names.forEach(name => used.add(name))
  }
  const names = [...used].sort()
  const missing = [...new Set([...names, ...keep])].filter(name => !shapes(font, name))
  return { files, sites, dynamic, listed: keep.length, names, missing, unlisted: names.filter(name => !keep.includes(name)) }
}

export function shapes(font, name) {
  const { glyphs } = font.layout(name)
  return glyphs.length === 1 && glyphs[0].id !== 0 && !font.characterSet.some(c => c < 128 && font.glyphForCodePoint(c).id === glyphs[0].id)
}

if (process.argv[1] === fileURLToPath(import.meta.url)) {
  const result = audit(process.argv[2])
  console.log(JSON.stringify(result, null, 2))
  if (result.missing.length || result.unlisted.length) process.exitCode = 1
}
