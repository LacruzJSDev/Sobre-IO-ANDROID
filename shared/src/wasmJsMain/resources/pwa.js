// Installable web app: registers the service worker and keeps the browser's install prompt for the app to use.
// A same-origin file (not inline) because the CSP of /app/ allows no other script than the WasmGC check of index.html.
window.sobreioPwa = {
    deferred: null,
    // Opens the browser's install prompt (Chrome and Edge); it can be used once
    install() {
        const event = this.deferred;
        this.deferred = null;
        if (event) event.prompt();
    },
};
window.addEventListener('beforeinstallprompt', (event) => {
    event.preventDefault();
    window.sobreioPwa.deferred = event;
});
window.addEventListener('appinstalled', () => { window.sobreioPwa.deferred = null; });
if ('serviceWorker' in navigator) {
    window.addEventListener('load', () => {
        navigator.serviceWorker.register('sw.js', { scope: './', updateViaCache: 'none' }).catch(() => {});
    });
}

// Starts downloading the wasm modules (6 MB compressed) at once, in parallel with sobreio.js, instead of after it has
// loaded and run: the distribution writes their names, named after their content, in place of the placeholder
// (shared/build.gradle.kts); in a development run it stays and nothing is preloaded. Same WasmGC check as index.html,
// so a browser that cannot open the app downloads nothing.
(() => {
    const files = '__WASM_FILES__'.split(',').filter((file) => file.endsWith('.wasm'));
    let wasmGc = false;
    try {
        wasmGc = WebAssembly.validate(new Uint8Array([0, 97, 115, 109, 1, 0, 0, 0, 1, 5, 1, 95, 1, 120, 0]));
    } catch (e) { /* no WebAssembly */ }
    if (!wasmGc) return;
    for (const file of files) {
        const link = document.createElement('link');
        link.rel = 'preload';
        link.as = 'fetch';
        link.crossOrigin = 'anonymous';
        link.href = file;
        document.head.appendChild(link);
    }
})();
