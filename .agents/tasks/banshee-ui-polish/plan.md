# Implementation Plan — BANSHEE UI/UX Polish

Objetivo: pulir end-to-end la UI/UX (estética híbrida "Instrumento de emergencia" + "Señal en la oscuridad"),
reemplazar todos los emojis por iconografía vectorial, extraer componentes reutilizables, añadir
transiciones y splash, reconectar BeaconScreen con estado REAL del servicio/TriageEngine, y añadir
un modo demo guionizado que dispare la transmisión LRA real.

NO se toca: núcleo DSP (`core/acoustic`, `core/seismic`) salvo exponer estado; backend; `google-services.json`; archivos de firma.

Restricciones (steering): solo LRA vía `VibrationEffect` (nunca altavoz); solo CSS chirp + Barker (nunca FSK);
`startForegroundService()` para iniciar el servicio (`startService()` solo para acciones a un servicio ya activo, p.ej. STOP);
chirp 100–250 Hz intacto; comentarios en español, identificadores en inglés; NUNCA la palabra
"infrasónico"/"infrasound" en código, comentarios ni UI.

VERIFICACIÓN GLOBAL (aplica a cada paso): desde `c:\Users\ferna\BANSHEE` en PowerShell ejecutar
`.\gradlew.bat assembleDebug --no-configuration-cache` y confirmar `BUILD SUCCESSFUL`, y confirmar
cero emojis en la UI con una búsqueda de los glifos (`🚨 📡 📵 🔍 🧪 📊 ✅ ❌ ✓ 📞 🔊 📶`) sobre `app/src/main/**/*.{kt,xml}`
con resultado vacío. Grep NO sustituye a la build: la verificación que prueba el trabajo es `BUILD SUCCESSFUL`.

---

- [ ] 1. Añadir dependencias al catálogo y al módulo app: `androidx.compose.material:material-icons-extended`
      (sin version: la gestiona el Compose BOM ya presente) y `androidx.core:core-splashscreen`.
      Files: `gradle/libs.versions.toml` (nuevas entradas `compose-material-icons-extended` y `androidx-core-splashscreen = { group = "androidx.core", name = "core-splashscreen", version = "1.0.1" }`),
      `app/build.gradle.kts` (dos `implementation(...)` en el bloque Compose).
      Verify: `.\gradlew.bat assembleDebug --no-configuration-cache` → BUILD SUCCESSFUL (resuelve las nuevas deps).

- [ ] 2. Ampliar el sistema de diseño en el paquete theme: añadir `Typography.kt` (Material3 `Typography` con
      `FontFamily.Monospace` para datos técnicos — displays/labels de métricas — y `FontFamily.SansSerif`
      limpia para texto de lectura), `Shapes.kt` (Material3 `Shapes` con esquinas refinadas), y `Spacing.kt`
      (tokens `xs/sm/md/lg/xl` como objeto de dp). Cablear `typography` y `shapes` en `BansheeTheme(...)`.
      Añadir tokens de elevación (dp) para profundidad sin gradientes chillones.
      Files: `app/src/main/java/com/banshee/android/ui/theme/Typography.kt` (nuevo),
      `.../ui/theme/Shapes.kt` (nuevo), `.../ui/theme/Spacing.kt` (nuevo),
      `.../ui/theme/BansheeTheme.kt` (modificar `MaterialTheme(...)`).
      Verify: `.\gradlew.bat assembleDebug --no-configuration-cache` → BUILD SUCCESSFUL.

- [ ] 3. Crear pantalla de splash con identidad BANSHEE: instalar `SplashScreen` de AndroidX en `MainActivity`
      (`installSplashScreen()` antes de `super.onCreate`) con un breve splash Compose animado (logotipo
      "BANSHEE" en rojo pulsante sobre negro, usando `Spacing`/`Typography`) como primer destino de navegación
      que auto-avanza a `onboarding`.
      Files: `app/src/main/java/com/banshee/android/MainActivity.kt` (modificar),
      `.../ui/splash/SplashScreen.kt` (nuevo).
      Verify: `.\gradlew.bat assembleDebug --no-configuration-cache` → BUILD SUCCESSFUL.

- [ ] 4. Añadir transiciones de navegación Compose en `BansheeNavHost`: usar `composable(..., enterTransition=…,
      exitTransition=…, popEnter/popExit=…)` con fundidos/deslizamientos sobrios; registrar el nuevo destino
      `splash` como `startDestination`. Mantener las rutas `onboarding/beacon/rescuer/simulation` y sus callbacks.
      Files: `app/src/main/java/com/banshee/android/BansheeNavHost.kt` (modificar).
      Verify: `.\gradlew.bat assembleDebug --no-configuration-cache` → BUILD SUCCESSFUL.

- [ ] 5. Crear el paquete `ui/components/` con componentes reutilizables que consumen el sistema de diseño:
      `BansheeButtons.kt` (PrimaryButton/SecondaryButton con icono opcional), `BansheeCard.kt`,
      `StatusChip.kt` (chip de estado por color de prioridad), `MetricRow.kt` (fila etiqueta/valor con
      tipografía monoespaciada), `EmptyState.kt` (estado vacío con icono + texto, no texto plano),
      `BansheeIcons.kt` (mapeo central de iconos de `Icons.Filled`/`Icons.Outlined` de material-icons-extended:
      alarma→`Warning`/`Campaign`, antena/transmisión→`SettingsInputAntenna`/`Podcasts`, sin-señal→`SignalCellularOff`/`SignalWifiOff`,
      lupa→`Search`, tubo de ensayo→`Science`, gráfica→`BarChart`/`ShowChart`, check→`CheckCircle`, cruz→`Cancel`,
      teléfono→`Phone`, altavoz→`VolumeUp`, play→`PlayArrow`, stop→`Stop`, volver→`ArrowBack`).
      Files: `app/src/main/java/com/banshee/android/ui/components/{BansheeButtons,BansheeCard,StatusChip,MetricRow,EmptyState,BansheeIcons}.kt` (nuevos).
      Verify: `.\gradlew.bat assembleDebug --no-configuration-cache` → BUILD SUCCESSFUL.

- [ ] 6. Reemplazar TODOS los emojis por los iconos/componentes nuevos en cada pantalla y en el servicio/strings,
      aplicando el tono emocional en onboarding/beacon y el tono técnico (mono, retículas, métricas) en
      rescuer/simulation. Sustituir los glifos `← ▶ ■ ✓ ✗` usados como texto por `Icon(...)`.
      En `strings.xml` quitar el `🚨` de `notification_alert_title`. En `BansheeBeaconService` quitar el `🚨`
      del título de notificación (sin tocar la lógica del servicio).
      Files: `.../ui/onboarding/OnboardingScreen.kt`, `.../ui/beacon/BeaconScreen.kt`, `.../ui/rescuer/RescuerScreen.kt`,
      `.../ui/simulation/SimulationScreen.kt`, `.../service/BansheeBeaconService.kt`, `app/src/main/res/values/strings.xml`.
      Verify: `.\gradlew.bat assembleDebug --no-configuration-cache` → BUILD SUCCESSFUL; búsqueda de glifos de emoji
      sobre `app/src/main/**/*.{kt,xml}` con resultado vacío.

- [ ] 7. Exponer estado observable del modo baliza. En `BansheeBeaconService` añadir un `companion object`
      `StateFlow<Boolean>` `transmittingState` (respaldado por `MutableStateFlow`) que se pone a `true` cuando
      arranca `startPeriodicTransmission` y a `false` en `shutdown()`. No cambiar el ciclo de vida ni la lógica DSP.
      El `TriageEngine` ya expone `triageState: StateFlow<TriageState>` (Singleton Hilt) — no se modifica para esto.
      Files: `.../service/BansheeBeaconService.kt` (modificar: añadir companion `MutableStateFlow`, setearlo en transmit/shutdown).
      Verify: `.\gradlew.bat assembleDebug --no-configuration-cache` → BUILD SUCCESSFUL.

- [ ] 8. Crear `BeaconViewModel` (Hilt) que inyecta el `TriageEngine` (Singleton) y combina
      `TriageEngine.triageState` + `BansheeBeaconService.transmittingState` en un `StateFlow<BeaconUiState>`
      con fase real READY→TRIAGE (exponiendo la pregunta actual del árbol)→TRANSMITTING, prioridad resultante,
      y un indicador de "activo". Reescribir `BeaconScreen` para observar el ViewModel vía `hiltViewModel()` y
      `collectAsStateWithLifecycle()`, eliminando el estado falso `triagePhase`/`beaconActive` local; conservar
      el arranque con `startForegroundService()` (START/TRANSMISSION) y `startService()` solo para STOP.
      Para exponer la "pregunta actual", `TriageEngine` publica la `TriageQuestion` activa en un
      `StateFlow<TriageQuestion?>` nuevo (solo lectura de estado; NO cambia el árbol ni frecuencias).
      Files: `.../ui/beacon/BeaconViewModel.kt` (nuevo), `.../ui/beacon/BeaconScreen.kt` (modificar),
      `.../core/triage/TriageEngine.kt` (modificar: añadir `currentQuestion: StateFlow<TriageQuestion?>` seteado en `askQuestion`).
      Verify: `.\gradlew.bat assembleDebug --no-configuration-cache` → BUILD SUCCESSFUL.

- [ ] 9. Añadir modo demo guionizado usando el `TriageEngine` existente (sin árbol nuevo). En `TriageEngine`
      añadir `startScriptedTriage(script: List<Boolean>, onComplete)` que recorre el MISMO árbol
      (`askQuestion`/`getNextQuestion`/`buildTriageResult`) pero en vez de esperar golpes alimenta las respuestas
      del guion con `delay` realistas (p.ej. 2–4 s por pregunta vía TTS + pausa), sin registrar el acelerómetro.
      Guion RED: consciente SÍ, respira SÍ, dolor de pecho SÍ, puede moverse NO, otros cerca SÍ
      (`[true, true, true, false, true]`). En `BansheeBeaconService` añadir `ACTION_START_DEMO` que llama a
      `startScriptedTriage` y al completar dispara `startPeriodicTransmission` (transmisión LRA REAL).
      Activación limpia para grabar: parámetro de navegación opcional `beacon?demo={true|false}` en `BansheeNavHost`
      y un `long-press` en el título del header del `BeaconScreen` que navega a `beacon?demo=true`; el `BeaconViewModel`
      lanza `ACTION_START_DEMO` en vez de `ACTION_START_BEACON` cuando `demo=true`.
      Files: `.../core/triage/TriageEngine.kt` (modificar), `.../service/BansheeBeaconService.kt` (modificar),
      `.../ui/beacon/BeaconViewModel.kt` (modificar), `.../ui/beacon/BeaconScreen.kt` (modificar),
      `.../BansheeNavHost.kt` (modificar: ruta con argumento `demo`).
      Verify: `.\gradlew.bat assembleDebug --no-configuration-cache` → BUILD SUCCESSFUL; cero emojis; revisión manual
      de que el flujo demo avanza solo las 5 preguntas y entra en TRANSMITTING (transmisión LRA real vía `transmitPacket`).

- [ ] 10. Micro-animaciones de entrada en las pantallas (p.ej. `AnimatedVisibility`/`animate*AsState` sobrias en
      headers, cards y botones) coherentes con el tono por pantalla, usando los tokens del sistema de diseño.
      Files: `.../ui/onboarding/OnboardingScreen.kt`, `.../ui/beacon/BeaconScreen.kt`,
      `.../ui/rescuer/RescuerScreen.kt`, `.../ui/simulation/SimulationScreen.kt`.
      Verify: `.\gradlew.bat assembleDebug --no-configuration-cache` → BUILD SUCCESSFUL; cero emojis.

---

## Digest

Comandos del proyecto (Windows / PowerShell, cwd `c:\Users\ferna\BANSHEE`):
- Build/verificación: `.\gradlew.bat assembleDebug --no-configuration-cache` → esperado `BUILD SUCCESSFUL`.
- No hay suite de tests unitarios de UI configurada relevante a estos cambios; la verificación que prueba el trabajo
  es la build de debug + cero emojis. (Existen `testImplementation(junit)` y `androidTestImplementation`
  compose-ui-test, pero no hay tests que cubran estas pantallas hoy.)
- Chequeo de emojis: búsqueda de `🚨 📡 📵 🔍 🧪 📊 ✅ ❌ ✓ 📞 🔊 📶` sobre `app/src/main/**/*.{kt,xml}` = vacío.

Estado verificado hoy: el árbol existe y compila (hay artefactos previos en `app/build/`). No se ejecutó la build
en esta sesión; el primer paso que la corra establece la línea base.

Archivos que toca el plan:

- `gradle/libs.versions.toml` — añadir `compose-material-icons-extended = { group = "androidx.compose.material", name = "material-icons-extended" }` (sin version; BOM) y `androidx-core-splashscreen = { group = "androidx.core", name = "core-splashscreen", version = "1.0.1" }`. Sin tests; cubierto por la build.
- `app/build.gradle.kts` — bloque `// Compose`: añadir `implementation(libs.compose.material.icons.extended)` y `implementation(libs.androidx.core.splashscreen)`. Cubierto por la build.
- `ui/theme/BansheeTheme.kt` — `BansheeTheme(content)` actualmente pasa solo `colorScheme`; añadir `typography = BansheeTypography` y `shapes = BansheeShapes`. Colores base existentes intactos (`BansheeRed/Amber/Green/Surface/OnSurf`). Cubierto por la build.
- `ui/theme/Typography.kt` (nuevo) — `val BansheeTypography: Typography` con Monospace para métricas/datos y SansSerif para lectura.
- `ui/theme/Shapes.kt` (nuevo) — `val BansheeShapes: Shapes`.
- `ui/theme/Spacing.kt` (nuevo) — objeto de tokens dp + elevación.
- `MainActivity.kt` — `onCreate` hace `enableEdgeToEdge(); setContent { BansheeTheme { BansheeNavHost() } }`; añadir `installSplashScreen()` antes de `super.onCreate`.
- `ui/splash/SplashScreen.kt` (nuevo) — splash Compose animado que invoca `onFinished()`.
- `BansheeNavHost.kt` — `NavHost(startDestination = "onboarding")` con `composable("onboarding"|"beacon"|"rescuer"|"simulation")`; añadir `splash` como start, transiciones, y ruta `beacon?demo={demo}` con `navArgument`. Callbacks existentes (`onBeaconMode/onRescuerMode/onSimulation/onBack`) se conservan.
- `ui/components/*` (nuevos) — `BansheeButtons/BansheeCard/StatusChip/MetricRow/EmptyState/BansheeIcons`.
- `ui/onboarding/OnboardingScreen.kt` — emojis `🚨 🔍 🧪 ✅` en `Text(...)` (líneas ~120, 137, 150, 190) → iconos; usar componentes. Firma `OnboardingScreen(onBeaconMode,onRescuerMode,onSimulation,viewModel)` intacta.
- `ui/beacon/BeaconScreen.kt` — hoy estado local falso (`beaconActive`, `triagePhase`, enum `BeaconPhase`), emojis `🚨 📡 📵` (líneas ~78, 108) y glifos `← ▶ ■`. Reescribir para `BeaconViewModel` vía `hiltViewModel()`; firma pasa a `BeaconScreen(onBack, demo: Boolean = false, viewModel = hiltViewModel())`. Conservar `startForegroundService` (START/DEMO/TRANSMISSION) y `startService` solo STOP.
- `ui/beacon/BeaconViewModel.kt` (nuevo) — `@HiltViewModel`, inyecta `TriageEngine`; combina `triageState` + `currentQuestion` + `BansheeBeaconService.transmittingState` en `StateFlow<BeaconUiState>`.
- `ui/rescuer/RescuerScreen.kt` — emojis `🔍 ✓ ✗` (líneas ~57, 244, y `StatusChip`/`MetricRow` internos) → iconos/componentes compartidos; tono técnico monoespaciado. ViewModel y `RescuerUiState` sin cambios.
- `ui/simulation/SimulationScreen.kt` — emojis `🧪 📊 ✅ ❌ ✓ ✗` (líneas ~56, 110, 147, 153) → iconos; reusar `MetricRow` del paquete components. ViewModel sin cambios.
- `core/triage/TriageEngine.kt` — `@Singleton`; añadir `currentQuestion: StateFlow<TriageQuestion?>` (seteado en `askQuestion`) y `startScriptedTriage(script, onComplete)` que reusa `getNextQuestion`/`buildTriageResult` SIN tocar el árbol, frecuencias ni el detector de golpes. `triageState` existente intacto.
- `service/BansheeBeaconService.kt` — añadir companion `transmittingState: StateFlow<Boolean>` (set en `startPeriodicTransmission`/`shutdown`), `ACTION_START_DEMO` que llama `startScriptedTriage` y luego `startPeriodicTransmission` (LRA real). Quitar `🚨` del título de notificación. No cambiar WakeLock, `startForegroundService`, ni `transmitPacket`.
- `res/values/strings.xml` — quitar `🚨` de `notification_alert_title`.

Sin tests nuevos salvo que el implementador quiera añadir un test JVM puro para `startScriptedTriage`/`toBytes` del guion RED (opcional; `TriageResult.toBytes()` es lógica pura y testeable con `testImplementation(junit)`). La verificación obligatoria por paso es la build de debug + cero emojis.
