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
