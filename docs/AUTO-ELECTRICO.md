# Lectura de vehículos eléctricos · Silvia OBD2

Soporte **solo de lectura** para coches eléctricos mediante OBD-II/CAN. No es una herramienta de diagnóstico de alta tensión.

## Principio

- La app **lee** lo que la ECU expone por OBD/CAN (o el fabricante vía PIDs específicos).
- **No se conecta, no interviene y no modifica** la batería de tracción ni el inversor.
- Si un dato no existe en esa ECU: **«sin dato en esta ECU»**. Nunca se inventa.
- Cada valor se etiqueta: **OBD** (lo da la ECU), **EV** (CAN específico del eléctrico), **CALC** (calculado en el móvil) o **GPS** (teléfono, opcional).

## Perfil `EV · OBD-II + CAN`

Disponible en **Mis carros** como «Vehículo eléctrico genérico». Seleccionable también para marcas concretas cuando exista perfil.

| Dato | Origen | Uso |
|---|---|---|
| SoC de batería de tracción | OBD/CAN (EV) | Estado de carga, solo lectura |
| Tensión de batería de tracción | OBD/CAN (EV) | Mostrado como referencia; **sin intervención** |
| Corriente de batería | OBD/CAN (EV) | Positivo = descarga, negativo = carga/regeneración |
| Potencia del motor (kW) | OBD/CAN (EV) | Tablero y registro |
| Regeneración (kW) | OBD/CAN o CALC | Se calcula si la ECU no lo expone |
| Energía usada (kWh) | CALC | Integrador local; acumulado por sesión |
| Autonomía estimada | CALC | Según SoC y consumo medio; se marca «estimado» |
| Temperatura batería / inversor | OBD/CAN (EV) | Solo lectura, con umbral de aviso |
| Estado de carga (conectado / cargando) | OBD/CAN (EV) | «sin dato en esta ECU» si no está expuesto |

## Fórmulas y reglas

- **Energía usada:** integral de potencia en el tiempo → `kWh += kW × Δt / 3600`.
- **Regeneración:** si no hay PID, `kW_regen = min(0, potencia_motor)`; se etiqueta `CALC`.
- **Autonomía:** `SoC (%) × capacidad Útil (kWh) / consumo medio (kWh/100 km) × 100`. Si falta capacidad o consumo, se muestra «estimado».
- **Equivalencia gasolina:** en híbrido/enchufable se mantiene `1 L ≈ 8,9 kWh` solo como referencia energética, nunca como dato de combustible real.
- **km/kWh:** se calcula con distancia de la ECU y energía integrada; si el dato viene del GPS se etiqueta `GPS`.

## Componentes añadidos (gasolina/Nissan)

| Componente | Comportamiento |
|---|---|
| Temperatura del aceite CVT (ATF) | Perfil `JF011E / RE0F10A`; si la ECU no lo expone, «sin dato en esta ECU». Solo lectura. |
| Batería 12 V: SoC y corriente | Estimados con voltaje `42` y estado de carga; etiqueta `CALC`. |
| Presión de riel | PID `23` cuando existe; si no, «sin dato en esta ECU». |
| EGR | PIDs `2C`/`2E`; se muestra solo si la ECU los entrega. |

## Límites que no cambian

- No se modifican códigos de alta tensión, odómetro, airbags/SRS ni calibraciones de seguridad.
- Borrar DTC sigue exigiendo confirmación y bitácora.
- El adaptador del usuario es un ELM327 Bluetooth (`BLT`, SPP); verificar firmware con `ATZ`. Si un clon `v2.1` no habla CAN, usar iCar Pro 2S, OBDLink MX+/CX o Veepeak.

## Vista previa

En `mockup/index-v11.html`: apartado **Vehículo eléctrico** dentro de «Todos los sensores» y perfil **EV** en «Mis carros». Los valores son ilustrativos.
