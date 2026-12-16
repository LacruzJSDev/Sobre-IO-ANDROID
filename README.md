# Sobre-IO · app Android, iOS y web

Cliente de Sobre-IO para Android (móvil, tablet y plegable), iOS y el navegador, hecho con Kotlin Multiplatform y Compose
Multiplatform: la interfaz, los ViewModels, los repositorios y los modelos se escriben una sola vez en el módulo
`shared`. Todas las reglas del dinero están en la base de datos de Supabase (repositorio `Sobre-IO-DB`); la app muestra
los datos y llama a su API.

Estructura: `shared/` (todo el código compartido y los recursos; su target `wasmJs` es además la app web, con su
cascarón en `shared/src/wasmJsMain`), `app/` (la aplicación Android, solo el cascarón) e `iosApp/` (el proyecto de Xcode,
solo el cascarón).

Normas para agentes de IA (en inglés): [AGENTS.md](AGENTS.md). El código, los comentarios y los commits van en
inglés. La app está en inglés y en español: cada texto que ve el usuario es un recurso con la misma clave en
`shared/src/commonMain/composeResources/values/strings.xml` (inglés, el idioma por defecto) y en `values-es-rES/strings.xml`
(español). En Android 13 o superior se puede elegir el idioma de la app en los ajustes del sistema (la lista de idiomas
está a mano en `app/src/main/res/xml/locales_config.xml`); en iOS se usa el idioma del sistema.

## Estado

Versión **1.5.0** publicada el 2026-12-15. Qué trae cada versión está en [CHANGELOG.md](CHANGELOG.md); la APK firmada y
el zip de la web de cada una, en las *releases* de GitHub. Los planes ya cumplidos (1.0, 1.1 y el orden del código) están
en [docs/historico](docs/historico/).

En resumen: alta con correo y código de 6 dígitos o con Google (Android e iOS); aceptación de los términos y la
privacidad y descarga de todos mis datos; grupos compartidos con invitaciones y papeles; las pestañas Grupo, Cuentas,
Sobres y Movimientos; compromisos, la lista de próximos movimientos y su revisión; importación de extractos del banco en
CSV; exportación de un periodo; informes por filtro y etiqueta; detalle de cada movimiento con su historial de cambios; gráficas que miran
varios periodos hacia delante; tiempo real entre miembros; tablet y plegable con lista y página lado a lado; ayuda enlazada a las
preguntas frecuentes de la web; español e inglés, modo oscuro y colores para daltonismo. La app web (en `/app/` de
`Sobre-IO-WEB`) es la misma y se puede instalar en la pantalla de inicio. Los cierres y los fallos inesperados se
informan a la propia base de datos, sin importes ni nombres, salvo que la persona lo desactive en Perfil (D-62; `docs/architecture.md`, «Error reports»).

Pendiente: Google en la web (la redirección OAuth de Supabase) y el correo propio (los correos de la app salen del
servidor de Supabase). La web y la app web ya tienen su dominio, `sobreio.entramaes.com`.

El [plan de rendimiento](docs/plan-rendimiento.md) (que la app aguante años de movimientos y cargue antes) está cumplido:
se hicieron todas sus fases (del 7 al 9 de diciembre de 2026) y queda como referencia de cómo se midió.

Paquete e identificador de la aplicación: `dev.lacruzjs.sobreio`.

## Requisitos

- Android Studio (versión reciente, con el Android Gradle Plugin 9).
- Un emulador o un móvil con Android 7.0 (API 24) o superior. Para probar tablet y plegable se usan los emuladores
  de Android Studio.
- Para iOS: un Mac con **Xcode** instalado (la app y el simulador no se pueden compilar sin él) y, solo si se cambia
  `iosApp/project.yml`, XcodeGen (`brew install xcodegen`).
- Para la web: nada más, Gradle descarga Node.js, Yarn y Binaryen. Funciona en navegadores con WasmGC: Chrome y Edge
  119+, Firefox 120+ y Safari 18.2+.
- Para trabajar contra la base de datos local: la pila de Supabase en marcha (ver `Sobre-IO-DB/README.md`).

## Abrir y ejecutar

1. Abrir esta carpeta (`Sobre-IO-ANDROID`) en Android Studio y esperar a que sincronice Gradle.
2. Elegir un emulador o el móvil y pulsar *Run*.

Desde la terminal:

    ./gradlew :app:assembleDebug           # genera la APK de depuración en app/build/outputs/apk/debug/
    ./gradlew :app:installDebug            # la instala en el dispositivo conectado
    ./gradlew :shared:testAndroidHostTest  # pruebas unitarias
    ./gradlew :app:lintDebug               # lint de Android

En GitHub, cada pull request compila la app Android y la web, pasa las pruebas y el lint de forma automática, y en un
runner de macOS compila el código compartido para iOS (el proyecto de Xcode no se compila: necesita firma); `main` no
acepta cambios si esa comprobación falla. Las versiones entregadas se publican como *releases* con la APK adjunta (ver «Versiones»).

Para instalarla en el móvil de pruebas sin Android Studio basta con copiar la APK y abrirla (hay que permitir
instalar aplicaciones de origen desconocido).

## Versiones

Cada versión entregada es un tag `vMAYOR.MENOR.PARCHE` en `main` con su GitHub Release y la APK adjunta. Lo que trae
cada una está en [CHANGELOG.md](CHANGELOG.md), en español y escrito para quien usa la app.

**Número de versión.** Sigue [SemVer](https://semver.org/lang/es/): la MENOR sube cuando hay funciones nuevas
(`feat`) y el PARCHE cuando solo hay arreglos (`fix`); la MAYOR, solo con un cambio que obligue a reinstalar o a migrar
datos a mano. Se escribe en un único sitio, `sobreio.version` en `gradle.properties`, y de ahí salen:

| Dónde | Valor | Ejemplo para 1.2.3 |
| --- | --- | --- |
| Android `versionName` | la versión | `1.2.3` |
| Android `versionCode` | mayor·10000 + menor·100 + parche | `10203` |
| iOS `CFBundleShortVersionString` (`iosApp/project.yml` e `Info.plist`) | la versión | `1.2.3` |
| iOS `CFBundleVersion` | el mismo `versionCode` | `10203` |
| Tag de git y Release | `v` + la versión | `v1.2.3` |

Los valores de iOS se escriben a mano en `iosApp/project.yml` (y en el `Info.plist` que genera `xcodegen`); la tarea
`./gradlew :app:checkIosVersion`, que corre en la CI, falla si no coinciden con `gradle.properties`.

**Cómo se anotan los cambios.** Cada PR `feat` o `fix` que se nota al usar la app añade una línea en la sección
«Sin publicar» de `CHANGELOG.md`, en *Novedades*, *Mejoras* o *Arreglos*. Un fallo de algo que todavía no se ha publicado
no es un arreglo y no se anota. La CI (`.github/workflows/changelog.yml`) no deja pasar un PR `feat` o `fix` que no toque
`CHANGELOG.md`, salvo que lleve la etiqueta `no-changelog`. Los PR `refactor`, `test`, `docs`, `build` y `chore` no
añaden nada.

**Cómo se publica una versión:**

1. Un PR `build(app): release vX.Y.Z` que cambia `sobreio.version`, los dos valores de iOS en `iosApp/project.yml` e
   `iosApp/iosApp/Info.plist` (con `xcodegen` si está instalado), y renombra «Sin publicar» a `## [X.Y.Z] · AAAA-MM-DD`
   dejando una «Sin publicar» vacía encima. Si la versión necesita una versión de la base de datos, se indica en la línea
   **Base de datos**.
2. Cuando se fusiona, se pone el tag en ese commit: `git tag vX.Y.Z <commit> && git push origin vX.Y.Z`.
3. Se genera la APK firmada (`./gradlew :app:assembleRelease`, ver «Firmar la APK de publicación»), que queda en
   `app/build/outputs/apk/release/app-release.apk`, y se renombra a `sobre-io-X.Y.Z.apk`.
4. Se crea la Release con las notas del CHANGELOG:

       gh release create vX.Y.Z sobre-io-X.Y.Z.apk --title "Sobre-IO X.Y.Z" --notes "$(tools/release-notes.sh X.Y.Z)"

5. Si el proyecto alojado de Supabase se actualizó para esta entrega, `Sobre-IO-DB` lleva el mismo tag.
6. Al publicarse la Release, `web-release.yml` adjunta el zip de la web (`sobre-io-web-X.Y.Z.zip`). Para que la web lo
   sirva hay que relanzar el despliegue de `Sobre-IO-WEB` (Actions → `deploy` → *Run workflow*): su imagen descarga el zip
   de la última Release.
7. iOS no se adjunta: se instala desde Xcode con la configuración *Release*.

Un tag publicado no se mueve ni se borra nunca; si algo sale mal, se publica la versión siguiente.

## Firmar la APK de publicación

Android solo instala APKs firmadas. La de depuración usa la clave de depuración de Android Studio; la de publicación usa
una clave propia, que se crea una vez y no necesita ninguna cuenta (ni Google Play ni de desarrollador):

    mkdir -p ~/keystores
    keytool -genkeypair -v -keystore ~/keystores/sobre-io-release.jks -alias sobre-io -keyalg RSA -keysize 4096 -validity 10000

El fichero `.jks` y sus contraseñas **nunca** entran en el repositorio. Hay que guardar una copia de seguridad fuera del
Mac: con otra clave, una versión nueva no se instala encima de la anterior (habría que desinstalar y se perderían la
sesión y las preferencias del móvil). Los datos de firma van en `local.properties`:

    RELEASE_STORE_FILE=/Users/<usuario>/keystores/sobre-io-release.jks
    RELEASE_STORE_PASSWORD=<contraseña del almacén>
    RELEASE_KEY_ALIAS=sobre-io
    RELEASE_KEY_PASSWORD=<contraseña de la clave, la misma si no se eligió otra>

Con los cuatro, `./gradlew :app:assembleRelease` genera `app/build/outputs/apk/release/app-release.apk` firmada. Si falta
alguno, la compilación sigue funcionando pero sale `app-release-unsigned.apk`, que Android no instala. Para comprobar la
firma: `apksigner verify --print-certs app/build/outputs/apk/release/app-release.apk` (está en
`~/Library/Android/sdk/build-tools/<versión>/`).

La versión de publicación pasa por R8 solo en los paquetes `androidx`, `kotlin` y `kotlinx` (`optimization.packageScope`
en `app/build.gradle.kts`); el código de la app, Supabase, Ktor y Koin quedan como están, por eso no hacen falta reglas
de R8 propias.

Una APK de publicación no se instala encima de una de depuración (están firmadas con claves distintas): hay que
desinstalar la otra primero.

## Abrir y ejecutar en iOS

1. Con Xcode instalado, abrir `iosApp/iosApp.xcodeproj`.
2. En *Signing & Capabilities* del target `iosApp`, elegir tu propio equipo (*Personal Team*, con un Apple ID gratuito).
   El repositorio no guarda ningún equipo de firma.
3. Elegir un simulador y pulsar *Run*. La primera vez Xcode ejecuta Gradle para compilar el framework `Shared`
   (tarda unos minutos).

Desde la terminal, sin firmar y con un simulador instalado (`xcrun simctl list devices available`):

    xcodebuild -project iosApp/iosApp.xcodeproj -scheme iosApp -sdk iphonesimulator \
      -destination 'id=<UDID del simulador>' build

**En tu iPhone con un Apple ID gratuito**: activar el *Modo de desarrollador* (Ajustes → Privacidad y seguridad),
conectar el móvil, elegirlo en Xcode y pulsar *Run*; la primera vez hay que confiar en el perfil en Ajustes → General →
VPN y gestión de dispositivos. Los perfiles gratuitos **caducan a los 7 días**: hay que volver a ejecutar la app desde
Xcode para renovarla.

**Supabase desde iOS.** El simulador comparte la red del Mac, así que llega a la pila local en
`http://127.0.0.1:54321`: es la dirección que usa por defecto (la de `DEV_SUPABASE_URL` cambiando `10.0.2.2` por `127.0.0.1`) y se puede
fijar con `DEV_SUPABASE_URL_IOS` en `local.properties`. La app permite HTTP sin cifrar solo en red local
(`NSAllowsLocalNetworking` en el `Info.plist`). Un iPhone o iPad físico usa siempre producción (`PROD_…`), también al
ejecutar en *Debug* desde Xcode: la base local es solo para el simulador (ver «Conectar con Supabase»).

## Abrir y ejecutar en el navegador

La app web es el ejecutable `wasmJs` del módulo `shared`:

    ./gradlew :shared:wasmJsBrowserDevelopmentRun     # servidor de desarrollo; abre la URL que imprime
    ./gradlew :shared:wasmJsBrowserDistribution       # versión final en shared/build/dist/wasmJs/productionExecutable

El servidor de desarrollo usa la conexión de desarrollo, con la misma dirección que el simulador de iOS
(`DEV_SUPABASE_URL_IOS`, o `DEV_SUPABASE_URL` cambiando `10.0.2.2` por `127.0.0.1`); la versión final, la de producción
(`PROD_…`). La versión final se sirve bajo `/app/` (la sirve `Sobre-IO-WEB`). Al publicar una Release, el workflow
`web-release.yml` la compila con las variables del repositorio `SUPABASE_URL` y `SUPABASE_PUBLISHABLE_KEY` (las escribe
como `PROD_…`) y adjunta
`sobre-io-web-X.Y.Z.zip`. Es instalable (manifiesto, iconos y service worker en `shared/src/wasmJsMain/resources`; los
iconos PNG se regeneran con `tools/web-icons.sh`). Los detalles, en la sección «Web» de
[docs/architecture.md](docs/architecture.md).

Después de cambiar un paquete npm de la web: `./gradlew kotlinWasmUpgradeYarnLock`.

## Conectar con Supabase

La app lee la conexión de `local.properties`, que no se sube a git, y lleva dos: la de **desarrollo** (la pila local) y la de
**producción** (el proyecto alojado). La elige **dónde corre la app**, no el tipo de compilación, sin tocar el archivo:

| Dónde corre | Conexión |
| --- | --- |
| Emulador de Android (*Run*, `tools/screenshots.sh`, perfil de arranque y benchmark) | desarrollo |
| Móvil o tablet Android real, `debug` o `release` | producción |
| Simulador de iOS (*Debug* o *Release*) | desarrollo |
| iPhone o iPad real, *Debug* o *Release* (*Run* o *Archive*) | producción |
| Web, `wasmJsBrowserDevelopmentRun` | desarrollo |
| Web, `wasmJsBrowserDistribution` (y la Release de GitHub) | producción |

    DEV_SUPABASE_URL=http://10.0.2.2:54321           # opcional: es la de por defecto
    DEV_SUPABASE_URL_IOS=http://127.0.0.1:54321      # opcional: simulador de iOS y navegador
    DEV_SUPABASE_PUBLISHABLE_KEY=<clave publicable de supabase status>
    DEV_GOOGLE_WEB_CLIENT_ID=<id de cliente web>     # opcional

    PROD_SUPABASE_URL=https://<ref>.supabase.co
    PROD_SUPABASE_PUBLISHABLE_KEY=<clave publicable del proyecto>
    PROD_GOOGLE_WEB_CLIENT_ID=<id de cliente web>    # opcional

- **En local**, la URL es `http://10.0.2.2:54321` desde el emulador (es el Mac visto desde el emulador) y la clave
  publicable la muestra `supabase status` en `Sobre-IO-DB`.
- **En el proyecto real**, la URL es `https://<ref>.supabase.co` y la clave publicable está en el panel de Supabase,
  en *Project Settings → API Keys*.
- La clave secreta (*secret* o `service_role`) no se pone nunca en la app.
- Cada juego se toma entero: en cuanto hay una clave `DEV_…`, la conexión de desarrollo solo lee las `DEV_…` (igual con
  `PROD_…`). Si un juego no tiene ninguna, usa las claves antiguas sin prefijo (`SUPABASE_URL`, `SUPABASE_URL_IOS`,
  `SUPABASE_PUBLISHABLE_KEY`, `GOOGLE_WEB_CLIENT_ID`), así que un `local.properties` de antes sigue funcionando como
  siempre, con las dos compilaciones contra lo mismo. Si la conexión de desarrollo apunta a algo que no es la pila local,
  la compilación lo avisa con una línea `w: AppConfig.DEVELOPMENT …`.
- Si falta la URL, se usa la del emulador. Si falta la clave, la app arranca, pero falla en cuanto intenta hablar con
  Supabase.
- Después de cambiar `local.properties` hay que volver a compilar.
- Opcional: `DEBUG_APPLICATION_ID_SUFFIX=.dev` instala la versión de depuración como otra app
  (`dev.lacruzjs.sobreio.dev`), junto a la de publicación. Sin él, las dos comparten paquete y una sustituye a la otra.
  La de depuración se llama «Sobre-IO Dev» en el lanzador en ambos casos. Con el sufijo, el inicio de sesión con Google
  en depuración necesita su propio cliente OAuth de Android (ver «Inicio de sesión con Google»).
- Las versiones de depuración pueden usar HTTP sin cifrar solo con `10.0.2.2`, `localhost` y `127.0.0.1`; la versión
  de publicación solo usa HTTPS.
- Si la app dice «No se puede conectar con el servidor» y Supabase está en marcha, en algunos emuladores las apps no
  llegan al Mac por `10.0.2.2` (el shell del emulador sí). La alternativa es pasar el puerto por adb, que funciona
  también con un móvil conectado por USB. Hay que repetir el `adb reverse` cada vez que arranca el emulador:

      adb reverse tcp:54321 tcp:54321

  y en `local.properties`, `DEV_SUPABASE_URL=http://127.0.0.1:54321` (después, volver a compilar).

## Capturas para la web

`tools/screenshots.sh` saca las capturas de las pantallas principales con `adb`, en móvil y tablet, español e inglés, claro y
oscuro, contra la pila local de Supabase con los datos de demostración del hogar «Casa». Nunca se ven datos reales.

1. En `Sobre-IO-DB`: `supabase start` y `tools/demo-seed.sh` (`--reset` para repetirlo con fechas de hoy).
2. En `local.properties`, la conexión de desarrollo (ver «Conectar con Supabase»): `DEV_SUPABASE_URL=http://127.0.0.1:54321`
   y la clave publicable de `supabase status`. El script se niega a compilar si apunta al proyecto real.
3. Una sola vez, `tools/screenshots.sh avds` crea dos emuladores desechables, `sobreio-shots-phone` (1080×2400) y
   `sobreio-shots-tablet` (2560×1600), copiando la configuración de uno de los tuyos. El script solo usa esos dos y **borra sus datos**
   cada vez que lo arranca; si uno de ellos ya está en marcha (una ejecución cortada a medias), lo reutiliza tal cual. No toca
   tus emuladores ni un móvil conectado.
4. `tools/screenshots.sh` compila e instala la APK de depuración, entra con el usuario de demostración (`DEMO_EMAIL`, `DEMO_PASSWORD`;
   por defecto los de `Sobre-IO-DB`), fija reloj y barra de estado, cambia idioma (`cmd locale set-app-locales`) y tema
   (`cmd uimode night`) y guarda en `build/screenshots/<idioma>/<dispositivo>-<tema>-<pantalla>.png` (`adb exec-out screencap -p`).

Pantallas: `groups`, `group`, `group-scrolled`, `review`, `accounts`, `account-detail`, `envelopes`, `envelope-detail`, `movements`.
Variables: `OUT`, `DEVICES` (`"phone tablet"`), `LANGS` (`"es en"`), `MODES` (`"light dark"`); `--no-build` reutiliza la APK. Para
copiarlas a la web: `cp -R build/screenshots/es/. ../Sobre-IO-WEB/src/assets/screens/es/` (y `en`).

Navegador (el diseño ancho de la web, sin script): `./gradlew :shared:wasmJsBrowserDevelopmentRun` (o servir la carpeta
construida con `:shared:wasmJsBrowserDistribution`), abrir la URL que imprime en Chrome con una ventana de, por ejemplo, 1440×900,
iniciar sesión con el usuario de demostración y capturar con las herramientas del navegador; el idioma es el del navegador y el
tema el del sistema. El navegador habla con `DEV_SUPABASE_URL_IOS` (ver «Abrir y ejecutar en el navegador»), que debe ser
`http://127.0.0.1:54321`.

## Ver las peticiones a la base de datos

Las compilaciones de depuración (y la web servida en `localhost`) escriben en la consola una línea por cada petición a
Supabase y un resumen por pantalla: cuántas peticiones, cuánto tardaron, cuánto pesaron y qué contestó la caché. Sirve para
medir una pantalla antes y después de un cambio (`docs/plan-rendimiento.md`). Las de publicación no escriben nada.

```bash
adb logcat -s System.out:I | grep --line-buffered sobreio.req
```

En iOS salen en la consola de Xcode y en la web en la del navegador; se filtran por `sobreio.req`. `CANCEL` es una
petición que la app dejó de esperar (la pantalla volvió a cargar o se cerró), no un fallo; `ERR`, una sin respuesta.

Para medir como si la base fuera la del plan gratuito de Supabase (media CPU y una conexión móvil por medio) y para cronometrar
las consultas una a una con los datos grandes de prueba (`tools/demo-seed.sh --big` en `Sobre-IO-DB`), `tools/perf/`; cómo se
monta, en la fase 0 de `docs/plan-rendimiento.md`.

## Perfil de arranque

La app de Android lleva un perfil de arranque (*Baseline Profile*, `app/src/release/generated/baselineProfiles/`): la lista del
código que corre al abrirla y en el primer minuto, que el móvil compila de antemano al instalarla, en lugar de interpretarlo
las primeras veces. Lo genera el módulo `:baselineprofile` recorriendo la app en un emulador: abrir, entrar en «Casa grande»,
pasar por las cuatro pestañas y bajar por las listas. Se vuelve a generar cuando cambian mucho las pantallas del arranque
(no hace falta en cada cambio: un perfil algo viejo sigue sirviendo para casi todo).

1. En `Sobre-IO-DB`: `supabase start` y `tools/demo-seed.sh --big` (el recorrido busca el grupo «Casa grande»).
2. En `local.properties`, la conexión de desarrollo (ver «Conectar con Supabase»): `DEV_SUPABASE_URL=http://127.0.0.1:54321`
   y la clave publicable de `supabase status`. Las compilaciones del perfil y del benchmark derivan de `release`, pero usan
   la conexión de desarrollo, nunca la de producción.
3. Un emulador en marcha (por ejemplo `sobreio-shots-phone`, de «Capturas para la web») y `adb reverse tcp:54321 tcp:54321`.
4. Generar el perfil (tarda unos 20 minutos; reinstala la app, así que la prueba entra sola con el usuario de demostración):

   ```bash
   ./gradlew :app:generateReleaseBaselineProfile -Pandroid.testInstrumentationRunnerArguments.sobreioEmail="$DEMO_EMAIL" -Pandroid.testInstrumentationRunnerArguments.sobreioPassword="$DEMO_PASSWORD"
   ```

5. Medir el arranque en frío sin perfil y con él (`timeToInitialDisplayMs` y `timeToFullDisplayMs`, este último hasta que la
   pestaña Grupo enseña sus cifras), con los mismos dos argumentos:

   ```bash
   ./gradlew :baselineprofile:connectedBenchmarkReleaseAndroidTest -Pandroid.testInstrumentationRunnerArguments.sobreioEmail="$DEMO_EMAIL" -Pandroid.testInstrumentationRunnerArguments.sobreioPassword="$DEMO_PASSWORD"
   ```

   Los resultados salen en `baselineprofile/build/outputs/connected_android_test_additional_output/`. En un emulador son
   orientativos; en un móvil de verdad, más fiables.

`DEMO_EMAIL` y `DEMO_PASSWORD` son los del usuario de demostración de `Sobre-IO-DB` (`tools/demo-seed.sh`): solo existen en la
pila local y se pasan como argumentos, nunca en el código.

## Probar el registro en local

Con la pila local de Supabase en marcha, todos los correos (códigos de confirmación y de recuperación) llegan a
Mailpit, sin salir del Mac: interfaz en <http://127.0.0.1:54324>.

1. Crear una cuenta con un correo inventado (por ejemplo `prueba@sobre-io.test`) y una contraseña de al menos 6 caracteres.
2. Abrir Mailpit, copiar el código de 6 dígitos del correo y escribirlo en la app: entra directamente.
3. Para la recuperación: «¿Has olvidado la contraseña?», pedir el código, copiarlo de Mailpit y elegir la contraseña nueva.

## Inicio de sesión con Google

El botón «Continuar con Google» solo aparece si la conexión de la compilación tiene el identificador de cliente **web**
de Google (el mismo que se configura en el proveedor Google de Supabase). Después de añadirlo hay que volver a compilar:

    DEV_GOOGLE_WEB_CLIENT_ID=<id de cliente web>.apps.googleusercontent.com
    PROD_GOOGLE_WEB_CLIENT_ID=<id de cliente web>.apps.googleusercontent.com

Además, en el mismo proyecto de Google Cloud tiene que existir un cliente OAuth de tipo **Android** con el paquete
`dev.lacruzjs.sobreio` y la huella SHA-1 de la clave que firma la APK (con `DEBUG_APPLICATION_ID_SUFFIX=.dev`, la de
depuración necesita uno más, con el paquete `dev.lacruzjs.sobreio.dev`). La de depuración se obtiene con:

    keytool -list -v -keystore ~/.android/debug.keystore -alias androiddebugkey -storepass android -keypass android

Para la APK de publicación hace falta otro cliente Android con la huella de su clave (`keytool -list -v -keystore
~/keystores/sobre-io-release.jks -alias sobre-io`, pide la contraseña). El emulador necesita una cuenta de
Google iniciada.

En iOS se usa el SDK GoogleSignIn (Swift Package Manager). Hace falta un cliente OAuth de tipo **iOS** con el bundle id
`dev.lacruzjs.sobreio`; su identificador y el esquema de URL invertido están en `iosApp/project.yml` (`GIDClientID` y
`CFBundleURLTypes`). El botón también depende de `DEV_GOOGLE_WEB_CLIENT_ID` (simulador) o `PROD_GOOGLE_WEB_CLIENT_ID`
(iPhone o iPad) en `local.properties`.
