# BANSHEE — Investigación: vibración del LRA a través de concreto y recepción con acelerómetro a 200 Hz

Fecha: 9 nov 2026. Rama revisada: `feat/ook-pivot`. Solo lectura: no se editó ni compiló nada. Las líneas de código citadas en §5 y §7 son del simulador anterior a PR #3 (`fix/simulator-real-values`). Actualizado el 10 nov 2026: se agrega §10 (revisión de ecuaciones) y se corrige el punto 7 de §8.

Regla: cada número lleva su fuente. "Cálculo" = derivado con fórmulas estándar a partir de valores con fuente (entradas indicadas). "Sin fuente" = no se encontró dato; se propone cómo medirlo.

---

## 1. Respuesta corta

- Con el receptor actual, **es poco probable que la trama cruce una losa de concreto entre dos teléfonos**. El SNR por muestra estimado tras 10–20 cm de losa es **−23 a +2 dB**. El simulador necesita **≈ +5 a +8 dB** (deducido de `app/sweep-result.txt`).
- **Madera:** más probable que funcione. Sin número con fuente.
- **Malla de acero:** no cambia nada medible a 175 Hz.

### ¿El OOK por envolvente funciona a 200 Hz? **Sí, con dos condiciones.**

- **Por qué sí:** una senoide de 175 Hz muestreada a 200 Hz da una senoide de 25 Hz con la **misma amplitud** (sin(2π·175·n/200) = −sin(2π·25·n/200)). La energía se conserva y el detector de energía la ve. Probado en hardware: autoprueba en NOTE 60 con trama CRC válida, r = 0.79, SNR 24.5 dB (SESSION-STATE §7, entrada 17).
- **Condición 1 — filtro del chip.** Algunos chips filtran antes de entregar la muestra:
  - ST LSM6DSx en modo alto rendimiento: LPF1 corta en ODR/2 ([ST community](https://community.st.com/t5/mems-sensors/what-is-the-resonant-frequency-of-lsm6dsox/m-p/167558)). El LSM6DSL tiene además un antialias analógico de 400 Hz para ODR < 1.6 kHz ([ST community](https://community.st.com/t5/mems-sensors/noise-comparison-of-three-accelerometers-lsm303c-lsm6ds3-lsm6dsl/td-p/276351)).
  - Bosch BMX160: para medir 100 Hz hay que usar ODR ≥ 400 Hz porque el corte de −3 dB depende del ODR ([Bosch community](https://community.bosch-sensortec.com/mems-sensors-forum-jrmujtaw/post/bmx160---setting-the-correct-odr-Rd1RFU6gCUS6cJr)).
  - Hay usuarios que observan aliasing pese al filtro esperado ([ST community](https://community.st.com/t5/mems-sensors/lsm6dsl-anti-aliasing-filters-do-not-appear-to-be-implemented/td-p/179539)); los filtros digitales internos pueden dejar pasar alias ([Analog Devices](https://www.analog.com/en/resources/technical-articles/2017/08/11/03/11/elusive-tones-aliasing-effects-in-digital-mems-accelerometers-in-condition-monitoring.html)).
  - **MiraMEMS (NOTE 60, driver `acc_mir3da`): sin fuente.** La autoprueba no lo resuelve: en el mismo teléfono la señal es ~70 dB más fuerte que tras concreto (ver §3), así que un filtro de −20 o −40 dB no se notaría ahí pero sí entre dos teléfonos.
- **Condición 2 — resonancia del LRA cerca de 200 Hz.** El alias cae cerca de 0 Hz y el pasa-altos de 5 Hz (`OokFrameReceiver.kt:72`) lo borra. La tasa real varía ±1% típico y ±5% máximo ([Bosch community, BMI160](https://community.bosch-sensortec.com/mems-sensors-forum-jrmujtaw/post/bmi160-odr-not-exact-100-hz-as-expected-5h4ldP5jHDLAjo5)). Riesgo para LRA entre ~190 y 210 Hz. Coincide con el barrido: f_r = 200 Hz → 0 éxitos.

---

## 2. Pregunta 1 — ¿Cuánto se debilita la vibración por metro?

| Medio | Valor | Fuente / cálculo |
|---|---|---|
| Concreto sin varilla, amortiguamiento interno | ζ = 0.1–1.0 % → η = 2ζ = 0.002–0.02 | [MDPI J. Compos. Sci. 2025](https://www.mdpi.com/2504-477X/9/6/254) |
| Concreto sin varilla, pérdida por material (onda de flexión, losa 15 cm, 175 Hz) | **0.01–0.12 dB/m** | Cálculo: dB/m = 2.17·η·k_B. k_B = ω/c_B = 2.76 rad/m con E = 25.7 GPa (ACI 318: 4700·√30 MPa), ρ = 2400 kg/m³, ν = 0.2, h = 0.15 m. Teoría de placas ([Cremer/Heckl, Structure-Borne Sound](https://link.springer.com/book/10.1007/978-3-662-10121-6)) |
| Dispersión geométrica en placa | −3 dB por cada duplicación de distancia (onda cilíndrica). Factor √(2/(π·k·r)): 1 m → −6.4 dB; 3 m → −11.2 dB; 10 m → −16.4 dB | Cálculo, campo lejano de placa infinita |
| Paso a través del grosor de la losa | ≈ 0 dB (grosor ≤ 0.2 m ≪ longitud de onda de flexión 2π/k_B ≈ 2.3 m: ambas caras se mueven juntas) | Cálculo, teoría de placa delgada |
| Lo que realmente limita en concreto | La losa es pesada y casi no se mueve (movilidad de punto baja). Ver §3 | — |
| Concreto armado (con varilla) | **Sin pérdida extra con fuente.** Una tesis halló que la varilla **reduce** el amortiguamiento en estado sin grietas y no halló relación con la cuantía | [d-nb.info 1286979579](https://d-nb.info/1286979579/34) |
| Concreto fracturado / escombro / grietas / uniones | **Sin fuente numérica.** La literatura correcta es del grupo de Hopkins (Liverpool), que estudia la transmisión por uniones dañadas de concreto armado para detectar sobrevivientes ([MDPI Vibration 2023](https://www.mdpi.com/2571-631X/6/1/11), [Inter-Noise 2021](https://livrepository.liverpool.ac.uk/3133023/1/Inter-Noise2021_Filippoupolitis_Hopkins_v4.pdf)); no se pudieron leer sus valores en dB | — |
| Referencia práctica USAR | Sensores sísmicos profesionales oyen golpes a 50–150 ft (≈15–46 m) según el escombro; acústicos 5–25 ft. Arena suelta y grava reducen mucho la señal | [Fire Engineering (FDNY)](https://www.fireengineering.com/technical-rescue/building-collapse-rescue-operations-technical-search-capabilities/) |
| Frecuencias bajas en concreto | El sonido estructural de baja frecuencia viaja lejos con poca atenuación | [Chalmers, tesis 2025](https://odr.chalmers.se/bitstreams/9d5e2704-3076-4141-9e48-07843fbce2c4/download) |

Nota: SESSION-STATE §2 dice que FSK de audio (1.5–4.5 kHz) sufre ">3 dB/m" en concreto. **Sin fuente.** Con el modelo de η, a 3 kHz da ≈ 0.05–0.5 dB/m para concreto intacto (k_B crece con √f).

---

## 3. Pregunta 2 — Aceleración del LRA y piso de ruido

### Fuente (LRA)

| Dato | Valor | Fuente / cálculo |
|---|---|---|
| Aceleración de LRA de teléfono | 1–1.7 G | [Boréas](https://pages.boreas.ca/blog/piezo-haptics/boreas-technologies-piezo-driver-ic-vs-linear-resonant-actuator-lra-haptic-technologies-showdown-part-2) |
| Condición de medida | Normalizada a una masa de prueba de 100 g | [Precision Microdrives](https://www.precisionmicrodrives.com/using-normalised-vibration-amplitudes) |
| Fuerza equivalente | F = m·a ≈ 1.0–1.7 N (no se sabe si es pico o RMS) | Cálculo |
| Arranque y paro del LRA | ~25 ms cada uno | [Boréas](https://pages.boreas.ca/blog/piezo-haptics/boreas-technologies-piezo-driver-ic-vs-linear-resonant-actuator-lra-haptic-technologies-showdown-part-2) |
| Resonancia típica | ~175 Hz | [Precision Microdrives](https://www.precisionmicrodrives.com/quick-lra-debugging) |
| Dirección | El LRA vibra en el plano del teléfono (SESSION-STATE §7, entrada 11). Fracción de fuerza perpendicular a la losa: **sin fuente** | — |

### Aceleración en concreto justo bajo el LRA (por cada 1 N perpendicular)

Cálculo: a = ω·F·Y∞, con Y∞ = 1/(8·√(D·m'')) (movilidad de punto de placa infinita, Cremer/Heckl), D = E·h³/(12(1−ν²)), m'' = ρ·h, ω = 2π·175.

| Losa | Y∞ (m/(N·s)) | Aceleración |
|---|---|---|
| 10 cm | 5.4e-6 | **605 µg/N** (5.9e-3 m/s²) |
| 15 cm | 2.4e-6 | **269 µg/N** (2.6e-3 m/s²) |
| 20 cm | 1.35e-6 | **151 µg/N** (1.5e-3 m/s²) |

Comparación: sobre el propio chasis del teléfono el LRA da del orden de 1 G. En concreto da 0.15–0.6 mg por newton. Son unos 65–75 dB menos. Por eso la autoprueba (24.5 dB) no predice el enlace entre dos teléfonos.

### Piso de ruido del acelerómetro

| Sensor | Densidad de ruido | Fuente |
|---|---|---|
| ST LSM6DSV (gama alta) | 60 µg/√Hz | [ST CES 2023](https://st.com/content/dam/ces23/pdf/new-imu-presentation-ces-2023.pdf) |
| ST LIS3DSH | 150 µg/√Hz (a 100 Hz ODR) | [ST community](https://community.st.com/mems-sensors-48/lis3dsh-equivalent-model-and-noise-spectral-density-49614) |
| ADI ADXL362 (bajo consumo, referencia) | 175 µg/√Hz | [ADXL362 datasheet](https://www.mouser.com/datasheet/2/609/adxl362-3122260.pdf) |
| Teléfonos reales en campo (sensor + ambiente) | σ = 0.5–10 mg (muestreo 25 Hz) | [MyShake, arXiv 2407.03570](https://arxiv.org/html/2407.03570v1) |
| MiraMEMS (NOTE 60) | **Sin fuente** de densidad. Resolución 12 bit (da218B, ±2/4/8 g) o 14 bit (da217) → paso de 1–4 mg en 12 bit | [da218B](https://uploadcdn.oneyac.com/upload/document/1638757346568_2540.pdf), [da217](https://static6.arrow.com/aropdfconversion/56e145f9f360f37b29cb596d7ec3ffb50ae018ac/da217.pdf) |

Ruido por muestra a 200 Hz (ancho de banda ≈ 100 Hz): σ = densidad·√100 → **0.6 mg** (60 µg/√Hz) a **1.5 mg** (150 µg/√Hz). Cálculo.

---

## 4. Pregunta 3 — Muestreo a 200 Hz y aliasing

| Resonancia LRA | Alias a 200 Hz | Alias a 190 Hz (−5%) | Alias a 210 Hz (+5%) | Riesgo |
|---|---|---|---|---|
| 150 Hz | 50 Hz | 40 Hz | 60 Hz | bajo |
| 175 Hz | 25 Hz | 15 Hz | 35 Hz | bajo |
| 200 Hz | 0 Hz | 10 Hz | 10 Hz | **alto** (cae en el pasa-altos de 5 Hz) |
| 235 Hz | 35 Hz | 45 Hz | 25 Hz | bajo |

Cálculo: alias = |f_r − k·fs| más cercano a 0. Tolerancia de ODR: [Bosch](https://community.bosch-sensortec.com/mems-sensors-forum-jrmujtaw/post/bmi160-odr-not-exact-100-hz-as-expected-5h4ldP5jHDLAjo5).

- Android 12+ limita a 200 Hz sin permiso; con `HIGH_SAMPLING_RATE_SENSORS` se puede pedir más ([Android SensorManager](https://developer.android.com/reference/android/hardware/SensorManager), [arXiv 2409.16438](https://arxiv.org/html/2409.16438v1)). La app **ya declara el permiso** (SESSION-STATE §7, entrada 1). Un Moto G Power llegó a 500 Hz ([Stack Overflow](https://stackoverflow.com/questions/78215083/andriod-phone-accelerometer-reading-native-code-vs-android-api)). A ≥ 500 Hz la portadora de 175 Hz queda bajo Nyquist y el filtro del chip deja de ser problema.
- Filtro antialias: ver §1, condición 1. Para MiraMEMS: sin fuente.

---

## 5. Tabla principal: valor real frente al simulador

Archivos (rama `feat/ook-pivot`):
- `app/src/main/java/com/banshee/android/core/seismic/SeismicChannelSimulator.kt` (abreviado SCS)
- `app/src/main/java/com/banshee/android/core/seismic/PipelineSimulator.kt`
- `app/src/main/java/com/banshee/android/core/acoustic/SeismicFrame.kt`
- `app/src/main/java/com/banshee/android/core/seismic/SeismicReceiver.kt`
- `app/src/test/java/com/banshee/android/PipelineSweepTest.kt`

| Parámetro | Valor real (fuente) | Simulador (archivo:línea) | ¿Coincide? |
|---|---|---|---|
| Pérdida por material, concreto | 0.01–0.12 dB/m (cálculo con η de [MDPI 2025](https://www.mdpi.com/2504-477X/9/6/254)) | 1.75 dB/m a 175 Hz (`f/100`), SCS:52 | ❌ 15–150× de más |
| Dispersión geométrica | −3 dB por duplicación; −6 dB a 1 m (cálculo) | no existe | ❌ falta |
| Pérdida al cruzar el grosor | ≈ 0 dB (cálculo, placa delgada) | "profundidad" × dB/m, SCS:52 | ❌ otro concepto |
| Malla de acero | sin pérdida extra con fuente ([d-nb](https://d-nb.info/1286979579/34)) | +6 dB, SCS:53 | ❌ sin fuente |
| Grietas / escombro | sin fuente numérica | no existe | — |
| Fuerza / amplitud de fuente | 1.0–1.7 N ([Boréas](https://pages.boreas.ca/blog/piezo-haptics/boreas-technologies-piezo-driver-ic-vs-linear-resonant-actuator-lra-haptic-technologies-showdown-part-2), [PMD](https://www.precisionmicrodrives.com/using-normalised-vibration-amplitudes)) → 151–605 µg/N en losa (cálculo) | `SOURCE_AMPLITUDE = 1.0` sin unidad, SCS:45 | ❌ sin unidad |
| Ruido | 60–175 µg/√Hz datasheet; 0.5–10 mg en campo ([MyShake](https://arxiv.org/html/2407.03570v1)) | implícito en `sourceSnrDb` | — |
| SNR por muestra en contacto | −23 a +2 dB (cálculo, §6) | −6 por defecto (SCS:33, PipelineSimulator.kt:27 y :83); barrido −6/0/10/20 (PipelineSweepTest.kt:72) | ❌ 10 y 20 dB muy optimistas |
| Eco / resonancia de la losa | T60 = 2.2/(f·η) = 0.6–6 s solo material (η 0.002–0.02); en obra real menor, sin número | 8 ecos, 1–20 muestras (5–100 ms), ganancia 0.6/k (SCS:36, :91, :92) | ❌ sin fuente |
| Pausa entre símbolos | LRA para en ~25 ms ([Boréas](https://pages.boreas.ca/blog/piezo-haptics/boreas-technologies-piezo-driver-ic-vs-linear-resonant-actuator-lra-haptic-technologies-showdown-part-2)) | 50 ms, SeismicFrame.kt:28 | ✅ para el LRA; ⚠️ la losa puede seguir sonando |
| Resonancia LRA por defecto | ~175 Hz ([PMD](https://www.precisionmicrodrives.com/quick-lra-debugging)) | 175 Hz, SCS:43 | ✅ |
| Tasa de muestreo | 200 Hz ±1% típ., ±5% máx. ([Bosch](https://community.bosch-sensortec.com/mems-sensors-forum-jrmujtaw/post/bmi160-odr-not-exact-100-hz-as-expected-5h4ldP5jHDLAjo5)) | 200.0 exacto, SeismicReceiver.kt:161 (vía SCS:35) | ⚠️ falta variación |
| Filtro antialias | depende del chip; MiraMEMS sin fuente | no existe | ⚠️ falta |
| Eje de la señal en el receptor | flexión → movimiento normal a la losa (eje Z si el teléfono está acostado) | solo X, SCS:103 (Z = gravedad + ruido, SCS:105) | ⚠️ |
| Cuantización | paso 1–4 mg (MiraMEMS 12 bit) | no existe | ⚠️ falta |

Umbral del receptor según el simulador (de `app/sweep-result.txt`, f_r = 175 Hz, sin malla): fuente 20 dB → 100% hasta 8 m (20 − 1.75·8 = 6 dB recibidos); 9 m (4.25 dB) → 2/5. Fuente 10 dB → 100% en 1 m (8.25 dB); 2 m (6.5 dB) → 3/5. Umbral ≈ **+5 a +8 dB** por muestra.

---

## 6. Alcance esperado

SNR por muestra = (A²/2)/σ², con A de §3 y σ = 0.6–1.5 mg. Mejor caso: 100% de la fuerza perpendicular a la losa, sin filtro antialias, teléfonos alineados uno encima del otro.

| Caso | 1 N, 150 µg/√Hz | 1.7 N, 60 µg/√Hz | ¿Decodifica con el receptor actual (+5 a +8 dB)? |
|---|---|---|---|
| Madera | sin número con fuente | — | probable. Hay sistemas vibrador→acelerómetro sobre mesas ([VibeComm, Sensors 2014](https://www.mdpi.com/1424-8220/14/11/21151); [Ripple, NSDI 2015](https://www.usenix.org/conference/nsdi15/technical-sessions/presentation/roy)) |
| Concreto 10 cm, sin malla | −10.9 dB | +1.7 dB | dudoso |
| Concreto 15 cm, sin malla | −17.9 dB | −5.4 dB | no |
| Concreto 20 cm, sin malla | −22.9 dB | −10.4 dB | no |
| Con malla (cualquier grosor) | igual que sin malla | igual | igual |
| 1 m de separación lateral | −6.4 dB más | −6.4 dB más | no |
| 3 m de separación lateral | −11.2 dB más | −11.2 dB más | no |

Comparación honesta con el barrido actual: el simulador dice "8 m sin malla, 1 m con malla" con fuente de 20 dB. Con valores físicos, la fuente real en contacto estaría entre −23 y +2 dB, y la distancia útil sería ~0 m en concreto (solo teléfonos alineados y losa delgada, en el mejor caso).

---

## 7. Lista de cambios al simulador (lista para aplicar en una rama nueva)

Ruta base: `app/src/main/java/com/banshee/android/core/seismic/SeismicChannelSimulator.kt` (SCS), salvo donde se indica.

| # | Archivo:línea | Constante / código | Valor actual | Valor nuevo | Fuente |
|---|---|---|---|---|---|
| 1 | SCS:52 | `attenuationDb` | `(lraResonanceHz / 100.0) * rubbleDepthMeters` | `2.17 * CONCRETE_LOSS_FACTOR * BENDING_WAVENUMBER * r + 10 * log10(r / R0)` para r > R0; 0 para r ≤ R0. Separar "distancia lateral r" de "grosor de losa" | MDPI 2025 (η) + teoría de placas |
| 2 | SCS (nueva) | `CONCRETE_LOSS_FACTOR` | — | `0.01` (barrer 0.002, 0.01, 0.02) | [MDPI 2025](https://www.mdpi.com/2504-477X/9/6/254) |
| 3 | SCS (nueva) | `BENDING_WAVENUMBER` | — | `2.76` rad/m (losa 15 cm, 175 Hz); fórmula k_B = √ω·(m''/D)^¼ si se quiere variar h | Cálculo (ACI 318 E, ρ = 2400) |
| 4 | SCS (nueva) | `R0` | — | `0.36` m (= 1/k_B, inicio del campo lejano) | Cálculo |
| 5 | SCS:53 | `if (hasRebarMesh) db += 6.0` | `+6.0` | `+0.0`. Agregar parámetro aparte `crackLossDb` (barrer 0/3/6/10), etiquetado "escenario, sin fuente" | [d-nb](https://d-nb.info/1286979579/34); ninguna fuente para +6 |
| 6 | SCS:45 | `SOURCE_AMPLITUDE` | `1.0` (sin unidad) | `2.64e-3` m/s² por newton (losa 15 cm); `5.94e-3` (10 cm); `1.49e-3` (20 cm). Multiplicar por F | Cálculo: [Boréas](https://pages.boreas.ca/blog/piezo-haptics/boreas-technologies-piezo-driver-ic-vs-linear-resonant-actuator-lra-haptic-technologies-showdown-part-2) + Y∞ de placa |
| 7 | SCS (nueva) | `LRA_FORCE_N` | — | `1.0` (barrer 1.0 y 1.7) | [Boréas](https://pages.boreas.ca/blog/piezo-haptics/boreas-technologies-piezo-driver-ic-vs-linear-resonant-actuator-lra-haptic-technologies-showdown-part-2), [PMD](https://www.precisionmicrodrives.com/using-normalised-vibration-amplitudes) |
| 8 | SCS (nueva) | `NOISE_DENSITY` | — | `150e-6 * 9.81` m/s²/√Hz; σ = NOISE_DENSITY·√(sampleRate/2). Barrer 60, 150, 175 µg/√Hz | [ST](https://st.com/content/dam/ces23/pdf/new-imu-presentation-ces-2023.pdf), [ST LIS3DSH](https://community.st.com/mems-sensors-48/lis3dsh-equivalent-model-and-noise-spectral-density-49614), [ADXL362](https://www.mouser.com/datasheet/2/609/adxl362-3122260.pdf) |
| 9 | SCS:33, PipelineSimulator.kt:27, PipelineSimulator.kt:83 | `sourceSnrDb` | `-6.0` | Quitar; calcular de #6–#8. Si se conserva, por defecto `-15.0` | Cálculo §6 |
| 10 | PipelineSweepTest.kt:72 | lista de fuentes | `-6.0, 0.0, 10.0, 20.0` | `-20.0, -15.0, -10.0, -5.0, 0.0` (o barrer F y ruido si se aplica #9) | Cálculo §6 |
| 11 | SCS:36, :91, :92 | `echoCount`, `delay`, `g` | 8 ecos, 1–20 muestras, `0.6 / echo` | Cola exponencial: nivel cae 60 dB en T60 = 2.2/(f·η_tot). Barrer η_tot 0.01, 0.03, 0.1 | Fórmula estándar; η_tot en obra sin fuente |
| 12 | SCS:35 | `sampleRate` | `SeismicReceiver.SAMPLE_RATE` (200.0) | Barrer 190, 200, 210 Hz | [Bosch](https://community.bosch-sensortec.com/mems-sensors-forum-jrmujtaw/post/bmi160-odr-not-exact-100-hz-as-expected-5h4ldP5jHDLAjo5) |
| 13 | SCS (nueva) | `aliasFilterDb` | — | Barrer 0, −10, −20, −40 dB sobre la portadora antes de muestrear | Sin fuente para MiraMEMS; ver [ST](https://community.st.com/t5/mems-sensors/what-is-the-resonant-frequency-of-lsm6dsox/m-p/167558), [Bosch](https://community.bosch-sensortec.com/mems-sensors-forum-jrmujtaw/post/bmx160---setting-the-correct-odr-Rd1RFU6gCUS6cJr) |
| 14 | SCS:103, :105 | eje de la señal | señal en `ax`; `az` = gravedad + ruido | señal en `az` (teléfono acostado sobre la losa); `ax` = solo ruido | Teoría de flexión (movimiento normal) |
| 15 | SCS (nueva) | `QUANTIZATION_STEP` | — | redondear cada eje a pasos de `0.001 * 9.81` a `0.004 * 9.81` m/s² | MiraMEMS 12 bit ([da218B](https://uploadcdn.oneyac.com/upload/document/1638757346568_2540.pdf)) |
| 16 | SCS:22–29 (KDoc) | texto del modelo | "alpha(f) = f/100 dB/m, +6 dB con malla" | Describir el nuevo modelo y marcar qué es cálculo y qué es escenario sin fuente | Regla del proyecto |

No cambiar: `DEFAULT_LRA_RESONANCE_HZ = 175.0` (SCS:43) y `SYMBOL_GAP_MS = 50` (SeismicFrame.kt:28) tienen respaldo.

---

## 8. Riesgos para la demo

1. **El concreto puede no pasar.** El SNR estimado está 3–30 dB por debajo de lo que el receptor necesita. Probar primero madera, luego losa de 10 cm.
2. **Alineación.** Cada metro de separación lateral cuesta ~6 dB. Pegar con cinta un teléfono justo encima del otro.
3. **Dirección de la fuerza.** El LRA empuja en el plano del teléfono; la losa responde a fuerza perpendicular. Presionar firme el teléfono contra la superficie. Fracción real: sin fuente.
4. **Filtro del chip.** Si el MiraMEMS filtra a ODR/2, la portadora de 175 Hz llega muy atenuada. Se mide (§9, paso 1).
5. **LRA cerca de 200 Hz.** Si un teléfono resuena en 190–210 Hz, el alias se pierde. Se mide (§9, paso 2).
6. **Resonancia de la losa.** La losa puede seguir vibrando después de los 50 ms de pausa y llenar los símbolos "0". Se mide (§9, paso 6).
7. **Palanca del receptor (solo propuesta, medida en §10):** un filtro angosto (Goertzel) de ~5 Hz sobre el alias (25 Hz para f_r = 175 Hz), estimado en el preámbulo, baja el ancho de ruido de ~95 Hz a ~5 Hz: 12.8 dB menos de potencia de ruido (10·log10(95/5)). Eso NO es la ganancia de detección, porque el receptor de energía ya promedia 30 muestras por símbolo. La cota ideal medida en §10 es ≈ 3.7 dB con la frecuencia conocida y < 1 dB si hay que buscarla. Segunda palanca: muestrear a ≥ 400–500 Hz con el permiso ya declarado.
8. **Texto sin fuente en SESSION-STATE §2:** ">3 dB/m" para FSK de audio en concreto.

---

## 9. Plan corto para medir en los teléfonos lo que no tiene fuente

Material: NOTE 60 y un segundo teléfono, tabla de madera, losa de 10 cm y losa de 15–20 cm (o cisterna con tapa de concreto), cinta, cinta métrica. Registrar todo en el log de la app (`adb shell setprop log.tag V`, `adb logcat -G 8M`).

| # | Qué medir | Cómo | Resultado que alimenta al simulador |
|---|---|---|---|
| 1 | **Filtro del chip MiraMEMS** | En la autoprueba (un solo teléfono), grabar la misma trama a 200 Hz y a la tasa máxima que dé `Sensor.getMinDelay()` (1e6/minDelay Hz). Comparar la energía del "1" en ambas. Registrar también `getName()`, `getVendor()`, `getResolution()`, `getMaximumRange()` | Diferencia en dB → `aliasFilterDb` (#13). Paso de cuantización → `QUANTIZATION_STEP` (#15) |
| 2 | **Frecuencia real del LRA** | Registrar `Vibrator.getResonantFrequency()` (API 34+; antes devuelve NaN en la app) en cada teléfono. **NOTE 60 (Android 15), 10 nov 2026: `dumpsys vibrator_manager` reporta `mResonantFrequency=NaN`, capacidades `[ON_CALLBACK]` y sin perfil de frecuencias**, así que en ese teléfono solo sirve el camino siguiente. Si da NaN: hacer FFT de la autoprueba a la tasa máxima (paso 1); si solo hay 200 Hz, medir el alias a dos tasas (p. ej. 200 y 100 Hz) para saber si f_r está arriba o abajo de 200 Hz | `lraResonanceHz` por teléfono; alerta si cae en 190–210 Hz |
| 3 | **Ruido** | Receptor quieto 60 s sobre cada superficie (mesa, madera, losa), sin transmitir. Calcular σ por eje tras el pasa-altos de 5 Hz, en mg (σ / 9.81). Repetir de día y de noche | σ real → `NOISE_DENSITY` (#8) = σ / √(fs/2) |
| 4 | **Señal en contacto (0 cm)** | Los dos teléfonos lado a lado, tocándose, sobre la misma superficie. Transmitir 3 tramas | SNR de fuente real → sustituye `sourceSnrDb` (#9) |
| 5 | **Señal tras madera y tras 10–20 cm de concreto** | Transmisor pegado con cinta abajo de la superficie, receptor encima, alineados. Orden: madera → losa 10 cm → losa 15–20 cm (sin malla) → losa con malla. 5 tramas por caso. Anotar SNR, r del Barker, CRC válido sí/no | Pérdida real por superficie; confirma si la malla cambia algo (#5) |
| 6 | **Separación lateral y resonancia** | En la losa, receptor a 0, 0.5, 1, 2 y 4 m. Además, medir cuánto tarda en caer la energía tras el último "1" del preámbulo | Pendiente en dB por duplicación (#1–#4). T60 → η_tot (#11) |
| 7 | **Dirección de la fuerza** | Repetir el paso 4 con el transmisor acostado y luego de canto (apoyado en el borde largo) | Cuánto gana la fuerza perpendicular (riesgo 3) |
| 8 | **Golpes reales (detector de golpes)** | La app todavía no guarda muestras crudas: hay que agregar un registro de unas 60 muestras (300 ms) alrededor de cada evento de `TapDetector`. Después, con el teléfono sobre la mesa: 20 golpes con el puño sobre la mesa, 20 sobre el teléfono, y 60 s sin tocar. Anotar cuántos golpes se dieron. `tools/analisis/umbral-golpe.js` ya resume los eventos del registro actual | Golpes perdidos y falsos con el piso de 0.25 m/s². Forma real de un golpe: fija `REARM_SAMPLES`, `RECENT_SAMPLES` y los parámetros STA/LTA de `TapDetector`, hoy de diseño o heredados, sin medida |

Criterio de éxito para la demo: 3 de 3 tramas con CRC válido en cada superficie que se muestre.

---

No verificado: fracción de fuerza perpendicular del LRA, filtro del MiraMEMS, pérdida en grietas y escombro, valores numéricos de Kij en uniones, y mobilidad de la madera. Son cálculo o "sin fuente" hasta medirlos.

---

## 10. Revisión de las ecuaciones de detección (10 nov 2026)

Origen: dos ecuaciones propuestas para el receptor (resonancia estocástica y Goertzel-Reinsch) y una revisión externa de su redacción. Aquí quedan corregidas y medidas con los parámetros reales de BANSHEE. Cada cifra sale de `docs/dsp/check-equations.js` (solo Node, sin librerías). Es una **cota ideal**: ruido blanco, sin ecos, sin cuantización y sin pérdida de sincronía. No es una predicción del receptor real (§1: necesita +5 a +8 dB).

### 10.1 Resonancia estocástica

Mal escrita: el lado izquierdo es la variable y no su derivada, y `f` se suma como fuerza (no es un umbral contra el que se compare):

    x = −x(t) + f(x(t)) + s(t) + n(t)

Forma canónica, sistema biestable tipo Langevin ([Gammaitoni et al., Rev. Mod. Phys. 70, 223 (1998)](https://journals.aps.org/rmp/abstract/10.1103/RevModPhys.70.223)):

    ẋ(t) = a·x − b·x³ + s(t) + ξ(t)            ẋ = dx/dt
    ⟨ξ(t)⟩ = 0,   ⟨ξ(t)·ξ(t′)⟩ = 2D·δ(t − t′)

- Potencial U(x) = −a·x²/2 + b·x⁴/4. Dos mínimos en x = ±√(a/b). Barrera ΔU = a²/(4b).
- Con D ≪ ΔU, el sistema cruza la barrera a la tasa de Kramers: r_K = (a/(√2·π))·e^(−ΔU/D) ([modelo y fórmula en Wikipedia, con las citas de Kramers 1940 y Hänggi et al. 1990](https://en.wikipedia.org/wiki/Stochastic_resonance)).
- **El parámetro que faltaba es D.** El SNR de salida frente a D no crece siempre: sube, llega a un máximo y baja. Con poco ruido no se cruza la barrera. Con mucho, el ruido entierra la señal.
- Regla de ajuste de tiempos (aproximada): la espera media entre cruces, 1/r_K, es cerca de la mitad del periodo de s(t). Con Ω = 2π/T_s y Ω ≪ a da D_opt ≈ ΔU / ln(a / (√2·Ω)). Cálculo propio a partir de la fórmula de r_K. El valor exacto depende de la amplitud de s(t) y de cómo se defina el SNR: se barre D en simulación.

**En BANSHEE.** El receptor actual (`OokFrameReceiver`) es un detector de energía: no tiene ningún elemento biestable. Lo más parecido es el *dither* del cuantizador del acelerómetro, y eso hoy no se puede evaluar:

- El simulador no modela cuantización (§5, última fila).
- **Medido el 10 nov 2026** (`docs/evidencia/2026-11-10-mediciones.md`): el paso del MiraMEMS del NOTE 60 es 0.00957 m/s² (0.976 mg) con rango de ±8 g, y el del Kionix KX120 del Realme es 0.00239 m/s² (0.244 mg), también ±8 g.
- Ruido del NOTE 60 en reposo, medido: σ ≈ 0.57 mg en X, 0.59 mg en Y y 2.74 mg en Z (cota superior: el volcado redondea a 0.01 m/s²). En X e Y es 0.6 pasos de cuantización, así que el ruido propio ya cubre medio paso y añadir más ruido solo resta SNR. En Z es 2.8 pasos. El rango 0.6–1.5 mg que daba este documento salía de hojas de datos de otros sensores (§3), no del teléfono. Para el Realme no hay medida de reposo limpio.

### 10.2 Goertzel-Reinsch

Mal copiado: `dv[n] = x[n] − 4202·v[n−1] + dv[n−1]`. El `4202` es `4·sin²(ω₀/2)` con los símbolos perdidos (el `0` suelto es ω₀ y `2k/N` es 2πk/N).

Correcto:

    ω₀ = 2π·k/N                      (o 2π·f/fs para una frecuencia cualquiera)
    ε  = 4·sin²(ω₀/2) = 2 − 2·cos ω₀
    dv[n] = x[n] − ε·v[n−1] + dv[n−1]
    v[n]  = v[n−1] + dv[n]
    |X|²  = v[N−1]² + v[N−2]² − 2·cos(ω₀)·v[N−1]·v[N−2]

Salen del Goertzel clásico y[n] = x[n] + 2·cos(ω₀)·y[n−1] − y[n−2] con d[n] = y[n] − y[n−1] y la identidad 2 − 2·cos ω₀ = 4·sin²(ω₀/2) (v ≡ y). Referencias: error del Goertzel clásico en Gentleman, *Computer Journal* 12(2), 160–165, 1969 ([PDF](https://academic.oup.com/comjnl/article-pdf/12/2/160/1021722/120160.pdf)). La modificación de Reinsch está descrita en Smoktunowicz y Wróbel, 2004 ([arXiv:math/0407177](https://arxiv.org/abs/math/0407177)), que la probaron y obtuvieron resultados comparables a los del Goertzel estándar.

Estabilidad (cálculo): la parte homogénea tiene traza 2 − ε y determinante 1, así que los autovalores quedan en el círculo unitario para 0 ≤ ε ≤ 4. Con ε = 4202 el módulo es ≈ 4200 y v[n] se desborda en float32 en n = 11 (medido). La revisión externa dice que cerca de ω₀ ≈ π conviene la variante con cos²(ω₀/2); no se verificó aquí.

Pruebas externas reproducidas en Node con float32 (`Math.fround`):

| Prueba | Resultado |
|---|---|
| A. N = 1000, k = 60, tono más ruido | Clásico, Reinsch y DFT coinciden a 6 decimales |
| B. N = 50 000, k = 1 (ω₀ = 1.26e-4) | Error relativo: clásico **3.9e-1**, Reinsch **2.8e-6**. Reinsch sí ayuda cuando ω₀ ≪ 1 |
| C. ε = 4202 | Se desborda a −∞ en n = 11 |

**En BANSHEE el régimen es otro.** El sensor muestrea a 200 Hz y el LRA (150–235 Hz) está sobre Nyquist: llega aliasado (§4). Ojo con una suposición equivocada de la revisión externa: "200 Hz necesita fs ≥ 400 Hz". 200 Hz es la tasa de muestreo, no el tono, y el diseño muestrea por debajo de Nyquist a propósito.

| f_LRA | Alias a fs = 200 Hz | ω₀ (rad) | ε | Error float32, clásico | Error float32, Reinsch |
|---|---|---|---|---|---|
| 150 Hz | 50 Hz | 1.5708 | 2.0000 | 5.2e-8 | 1.2e-8 |
| 175 Hz | 25 Hz | 0.7854 | 0.5858 | 2.2e-8 | 7.7e-8 |
| 235 Hz | 35 Hz | 1.0996 | 1.0920 | 5.4e-8 | 3.8e-8 |
| 200 Hz | 0 Hz | 0 | 0 | 1.3e-6 | 6.9e-9 |

Ventana de N = 30 muestras (la de decisión). Con N = 300 el error es del mismo orden (1e-7 a 5e-7), salvo en 200 Hz. En 200 Hz el tono se vuelve una constante y el pasa-altos de 5 Hz lo borra (§1, condición 2), así que esa fila no importa en la práctica.

**Conclusión:** con ω₀ entre π/4 y π/2, el Goertzel clásico en float32 ya llega a ~1e-7. **Reinsch no hace falta** en BANSHEE. Su ventaja aparece solo cuando ω₀ ≪ 1 (mucho sobremuestreo).

JVM test: tests A, B and C and the N = 30 rows of the table above are enforced by `app/src/test/java/com/banshee/android/dsp/GoertzelReinschTest.kt`, which calls `core/seismic/Goertzel.kt`. That class also rejects any ε outside [0, 4] (`Goertzel.requireStableEpsilon`). `docs/dsp/check-equations.js` stays as the readable reference.

### 10.3 ¿Cuánto ganaría un Goertzel frente al receptor de energía actual?

Cada bit Manchester compara una mitad con vibración contra una mitad sin ella, con una ventana de 150 ms = 30 muestras (`OokFrameReceiver`: 6 bins de 25 ms menos la guarda). Monte Carlo de 40 000 pruebas por punto, fase aleatoria, alias elegido al azar entre 10 y 60 Hz. SNR por muestra = A²/(2σ²). Una trama de 40 bits (24 de datos y 16 de CRC) llega sana la mitad de las veces con BER = 1.7 % ((1 − BER)⁴⁰ = 0.5).

| Detector | SNR por muestra para BER 1.7 % |
|---|---|
| Energía (receptor actual) | +0.4 dB |
| Goertzel, frecuencia conocida | −3.3 dB (3.7 dB mejor) |
| Goertzel, banco de 19 bins de 5 a 95 Hz (frecuencia desconocida) | −0.4 dB (0.8 dB mejor) |

La fórmula del Goertzel con frecuencia conocida es exacta para este modelo (función generadora de la χ² no central): P(error) = ½·exp(−N·SNR/4). Con N = 30 y P = 1.7 % da −3.5 dB, de acuerdo con el −3.3 dB medido. El de energía se midió por simulación.

Lectura:

- **No cierra la brecha de la losa.** En el simulador, una losa de 15 cm tiene 15.4 a 19.3 dB bajo cero por muestra en contacto (salida de `PipelineSweepTest`, que regenera `app/sweep-result.txt`, archivo no versionado; el modelo usa coeficientes sin medir en un teléfono y fuerza y ruido de hojas de datos de otros componentes): le faltan 16 a 20 dB al receptor de energía y 12 a 16 dB al Goertzel con frecuencia conocida.
- **La frecuencia no se conoce.** La resonancia del LRA cambia por modelo (§4), así que el caso realista es el banco: menos de 1 dB.
- **Lo que limita es la energía por bit.** Con frecuencia conocida el SNR necesario es 4·ln(1/(2P))/N: baja 3 dB cada vez que se duplica la duración del símbolo. Ganar 10 dB pide símbolos 10 veces más largos, o sumar tramas repetidas (la baliza repite cada 30 s). Ideas sin probar.
- **Cota, no predicción.** El receptor completo, en el simulador, pide +5 a +8 dB (§5, tabla principal) y el detector de energía ideal +0.4 dB. The three rows of the table above are this ideal bound (white noise, known timing). The bank was then implemented in `OokFrameReceiver` (flag `useGoertzel`, off by default) and measured in `PipelineSimulator`: see the next block.

#### Measured in the simulator (12 Nov 2026)

What was compared. The default receiver (`OokFrameReceiver()`, mean energy of each slot's decision window) against `OokFrameReceiver(useGoertzel = true)`. In the second, the per-slot, per-axis scalar is the maximum over a 19-bin Goertzel bank (5, 10, ..., 95 Hz, ω = 2π·f/200, `Goertzel.classicMagnitude`) of |X(f)|²/N on the high-pass samples of that window. The channel frequency is not given to the bank. Synchronisation (Pearson over 25 ms energy bins, too short for a Goertzel window) stays on energy in both variants, so it is identical. The axis-weight formula, the Manchester rule, erasures and CRC-16 are the same code; their input is the scalar above, so the weights and the `snrDb` and `slotDbOverThreshold` diagnostics also come from the bank when the flag is on. Both variants receive the same channel recording for every seed.

1. The same sweep as `PipelineSweepTest` (4 f_r × 4 surfaces × 2 sources × 7 distances × 5 trials = 1120 trials per variant, same seeds). Test: `app/src/test/java/com/banshee/android/GoertzelVsEnergySweepTest.kt`. Output: `docs/evidencia/2026-11-12-goertzel-vs-energy-sweep.txt`.

| | Energy (default) | Goertzel bank |
|---|---|---|
| Trials that synchronised | 216 | 216 |
| Exact packets | 215 | 216 |
| Payload bit errors over the synced trials | 1 of 8640 | 0 of 8640 |
| Undetected errors (accepted packet different from the one sent) | 0 | 0 |

Only one of the 224 cells differs: f_r = 175 Hz, slab 10 cm, best source, r = 0.5 m (received SNR −2.6 dB), where the energy receiver decoded 0 of 5 packets (one frame synchronised, with 1 bit error) and the bank decoded 1 of 5. This sweep is almost all saturated at 0/5 or 5/5, so it cannot place a threshold.

2. A finer scan on the same pipeline. f_r = 150, 175 and 235 Hz, wood 19 mm, r = 0, contact SNR set from −12 to +12 dB in 1 dB steps by scaling the noise density, 100 seeds per point (7500 trials per variant). SNR at which the exact-packet rate first reaches the level (linear interpolation on the 1 dB grid). Output: `docs/evidencia/2026-11-12-goertzel-vs-energy-snr-scan.txt`.

| f_r | 50 %, energy | 50 %, bank | 90 %, energy | 90 %, bank |
|---|---|---|---|---|
| 150 Hz | 2.0 dB | 2.0 dB | 7.6 dB | 7.7 dB |
| 175 Hz | 1.8 dB | 1.7 dB | 6.4 dB | 6.4 dB |
| 235 Hz | 1.9 dB | 1.9 dB | 7.5 dB | 7.5 dB |

Pooled: exact packets 2959 (energy) against 2973 (bank) of 7500; 2974 trials synchronised. On the same recording, only the bank decoded 15 trials and only the energy receiver decoded 1. Payload bit errors over the synced trials: 16 against 1, of 118 960 bits. Undetected errors: 0 in both variants.

Reading:

- **Threshold gain: none measurable.** The SNR for 50 % and 90 % exact packets differs by at most 0.1 dB between variants, below the resolution of the scan (1 dB grid, 100 seeds per point). The ideal bound for an unknown frequency was 0.8 dB (table above). In the full simulated pipeline the gain is smaller than the bound.
- **Why: synchronisation sets the threshold.** An exact packet cannot exceed the number of synchronised frames, and the energy receiver already decodes 2959 of the 2974 synchronised trials (99.5 %). Synchronisation reaches 50 % near +2 dB and 90 % only at about +6 to +8 dB, which is where the +5 to +8 dB of §5 comes from. So in this simulator the gap between the ideal energy detector (+0.4 dB) and the full receiver is the synchronisation stage. Which part of it (echoes, the sum of axes, the r ≥ 0.6 threshold) was not measured.
- **Where the bank does help: the bit decision after synchronisation.** The energy receiver lost 15 synchronised frames to bit errors (0.5 %), at contact SNRs from −2 to +3 dB (f_r = 150 and 175 Hz also at +4 dB); the bank lost 1, at +8 dB (f_r = 150 Hz). This is a small gain on a small slice of trials. The bit-error counts are taken over synchronised trials only, so they are not the bit error rate of the decision at a given SNR.
- **Decision: the energy detector stays the default.** `useGoertzel` stays `false` everywhere in the app.

Limits of this measurement:

- It is a simulation of a channel model with coefficients not measured on a phone (§5). The two-phone physical test is still the authority; no hardware value was used or needed.
- The pipeline never decides bits where synchronisation fails, so the bank's effect on the decision at lower SNR is invisible here. A Goertzel-based synchroniser was not tried.
- The bank assumes exactly 200 Hz sampling (`GOERTZEL_FS_HZ`) while the receiver bins by sensor timestamp. The simulator samples at exactly 200 Hz; the effect of a real rate error (§4) was not evaluated.
- Run time and battery cost of the bank (19 recurrences × 3 axes × 93 slots per frame, plus a buffer of high-pass samples) were not measured. The simulation uses float64; §10.2 shows the classic recurrence in float32 is enough for N = 30.
- Reproduce: `.\gradlew.bat testDebugUnitTest --tests "com.banshee.android.GoertzelVsEnergySweepTest" --no-configuration-cache` writes `app/goertzel-vs-energy-result.txt` and `app/goertzel-vs-energy-snr-scan-result.txt` (not versioned; copies in `docs/evidencia/`).

### 10.4 Redacción para Devpost, blog y video

- Cambiar "inquebrantable", "estabilidad absoluta" y "garantiza" por "estable en el régimen X" y "mejora la detección bajo las condiciones Y".
- No hay base para "10 m a través de concreto": §6 estima ~0 m en losa de 10–20 cm con el receptor actual.
- No presentar Goertzel-Reinsch como lo que arregla la señal perdida: §10.2 y §10.3 dicen lo contrario.

No verificado en §10: variante de Reinsch cerca de ω₀ ≈ π, D_opt exacto para una s(t) concreta, paso de cuantización del MiraMEMS y cualquier ganancia de un Goertzel dentro del receptor real de un teléfono (en el simulador: §10.3, sin ganancia medible en el umbral).
