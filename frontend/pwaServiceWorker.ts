import { createHash } from 'node:crypto'
import { existsSync, readdirSync, readFileSync, writeFileSync } from 'node:fs'
import { join, relative, sep } from 'node:path'
import type { Plugin, ResolvedConfig } from 'vite'

const IGNORED = new Set(['sw.js', 'version.json'])

function listFiles(dir: string, current = dir): string[] {
  return readdirSync(current, { withFileTypes: true }).flatMap((entry) => {
    const path = join(current, entry.name)
    return entry.isDirectory() ? listFiles(dir, path) : [path]
  })
}

function buildServiceWorker(outDir: string) {
  const files = listFiles(outDir)
    .map((path) => ({
      path,
      url: '/' + relative(outDir, path).split(sep).join('/'),
    }))
    .filter(({ url }) => !IGNORED.has(url.slice(1)))
    .sort((a, b) => a.url.localeCompare(b.url))

  const hash = createHash('sha256')
  for (const file of files) {
    hash.update(file.url)
    hash.update('\0')
    hash.update(readFileSync(file.path))
  }
  const version = hash.digest('hex').slice(0, 12)
  const precache = files.map(file => (file.url === '/index.html' ? '/index.html' : file.url))

  const source = `const VERSION = ${JSON.stringify(version)};
const PRECACHE = ${JSON.stringify(precache)};
const CACHE_PREFIX = 'pentask-';
const CACHE_NAME = CACHE_PREFIX + VERSION;
const SHELL_URL = '/index.html';
const OFFLINE_URL = '/offline.html';

self.addEventListener('install', (event) => {
  event.waitUntil((async () => {
    const cache = await caches.open(CACHE_NAME);
    await cache.addAll(PRECACHE);
  })());
});

self.addEventListener('activate', (event) => {
  event.waitUntil((async () => {
    const keys = await caches.keys();
    await Promise.all(keys
      .filter((key) => key.startsWith(CACHE_PREFIX) && key !== CACHE_NAME)
      .map((key) => caches.delete(key)));
    await self.clients.claim();
  })());
});

self.addEventListener('message', (event) => {
  if (event.data && event.data.type === 'SKIP_WAITING') {
    void self.skipWaiting();
  }
});

function bypass(request, url) {
  if (request.method !== 'GET') return true;
  if (url.origin !== self.location.origin) return true;
  return url.pathname.startsWith('/api/')
    || url.pathname.startsWith('/oauth/')
    || url.pathname === '/sw.js'
    || url.pathname === '/version.json'
    || url.pathname === '/deploy-status.json';
}

self.addEventListener('fetch', (event) => {
  const request = event.request;
  const url = new URL(request.url);
  if (bypass(request, url)) return;

  if (request.mode === 'navigate') {
    event.respondWith((async () => {
      try {
        return await fetch(request);
      } catch {
        const shell = await caches.match(SHELL_URL);
        if (shell) return shell;
        const offline = await caches.match(OFFLINE_URL);
        if (offline) return offline;
        return new Response('<!doctype html><meta charset="utf-8"><title>Offline</title><p>You are offline.</p>', {
          status: 503,
          headers: { 'Content-Type': 'text/html; charset=utf-8' },
        });
      }
    })());
    return;
  }

  if (url.pathname.startsWith('/assets/')) {
    event.respondWith((async () => {
      const cached = await caches.match(request);
      if (cached) return cached;
      const response = await fetch(request);
      if (response.ok) {
        const cache = await caches.open(CACHE_NAME);
        await cache.put(request, response.clone());
      }
      return response;
    })());
    return;
  }

  event.respondWith((async () => {
    const cached = await caches.match(request);
    if (cached) return cached;
    return fetch(request);
  })());
});
`
  writeFileSync(join(outDir, 'sw.js'), source)
}

export function pwaServiceWorker(): Plugin {
  let config: ResolvedConfig
  return {
    name: 'pwa-service-worker',
    apply: 'build',
    enforce: 'post',
    configResolved(resolved) {
      config = resolved
    },
    closeBundle() {
      if (!existsSync(config.build.outDir)) return
      buildServiceWorker(config.build.outDir)
    },
  }
}
