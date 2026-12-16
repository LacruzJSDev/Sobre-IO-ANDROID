# Novedades de Sobre-IO

Qué cambia en cada versión de la app, escrito para quien la usa. Las versiones siguen
[SemVer](https://semver.org/lang/es/) (`MAYOR.MENOR.PARCHE`): la MENOR sube cuando hay funciones nuevas y el PARCHE
cuando solo hay arreglos. El formato sigue [Keep a Changelog](https://keepachangelog.com/es-ES/1.1.0/).

Cómo se mantiene (las reglas completas están en la sección «Versiones» del `README.md`):

- Cada PR `feat` o `fix` que se nota al usar la app añade una línea en «Sin publicar», en el apartado que toca:
  **Novedades** (algo que antes no se podía hacer), **Mejoras** (algo que ya existía y ahora funciona o se ve mejor) o
  **Arreglos** (un fallo de una versión ya publicada). Una frase por cambio, desde el punto de vista del usuario, con el
  número del PR al final.
- Un fallo de algo que todavía no se ha publicado no es un arreglo: no se anota.
- Si la versión necesita una versión concreta de la base de datos, se dice en una línea **Base de datos**.
- Al publicar, «Sin publicar» pasa a ser `## [X.Y.Z] · AAAA-MM-DD` y ese texto es el de la GitHub Release
  (`tools/release-notes.sh X.Y.Z`).

## Sin publicar

### Mejoras

- Cuando la app se cierra de golpe o algo falla sin explicación, se guarda un informe técnico y se envía a la base de datos de Sobre-IO (nunca a otra empresa) para poder arreglarlo: dice qué falló y en qué pantalla, pero nunca lleva importes, nombres, notas ni búsquedas. Se borra a los 90 días y al eliminar la cuenta, y va incluido en «Descargar mis datos». **Base de datos:** necesita la migración `d62_client_errors` (#107).
- En Perfil, «Enviar informes de errores» permite dejar de enviarlos; al desactivarlo se borran los que ya se habían enviado. **Base de datos:** necesita la migración `d62_error_reports_objection`.

## [1.5.0] · 2026-12-15

### Novedades

- Al tocar un movimiento se abre su detalle: el importe, el tipo y la fecha; sus datos (cuenta, sobre, etiquetas, nota, quién lo registró y el compromiso o la importación de la que viene) y su historial de cambios, que ya no está al final del formulario. Desde ahí se puede editar, duplicar o eliminar con Deshacer, y funciona igual desde Movimientos, desde las listas de una cuenta, un sobre o una etiqueta y desde los últimos movimientos de una cuenta o un sobre.

### Mejoras

- Las pantallas entran y salen igual en Android, iPhone, iPad y la web: la nueva llega por la derecha y, al volver, se va por la derecha, también siguiendo el dedo con el gesto atrás. En tablet, cerrar un formulario ya no se anima como si se avanzara y al deslizar para volver se ve la página de la derecha (#105).
- En Grupo, «Por hacer» pasa justo bajo la tarjeta y suma dos avisos: un recibo vencido sin registrar y un sobre que gasta más deprisa de lo que pasan los días; tocar uno abre el sobre. «Próximos 30 días» sigue debajo, y las barras de gasto y el gráfico de entradas y salidas ya solo están en el informe de Movimientos. El botón de mover dinero de Sobres abre directamente el formulario de un movimiento nuevo.
- Cada sobre de la lista tiene una sola barra que depende de su tipo: en los mensuales, lo gastado frente al presupuesto con una raya en el día de hoy («Va rápido» si gastas más deprisa de lo que pasan los días); en los de recibos, un tramo por pago, y en los de ahorro, un tramo por mes aportado. El detalle del sobre muestra la misma barra. **Base de datos:** necesita la migración `d61_envelope_progress_bars`.
- En tablet y plegable cada pantalla vuelve a ser una sola columna y la lista se queda a la izquierda con una página a la derecha que nunca está vacía: la proyección en Grupo, el total en Cuentas, «Sin asignar» en Sobres y el informe en Movimientos; en el móvil, tocar la tarjeta abre esa misma página.
- Las tarjetas negras de Grupo, Cuentas, Sobres y Movimientos son más compactas y miden lo mismo: una cifra y una línea; tocarlas abre la gráfica o el informe. Los títulos de sección llevan un filete negro, Movimientos abre en «Este periodo» con su tarjeta «Neto del periodo» y el desglose de «Por repartir» está en su detalle.
- Los detalles dicen cada cosa una vez: la cuenta junta «Hasta fin de periodo» (próximos vencimientos y saldo previsto), el sobre muestra su barra y, según el tipo, nada más que lo que le sirve (los de recibos, el estado de cada pago del mes; los de ahorro, el saldo al cierre de cada periodo; «Por repartir», de dónde sale) y el compromiso resume su reserva en una línea.

### Arreglos

- El teclado de los formularios se comporta mejor, sobre todo en iPad: el importe abre el teclado numérico normal en lugar de un teclado flotante pequeño que tapaba la cuenta y el sobre y a veces no volvía a abrirse, el teclado espera a que la pantalla termine de entrar y, al guardar o salir del formulario, se cierra antes que la pantalla en vez de quedarse detrás (#104).
- Al girar el móvil o la tableta la app ya no se recarga ni se atasca; en horizontal las secciones del grupo pasan a una barra lateral, y la lista y el detalle ocupan todo el ancho sin hueco entre ellos y sin animación al abrirse.


## [1.4.1] · 2026-12-09

### Arreglos

- Un movimiento borrado ya no vuelve a aparecer al cambiar de pestaña o actualizar justo después, y borrarlo otra vez ya no cierra la app (#90).
- Lo que borras (movimientos, traspasos entre sobres, miembros, invitaciones, salir de un grupo) ya no reaparece un momento al actualizar mientras puedes deshacer, y paginar traspasos ya no puede cerrar la app (#91).

## [1.4.0] · 2026-12-09

### Mejoras

- El formulario de un movimiento ya no espera a tus etiquetas ni a tus otros grupos la primera vez que lo abres:
  se abre al momento y los añade en cuanto llegan (#72).
- Abrir un grupo y cambiar de pestaña es bastante más rápido, sobre todo con conexiones lentas: la app ya no pide dos veces
  lo mismo al entrar y Cuentas, Sobres y Movimientos piden sus datos a la vez en lugar de uno detrás de otro (#81).
- La pestaña Grupo y los filtros de Movimientos tardan menos, también con años de movimientos: cada filtro hace una
  consulta menos (#83).
- Cuando alguien del grupo apunta un movimiento, tu app ya no vuelve a pedir el grupo, sus miembros y sus etiquetas, y el
  formulario y los filtros los encuentran ya cargados (#84).
- La pestaña Grupo enseña antes sus cifras principales, y un movimiento de otra persona del grupo ya no hace que se vuelva a
  leer la pestaña Grupo mientras miras otra (#85).
- En Android la app abre antes, y las listas largas se mueven con más soltura al bajar por ellas; en la web la app empieza a
  descargarse nada más abrir la página (#86).
- Si alguien del grupo apunta o borra un movimiento mientras bajas por la lista de Movimientos, al cargar más ya no se
  repite ni se salta ninguno (#88).

### Arreglos

- Al filtrar los movimientos (por ejemplo, por una etiqueta) ya no se pueden quedar en pantalla los de antes con el
  filtro puesto: si la lectura falla, se ve el error con «Reintentar», y la lista vuelve arriba para que se vea el
  resumen del filtro (#76).
- En Android, la copia de seguridad y el paso a un móvil nuevo ya no se llevan tu sesión: la app nueva te pide entrar
  otra vez en lugar de compartir la sesión con el móvil antiguo (#75).

**Base de datos:** necesita las migraciones de Sobre-IO-DB #29 a #32, sobre todo `movements_cursor` (#32), sin la que la lista de Movimientos no carga.

## [1.3.0] · 2026-12-07

### Novedades

- **Instala la app web en el móvil:** en el navegador, Sobre-IO ofrece añadirse a la pantalla de inicio (en iPhone, con las instrucciones de Compartir), con su icono y abriéndose a pantalla completa (#69).
- **Ayuda dentro de la app:** en Perfil, «Ayuda» abre las preguntas frecuentes de la web, y los botones ⓘ de las cifras
  (libre de verdad, sin asignar, total de cuentas, previsión y periodo del sobre) llevan con «Más en la ayuda» a la
  pregunta que las explica (#68).

### Mejoras

- En Grupo, «Por hacer» pasa justo bajo la tarjeta y suma dos avisos: un recibo vencido sin registrar y un sobre que gasta más deprisa de lo que pasan los días; tocar uno abre el sobre. «Próximos 30 días» sigue debajo, y las barras de gasto y el gráfico de entradas y salidas ya solo están en el informe de Movimientos. El botón de mover dinero de Sobres abre directamente el formulario de un movimiento nuevo.
- **Gráficas que miran más adelante:** la del Grupo, la del total de Cuentas y la del detalle de una cuenta enseñan la
  previsión de los próximos tres periodos, empiezan en tu primer movimiento en lugar de en meses vacíos y marcan dónde
  empieza cada periodo. Al ampliarlas eliges cuánto mirar hacia atrás y hacia delante (hasta un año) (#65).
- El formulario de un movimiento se abre al momento con tus cuentas, sobres y etiquetas, sin quedarse en blanco
  cargando (#66).

### Arreglos

- El último día del periodo la gráfica del Grupo y la previsión de una cuenta ya no se quedan vacías (#65).

**Base de datos:** necesita las migraciones `d59_chart_horizon` (Sobre-IO-DB #23) y `d59_free_projection_one_pass` (Sobre-IO-DB #24), y `d60_app_links` (Sobre-IO-DB #27) para el enlace a la ayuda (sin ella la app funciona igual, solo oculta la ayuda).

## [1.2.0] · 2026-11-27

Adelantar movimientos desde el Grupo, y la app en el navegador ya se ve en Safari.

### Novedades

- **Adelantar movimientos:** en el Grupo, «Próximos movimientos» enseña los cuatro siguientes, y su icono abre la
  pantalla donde se revisan los atrasados y se pueden apuntar u omitir los próximos antes de su día. El icono lleva un
  círculo con el número de pendientes de revisar (#62).

### Arreglos

- **Safari:** la app en el navegador se quedaba en blanco en Safari 27.2 (Mac, iPhone y iPad) por un fallo de Safari;
  ahora se ve (#63).
- **Mirar hasta:** al mirar hasta un día del periodo siguiente, el dinero libre ya descuenta lo que ese periodo pasará a
  los sobres con objetivo (#62).

**Base de datos:** necesita la migración `d34_outlook_pending_targets` (Sobre-IO-DB #22).

## [1.1.0] · 2026-11-26

Términos y privacidad, descargar tus datos y la app en el navegador.

### Novedades

- **Sobre-IO en el navegador:** la misma app en la web, en `/app/` de la web de Sobre-IO, en Chrome, Edge, Firefox o
  Safari recientes; todo salvo entrar con Google, que llegará después (#60).
- **Términos y privacidad:** al entrar por primera vez, o cuando cambian, la app pide leer y aceptar los términos de uso
  y la política de privacidad; el alta los enlaza y en Perfil se pueden volver a leer, con la fecha en que se aceptaron
  (#57).
- **Descargar mis datos:** desde Perfil, un archivo con tu perfil y todo lo de tus grupos (#57).

**Base de datos:** `Sobre-IO-DB` con las migraciones hasta D-58.

## [1.0.0] · 2026-11-26

Primera versión completa: todo lo que pedía el plan 1.0.

### Novedades

- **Cuenta:** alta con correo y contraseña, confirmada con un código de 6 dígitos; recuperación de la contraseña con
  otro código; inicio de sesión con Google en Android e iOS; borrar la cuenta desde Perfil.
- **Grupos:** crear un grupo con su moneda, zona horaria, color e icono; invitar con un código y unirse con él;
  archivar, eliminar o salir; papeles de owner, admin y miembro. Al abrir la app se entra en el último grupo usado.
- **Pestaña Grupo:** cuánto dinero queda realmente libre este periodo, a dónde fue el dinero, entradas y salidas,
  próximos vencimientos y avisos; «Mirar hasta…» una fecha y la revisión del periodo con el plan de movimientos entre
  sobres.
- **Cuentas:** cuentas bancarias, de ahorro, de inversión, de efectivo y tarjetas de crédito con saldo inicial;
  saldo previsto a fin de periodo en cada fila; detalle con gráfica, saldo de un día concreto, últimos movimientos,
  vencimientos y comparación con el banco.
- **Sobres:** sobres mensuales, de recibos, de ahorro y libres, con su barra de progreso; repartir el dinero «Sin
  asignar», mover dinero entre sobres y rellenarlos cada periodo hasta lo que necesitan.
- **Compromisos:** gastos, ingresos y transferencias que se repiten, con su reserva en un sobre de recibos;
  confirmar o saltar cada vencimiento; aportaciones periódicas a otro grupo.
- **Movimientos:** gastos, ingresos, ajustes y transferencias entre cuentas; búsqueda con filtros por cuenta, sobre,
  tipo, fechas, etiquetas y autor; totales e informe por periodo y por sobre de cualquier filtro; historial de cambios
  de un movimiento; al apuntar uno que parece un vencimiento pendiente, la app lo propone.
- **Etiquetas:** crear, renombrar, unir y ver los movimientos de una etiqueta.
- **Importar del banco:** leer el CSV de una cuenta, revisar qué es cada fila (ya apuntada, vencimiento, nueva) y
  aplicarlo todo de una vez, con la opción de deshacer la importación.
- **Exportar** un periodo a CSV y compartirlo.
- **Tiempo real:** lo que apunta otro miembro del grupo aparece en unos segundos sin recargar.
- **Gráficas** que se abren a pantalla completa con rango, valores y tabla.
- **Deshacer** en cada borrado, sin diálogos de confirmación.
- **Pantallas grandes:** tablet y plegable con lista y detalle a la vez y dos columnas con su propio scroll.
- **Idiomas y accesibilidad:** español e inglés, modo oscuro, colores para daltonismo y una etiqueta en cada icono al
  mantenerlo pulsado; un «ⓘ» explica las cifras clave.
- **Versión de la app** al pie de Perfil, para saber qué versión está instalada al avisar de un fallo. (#51)

**Base de datos:** `Sobre-IO-DB` con todas las migraciones hasta D-56.
