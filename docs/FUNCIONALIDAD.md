# Funcionalidad de Silvia OBD2

Equivalencia funcional con Car Scanner ELM OBD2, **reimplementada con código y diseño propios**. No se copian archivos, iconos ni textos de esa app. Aquí están todas las pantallas, botones y módulos que debe tener, más los añadidos.

**Demo firmada v0.1:** [APK de Releases](https://github.com/deancavero23-ops/SilviaOBD2/releases/download/demo-v0.1/SilviaOBD2-0.1.0-demo.apk). Firma v2 verificada con `apksigner`; aún pendiente de probar en el coche con el ELM327 Bluetooth del usuario.

## 1. Conexión y adaptador

| Función de Car Scanner | Silvia OBD2 |
|---|---|
| Wi‑Fi, Bluetooth clásico y Bluetooth 4.0 (LE) | ✅ Los tres, con asistente paso a paso |
| Selección de dispositivo | ✅ Botón **Elegir adaptador** |
| Trabajar en segundo plano | ✅ Opción **Mantener conexión en segundo plano** (Ajustes) |
| Aviso «bad adapter» | ✅ Aviso **Adaptador dudoso** con explicación |
| Velocidad de conexión | ✅ **Optimizar velocidad** (PIDs rápidos/lentos) |
| Funciones experimentales | ✅ **Modo avanzado** (bloqueado hasta activarlo explícitamente) |

**Botones:** `Conectar`, `Desconectar`, `Elegir adaptador`, `Probar adaptador`, `Mantener en segundo plano`, `Optimizar velocidad`.

## 2. Códigos de fallo (DTC) — núcleo

| Función | Silvia OBD2 |
|---|---|
| Leer códigos | ✅ **Leer códigos** → modo `03` + `07`, lista con descripción local y estado CONFIRMADO / PENDIENTE / AMBOS |
| Borrar códigos | ✅ **Borrar códigos** → modo `04`, **confirmación obligatoria** y registro en bitácora |
| Base de datos de descripciones | ✅ Base local `P0xxx`, `P1xxx`, `Bxxxx`, `Cxxxx`, `Uxxxx` |
| Freeze frame | ✅ **Foto del fallo** → modo `02` |
| Modo 06 (autotests ECU) | ✅ **Autotests ECU** |
| readiness / emisiones | ✅ **Listo para ITV/emisiones** con monitorización por sistema |
| Borrar solo después de reparar | ✅ La app lo recuerda y pide confirmación |

**Botones:** `Leer códigos`, `Borrar códigos`, `Ver foto del fallo`, `Autotests`, `Preparación emisiones`, `Compartir informe`.

**Implementación actual:** `app/src/main/java/com/silviaobd2/obd/Elm327Protocol.kt` decodifica Mode `03` (DTC confirmados) y `07` (pendientes) con catálogo local, `02` (freeze frame), `06` (contadores por cilindro), `09` (VIN) y `04` (borrado). Desde v0.3.6 el parser acepta respuestas reales con cabecera CAN (`7E8 06 43 …`, `18DA…`) y varios frame ISO-TP; antes solo aceptaba líneas que empezaban por `43`, por lo que un P0171 visible en Car Scanner podía no aparecer. `readEcuHeaders()` usa `ATH1/ATH0` para listar las ECU que responden; si el clon ignora el comando, no se inventa dirección. `SimulatedTransport(canFrames = true)` reproduce el formato del adaptador real en pruebas. El borrado va siempre precedido del diálogo de confirmación (`AlertDialog`) y queda registrado en bitácora.

Cada DTC muestra un botón «Ver causas de <código>» que abre el modo técnico con causas posibles tiqueables. Desde v0.3.7 también aparece «Buscar información de <código>» junto a cada DTC y en el modo técnico: `MainActivity.abrirBusquedaDtc()` sanitiza el código (solo letras y dígitos), lo codifica y abre `https://duckduckgo.com/?q=…` con `ACTION_VIEW` en el navegador del teléfono. Es una búsqueda web normal: pueden aparecer videos, manuales, foros o notas técnicas, y la fuente la elige el usuario. No se envían VIN, lecturas OBD ni datos del vehículo; si no hay navegador, se muestra un aviso. `DtcCatalog` incluye P0101 con seis causas orientativas. Al guardar como «resuelto» o «pendiente», `HistorialSoluciones.kt` conserva código, causas, resultado y fecha en `SharedPreferences`; el historial se consulta por código o completo y también deja entrada en bitácora. Nada de esto escribe en la ECU.

**Bitácora (`Bitacora.kt`):** entradas con fecha, acción, códigos y resultado; se guarda en `SharedPreferences` y se consulta desde el botón «📒 Ver bitácora». Cubre el borrado de DTC (incluido el resultado `OK` / `SIN CONFIRMACIÓN` / error), las pruebas de inyectores registradas y las soluciones guardadas. `SafetyFeaturesTest` verifica registro, serialización y mensaje de bitácora vacía.

**Voz y vibración (`VoiceAlerts.kt`, `VoiceText.kt`):** selecciona la voz `Lia` (o cualquier voz italiana) del TTS del dispositivo; si no está, usa el idioma del sistema. Anuncia solo cuando cambia el nivel de aviso. `VoiceText.limpiar()` sustituye `⛔/⚠/✔` por palabras, convierte `°` en «grados» y **descarta emoji e iconos** antes de hablar. La vibración es distinta para crítico y preventivo; en verde no vibra.

**Datos en vivo (Mode 01):** `Mode01Reader.kt` consulta **un PID por orden** (compatible con BLE y clones). Sin scan previo usa el conjunto básico `04, 05, 06, 07, 0C, 0D, 11, 2F, 42, 10, 14, 5E`; tras escanear usa los PID declarados por la ECU en `0100/0120/0140/0160` y añade escalas reales para presión de riel (`0A`), MAP (`0B`), avance (`0E`), aire (`0F`/`46`), catalizador (`3C`‑`3F`), lambda (`44`), mariposa relativa (`45`), trims B2 (`08`/`09`), tiempo (`1F`) y distancia (`31`). Cada métrica se etiqueta con origen **OBD / CALC / GPS**; la potencia estimada (`MAF × 0,84`, rendimiento 28 % ajustable) es `CALC`, la altitud es `GPS`. Sin respuesta → `sin dato en esta ECU`. `Umbrales` clasifica verde/amarillo/rojo/gris; si faltan datos el resumen dice «Sin datos suficientes para evaluar todos los parámetros» en vez de «todo correcto». La frecuencia se cambia en la app entre **1 y 5 Hz**.

**Comparación con Car Scanner (v0.3.6):** `Referencias.kt` guarda valores escritos a mano y `ComparadorReferencia` calcula delta y tolerancia por métrica (2 % para trims, 0,05 V para O2, 0,3 V para voltaje, 3 °C para temperaturas, 5 % para el resto). El adaptador atiende una conexión a la vez: Silvia **no lee Car Scanner en directo**, por eso la referencia se introduce manualmente desde el botón «Comparar con Car Scanner» y se etiqueta como tal. Cada fila en vivo muestra `Ref · Δ · dentro/fuera`; el tablero resume cuántas métricas están fuera y el color pasa a ámbar/rojo. Si Silvia ya marca una métrica en amarillo/rojo por su umbral, se considera fuera aunque la diferencia con la referencia sea pequeña; si el valor no es numérico se muestra «sin valor comparable», nunca un invento.

**Pruebas de emisiones (Mode 06):** `Elm327Protocol.readMode06()` une frame ISO‑TP y lee grupos de 5 bytes (MID, TID, valor, mínimo y máximo). La pantalla Emisiones agrupa por monitor y marca «fuera de rango» cuando el valor excede el máximo o baja del mínimo que reporta la propia ECU. No es un test oficial de emisiones ni una medición de gases.

**Cilindros en vivo (v0.3.6):** `Cilindros.kt` interpreta solo MID `01` / TID `01`‑`04` de Mode 06 como contadores reales de fallo de encendido por cilindro. Muestra el valor absoluto, el incremento desde la lectura anterior (para detectar fallos intermitentes) y un nivel verde/ámbar/rojo. Si la ECU no expone esos TID, muestra «sin dato en esta ECU» y **nunca los resume como cero fallos**. OBD2 estándar no ofrece mezcla rica/pobre por cilindro: STFT/LTFT son por banco; Silvia lo dice en pantalla en vez de inventar un valor por inyector.

**Demo de alertas:** sin adaptador, Configuración permite activar «Demo fuera de rango». `SimulatedTransport(extremo = true)` simula 6800 rpm, 150 °C de refrigerante, 10,8 V, LTFT +25 %, aceite 145 °C y catalizador 950 °C: las filas se ponen rojas/ámbar, el estado pasa a FALLO CRÍTICO, vibra el teléfono y la voz lee el aviso sin emoji. Sigue siendo dato simulado, nunca se presenta como real.

## 3. Datos en vivo y panel

| Función | Silvia OBD2 |
|---|---|
| Todos los sensores en una pantalla | ✅ **Todos los sensores**, agrupados por origen: OBD, calculado y GPS |
| Panel personalizable | ✅ **Mi panel** con medidores, gráficas, barras y dígitos |
| PIDs extendidos personalizados | ✅ **Añadir PID** |
| HUD | ✅ **Modo HUD** (proyectar en parabrisas) |
| Aceleración 0‑100 / 0‑60 | ✅ **Cronómetro** |
| Ordenador de viaje y consumo | ✅ **Viaje** con consumos y distancia |

**Botones:** `Mi panel`, `Todos los sensores`, `Añadir PID`, `Grabar`, `HUD`, `Cronómetro`, `Viaje`.

### 3a. Actualización automática y avisos

- Los datos en vivo se **actualizan solos** mediante sondeo de PIDs, sin pulsar botones. Frecuencia: **1‑5 Hz** según el adaptador y la carga de la ECU; el usuario puede pausar/reanudar.
- Cada lectura se compara con **umbrales configurables**: verde = normal, amarillo = revisar, rojo = fallo, gris = sin dato en esta ECU.
- Umbrales iniciales: voltaje `<12,4 V` amarillo y `<12,0 V` rojo; agua `>98 °C` amarillo y `>105 °C` rojo; ATF CVT `>100 °C` amarillo y `>120 °C` rojo; trims `>±10 %` amarillo y `>±20 %` rojo; O2 fuera de rango; MAF incoherente con RPM/carga; misfire por cilindro `>0` rojo; SoC EV `<30 %` amarillo y `<15 %` rojo.
- El aviso aparece **automáticamente** al cruzar un umbral: banner coloreado en pantalla y, en la app real, vibración y voz Lia (sin leer emoji). Se registra en la bitácora con fecha, km y valor.
- Si un PID deja de responder, se marca **«sin dato en esta ECU»** o «posible sensor congelado»; nunca se muestra un valor inventado.
- En la maqueta, `mockup/index-v11.html` simula esta actualización cada 1,8 s con el botón `Autoactualización: ON/OFF`.

### 3b. Lectura completa de «Todos los sensores»

Cada valor lleva una etiqueta de origen: **OBD** (lo entrega la ECU), **CALC** (se calcula en el móvil) o **GPS** (lo da el teléfono, con permiso opcional).

| Grupo | Sensores incluidos | Origen / PID |
|---|---|---|
| Movimiento | Velocidad, **aceleración**, RPM, marcha | OBD `0D`, `0C`; aceleración = derivada de velocidad en m/s² |
| GPS | **Altitud GPS**, señal y precisión | GPS del teléfono; si no hay fix: «sin señal» |
| Combustible | Nivel de depósito, caudal, **combustible hoy**, **usado esta semana**, **usado total**, consumo instantáneo L/100 km | OBD `2F`, `5E`; acumuladores locales |
| Energía | **Consumo instantáneo de energía** (kWh/100 km y km/kWh), **Power from MAF** (kW) | CALC. Gasolina ≈ 8,9 kWh/L; potencia ≈ MAF × 0,84 con rendimiento 28 % (ajustable) |
| Encendido y admisión | **Avance de encendido**, **temperatura del colector** (IAT y superficie), MAP, presión barométrica, MAF, carga absoluta, avance de inyección | OBD `0E`, `0F`, `84`, `0B`, `33`, `10`, `43`, `5D` |
| Mariposa y pedal | **Posición absoluta de la mariposa**, mariposa relativa, **posición del pedal** D/E/F y pedal relativo | OBD `11`, `45`, `47`, `48`, `8D`, `49`, `4A`, `4B`, `5A` |
| Motor y emisiones | Refrigerante, O2, trims, voltaje ECU, temperatura aceite, catalizador, EVAP, EGR | OBD `05`, `14`‑`1B`, `06`/`07`, `42`, `5C`, `3C`‑`3F`, `2E`, `2C` |
| Componentes añadidos | **Temperatura del aceite CVT (ATF)** (perfil Nissan/JF011E), **SoC y corriente de la batería de 12 V**, **presión de riel** y **EGR** | OBD/CAN específico de ECU + CALC. Si el PID no existe: «sin dato en esta ECU» |
| Otros | **ABS** (estado del interruptor, solo lectura), VIN, odómetro expuesto, calibraciones | OBD `A9`, `0902`, `A6`, `0904` |
| Eléctricos | **SoC de tracción**, tensión y corriente de batería, potencia del motor, regeneración, energía usada, autonomía, temperatura de batería/inversor y estado de carga | OBD/CAN del fabricante (EV) + CALC. Solo lectura; el detalle está en `docs/AUTO-ELECTRICO.md` |

Reglas de los valores calculados:

- **Aceleración:** derivada de la velocidad de la ECU. Si se activa el acelerómetro del móvil, se indica la fuente.
- **Combustible hoy / semana / total:** se integra el caudal `5E` (o MAF + trims si la ECU no entrega caudal). El total es un acumulado local desde el primer uso; **no modifica el odómetro**.
- **km/kWh:** en gasolina es equivalente energético (1 L ≈ 8,9 kWh). En híbrido/eléctrico se usa el PID de potencia si existe; si no, se marca «estimado».
- **Power from MAF:** potencia mecánica estimada, no medición de dinamómetro.
- **Batería 12 V:** el SoC y la corriente se estiman con voltaje, carga del motor y consumo; se etiqueta `CALC`, nunca como medición directa.
- **EV:** la potencia y la regeneración se leen por CAN cuando la ECU las expone; energía y autonomía se calculan en el móvil y se marcan `CALC`/`estimado`.

Si un PID no existe en tu ECU, la app muestra **«sin dato en esta ECU»** en vez de inventarlo.

## 4. Perfiles de coche

| Función | Silvia OBD2 |
|---|---|
| Perfiles por marca | ✅ **Japonesas:** Toyota, Lexus, Nissan, Infiniti, Mazda, Mitsubishi, Subaru, Honda, Acura, Suzuki, Isuzu · **Coreanas:** Hyundai, Kia · **Americanas:** Chevrolet, Ford, GM, Chrysler, Jeep, Dodge, Buick, Cadillac · **Europeas:** Fiat, Peugeot, Citroën, Opel, Renault, Dacia, VW, Skoda, Seat, Audi, Mercedes-Benz, BMW, Volvo, Ford Europa · **EV:** Tesla, BYD, MG, Nissan Leaf, Renault Zoe y perfil genérico |
| Perfiles OBD‑II genéricos | ✅ `Marca + OBD-II` cuando no existe perfil específico |
| Perfil de vehículo eléctrico | ✅ `EV · OBD-II + CAN`, con SoC, potencia, energía, regeneración y temperaturas; **solo lectura** |
| Codificación VAG | ✅ MQB, PQ26, MLB‑EVO (solo modelos compatibles) |
| Codificación Toyota/Lexus, Renault/Dacia | ✅ Según modelo y versión |
| Funciones de servicio | ✅ Hyundai/Kia, Mitsubishi CVT, GM, Nissan, Renault, Toyota |

**Botones:** `Elegir mi coche`, `Perfil OBD-II`, `Codificación`, `Funciones de servicio`.

## 5. Grabación y archivos

| Función | Silvia OBD2 |
|---|---|
| Grabar datos mostrados | ✅ **Grabar** (archivo local) |
| Ver grabación | ✅ **Mis grabaciones** con gráficas |
| Exportar `CSV` | ✅ |
| Exportar/importar `BRC` | ✅ |
| Renombrar y borrar grabaciones | ✅ Con confirmación |

**Botones:** `Grabar`, `Detener`, `Mis grabaciones`, `Exportar CSV`, `Exportar BRC`, `Importar BRC`, `Renombrar`, `Borrar`.

## 6. Lo que añado yo

| Novedad | Implementación |
|---|---|
| **Leer y borrar código** | Ya está en el apartado 2, con confirmación y bitácora |
| **Voltaje de batería** | **Batería**: apagado / encendido / estimación con carga, más **SoC y corriente estimados** |
| **Lectura de eléctricos** | Perfil **EV** con datos de tracción leídos por CAN; sin intervención en alta tensión |
| **Kilometraje real** | **Km**: lee el PID `01 A6` de la ECU y el PID `31` (distancia desde borrado de DTC), y coteja A6 con el km del tablero que escribe el usuario (tolerancia 50 km), con aviso «revisar posible manipulación o fuentes distintas» y registro en bitácora. Es orientativo, no forense; nunca modifica el odómetro |
| **Reset de service y CVT** | **Service**: aceite, filtro e indicador CVT; copia de valores y confirmación |
| **Modo técnico** | Código → causa probable → pasos → esquema genérico → recomendaciones finales |
| **Informe para el mecánico** | **PDF** con códigos, foto del fallo, voltaje, km, capturas y pasos probados |
| **Bitácora** | Fecha, km, operación y valor anterior de cada cambio |
| **Lia** | Asistente de voz del TTS: prefiere la voz Lia, sin leer emoji |
| **Sin anuncios ni telemetría** | ✅ Funciona sin conexión y sin servidor propio |
| **Colores por estado** | Verde = correcto, amarillo = revisar, rojo = urgente, gris = sin estado |

**Botones nuevos:** `Batería`, `Km`, `Service CVT`, `Modo técnico`, `Informe PDF`, `Bitácora`, `Lia explica`.

## 6b. Perfil del coche del usuario y prueba de inyectores

**Coche declarado:** Nissan Sentra 2011, 2.0, CVT, versión full.  
**Motor:** confirmado por el usuario como **2.0 de 16 válvulas**. Se usa `MR20DE` como **perfil provisional**; el código exacto se coteja leyendo VIN/ECU con el ELM327 Bluetooth. El antiguo `B16` no corresponde.  
**Caja probable:** JATCO `JF011E` / `RE0F10A`.

### Qué se puede leer con ELM327 en este coche
- Códigos `P` genéricos y muchos códigos específicos Nissan expuestos por CAN.
- Datos en vivo estándar: RPM, carga, velocidad, MAF,TPS, temperatura, STFT/LTFT, sensores O2, presión, voltaje.
- **Modo 06**: contadores de fallos de encendido **por cilindro**.
- Datos de CVT **solo si la ECU los expone**; si no, se marca «no disponible».

### Prueba de inyectores — límite técnico real
Un ELM327 **no puede cortar inyectores uno por uno por OBD2**. Eso es una prueba bidireccional tipo Consult-III y no está en el estándar OBD2. Por tanto **no voy a fingir que la app lo hace**.

Lo que sí implemento es un **Asistente de prueba de inyectores**:

1. **Prueba general (sin desconectar nada):** trims de combustible, O2 B1S1/B1S2, MAF, misfire counters por cilindro (Modo 06), RPM y temperatura. Desde v0.3.6 el botón «Leer cilindros (Mode 06)» actualiza los contadores en directo y muestra el delta desde la lectura anterior. Marca `correcto / revisar / urgente`. La mezcla rica/pobre por cilindro no está en OBD2 estándar: se reporta como sin dato en vez de inventarla.
2. **Prueba uno por uno (asistida, manual):** desde v0.3.6 la pantalla Inyectores trae una lista de 10 pasos que se marcan ○ (sin marcar) → ✓ (OK) → ✗ (revisar): confirmar DTC y freeze frame, bujías/bobinas, resistencia del inyector con multímetro, lámpara noid, 12 V y masa, presión/filtro/trims, fugas de vacío y MAF si hay P0171, compresión y encendido, precauciones y no borrar antes de reparar. «Registrar prueba de inyectores» guarda el resultado y los DTC P03xx/P017x en bitácora. **No emite la orden electrónicamente** ni mide corriente: el ELM327 no puede cortar inyectores.
3. **Recomendaciones finales:** comparar los cuatro cilindros, repetir con motor frío, borrar códigos solo al terminar y verificar readiness.

Advertencia: desconectar inyectores con el motor en marcha genera fallos de encendido y combustible sin quemar; hacerlo en zona ventilada, sin chispas y solo brevemente.

### Adaptador recomendado
**Adaptador del usuario:** ELM327 Bluetooth, etiqueta `BLT` (Bluetooth SPP clásico). La app usa `BluetoothElm327Transport` con UUID SPP `00001101-0000-1000-8000-00805F9B34FB`. Probar primero `ATZ` y Mode `03`; si un clon `v2.1` no habla CAN, cambiar a **V-Gate iCar Pro 2S**, **OBDLink MX+/CX** o **Veepeak**.

## 7. Pantallas finales (17)

Equivalencia con las 12 pantallas de Car Scanner más las añadidas:

1. **Tablero digital** — velocidad, rpm, marcha, agua, voltaje, combustible y temperatura; es la pantalla de inicio.
2. **Datos en tiempo real** — panel principal con carga, MAF, TPS, trims y voltaje.
3. **Todos los sensores** — lista de la ECU; si no entrega un dato se marca «sin dato».
4. **Fallas DTC** — leer y borrar con confirmación, descripción y causa probable.
5. **Datos congelados** — freeze frame del modo `$02`.
6. **Monitores no continuos** — Mode `$06`, contadores por cilindro y catalizador/EVAP.
7. **Mis carros** — varios vehículos con marca, modelo, año, motor y caja; selección de perfil.
8. **Configuración** — adaptador, segundo plano, velocidad, idioma, voces y modo avanzado.
9. **Estadísticas e identificadores ECU** — VIN, sensores declarados, direcciones OBD que respondieron (`ATH1`, p. ej. `7E8` motor y `7E9` TCM) y estado de la ECU de la caja CVT. ATF/presión/adaptaciones del JATCO JF011E requieren PID propietario: «sin dato en esta ECU». Sin intervenir airbags.
10. **Grabación de datos** — grabar, ver, exportar CSV/BRC e importar BRC.
11. **Medición de aceleración** — 0-60 / 0-100 con datos de velocidad de la ECU.
12. **Prueba de emisiones** — readiness y monitores; comprobación previa, no ITV oficial.
13. **Kilometraje** — comparación entre ECU; solo lectura.
14. **Prueba de inyectores** — general + asistente manual uno por uno.
15. **Service CVT y codificación** — reset con confirmación y bitácora.
16. **Modo técnico** — causas posibles por DTC que se tiquean una a una, pasos, esquema genérico, recomendaciones y guardado de solución resuelto/pendiente con historial persistente por código.
17. **Informe PDF y bitácora** — para entregar al mecánico.

Vista previa navegable en `mockup/index-v11.html` (actualización automática incluida), con el logo definitivo aportado por el usuario (`assets/premium/logo-usuario-icono.png`). Simulación de mecánico en `mockup/simulacion-mecanico.html`.

## 8. Límites que no cambian

- No se copian archivos de la otra app; es una reimplementación propia.
- No se modifica el odómetro ni se eliminan datos de seguridad.
- No se trabaja con airbags/SRS. La batería de alta tensión de un eléctrico **solo se lee por OBD/CAN**: no se conecta, no se interactúa ni se modifica.
- Los esquemas son genéricos, no planos de fábrica.
- Borrar un código o un testigo no repara la causa.
- Si la ECU no entrega un dato, se indica en vez de inventarlo.
