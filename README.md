# SILVIA OBD2

**Diagnóstico OBD2 universal · no afiliado a Nissan**

Sustituye al borrador `Lince Auto`. La marca pasa a ser **Silvia OBD2**, con escudo y letra **S**.

## Estado actual · v0.3.7

- **APK firmada lista para instalar:** [SilviaOBD2-0.3.7.apk](https://github.com/deancavero23-ops/SilviaOBD2/releases/download/v0.3.7/SilviaOBD2-0.3.7.apk) · Release [`v0.3.7`](https://github.com/deancavero23-ops/SilviaOBD2/releases/tag/v0.3.7). SHA-256 `AF757A06F851583AF1652BDD7613B06D758A483FAB97B211813FFDE7883C6A3C`.
- En v0.3.7 **P0101** ya tiene descripción y 6 causas posibles marcables, y cada DTC incluye **«Buscar información de <código>»**: abre una búsqueda en el navegador sin enviar VIN, lecturas OBD ni datos del coche. Los textos nuevos están en es/en/it.
- Hereda todo lo de v0.3.6, que sigue disponible en [su Release](https://github.com/deancavero23-ops/SilviaOBD2/releases/tag/v0.3.6) (SHA-256 `AF78C942E1E8F6036AEFA73A0CFFBC4BD2705B02D7321D57515429B45BCC9948`).

## Historial · v0.3.6

- **APK:** [SilviaOBD2-0.3.6.apk](https://github.com/deancavero23-ops/SilviaOBD2/releases/download/v0.3.6/SilviaOBD2-0.3.6.apk) · Release [`v0.3.6`](https://github.com/deancavero23-ops/SilviaOBD2/releases/tag/v0.3.6).
- Incluye menú completo de 18 secciones, Bluetooth SPP, BLE y WiFi/TCP reales, Mode 01/02/03/04/06/07/09, voz Lia, vibración, umbrales, altitud GPS, CSV y bitácora.
- En v0.3.6 se corrige la lectura de DTC con respuestas CAN reales (`7E8 06 43 …` e ISO-TP multi-frame), se añade Mode 07 con estado CONFIRMADO/PENDIENTE, cada DTC enlaza con causas tiqueables y un historial de soluciones, el asistente de inyectores registra resultados, la pantalla ECU/VIN muestra las ECU que respondieron (incluida TCM si aplica) y los datos en vivo permiten **comparar con valores de Car Scanner escritos a mano** con aviso dentro/fuera de parámetro.
- También en v0.3.6: **cilindros en vivo** con contadores reales de fallo de encendido (Mode 06 MID 01 / TID 01‑04) y delta entre lecturas para ver fallos intermitentes; **no hay mezcla rica/pobre por cilindro** en OBD2 estándar (STFT/LTFT son por banco), así que se indica en vez de inventarla. El **cotejo de kilometraje** compara el PID A6 de la ECU con el km del tablero introducido manualmente, con aviso si difieren más de 50 km y registro en bitácora; también muestra la distancia desde el borrado de DTC (PID 31) para fechar el evento. Es orientativo, no forense, y nunca modifica el odómetro.
- En v0.3.5 «Todos los sensores» consulta los PID numéricos declarados por la ECU (no solo los básicos), Mode 06 lee valor/mín/máx por MID/TID en varios frame y hay una **demo fuera de rango** en Configuración para ver colores, vibración y voz sin coche. «Sin dato» ya no se resume como «todo correcto».
- Sin adaptador conectado muestra `Sin adaptador conectado · modo demostración (datos ilustrativos)`: son datos simulados, no un fallo.
- Para verificar en coche: emparejar `BLT` en Android → `↻ Buscar dispositivos` → elegir `ELM327 · <MAC>` → `▶ Probar adaptador (ATZ)` → `▶ Escanear con Bluetooth`.
- Los auriculares o el car-kit de audio aparecen como `Audio · no es OBD2` y se rechazan: no entienden comandos ELM327. El adaptador real debe responder a `ATZ`.
- En v0.3.5 el catálogo Mode 01 añade escalas para presión de riel, MAP, avance, aire/catalizador/ambiente, O2 B2, trims B2, lambda, mariposa relativa, tiempo de funcionamiento y distancia; solo se consultan los PID que la ECU declara. Mode 06 agrupa por monitor y marca «fuera de rango» cuando el valor supera el máximo o baja del mínimo. La demo extrema simula 6800 rpm, 150 °C de agua, 10,8 V y LTFT +25 % para comprobar alertas.
- En v0.3.4 la pantalla ECU/VIN decodifica 0100/0120/0140/0160 y lista los sensores que la ECU declara, con una línea específica para el refrigerante (0105). El aire acondicionado y el voltaje de bobinas/corriente de inyectores se marcan como «sin dato en esta ECU» con la explicación y la alternativa de comprobación; Inyectores muestra P0301-P0304 y contadores Mode 06 por cilindro sin cortar inyectores.
- En v0.3.3 los PID se consultan uno por uno como Car Scanner (010C, 010D, 0105…), ya que muchos ELM327 BLE solo responden a consultas individuales: por eso antes solo salían RPM y voltaje. Tiempo real y sensores colorizan cada métrica por separado. Se añaden 015C aceite motor y 01A6 odómetro OBD si la ECU los da; Emisiones muestra PID soportados, readiness/MIL y Mode 06; el borrado DTC vuelve a leer los códigos; hay selector de modelo, kilometraje guardado y Service CVT con recordatorio local (sin reset de TCM).
- En v0.3.2 el tablero son **relojes digitales** con velocidad grande y ocho medidores (RPM, agua, voltaje, nivel, carga, TPS, MAF, caudal) coloreados por umbral; muestra el origen real y el estado de lectura. La voz sigue el idioma elegido (Lia en italiano) y los PID viajan en lotes cortos compatibles con BLE.
- En v0.3.0 Configuración tiene **Auto / SPP / BLE / WiFi**: Auto prueba los tres transportes en orden, hay buscador BLE y campos de IP/puerto. El diagnóstico muestra modo, WiFi guardado y dispositivos BLE.
- En v0.2.4 hay un **selector de idioma** en Configuración (es/en/it), la lectura en vivo va en segundo plano y la selección Bluetooth se conserva por dirección MAC; los dispositivos de audio no aparecen en la lista.
- En v0.2.3 hay un botón **Ver diagnóstico Bluetooth** con permisos, vinculados en Android, lista de Silvia, seleccionado y último error `ATZ`. La pantalla ya no vuelve arriba al refrescarse.
- En v0.2.2, la prueba `ATZ` ya no bloquea la interfaz: los comandos de iniciación usan timeout de 3 s y la lectura en vivo se suspende mientras se conecta.

## Sobre el nombre

- **A favor:** corto, fácil de recordar y el escudo con la `S` queda muy bien.
- **En contra:** Silvia es otro modelo de Nissan y tu coche es un **Sentra**. Además, puede parecer producto oficial.
- **Solución:** se mantiene `Silvia OBD2` con el subtítulo **«Diagnóstico OBD2 universal · no afiliado a Nissan»** y funciona con cualquier coche OBD2, no solo Nissan.
- Si prefieres ser literal con tu coche, el alternativo es `Sentra OBD2`; si quieres conservar la `S` sin marca, `S-CAN OBD2`.

## Logo y colores

- **Logo definitivo (PNG aportado por el usuario)**: `assets/premium/logo-usuario-original.png` (2048×2048, fondo negro) y `assets/premium/logo-usuario-icono.png` (512×512, fondo transparente). El OCR del archivo lee «Silvia OBD2».
- **Usado en la maqueta** `mockup/index-v11.html` y **en la app** como `app/src/main/res/mipmap-xxxhdpi/ic_launcher.png` y `app/src/main/res/drawable/logo_usuario.png`.
- Comparación antes/después: `assets/premium/ver-cambios.html`. Los escudos generados (`logo-icon-premium.*`, `logo-premium.*`, `assets/pro/`, `assets/logo*`) quedan como borradores descartados.
- Paleta: negro `#0B0B0C`, panel `#141518`, verde `#39FF14`, amarillo `#FFD400`, rojo `#FF2D2D`, gris `#9AA0A6`, blanco `#FFFFFF`.
- La misma paleta está en `app/src/main/res/values/colors.xml`.

## Tu coche

- **Nissan Sentra 2011 2.0 CVT full.**
- Motor confirmado por el usuario como **2.0 de 16 válvulas**. Perfil **`MR20DE` provisional**: el código exacto se coteja con VIN/ECU al conectar el adaptador. El antiguo `B16` no corresponde.
- Caja probable: JATCO `JF011E` / `RE0F10A`.
- Adaptador del usuario: **ELM327 Bluetooth (etiqueta `BLT`)**, perfil Bluetooth SPP. Si es un clon `v2.1` y falla en CAN, usar iCar Pro 2S, OBDLink MX+/CX o Veepeak.
- Perfil Nissan específico + perfil genérico `OBD-II` como respaldo.

## Sensores

«Todos los sensores» muestra aceleración, altitud GPS, combustible hoy / semana / total, consumo instantáneo, energía en km/kWh, **Power from MAF**, avance de encendido, temperatura del colector, posición absoluta de la mariposa, posición del pedal y ABS en solo lectura, entre otros. Se añaden **temperatura del aceite CVT (ATF)**, **SoC y corriente de la batería de 12 V**, **presión de riel** y **EGR**. Cada dato se etiqueta como **OBD**, **CALC** o **GPS**; si la ECU no lo entrega aparece «sin dato en esta ECU». Detalle y PIDs en [`docs/FUNCIONALIDAD.md`](docs/FUNCIONALIDAD.md).

## Coches eléctricos

Perfil **`EV · OBD-II + CAN`** en «Mis carros». Lee SoC, tensión y corriente de tracción, potencia, regeneración, energía usada, autonomía estimada y temperaturas de batería/inversor. **Solo lectura por OBD/CAN**: la app no interviene en alta tensión. Detalle en [`docs/AUTO-ELECTRICO.md`](docs/AUTO-ELECTRICO.md).

## Kilometraje

- «Kilometraje» lee el **PID 01 A6** (distancia que informa la ECU), muestra el **PID 31** (distancia desde el borrado de DTC) y permite escribir a mano el km que marca el tablero.
- «Verificar kilometraje» compara ambos con tolerancia de 50 km y guarda el resultado en bitácora. Si difieren, avisa de **posible manipulación o fuentes distintas**; nunca afirma que hubo adulteración sin más pruebas.
- No es una prueba forense: una ECU sustituida o reprogramada puede dar otro valor. Silvia **nunca escribe** el odómetro ni modifica la ECU.

## Inyectores

- **General:** trims, O2, MAF, temperatura y contadores de fallo por cilindro (Modo 06). En v0.3.6 el botón «Leer cilindros (Mode 06)» los consulta en directo y muestra cuántos fallos sumó cada cilindro desde la lectura anterior (útil para un fallo intermitente).
- **Mezcla por cilindro:** OBD2 estándar **no la expone**; STFT/LTFT son por banco. Si Car Scanner u otro escáner muestra correcciones por inyector, son PID propietarios: Silvia marcará «sin dato en esta ECU» en vez de inventar «cilindro 1 rico, 2 pobre».
- **Uno por uno:** asistente **manual** con tabla para los 4 cilindros. Desde v0.3.6 hay una lista de 10 pasos que se marcan ○ / ✓ / ✗ y se registran en bitácora con «Registrar prueba de inyectores». Un ELM327 **no puede ordenar el corte de inyectores** por OBD2; la app no finge hacerlo.
- Después de la prueba: recomendaciones de verificación y borrado de códigos solo al final.

## Perfiles de coche

Perfiles disponibles en «Mis carros»: **Toyota, Lexus, Nissan, Infiniti, Mazda, Mitsubishi, Subaru, Honda, Acura, Suzuki, Isuzu, Hyundai, Kia, Chevrolet, Ford, GM, Chrysler, Jeep, Dodge, Buick, Cadillac, Fiat, Peugeot, Citroën, Opel, Renault, Dacia, VW, Skoda, Seat, Audi, Mercedes-Benz, BMW, Volvo** y eléctricos **Tesla, BYD, MG, Nissan Leaf, Renault Zoe** más el perfil `EV` genérico. Cualquier marca no listada usa **OBD-II genérico**. Codificación y servicios solo en modelos compatibles.

## Funciones

La lista completa de pantallas, botones, equivalencia con Car Scanner y el módulo de inyectores está en [`docs/FUNCIONALIDAD.md`](docs/FUNCIONALIDAD.md).

Incluye leer/borrar códigos con confirmación, freeze frame, Modo 06, readiness, datos en vivo con **actualización automática (1‑5 Hz)** y **avisos por umbral** (verde/amarillo/rojo, vibración y voz Lia), panel personalizable, PIDs, HUD, cronómetro, viaje, codificación y service (con perfiles), grabación CSV/BRC, batería, comparación de km, modo técnico con causas/pasos/esquemas, informe PDF y bitácora. Sin anuncios ni telemetría.

## Proyecto Android (scaffold)

- **Paquete provisional:** `com.silviaobd2` (cambiable antes de publicar).
- Archivos reales: `settings.gradle.kts`, `build.gradle.kts`, `app/build.gradle.kts`, `app/src/main/AndroidManifest.xml` y `app/src/main/java/com/silviaobd2/MainActivity.kt` (Kotlin).
- Permisos declarados: Bluetooth clásico y BLE, Wi‑Fi, GPS opcional y vibración.
- Idiomas base **es / it / en** en `app/src/main/res/values*/strings.xml`. Los colores ya no conservan el nombre `lince_*`: ahora son `silvia_*`.
- Icono del usuario en todos los `mipmap-*` y adaptive icon para API 26+.
- **Repositorio:** `https://github.com/deancavero23-ops/SilviaOBD2` (rama `main`).
- Compilación verificada en GitHub Actions: `.github/workflows/build.yml` ejecuta los tests y genera el artifact **`SilviaOBD2-demo-debug`** con `app-debug.apk`. La v0.3.5 pasó con el commit `bfe817a` (CI `46114656111`, 28/28 pruebas); la v0.3.6 con `2116095` (CI `46221150394`, 36/36); la v0.3.7 se publica desde `.github/workflows/release.yml` con el commit `c40d6d7` (CI `46318390876`, 37/37 pruebas).
- **APK firmada publicada:** [SilviaOBD2-0.3.7.apk](https://github.com/deancavero23-ops/SilviaOBD2/releases/download/v0.3.7/SilviaOBD2-0.3.7.apk) · Release [`v0.3.7`](https://github.com/deancavero23-ops/SilviaOBD2/releases/tag/v0.3.7). SHA-256 `AF757A06F851583AF1652BDD7613B06D758A483FAB97B211813FFDE7883C6A3C`. Firma verificada con `apksigner` (esquema v2, RSA 2048, certificado `CN=Silvia OBD2`). Instala encima de la v0.3.6: conserva la firma, la bitácora y el historial de soluciones.
- Versión anterior verificada: [SilviaOBD2-0.3.5.apk](https://github.com/deancavero23-ops/SilviaOBD2/releases/download/v0.3.5/SilviaOBD2-0.3.5.apk) · SHA-256 `BC1C2C4F805C1AEFDA4F49D7C3ABFB9CC12247B63FE163B1ACE2179D1ACE65EB`.
- Versión anterior: [SilviaOBD2-0.1.0-demo.apk](https://github.com/deancavero23-ops/SilviaOBD2/releases/download/demo-v0.1/SilviaOBD2-0.1.0-demo.apk) · Release [`demo-v0.1`](https://github.com/deancavero23-ops/SilviaOBD2/releases/tag/demo-v0.1). SHA-256 `8F89FF6648F63B8D15392587E147C66D28BBE2FA0FBC62474A5062255A2EC56A`.
- **QR de descarga v0.3.7:** [`assets/qr-instalar-v0.3.7.png`](assets/qr-instalar-v0.3.7.png) (1024×1024, corrección de error `H`, decodificado y verificado con la URL del APK). Página lista para mostrar/escanear: [`descargar.html`](descargar.html).
- **QR final de instalación guardado:** [`assets/qr-instalar-v0.3.7.png`](assets/qr-instalar-v0.3.7.png) y página autocontenida [`qr-instalar-v0.3.7.html`](qr-instalar-v0.3.7.html) (1024×1024, corrección `H`, SHA-256 del PNG `7FBE431D29355D5455AC7EBDCC264CAB91DDFE73985ED0CB6BF233BA3F319CB6`, decodificado a la URL directa del APK). Copia en la raíz: `QR-instalar-Silvia-v0.3.7.png`. El QR de v0.3.6 sigue en [`qr-instalar-v0.3.6.html`](qr-instalar-v0.3.6.html).
- **Núcleo OBD implementado en Kotlin**: inicialización ELM327, **Mode 01** (PID en vivo), **Mode 03** (DTC confirmados con cabecera CAN/ISO-TP), **Mode 07** (DTC pendientes), **Mode 02** (freeze frame), **Mode 06** (contadores por cilindro), **Mode 09** (VIN) y **Mode 04** (borrado), con `ObdTransport` intercambiable.
- `SimulatedTransport` alimenta la demo y hay **37 pruebas unitarias** (`Elm327ProtocolTest`, `Mode01ReaderTest`, `SafetyFeaturesTest` y `DiagnosisFlowsTest`). `BluetoothElm327Transport` es el transporte Bluetooth SPP real: la app lista dispositivos vinculados, pide `BLUETOOTH_CONNECT` en Android 12+, permite probar con `ATZ` y escanear con Mode `03/07/02/06/09`.
- `Mode01Reader` consulta cada PID por separado (BLE/clones); tras un scan usa los PID declarados por la ECU y añade escalas para presión de riel, MAP, avance, temperaturas, O2, trims B2, lambda, mariposa relativa, tiempo y distancia. Etiqueta cada valor como **OBD / CALC / GPS**. Si la ECU no responde, muestra `sin dato en esta ECU`.
- Mode 06 lee grupos completos MID/TID/valor/mín/máx y admite varios frame ISO-TP; Emisiones los agrupa por monitor y marca «fuera de rango». En Configuración se activa la **demo fuera de rango** para ver colores, aviso crítico, vibración y voz sin coche.
- El informe muestra el **VIN** (Mode 09 PID 02) y el perfil **`MR20DE provisional · 2.0 16V`**; el código exacto se coteja con la ECU al conectar tu ELM327 Bluetooth.
- Autoactualización de **1 a 5 Hz** (botón de frecuencia) con umbrales verde/amarillo/rojo/gris por métrica y aviso de prioridad crítica sobre prevención.
- **Voz Lia + vibración** (`VoiceAlerts.kt`): prefiere la voz `Lia` (o cualquier voz italiana) del TTS del dispositivo, avisa solo cuando cambia el nivel y **nunca lee emoji ni iconos** (`VoiceText.limpiar`). Vibración distinta para crítico, preventivo y silencio en verde.
- **Bitácora persistente** (`Bitacora.kt`): el borrado de DTC exige un diálogo de confirmación, se ejecuta en segundo plano y queda registrado (fecha, códigos y resultado) en `SharedPreferences`; se consulta con el botón «📒 Ver bitácora». Desde v0.3.6 también se registran pruebas de inyectores y soluciones guardadas. `HistorialSoluciones.kt` conserva por código las causas marcadas y el resultado resuelto/pendiente.
- **Comparación en vivo:** en tablero, tiempo real y sensores hay «Comparar con Car Scanner»; se escriben los valores vistos en el otro escáner (el adaptador solo atiende una conexión) y cada fila muestra referencia, delta y dentro/fuera de parámetro. Un nivel crítico de Silvia se marca fuera aunque la diferencia sea pequeña.
- La UI v0.3.6 incluye **17 pantallas + menú** (`☰ Todas las pantallas`): tablero, tiempo real, todos los sensores, DTC, freeze frame, Modo 06, mis carros, configuración, ECU/VIN, grabación, aceleración, emisiones, kilometraje, inyectores, service CVT, modo técnico e informe. El escaneo real conecta → 03 → 07 → 02 → 06 → 09; sin adaptador, la demo usa `SimulatedTransport` y lo indica en pantalla. En Configuración se activa la demo fuera de rango para probar colores/voz/vibración.
- Estado real: falta validar en coche con el ELM327 Bluetooth (SPP) y probar la voz en un dispositivo con TTS italiano instalado. El keystore de Silvia está cifrado en los Secrets del repo; el workflow `.github/workflows/release.yml` lo restaura, firma, verifica y publica la APK.

## Límites

No se modifica el odómetro; no se tocan airbags/SRS ni alta tensión; los esquemas son genéricos; borrar un código no repara la causa; si la ECU no da un dato, se indica en vez de inventarlo.
