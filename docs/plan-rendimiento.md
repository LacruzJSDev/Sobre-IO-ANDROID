# Plan de rendimiento: que la app aguante años de movimientos

**Cumplido** (fases 0 a 5 y 2.1, del 2026-12-07 al 2026-12-09; ver «Estado»). Queda como referencia de las medidas y de
las reglas que salieron de él, que viven en `AGENTS.md`.

Revisión del 2026-12-07 sobre `main` (v1.3.0 y #76). El MVP está completo; este plan no añade funciones: hace que la app
cargue antes, pida menos a la base de datos y siga igual de rápida con miles de movimientos. Cada fase es uno o varios PRs
pequeños, y nada se optimiza sin medirlo antes y después.

## Lo que hay hoy (con su evidencia)

**Lo que ya está bien:**

- Las listas que crecen ya se paginan al hacer scroll: Movimientos (50 por página, pide la siguiente cerca del final), los
  movimientos del detalle de cuenta, los movimientos entre sobres y las fechas de un compromiso. Las demás (cuentas,
  sobres, etiquetas, compromisos, miembros) tienen decenas de filas por naturaleza.
- `QueryCache` pinta al momento lo que ya se leyó (dos pasadas: caché y luego base de datos) y agrupa dos lecturas iguales
  en una sola petición.
- Los detalles de cuenta y de sobre, el Grupo, Cuentas y el formulario de movimiento leen en paralelo (`async`).

**Lo que no escala o hace esperar de más:**

1. **Toda escritura invalida toda la caché** (`cacheEffectOf`: cualquier petición que no sea de lectura) y cada aviso de
   tiempo real también (`invalidateAll`). Después de apuntar un gasto, todas las pantallas vuelven a pedirlo todo, también
   lo que no ha cambiado: etiquetas, miembros, nombres de cuentas y sobres, calendario.
2. **Las pantallas grandes hacen unas 15 peticiones**: el detalle de cuenta, el Grupo y el detalle de sobre leen 14 o 15
   cosas distintas cada una. Van en paralelo, pero son 15 idas y vueltas que se repiten tras cada invalidación.
3. **Algunas pantallas leen en serie.** Movimientos espera a grupo, cuentas, sobres, miembros, etiquetas y calendario, uno
   detrás de otro, antes de pedir la primera página: seis idas y vueltas antes de ver una fila. Sobres, el detalle de
   compromiso, los compromisos de una cuenta, Etiquetas y los ajustes del grupo tampoco usan `async`.
4. **Nada se precarga.** Las etiquetas, los miembros y el calendario se piden en cada pantalla que los usa; caducan a los
   30 s como las cifras, aunque casi nunca cambian.
5. **La paginación de la base de datos es por `OFFSET`.** `search_movements` llama a `private.movements_filtered`
   (SQL con `SET search_path`, que impide que Postgres la integre en la consulta): cada página calcula y ordena el conjunto
   filtrado entero y luego salta las filas anteriores. La página 20 cuesta lo que las 20 juntas.
6. **Cada filtro recorre el conjunto tres veces**: la página, `search_movements_count` y `search_movements_summary`, que
   ya devuelve el mismo `count(*)`.
7. **Los saldos se calculan desde el principio.** `account_balances`, `envelope_balances` y `*_balance_at` suman todo el
   histórico en cada lectura; el Grupo y Sobres lo hacen por cada sobre (`CROSS JOIN LATERAL envelope_balance_at`). Con
   unos cientos de movimientos no se nota; con años de datos, crece con cada uno.
8. **No medimos.** No hay registro de cuántas peticiones hace una pantalla ni de cuánto tardan, ni datos de prueba grandes
   con los que mirar los planes de las consultas.

## Lo que NO entra (y por qué)

- **Modo sin conexión o caché en disco:** fuera de alcance desde el principio; la caché en memoria basta para pintar al
  momento.
- **Partir más las pantallas por partirlas:** los ficheros ya están por debajo de 400 líneas (fase 6 del plan 1.0). Partir
  ayuda a leer el código, no a cargar antes. Lo que sí ayuda es que una sección que no se ve no lea nada hasta mostrarse
  (fase 3).
- **Cambiar cómo se calculan los saldos sin una medición que lo pida:** es el cambio más delicado de la base de datos (las
  cifras son la razón de ser de la app). Solo entra si la fase 0 muestra que hace falta.

## Fase 0 · Medir (S, primero)

1. **Datos grandes de prueba** en `Sobre-IO-DB`: `tools/demo-seed.sh --big` con 2 años de un hogar muy activo
   (4 cuentas, 20 sobres, 60 etiquetas, compromisos y unos 15.000 movimientos, muchos con etiquetas). Nunca en el
   proyecto real. Hecho: el grupo «Casa grande» de los usuarios de demostración (README de `Sobre-IO-DB`, «Datos de
   demostración»).
2. **Dos entornos de medida**, porque los números de un Mac no son los del servidor:
   - **Local, tal cual**: la pila de Supabase del Mac, para comparar antes y después de cada cambio.
   - **Local, como el plan gratuito de Supabase**: el contenedor de Postgres limitado a la instancia más pequeña del plan
     gratuito (CPU compartida y poca memoria: `docker update --cpus … --memory …` sobre `supabase_db_*`, con los valores
     que el panel de Supabase muestre para esa instancia al empezar) y la red del emulador con el retardo de una conexión
     móvil al servidor (`adb emu network delay` / `speed`). Es el entorno que fija los objetivos.
   - Si los dos locales no bastan, un segundo proyecto gratuito de Supabase solo para medir, con los datos de prueba;
     nunca el proyecto real.
   - Cómo se monta (2026-12-07): `docker update --cpus 0.5 --memory 512m --memory-swap 512m supabase_db_sobre_io_db`
     (la instancia Nano del plan gratuito: 0,5 GB y CPU compartida) y `tools/perf/latency-proxy.py 54331 54321 50` con
     `adb reverse tcp:54321 tcp:54331` (100 ms de ida y vuelta; `adb emu network delay` no afecta a `adb reverse`). Para
     quitar los límites hay que recrear el contenedor (`supabase stop && supabase start`, los datos se conservan):
     `docker update` con 0 no los quita.
3. **Registro de peticiones en debug**: el plugin del cliente HTTP que ya ve cada petición (`cacheInvalidationPlugin`)
   anota método, RPC o tabla, duración, tamaño y si la caché la sirvió. Un resumen por pantalla en el log de debug.
4. **Planes de las consultas** (tiempos sueltos: `tools/perf/time-queries.sql`): `EXPLAIN ANALYZE` de `search_movements` (página 1 y página 20, con y sin etiqueta),
   `search_movements_summary`, `envelopes_summary`, `account_forecast` y los saldos, con los datos grandes, en los dos
   entornos locales. En el proyecto alojado, `pg_stat_statements` para ver las más lentas de verdad.
5. **Objetivos que se apuntan aquí** (apuntados en «Estado», fase 0.2), medidos en el entorno «como el plan gratuito»: abrir una pestaña ya visitada sin
   ninguna petición; abrirla en frío con una sola ronda de peticiones en paralelo; una página de movimientos por debajo de
   100 ms en la base de datos con los datos de 2 años.

## Fase 1 · Menos idas y vueltas (M, app)

1. **Todas las lecturas de una pantalla en paralelo**, como ya hacen las pantallas grandes. Movimientos pide la primera
   página a la vez que los nombres. Lo mismo en Sobres, el detalle de compromiso, los compromisos de una cuenta, Etiquetas
   y los ajustes del grupo.
2. **Precargar el catálogo del grupo al abrirlo**: `GroupViewModel` pide cuentas, sobres, etiquetas, miembros y el
   contexto de fechas a la `QueryCache` en cuanto se abre el grupo, sin esperar a ninguna pantalla. Así el formulario,
   los filtros y las listas abren siempre desde memoria.
3. **Invalidar por ámbito en lugar de todo**: `cacheEffectOf` pasa a devolver qué ámbitos cambian (movimientos y saldos,
   catálogo, compromisos, ajustes) según la RPC o la tabla escrita, y cada clave de la caché declara su ámbito. Un gasto
   nuevo deja intactos etiquetas, miembros y calendario. Si una escritura no está en el mapa, se invalida todo, como hoy,
   para no mostrar nunca datos viejos por olvido.
4. **Caducidad por ámbito**: el catálogo dura 5 min porque sus cambios llegan por la invalidación y el
   tiempo real; las cifras siguen en 30 s.
5. **Tiempo real con ámbito**: el aviso de la base de datos (D-55) dice qué tabla cambió, y la app invalida solo ese ámbito
   (necesita un PR pequeño en `Sobre-IO-DB`).

## Fase 2 · Una base de datos que escala (M, `Sobre-IO-DB` + app)

1. **Paginación por cursor** (menos urgente de lo que se pensaba: con 15.000 movimientos la página 200 tarda 20–45 ms,
   ver «Estado»): `search_movements` recibe la última fila vista (`date`, `created_at`, `id`) en lugar de
   `p_offset` y filtra `WHERE (date, created_at, id) < cursor`. Cada página cuesta lo mismo, sea la primera o la
   centésima, y una fila borrada o nueva no descoloca las páginas siguientes. La app guarda el cursor en vez de `fetched`.
2. **Que Postgres pueda integrar `movements_filtered`** (quitar `SET search_path` o fijarlo de otra forma) o escribir la
   consulta de la página directamente, para que el `LIMIT` y el orden usen los índices (`idx_transactions_group_date` y
   compañía). Lo confirma el `EXPLAIN` de la fase 0.
3. **Una pasada menos por filtro**: la app toma el total de `search_movements_summary` y deja de llamar a
   `search_movements_count`.
4. **Índices que digan los planes**: por ejemplo, `(group_id, date DESC, created_at DESC, id)` para la página, y `pg_trgm`
   sobre `notes` si la búsqueda por texto es lenta.
5. **Saldos (solo si la medición lo pide, L)**: guardar el saldo de cada cuenta y sobre al cierre de cada periodo y sumar solo
   desde ahí. Con tests que comparen, para todos los datos de prueba, el saldo nuevo con el calculado desde cero.

## Fase 3 · Pantallas grandes más ligeras (M, app, después de medir)

1. **Leer al mostrar**: lo que no se ve al abrir (la gráfica ampliada, una sección plegada, el informe) se pide cuando
   aparece, no al abrir la pantalla.
2. **Una RPC por pantalla, solo donde la medición lo justifique**: el detalle de cuenta o el Grupo podrían pedir una sola
   respuesta con todo lo que pintan. Una ida y vuelta en lugar de 15 a cambio de una función más en la base de datos;
   se decide con los números de la fase 0 (con HTTP/2, 15 peticiones en paralelo pueden bastar).

## Fase 4 · Arranque y fluidez (S–M)

1. **Baseline Profiles en Android** (módulo `:baselineprofile` con Macrobenchmark): el arranque en frío y el primer scroll
   van compilados de antemano. Suele ser la mejora más barata para el arranque.
2. **Informes de estabilidad del compilador de Compose**: buscar estados inestables que recomponen listas enteras, y
   `contentType` en las `LazyColumn` con filas de varios tipos (cabecera del día, fila, tarjeta de totales).
3. **Web**: medir la primera carga (unos 19 MB de wasm, 6 MB comprimidos) y la de una visita con el service worker; ver si
   se puede repartir el código o precargar el wasm desde el HTML.

## Fase 5 · Que no vuelva a pasar (S, repartida)

1. **Tests que cuentan peticiones**: los fakes ya cuentan llamadas. Por ejemplo, «abrir Movimientos con la caché caliente
   no pide nada» o «un gasto nuevo no vuelve a pedir las etiquetas».
2. **Reglas en `AGENTS.md`**: lecturas de una pantalla en paralelo, el catálogo del grupo se lee de la precarga, ninguna
   lista nueva pagina por `OFFSET`, una lectura nueva declara su ámbito de caché.

## Orden y paralelismo

```
Fase 0 (medir) ──┬─> Fase 1 (app: paralelo, precarga, invalidación por ámbito) ──┐
                 ├─> Fase 2 (BD: cursor, una pasada menos, índices) ────────────┼─> Fase 5 (tests y reglas)
                 └─> Fase 3 (pantallas grandes, según los números) ──────────────┘
Fase 4 (Baseline Profiles, Compose, web) ── independiente
```

Las fases 1.1 (lecturas en paralelo) y 2.3 (sin `search_movements_count`) son pequeñas y seguras: pueden ir antes de
terminar la fase 0.

## Decisiones (2026-12-07)

1. **Datos de prueba:** 2 años de un hogar muy activo (unos 15.000 movimientos).
2. **Caducidad del catálogo** (cuentas, sobres, etiquetas, miembros, calendario): 5 min.
3. **Saldos guardados por periodo** (fase 2.5): solo si la medición lo pide.
4. **Dónde se mide:** en local tal cual y en local limitado como el plan gratuito de Supabase (CPU, memoria y retardo de
   red); los objetivos valen para este segundo.

## Estado

- Plan escrito el 2026-12-07.
- Fase 0.3 hecha (2026-12-07): registro de peticiones en debug (`data/debug/`, «Data loading» en `docs/architecture.md`,
  cómo leerlo en el README). Primera lectura con los datos de demostración, en local: la pestaña Grupo en frío hace unas
  22 peticiones en ~450 ms, Movimientos 9 en ~440 ms (con `search_movements_count` aparte del resumen), Sobres 6; varias
  pantallas cancelan y repiten peticiones porque una carga sustituye a otra aún en curso (entra en la fase 1).
- Fase 0.1 hecha (2026-12-07): `tools/demo-seed.sh --big` en `Sobre-IO-DB` crea «Casa grande» (14.955 movimientos, 14.530
  etiquetas puestas, 2 años) en unos 15 s. Primera medida con la app de debug en el emulador contra la pila local, sin
  limitar (en frío, cada pestaña una vez):

  | Pantalla | Peticiones | Tiempo | Tamaño | Notas |
  | --- | --- | --- | --- | --- |
  | Grupo | 27 | 623 ms | 19 KB | 10 canceladas y repetidas al entrar; la más lenta `envelope_progress` 235 ms |
  | Cuentas | 10 | 374 ms | 5 KB | `group_balance_series` 108 ms |
  | Sobres | 4 | 309 ms | 2 KB | `materialize_through_today` cancelada y repetida |
  | Movimientos | 8 | 346 ms | 29 KB | `search_movements_summary` 120 ms, el resumen de todo el historial; etiquetas 7,9 KB |
  | Movimientos, cada página más | 1 | 40–65 ms | 21 KB | páginas 2 a 5; las profundas, en el `EXPLAIN` de la fase 0.4 |

  Con 15.000 movimientos en local la base aún contesta rápido: lo que más pesa hoy son las idas y vueltas (27 peticiones
  y 10 repetidas al abrir el grupo), que es la fase 1. Falta la medida «como el plan gratuito» (fase 0.2), que es la que
  fija los objetivos.
- Fase 0.2 hecha (2026-12-07): la misma vuelta (en frío, cada pestaña una vez) en el entorno «como el plan gratuito»
  (Postgres con media CPU y 512 MB, 100 ms de ida y vuelta):

  | Pantalla | Peticiones | Tiempo | Local sin limitar |
  | --- | --- | --- | --- |
  | Grupo, en frío | 28 (10 canceladas y repetidas) | 3,4 s | 0,6 s |
  | Grupo, al volver pasados 30 s | 15 | 2,1 s | |
  | Cuentas | 10 | 1,1 s | 0,4 s |
  | Sobres | 4 | 0,7 s | 0,3 s |
  | Movimientos | 13, una detrás de otra | 1,7 s | 0,3 s |
  | Movimientos, cada página más | 1 | 150 ms | 40–65 ms |

  Cada consulta sola, con media CPU (`tools/perf/time-queries.sql`, mediana de 3; sin limitar, la mitad o menos):
  `group_outlook_current` 200 ms, `envelope_progress` 100 ms, `envelopes_summary` 86 ms, `group_balance_series` 84 ms,
  `group_free_projection` 71 ms, `search_movements` 19 ms en la página 1, la 20 y la 200, con etiqueta 12 ms, su resumen
  17 ms; el resto por debajo de 20 ms.

  Lo que dice:
  1. **El Grupo es lento por competir por la CPU, no por una consulta mala.** Lanza 10–15 lecturas a la vez y la base,
     con media CPU, las reparte: cada una pasa de 5–200 ms sola a 1,3–3 s juntas. Las 10 canceladas y repetidas al
     entrar le hacen pagar ese trabajo dos veces. Primero la fase 1 (que no se repitan, y menos lecturas por pantalla);
     en la fase 2, las cinco consultas de arriba, que son casi todo el trabajo del Grupo.
  2. **Movimientos es lento por esperar en fila**: 13 lecturas de unos 115 ms una detrás de otra, sin ninguna pesada.
     Leer en paralelo (fase 1) y el catálogo de 5 minutos (que no se vuelva a pedir) lo bajan a una o dos rondas.
  3. **El `OFFSET` no es problema todavía**: la página 200 cuesta lo que la primera. La paginación por cursor baja de
     prioridad dentro de la fase 2; `search_movements_count` sigue sobrando.
  4. **Objetivos** (en este entorno): abrir el Grupo en frío en menos de 1 s y sin peticiones repetidas; una pestaña ya
     vista, sin peticiones; la primera página de Movimientos en menos de 500 ms; cada página más en menos de 200 ms.
- Fase 1, primera parte hecha (2026-12-07): `ScreenLoad` (una carga en curso no se cancela si los datos no han cambiado),
  lecturas a la vez en Movimientos, Cuentas, Sobres, Etiquetas, ajustes del grupo y compromisos, y el catálogo del grupo
  5 min. Misma vuelta en frío en el entorno «como el plan gratuito»:

  | Pantalla | Antes | Ahora |
  | --- | --- | --- |
  | Grupo, en frío | 28 peticiones (10 repetidas), 3,4 s | 18, ninguna repetida, 1,4–1,9 s (mediana 1,8 s de 3) |
  | Cuentas | 10, 1,1 s | 9, 0,6 s |
  | Sobres | 4, 0,7 s | 3, 0,4 s |
  | Movimientos | 13 en fila, 1,7 s | 11 a la vez, 0,4 s |

  Movimientos ya cumple el objetivo. El Grupo no: con media CPU lo que queda es el trabajo de la base
  (`envelope_progress` y `group_outlook_current` llegan a 1–1,8 s cuando compiten con las otras 16), que es la fase 2.
  Pendiente de la fase 1: precargar el catálogo al abrir el grupo, la invalidación y el tiempo real por ámbito.
- Fase 2, primera parte hecha (2026-12-08, `Sobre-IO-DB` #29, migración `d03_balances_per_group`): los saldos y
  `boundary_effects` sumaban las filas de todos los grupos antes de filtrar por el del usuario, así que su coste crecía
  con la base de datos entera, no con el grupo. Ahora suman por cuenta o sobre (`LATERAL` por índice) y agrupan también
  por `group_id`, para que el filtro llegue a las tablas (la regla queda en D-03). Mismas columnas y mismas respuestas
  (instantánea idéntica, 679 pruebas pgTAP). Cada consulta sola, local sin limitar:

  | Consulta | Antes | Ahora |
  | --- | --- | --- |
  | `group_outlook_current` | 85 ms | 11 ms |
  | `envelope_progress` | 51 ms | 18 ms |
  | `envelopes_summary` | 33 ms | 9 ms |
  | `group_free_projection` | 20 ms | 7 ms |
  | `boundary_effects` | 24 ms | 0,4 ms |

  El Grupo en frío, abierto desde la lista con la app ya en marcha y la caché caducada, en el entorno «como el plan
  gratuito»: 16–17 peticiones en 929, 868, 617 y 813 ms (mediana ~840 ms; antes 1,8 s). **Cumple el objetivo de 1 s.**
  La más lenta pasa a ser `transfer_plan` (0,5–1 s cuando compite con las demás). Al arrancar la app en frío el mismo
  Grupo tarda unos 3 s: la primera ronda de 11 lecturas a la vez se reparte la media CPU y el proceso aún está
  arrancando (`legal_status` sola, 2 s).
  Pendiente de la fase 2: `transfer_plan`, quitar `search_movements_count` y, con menos prioridad, el cursor. Del arranque
  en frío se ocupa la fase 4.
- Fase 2, segunda parte hecha (2026-12-08): `transfer_plan` lee la previsión del grupo una vez en lugar de dos o tres por
  cuenta (`Sobre-IO-DB` #30, de ~9 ms a ~1,5 ms en «Casa grande», mismas respuestas), y la app deja de llamar a
  `search_movements_count` (2.3): pide una fila más que la página para saber si hay otra, y el total ya lo da
  `search_movements_summary`. En el entorno «como el plan gratuito», abriendo desde la lista con la caché caducada:

  | Pantalla | Antes | Ahora |
  | --- | --- | --- |
  | Grupo, en frío | 16–17 peticiones, mediana ~840 ms | 16, 635–852 ms (mediana ~660 ms) |
  | Movimientos | 11 peticiones, 0,4 s | 5–7, 0,36–0,51 s, sin `search_movements_count` |

  Lo que queda del Grupo ya no es una consulta: son 16 lecturas a la vez sobre media CPU (cada una 0,3–0,6 s juntas,
  1–20 ms solas). Bajarlo más es la fase 3 (leer al mostrar, o una RPC para la pantalla si se decide). Pendiente de la
  fase 2, sin prisa: el cursor (2.1) y lo que digan los planes (2.2, 2.4). `search_movements_count` sigue en la base de
  datos para las versiones publicadas de la app; se podrá quitar cuando ninguna la use.
- Fase 1 terminada (2026-12-08): invalidación por ámbito (1.3), tiempo real por ámbito (1.5, `Sobre-IO-DB` #31) y
  precarga del catálogo (1.2). La caché tiene dos ámbitos: **catálogo** (grupos, miembros, etiquetas, textos legales,
  enlaces) y **dinero** (todo lo demás). Las escrituras del libro (`MONEY_ONLY_RPCS`, `MONEY_ONLY_TABLES`, comprobadas
  contra el cuerpo de cada función: ninguna escribe grupos, miembros ni etiquetas salvo `apply_bank_import`, que crea
  etiquetas) solo invalidan el dinero; cualquier otra, o una que no esté en la lista, invalida todo. La base de datos
  manda un aviso por grupo, ámbito y transacción con `scope`; uno sin ámbito (una base anterior) invalida todo.
  `GroupViewModel` precarga miembros y etiquetas 2 s después de abrir el grupo. Medido como el plan gratuito:

  | Caso | Antes | Ahora |
  | --- | --- | --- |
  | Grupo, en frío desde la lista | mediana ~660 ms | 599–719 ms (igual: la precarga va después) |
  | Movimientos tras el Grupo | 5–7 peticiones | 5, sin miembros ni etiquetas |
  | Otro miembro apunta un gasto (aviso `money`) | 23 peticiones, también grupo, miembros y etiquetas (7,9 KB) | 20, catálogo desde memoria |
  | Otro miembro cambia una etiqueta (aviso `catalog`) | 23 | 23: se lee todo, como debe |

  Visto al medir, para la fase 3: un aviso recarga a la vez la pantalla que se ve y la pestaña Grupo (su insignia), que
  sigue viva debajo; con media CPU son 20 peticiones en 2,3 s. Leer solo lo que se ve (3.1) lo reduciría a la mitad.
- Fase 3.1 hecha (2026-12-08), leer lo que se ve:
  - **Un aviso solo recarga lo que se ve.** Con otra pestaña a la vista, la carcasa del grupo ya no recarga entera la
    pestaña Grupo para su insignia: lee solo los vencimientos que cuenta (`RefreshPending`). La pestaña Grupo se lee
    al mostrarse y con cada aviso, como las demás.
  - **El Grupo pinta lo de arriba primero.** Antes leía en tres rondas seguidas (diez lecturas, luego los próximos
    movimientos, luego el gasto por sobre) y pintaba al final. Ahora lee lo de arriba en una ronda (los próximos
    movimientos salen en cuanto llega la fecha de hoy), pinta, y después lee lo de abajo (gasto por sobre y flujos).

  Medido como el plan gratuito:

  | Caso | Antes | Ahora |
  | --- | --- | --- |
  | Grupo en frío: lo de arriba en pantalla | ~660 ms (todo al final) | 500–590 ms |
  | Grupo en frío: todo | 599–719 ms | 613–693 ms |
  | Otro miembro apunta un gasto, con Movimientos a la vista | 20 peticiones, 2,3 s | 10, 1,0 s |

  La 3.2 (una RPC por pantalla) no se hace por ahora: con todo en paralelo el Grupo ya cumple el objetivo, y lo que
  queda es CPU de la base de datos, no idas y vueltas.
- Fase 4 hecha (2026-12-08), arranque y fluidez:
  - **4.1 Perfil de arranque en Android.** Nuevo módulo `:baselineprofile`: un recorrido (abrir, entrar si hace falta, «Casa
    grande», las cuatro pestañas bajando por las listas) genera `app/src/release/generated/baselineProfiles/` (24.465
    reglas: la app, Ktor, Compose, supabase-kt, corrutinas, Koin, serialización), y `profileinstaller` lo instala.
    `ReportDrawnWhen` marca el final del arranque (Grupo con sus cifras, lista de grupos o entrada) para medir
    `timeToFullDisplay`. Medido en el emulador no se ve diferencia: sin perfil, mediana 5,3 s a la primera imagen y 9,9 s
    a las cifras; con perfil, 5,4 s y 9,7 s. Ahí manda la emulación gráfica (el `RenderThread` cargando las librerías GL
    del emulador) con el Mac muy cargado; del hilo principal, el 62 % de su CPU es ART cargando y enlazando clases, que
    es lo que el perfil ahorra. La cifra buena hay que sacarla en un móvil (README, «Perfil de arranque»).
  - **4.2 Compose.** Con `shared/compose-stability.conf` (fechas de kotlinx-datetime, `Instant` y colecciones) las clases
    inestables pasan de 130 a 49, y ya no queda ningún modelo de `domain.model` ni ningún `UiState`: una fila con los
    mismos datos se salta al recargar. Todas las funciones componibles que se pueden reiniciar se pueden saltar. Las
    listas con varios tipos de fila (Movimientos, Cuentas, Sobres, Compromisos, Grupos, importación) llevan `contentType`.
  - **4.3 Web.** `pwa.js` precarga los dos `.wasm` en paralelo con `sobreio.js` (antes empezaban cuando este había
    cargado y corrido). Con 20 Mbit/s y 150 ms de latencia, el wasm llega 0,3–0,7 s antes en la primera visita. Las
    siguientes ya lo sacan de la caché. Repartir el código no merece la pena: el 45 % es Skia, que hace falta para
    pintar lo primero. Queda en `Sobre-IO-WEB`: servir los `.wasm` precomprimidos con Brotli (4,6 MB en lugar de 6,1 MB
    con gzip, y sin comprimir 18 MB en cada petición).
- Fase 5 hecha (2026-12-08), que no vuelva a pasar: `RequestBudgetTest` cuenta lo que llega a la base de datos con los
  ViewModels y repositorios con caché reales: la pestaña Grupo en frío hace 13 lecturas y ninguna dos veces; las otras
  pestañas reutilizan lo suyo (solo vuelven a preguntar el calendario y los próximos movimientos, con otro rango); con la
  caché caliente ninguna pantalla pide nada; un gasto nuevo no vuelve a leer el catálogo y un cambio del catálogo solo
  lee el catálogo. Las reglas (ámbito de cada lectura nueva, catálogo desde la caché, nada de `OFFSET` en listas nuevas,
  presupuesto en el mismo cambio) están en `AGENTS.md`.
- Fase 2.1 hecha (2026-12-09), paginación por cursor: `search_movements` recibe la última fila leída (`p_after_date`,
  `p_after_created_at`, `p_after_id`; `Sobre-IO-DB` #32, que conserva `p_offset` para las versiones publicadas) y
  Movimientos pide cada página a partir de ella. Medido en «Casa grande» (15.128 movimientos): una página de 51 cuesta
  16–20 ms con offset 0, offset 10.000 o cursor, porque lo caro es filtrar la vista, no saltar filas. La ganancia es que
  un movimiento apuntado o borrado mientras se baja por la lista ya no repite ni salta filas. Las transferencias entre
  sobres y los vencimientos de un compromiso siguen por offset: listas cortas, sin prisa. `search_movements_count` y
  `p_offset` se pueden quitar de la base cuando ninguna versión publicada los use.
