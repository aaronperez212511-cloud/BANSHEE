# Mediciones del 10 nov 2026 (NOTE 60 y Realme RMX2195)

Todo lo de este archivo sale de un comando o de un archivo de esta carpeta. Lo que no se pudo medir está
en la última sección. Fecha de las pruebas: 10 nov 2026, 09:13 a 10:45 (hora del PC).

## 1. Teléfonos y sensores (leídos del propio teléfono)

| | NOTE 60 (CUBOT) | Realme RMX2195 |
|---|---|---|
| Android | 15 (SDK 35) | 11 (SDK 30) |
| Acelerómetro | `acc_mir3da`, MiraMems | `KX120 Accelerometer Non-wakeup`, Kionix |
| `minDelay` que ve BANSHEE | **4000 µs** | 5000 µs |
| `minDelay` que ve otra app sin el permiso `HIGH_SAMPLING_RATE_SENSORS` | 5000 µs | no probado |
| Tasa máxima (`dumpsys sensorservice`) | 250 Hz | 200 Hz |
| Resolución | 0.00957 m/s² (0.976 mg) | 0.0023928226 m/s² (0.244 mg) |
| Rango | ±78.45486 m/s² (±8.00 g) | ±78.45318 m/s² (±8.00 g) |
| Intervalo medido entre muestras (50 muestras) | 5.005 ms (199.8 Hz) | 5.000 ms (200.0 Hz) |
| Motor, según `dumpsys vibrator_manager` | capacidades `[ON_CALLBACK]` (sin control de amplitud), `mResonantFrequency=NaN`, sin perfil de frecuencias | no reporta capacidades en Android 11 |

Cómo se obtuvo: la línea `SeismicReceiver: geofono activo ... sensor ...` del registro (agregada en este cambio) y
`adb shell dumpsys sensorservice` / `dumpsys vibrator_manager`. La resolución del NOTE 60 es 4.00 veces la del Realme.

Hallazgos que corrigen documentos anteriores:

- `.kiro/SESSION-STATE.md` decía "minDelay 5000 us (= 200 Hz exactos)" para el NOTE 60. La app ve 4000 µs (250 Hz) porque
  tiene el permiso; las apps sin él ven 5000 µs. La cadencia con la escucha de BANSHEE activa es 200 Hz porque la app pide 5000 µs.
- El acelerómetro es **compartido**. En el NOTE 60 otra app (`com.facebook.stella`) mantiene una conexión a 30 ms
  (`samplingPeriod=30000us`). Con BANSHEE conectado el hardware eligió 5.00 ms para todos
  (`sampling_period(ms) = {64.0(disabled), 5.0, 64.0, 30.0}, selected = 5.00 ms`). Sin BANSHEE conectado, el sensor entrega a
  20.02 ms (50 Hz): una de mis mediciones (10:23 a 10:24) cayó en un hueco en que BANSHEE no estaba conectado
  (conexión de 10:21:16 a 10:22:51, la siguiente desde 10:25:19 según `dumpsys sensorservice`) y salió con ese intervalo.
  Se descartó. Mi script ahora informa el intervalo mediano para que se vea.
  La conexión se cortó a las 10:22:51.296 por un toque inyectado con `adb input tap` (`DeviceId(-1)` en el registro de entrada; los
  toques de un dedo son `DeviceId(4)`): fue el último toque de mi propio script de medición.

## 2. Ruido en reposo del NOTE 60 (`tools/analisis/ruido-reposo.js`)

NOTE 60 quieto sobre la mesa, USB conectado, escucha de BANSHEE activa, 15 s de espera tras el último toque, 60 s de captura.
Cobertura completa: 12 015 muestras únicas, 60.1 s cubiertos de 60.1 s transcurridos. Muestras crudas:
`2026-11-10-note60-reposo-60s.csv`.

| | Resultado |
|---|---|
| σ por eje (m/s²) | x 0.0056, y 0.0058, z 0.0269 |
| Señal `dynamic` tras el pasa-altos de 15 Hz (m/s²) | mediana 0.0071, p90 0.0291, p99 0.0490, máximo 0.0541 (n = 11 990) |
| Muestras con `dynamic` ≥ 0.25 (piso de golpe) | 0 de 11 990 |

Segunda captura de 45 s con el mismo montaje (9 023 muestras, cobertura completa): mediana 0.0072, p90 0.0310, p99 0.0492,
máximo 0.0540; 0 muestras ≥ 0.25.

Primera corrida, con cobertura parcial (38.5 s cubiertos de 59.9 s por una pausa de 300 ms entre volcados): mediana 0.0066,
p99 0.0499, **máximo 0.3661**, 2 de 6 915 muestras ≥ 0.25. Una perturbación puntual sobre la mesa sí cruzó el piso.

Límites: el volcado de `dumpsys` redondea a 0.01 m/s² (el paso real es 0.00957), así que σ es una cota superior. Es reposo
sobre una mesa, no una mano temblando. Las cifras en m/s² equivalen a σ_x ≈ 0.57 mg y σ_y ≈ 0.59 mg: menos de un paso de
cuantización (0.976 mg).

## 3. Realme en reposo: dos capturas, ninguna es reposo limpio

| Captura | σ por eje (x, y, z) | `dynamic` mediana / p99 / máximo | ≥ 0.25 |
|---|---|---|---|
| 1 (60 s, 8 000 muestras) | 0.1215, 0.1342, 0.1444 | 0.0431 / 0.5031 / 0.9613 | 7.56 % |
| 2 (60 s, 8 000 muestras, tras 15 s de espera) | 0.0995, 0.0825, 0.0277 | 0.0166 / 0.2667 / 0.3139 | 2.48 % |

En la captura 1 la σ por segundo varió de 0.0087 a 0.4329 y 50 de 61 segundos pasaron de 0.05: algo movía el teléfono o la mesa.
Estas cifras **no** describen el ruido del sensor KX120 y no se usan para ningún umbral.

## 4. Escucha con la pantalla apagada (Realme, Android 11, `KEYCODE_SLEEP`, 120 s)

| | Lecturas del receptor | Hueco máximo entre lecturas | Archivo |
|---|---|---|---|
| Sin `BansheeRescuerService` | 25 | **87.1 s** (la escucha se cortó 35 s después de apagar la pantalla) | `2026-11-10-realme-pantalla-apagada-SIN-servicio.txt` |
| Con `BansheeRescuerService` | 66 | **2.0 s** (la cadencia normal) | `2026-11-10-realme-pantalla-apagada-CON-servicio.txt` |

El receptor escribe `SeismicReceiver: piso=... pico4s=...` cada ~2 s mientras recibe muestras. Con el servicio, `dumpsys` mostró
`isForeground=true foregroundId=912`, el WakeLock `BANSHEE:RescuerWakeLock` y la notificación con el canal
`banshee_rescuer_channel`. Al detener desde el botón, el servicio y la notificación desaparecieron y el WakeLock se liberó
(`REL BANSHEE:RescuerWakeLock`). Android 9 documenta la restricción:
[Behavior changes: all apps](https://developer.android.com/about/versions/pie/android-9.0-changes-all).

NOTE 60 (Android 15): arranque y parada del servicio verificados con `dumpsys` (10:10 y 10:21). Con la pantalla apagada
(`mWakefulness=Asleep`, 25 s después de `KEYCODE_SLEEP`, servicio activo) el acelerómetro siguió entregando muestras cada
5.005 ms (199.8 Hz, 50 muestras), igual que con la pantalla encendida antes y después; el hardware siguió eligiendo 5.00 ms.
Esa prueba de 25 s en el NOTE 60 no reemplaza la de 120 s sin y con servicio, que solo se hizo en el Realme.

Solo se probaron dos teléfonos, tiempos de 25 a 120 s y con USB conectado. Doze, otros fabricantes y duraciones largas no se midieron.

## 5. Hallazgo del detector con el ruido medido (simulación, no campo)

Al reemplazar el ruido inventado de las pruebas (0.005 a 0.04 por eje) por el medido del NOTE 60 (x 0.0056, y 0.0058, z 0.0269),
dos pruebas fallaron. Para entender por qué corrí una sonda temporal (borrada): un golpe SINTÉTICO (decaimiento 40 ms, tono de
60 Hz, ambos inventados) sobre el eje X, con 20 semillas de ruido por pico:

| Pico (m/s²) | σ_z = 0.0056 (eje Z tan tranquilo como X) | σ_z = 0.0269 (medido) |
|---|---|---|
| 0.25 y 0.4 | 0 de 20 | 0 de 20 |
| 0.6 | 20 de 20 | 2 de 20 |
| 1.0 | 20 de 20 | 14 de 20 |
| 1.5 | 20 de 20 | 19 de 20 |
| 2.0 o más | 20 de 20 | 20 de 20 |

Lectura: con el ruido real del eje Z, el disparo del STA/LTA deja pasar pocos golpes suaves (0.6 a 1.0 m/s²), aunque el piso de
`TAP_MIN_DYNAMIC_MS2` sea 0.25. La forma del golpe es inventada, así que esto señala un límite del diseño, no una tasa de campo.
Hace falta medir golpes reales (paso 8 del §9 de la investigación).

## 5b. El mapa de casos de la pantalla reproduce el barrido (Realme, 11:00)

Primera versión del mapa (semilla `trial * 7919` y `timestamp` del reloj): Madera 19 mm, 150 Hz, 0 m daba 5/5 y `app/sweep-result.txt`
daba 4 de 5. Con las semillas del barrido (`índice de la distancia * 1000 + intento`) y el `timestamp` fijo de `PipelineSweepTest`, el
mapa a 0 m con "Referencia baja (1.0 N, 150 µg/√Hz)" muestra Madera 19 mm = 4/5, 5/5, 0/5, 5/5 en 150, 175, 200 y 235 Hz, igual que el
primer dígito de las líneas `f_r=...Hz madera 19mm tipico(1.0N,150ug)` del archivo (`4555544`, `5555555`, `0000000`, `5555555`).
Las losas de 10 y 15 cm dan 0/5, igual que el archivo. Captura: `capturas/mapa-realme-semillas.png` (carpeta de salida de la sesión).

## 6. Lo que NO se pudo medir hoy

- **Resonancia, Q y amplitud del motor del NOTE 60.** El sistema reporta `NaN` y solo `ON_CALLBACK`: no hay otra fuente que medirla.
  Un intento con `cmd vibrator_manager synced -f oneshot` vibró cinco veces (el historial del vibrador lo confirma), pero el análisis de
  esas muestras no fue válido (la línea base del eje X salió con σ = 0 por el redondeo a 0.01) y se descartó.
  A 200 Hz una vibración de 150 a 250 Hz llega aliasada, así que además hay que muestrear a otra tasa.
- **Golpes reales.** Ninguna captura contiene golpes de una persona. `REARM_SAMPLES` y `RECENT_SAMPLES` de `TapDetector` no tienen medida.
- **Latencia del vibrador.** Solo existe la observación del 10 nov 02:13:20 (registro no conservado).
- **Ruido del KX120 del Realme en reposo limpio.**
- **Los dos registros del NOTE 60 del 10 nov que dieron 0.25** (253 muestras, 10 eventos, 17 golpes): ya no existen.
  `tools/analisis/umbral-golpe.js` los vuelve a calcular si se guarda otro `adb logcat -d`.
