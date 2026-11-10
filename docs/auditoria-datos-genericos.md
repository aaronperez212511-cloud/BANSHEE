# Auditoría de datos genéricos (10 nov 2026)

Regla del proyecto (`.kiro/SESSION-STATE.md` §0 y `.kiro/steering/project.md`): prohibido producir datos genéricos, asumidos o
inventados, sobre todo en la lógica de seguridad de vida. Todo debe ser comprobable. Esta auditoría cuenta dónde la rompí y qué
se hizo. "Dato genérico" aquí es un número, una afirmación física o una etiqueta que se presenta como dato y no tiene una
medición, una fuente citada o un cálculo reproducible detrás.

## Alcance y método

- **Auditado:** todo lo que escribí o modifiqué el 10 nov 2026: 13 commits desde las 00:00 (11 míos y 2 *merges* de ramas
  anteriores), más los cambios sin commitear de esta sesión. Se leyó cada diff de los archivos con números o afirmaciones
  (`git log --since="2026-11-10 00:00" -p`) y se buscaron palabras de afirmación sin fuente ("típico", "suele", "ya decayó",
  "aproximadamente", "siempre").
- **Verificado con datos nuevos:** relaciones de contraste (se recalcularon), colores de marca (se contaron los píxeles de la
  imagen), tamaños y dimensiones de las imágenes (se leyeron los archivos), cifras de `§10` (se volvió a correr
  `docs/dsp/check-equations.js`, semilla fija; coinciden, salvo que el documento redondea 5.39e-7 a "5e-7"), sensores y ruido de los teléfonos (ver
  `docs/evidencia/2026-11-10-mediciones.md`).
- **NO auditado línea por línea:** el resto del repositorio escrito antes del 10 nov (receptor OOK, simulador de canal,
  `BansheeBeaconService`, backend de BANSHEE-OPS). Solo se anotó lo que apareció al revisar los archivos de arriba.
- **No reescribible:** los mensajes de commit ya subidos (por ejemplo `7254e5c`) citan cifras de registros que se perdieron. No se
  reescribió el historial publicado.

## Resultado en números

| Concepto | Cantidad |
|---|---|
| Hallazgos míos del 10 nov | **22**, en **11 archivos** |
| Números inventados que escribí en pruebas (`TapDetectorTest.kt`) | **12**: 4 sustituidos por medidas (el ruido de reposo y una prueba de 10 min de ruido inventado) y 8 que siguen, ahora rotulados "sintético" |
| Cifras de contraste erróneas | **8**, en 7 líneas de 2 archivos |
| Pasos de cuantización hipotéticos en el documento | 2 (1 mg y 4 mg), sustituidos por los medidos |
| Hallazgos heredados de sesiones anteriores, hallados al revisar | **9** (los corrijo o los rotulo; no los escribí hoy) |
| Medidas nuevas, reproducibles, que reemplazan datos | 10 (ver "Datos que reemplazan a los genéricos") |

## Hallazgos míos (M)

| # | Archivo | Qué había | Estado |
|---|---|---|---|
| M1 | `core/triage/TapDetector.kt` | `REARM_SAMPLES = 4` con "el golpe ya decayó" (20 ms), sin medida | Rotulado "diseño, no medido"; afirmación borrada |
| M2 | `core/triage/TapDetector.kt` | `RECENT_SAMPLES = 12` (60 ms), sin medida | Rotulado "diseño, no medido" |
| M3 | `core/triage/TapDetector.kt` | "movimiento lento de la mano (< 10 Hz)", sin fuente | Borrado |
| M4 | `core/triage/TapDetector.kt` | "varios golpes seguidos suben el fondo largo igual que mover el teléfono", no verificado | Borrado |
| M5 | `core/triage/TriageEngine.kt` | "el temblor de la mano ya puede contar", especulación | Reemplazado por "la tasa de falsos golpes no se ha medido" |
| M6 | `core/triage/TriageEngine.kt` | "ese 1 % puede ser un golpe que cayó justo en la muestra", especulación | Borrado |
| M7 | `TriageEngine.kt`, commit `7254e5c`, pruebas | Cifras de registros que ya no existen: 253 muestras de reposo (mediana 0.012, p90 0.056, p99 0.505), 10 eventos de 0.13 a 1.28, 17 golpes | Marcadas "no reproducibles"; se agregó una **medición nueva reproducible** y el script `tools/analisis/umbral-golpe.js`. El commit publicado no se reescribe |
| M8 | `core/triage/TriageEngine.kt` | `FEEDBACK_LATENCY_MS = 150` ("100-150 ms"): una sola observación, registro perdido | Rotulado como una observación |
| M9 | `core/triage/TriageEngine.kt` | `FEEDBACK_GAP_MS = 120`, `FEEDBACK_LONG_MS = 300`: patrones de vibración sin prueba con una persona | Rotulado "diseño, no medido" |
| M10 | `TapDetectorTest.kt` | 12 números sintéticos (ver arriba) y la afirmación "los umbrales del detector sí [son mediciones]" | Ver "Pruebas" abajo |
| M11 | `ui/simulation/SimulationViewModel.kt` | `MAP_TRIALS = 3`, semilla `trial * 7919` y `timestamp` del reloj, mientras mi commit decía "mismos casos que PipelineSweepTest" (5 intentos, otras semillas, timestamp fijo). Resultado visible: Madera 19 mm, 150 Hz, 0 m daba 5/5 en la pantalla y 4 de 5 en el archivo | 5 corridas, semillas y `timestamp` del barrido (distancias en `SeismicChannelSimulator.SWEEP_DISTANCES_M`, que ahora comparte `PipelineSweepTest`). Las 12 casillas de madera, losa 10 y losa 15 a 0 m coinciden con el archivo; la fila de losa 20 cm del archivo es 0/5 en las cuatro |
| M12 | `strings.xml` (EN y ES) | Etiquetas "Típico" y "Mejor" para valores de hojas de datos de **otros** componentes | "Referencia baja/alta" y una frase en la leyenda que dice que no son de este teléfono |
| M13 | `ui/simulation/SimulationViewModel.kt` | "Madera 19 mm" (valor de `PipelineSweepTest`, sin medir) | Se conserva rotulada "escenario sin medir"; el comentario pide sustituirla por el grosor de la tabla real |
| M14 | `ui/simulation/SimulationViewModel.kt` | Comentario "valores con fuente" para fuerza y ruido | Reescrito: son de otros componentes y los teléfonos montan MiraMEMS y Kionix |
| M15 | `ui/theme/BansheeTheme.kt`, `docs/diseno/README.md` | 8 cifras de contraste erróneas en 7 líneas (7.6→**7.77**, 6.9→**7.02**, 5.3→**5.45**, 6.4→**6.12**; 3.2→3.21) | Recalculadas y dichas contra `BansheeNight` (no contra la niebla) |
| M16 | `docs/diseno/README.md` | Cartel "188 KB" (ya eran 190 280 bytes) | Corregido |
| M17 | `BansheeTheme.kt`, `docs/diseno/README.md` | "Colores medidos en la imagen", sin comprobar | Comprobado: los 9 existen (distancia mínima 0 a 6); `VioletHi` y `Muted` con pocos píxeles (38 y 114) |
| M18 | `docs/investigacion-vibracion.md` §10.1 | Pasos de cuantización hipotéticos (1 mg ±2 g y 4 mg ±8 g) | Sustituidos por los medidos (0.976 mg y 0.244 mg, ±8 g) |
| M19 | `docs/investigacion-vibracion.md` §10.1 | "Ruido propio 0.6-1.5 mg" presentado como del teléfono; sale de hojas de datos | Sustituido por el medido en el NOTE 60 |
| M20 | `docs/investigacion-vibracion.md` §10.3 | "Losa de 15 cm (caso típico)" con fuente `app/sweep-result.txt`, que no está en git, sin decir que es del simulador | Reescrito: "en el simulador", con la salvedad |
| M21 | `docs/investigacion-vibracion.md` §10.3 | "la diferencia es sincronía, ecos y suma de ejes", sin medir | Reescrito como hipótesis |
| M22 | `service/BansheeRescuerService.kt`, `core/seismic/SeismicReceiver.kt` | "dura 23 s" (son 23.25 s), "Android lo exige en ≤ 5 s" (no lo pude confirmar en la documentación), "sin él la CPU se suspende" (no lo aislé) | Cifra exacta; las otras dos reformuladas o quitadas; se cita la documentación de Android 9 y la evidencia |

### Pruebas (`TapDetectorTest.kt`, M10)

| Antes | Ahora |
|---|---|
| `noiseMs2 = 0.03` "ruido por eje, teléfono quieto" | σ medido del NOTE 60: x 0.0056, y 0.0058, z 0.0269 |
| `axisNoise = 0.005`, `0.01` en dos pruebas | Ruido medido (o σ_x en la prueba de golpe débil, dicho en su comentario) |
| `restNoiseNeverCountsATap`: 10 min de ruido gaussiano con σ = 0.04 inventado | `realRestCaptureNeverCountsATap`: reproduce las 12 015 muestras reales del NOTE 60 (`docs/evidencia/2026-11-10-note60-reposo-60s.csv`), 0 golpes |
| `softTableTapCounts`: pico 0.6 | Pico 1.5. Con el ruido real de Z, 0.6 solo se cuenta 2 de 20 veces (ver "Hallazgo nuevo") |
| 8 números de golpe sintético (picos 0.2 y 1.5, decaimientos 40/60 ms, tono 60 Hz) | Siguen, **rotulados como inventados** en cada comentario |
| `tapPeakMs2 = 15.0`, `tapDecayMs = 10.0` (heredados, 9 nov) | Rotulados "sintético" |

## Hallazgos heredados (H)

| # | Dónde | Qué | Estado |
|---|---|---|---|
| H1 | `TapDetector.kt` | STA 0.15 s, LTA 3.0 s, razón de disparo 4.0, de reposición 1.5 (commit `53b87eb`, 7 nov): sin medida documentada | Rotulado con su origen; el valor no se cambió |
| H2 | `TriageEngine.kt` | `TAP_HIGH_PASS_HZ = 15` con "energía hasta ~100 Hz", "< 10 Hz", "100+ ms": sin medida | Justificación reemplazada por su origen (incidente 16 de `SESSION-STATE.md`) |
| H3 | `TriageEngine.kt` | `TAP_DEBOUNCE_MS`, `DOUBLE_TAP_WINDOW_MS`, `TAP_TIMEOUT_MS`, `TAP_FEEDBACK_MS`, `FEEDBACK_SETTLE_MS`, `SPEECH_SETTLE_MS` | Rotulados "diseño, no medidos" |
| H4 | `SimulationViewModel.kt` | `SIM_RESONANCES_HZ = 150, 175, 200, 235` copiados de `PipelineSweepTest`, sin fuente (el 235 no se explica en ningún lado) | Origen documentado |
| H5 | `.kiro/SESSION-STATE.md` §8 | "minDelay 5000 us (= 200 Hz exactos)" para el NOTE 60 | El teléfono reporta 4000 µs a BANSHEE; §14 lo corrige (la línea original no se reescribió) |
| H6 | `.kiro/SESSION-STATE.md` encabezado | "En el NOTE 60 sigue instalada v0.2.0" | Corregido |
| H7 | `service/BansheeBeaconService.kt` | "WakeLock de 72 horas, ventana de supervivencia típica en escombros": sin fuente | **No tocado.** El servicio del rescatista reutiliza el valor y lo dice |
| H8 | `core/seismic/SeismicChannelSimulator.kt` | Fuerza del LRA y ruido de hojas de datos de otros componentes; coeficientes y 8 ecos "de modelo" | **No tocado.** Su autor ya los rotula "sin fuente: medir en teléfono" |
| H9 | Modo rescatista (pantalla) | "2 detectadas" en el mapa: posición 20.6492, -101.3362, SNR 17.3 y 8.2 dB, estados "Sin respuesta" y "Consciente" | **No verificado.** No leí Firestore. Pueden ser de pruebas con el pipeline real; hay que confirmarlo |

## Hallazgo de seguridad (no es un dato genérico)

`firestore.rules` de BANSHEE-OPS permite `read` de `detected_victims` a cualquier usuario autenticado, y la autenticación de la app es
anónima. Cualquier instalación puede leer el estado de salud (`priority`, `conscious`, `breathing`...) y la posición de las víctimas.
Contradice el plan de cuentas aparte para rescatistas, que existe para no revelar la salud sin consentimiento. No se cambió: es una
decisión de diseño del dueño del proyecto.

## Datos que reemplazan a los genéricos (reproducibles)

1. Resolución y rango de los dos acelerómetros, `minDelay` y tasa máxima.
2. Intervalo entre muestras con la escucha activa: 5.005 ms (NOTE 60) y 5.000 ms (Realme), 50 muestras cada uno.
3. Ruido de reposo del NOTE 60: 12 015 muestras, σ por eje y magnitud tras el filtro de 15 Hz (mediana 0.0071, p99 0.0490, máximo 0.0541).
4. Capacidades del motor del NOTE 60: `[ON_CALLBACK]`, resonancia `NaN`.
5. El sensor es compartido con otra app (30 ms); con BANSHEE conectado el hardware elige 5.00 ms.
6. Pantalla apagada: hueco de 87.1 s sin el servicio y de 2.0 s con él (Realme); 5.005 ms con la pantalla apagada en el NOTE 60.
7. Contraste de los colores: calculado.
8. Colores de marca: píxeles contados en la imagen.
9. Dimensiones y tamaños de las imágenes: leídos de los archivos.
10. El mapa de casos de la pantalla reproduce `app/sweep-result.txt` a 0 m (Realme, 11:00): 4/5, 5/5, 0/5, 5/5 en la madera y 0/5 en las losas de 10 y 15 cm.

## Hallazgo nuevo al usar datos reales

Con el ruido medido del eje Z del NOTE 60, el STA/LTA deja pasar pocos golpes suaves sintéticos (0.6 m/s²: 2 de 20; 1.0: 14 de 20; 1.5: 19
de 20; 2.0: 20 de 20). Antes lo ocultaba el ruido inventado. La forma del golpe es inventada, así que es un límite del diseño y no una tasa de campo.
Detalle en `docs/evidencia/2026-11-10-mediciones.md`.

## Pendiente de medir (no se inventa)

- Golpes reales: forma, `REARM_SAMPLES`, `RECENT_SAMPLES`, parámetros STA/LTA, falsos golpes. Falta un registro de muestras crudas en la app.
- Frecuencia, Q, amplitud y tiempo de caída del motor de cada teléfono. Un intento con `cmd vibrator_manager` se descartó por inválido.
- Latencia del vibrador con más de una observación.
- Ruido en reposo limpio del Kionix KX120 del Realme (las dos capturas tuvieron perturbaciones).
- Constantes de las ondas de la pantalla de inicio (centro 486, 325 y radio 215 px): medidas sobre la imagen el 10 nov, **no vueltas a medir** en esta auditoría.
- Parámetros de diseño de la interfaz (periodo de 2600 ms, 3 anillos, márgenes): son decisiones de diseño, no datos; no se tocaron.

## Cómo repetirla

    git log --since="2026-11-10 00:00" -p --format="@@ %h %s"
    node docs/dsp/check-equations.js
    node tools/analisis/ruido-reposo.js <serial> acc_mir3da 60 salida.csv
    node tools/analisis/umbral-golpe.js <logcat.txt>
