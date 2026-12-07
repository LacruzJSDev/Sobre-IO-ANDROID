// Service worker of the web app (scope /app/). It exists so browsers treat the app as installable and so an installed
// app opens offline to the shell; the data always comes from Supabase and is never cached here.
// "__VERSION__" is replaced by the release version when the resources are processed (shared/build.gradle.kts).
const CACHE = 'sobreio-__VERSION__';
const SHELL = ['./', 'index.html', 'pwa.js', 'manifest.webmanifest'];

self.addEventListener('install', (event) => {
    event.waitUntil(caches.open(CACHE).then((cache) => cache.addAll(SHELL.map((url) => new Request(url, { cache: 'reload' })))));
    self.skipWaiting();
});

self.addEventListener('activate', (event) => {
    event.waitUntil(
        caches.keys()
            .then((keys) => Promise.all(keys.filter((key) => key !== CACHE).map((key) => caches.delete(key))))
            .then(() => self.clients.claim()),
    );
});

self.addEventListener('fetch', (event) => {
    const request = event.request;
    const url = new URL(request.url);
    // Supabase and every other origin go straight to the network, and so does anything that is not a plain GET
    if (request.method !== 'GET' || url.origin !== self.location.origin) return;
    if (!url.pathname.startsWith(new URL('./', self.location.href).pathname)) return;
    // .wasm files are named after their content: the cache is always right and saves 6 MB
    const contentNamed = url.pathname.endsWith('.wasm');
    event.respondWith(contentNamed ? cacheFirst(request) : networkFirst(request));
});

async function store(request, response) {
    if (response.ok) {
        const cache = await caches.open(CACHE);
        await cache.put(request, response.clone());
    }
    return response;
}

async function cacheFirst(request) {
    return (await caches.match(request)) || store(request, await fetch(request));
}

// Network first, so a release is picked up at once; the cache answers only when there is no connection
async function networkFirst(request) {
    try {
        return await store(request, await fetch(request));
    } catch (error) {
        const cached = await caches.match(request, { ignoreSearch: true });
        if (cached) return cached;
        if (request.mode === 'navigate') {
            const shell = await caches.match('index.html');
            if (shell) return shell;
        }
        throw error;
    }
}
