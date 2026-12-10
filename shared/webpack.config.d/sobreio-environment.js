// Tells the web app which Supabase project it talks to (docs/architecture.md, "Configuration"): SOBREIO_PRODUCTION is
// true in the bundle of wasmJsBrowserDistribution (webpack's production mode: the published app, AppConfig.PRODUCTION)
// and false under wasmJsBrowserDevelopmentRun (the local stack, AppConfig.DEVELOPMENT). Main.kt reads it through js().
// In a function: every file of webpack.config.d is pasted into the same generated webpack.config.js.
(function () {
  const { DefinePlugin } = require('webpack');
  config.plugins = config.plugins || [];
  config.plugins.push(new DefinePlugin({ SOBREIO_PRODUCTION: JSON.stringify(config.mode === 'production') }));
})();
