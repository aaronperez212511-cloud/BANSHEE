# Implementation Plan — i18n (EN default + ES) + privacidad/consentimiento

Build/verify en Windows/PowerShell desde `c:\Users\ferna\BANSHEE`:
`.\gradlew.bat assembleDebug --no-configuration-cache` → se espera `BUILD SUCCESSFUL`.
No hay tests JVM hoy (`app/src/test/java/com/banshee/android` vacío); la build es la verificación principal.

Decisiones de diseño tomadas (puntos abiertos del brief):
- **Consentimiento = pantalla dedicada en el NavHost** (`consent`), no diálogo modal. Es más limpio: aísla el texto largo de la política, permite scroll y botón de aceptar que desbloquea el registro, y no ensucia el estado de `OnboardingScreen`.
- **Política in-app renderizada desde recursos** (no Intent a navegador). La app es de emergencia y debe funcionar sin red; abrir un navegador a una URL externa no es offline-friendly. La pantalla de consentimiento muestra el texto de la política desde string resources, y el onboarding tiene un enlace visible (`TextButton`) que navega a esa misma pantalla en modo solo-lectura.
- **Strings en enums** (`TriageQuestion.prompt`, `TriagePriority.label`): los enums no tienen `Context`, así que se reemplaza el `String` del constructor por `@StringRes val ...Res: Int` y se resuelve con `context.getString(...)` (código no-Compose) o `stringResource(...)` (Compose). Esto mantiene el árbol de triaje y la lógica intactos.
- **Idioma por defecto**: `values/strings.xml` en inglés; `values-es/strings.xml` en español. El sistema elige por el locale del dispositivo; inglés es el fallback automático de Android.

Restricciones respetadas: no se toca el núcleo DSP (`core/acoustic`, `core/seismic`) ni parámetros de frecuencia; no se usa la palabra "infrasónico/infrasound"; ForegroundService sigue iniciándose con `startForegroundService()`; no se toca `google-services.json` ni firma; no se toca el backend; comentarios en español, identificadores en inglés.

---

- [ ] 1. Reescribir `values/strings.xml` en **inglés** (default) y crear `values-es/strings.xml` en **español** con TODAS las claves de UI, notificación, triaje (preguntas + anuncios TTS), consentimiento y privacidad. El español actual del código es la fuente de verdad del significado; el inglés es traducción natural. Claves con prefijos: `onboarding_*`, `beacon_*`, `rescuer_*`, `simulation_*`, `triage_q_*`, `triage_announce_*`, `triage_intro*`, `priority_*`, `rescue_status_*`, `nav_back`, `notification_*`, `consent_*`, `privacy_*`. Para `TriagePriority.label` usar clave única por valor (`priority_green_label` … `priority_black_label`). Las frases TTS con datos variables no las hay salvo plantillas simples; usar `%1$s` donde el código concatene (p. ej. `beacon_notification_active` = "Beacon active — %1$s"). Mantener la clave existente `app_name`.
      Files: `app/src/main/res/values/strings.xml`, `app/src/main/res/values-es/strings.xml`
      Verify: `.\gradlew.bat assembleDebug --no-configuration-cache` → `BUILD SUCCESSFUL` (aún sin referencias nuevas, compila el merge de recursos).

- [ ] 2. Localizar `TriageEngine.kt`: (a) cambiar los enums `TriageQuestion` y `TriagePriority` para que lleven `@StringRes val promptRes: Int` / `@StringRes val labelRes: Int` en vez de `String`; (b) en `askQuestion`/`runScriptedQuestion` hablar con `context.getString(question.promptRes)`; (c) sustituir las frases hardcodeadas de `startTriageSequence` (intro), `startScriptedTriage` (intro demo) y `announceResult` (4 mensajes por prioridad) por `context.getString(R.string.triage_*)`; (d) en `initializeTts` reemplazar el forzado de `Locale("es","MX")` por `Locale.getDefault()` con fallback a `Locale.ENGLISH` si `LANG_NOT_SUPPORTED`/`LANG_MISSING_DATA`. No tocar el árbol (`getNextQuestion`), `buildTriageResult`, `toBytes`, STA/LTA ni los parámetros de golpes. Mantener comentarios en español y KDoc del fundamento físico.
      Files: `app/src/main/java/com/banshee/android/core/triage/TriageEngine.kt`
      Dep: item 1 (las claves deben existir).
      Verify: `.\gradlew.bat assembleDebug --no-configuration-cache` → `BUILD SUCCESSFUL`.

- [ ] 3. Propagar el cambio de `TriagePriority.label` → `labelRes` en los 4 consumidores: notificaciones del servicio (`context.getString`), log + reporte Firestore, y las dos pantallas Compose (`stringResource`). En `BeaconViewModel`, `currentQuestion?.prompt` pasa a exponer `promptRes: Int?` y `BeaconScreen` lo resuelve con `stringResource`; cuando sea `null` usar fallback `R.string.beacon_phase_triage_default`.
      Files: `app/src/main/java/com/banshee/android/service/BansheeBeaconService.kt`, `app/src/main/java/com/banshee/android/data/firebase/VictimSyncRepository.kt`, `app/src/main/java/com/banshee/android/ui/simulation/SimulationScreen.kt`, `app/src/main/java/com/banshee/android/ui/beacon/BeaconViewModel.kt`, `app/src/main/java/com/banshee/android/ui/beacon/BeaconScreen.kt`
      Dep: item 2.
      Verify: `.\gradlew.bat assembleDebug --no-configuration-cache` → `BUILD SUCCESSFUL`.

- [ ] 4. Extraer strings hardcodeados de las pantallas Compose a `stringResource(R.string....)`: `OnboardingScreen.kt` (subtítulo, textos de modo, tarjeta de registro, simulación, footer), `BeaconScreen.kt` (header, fases, tarjeta técnica, botones, `contentDescription` de "Volver"), `RescuerScreen.kt` (header, botones, mapa de víctimas, estados de rescate, textos de tarjeta), `SimulationScreen.kt` (header, controles del canal, botones, tarjeta de resultado, leyenda de gráfica), y los defaults de `ui/components/` que contengan literales de usuario (p. ej. `StatusChip.kt` `PriorityChip`/`RescueStatusChip` → mapear a claves `priority_*_chip`/`rescue_status_*`). Los `contentDescription = null` decorativos se dejan igual. Sustituir los glifos de texto NO aplica (ya hay iconos vectoriales). Mantener BANSHEE como marca literal.
      Files: `app/src/main/java/com/banshee/android/ui/onboarding/OnboardingScreen.kt`, `.../ui/beacon/BeaconScreen.kt`, `.../ui/rescuer/RescuerScreen.kt`, `.../ui/simulation/SimulationScreen.kt`, `.../ui/components/StatusChip.kt`
      Dep: item 1.
      Verify: `.\gradlew.bat assembleDebug --no-configuration-cache` → `BUILD SUCCESSFUL`. Además `grep` de literales en español conocidos (p. ej. "Volver", "Activar protección", "DETENER BALIZA") sobre `app/src/main/java/.../ui/**` debe estar vacío (apoyo, no sustituye a la build).

- [ ] 5. Localizar los strings de usuario de `BansheeBeaconService.kt` no cubiertos aún: textos de `startForeground`/`buildNotification`/`updateNotification`/`createNotificationChannel` ("Alerta sísmica activa", "Modo demostración activo", título y canal) vía `getString`. Las claves `beacon_channel_name`, `beacon_channel_desc`, `notification_alert_title` ya existen en strings.xml (reusarlas o renombrarlas de forma consistente con el item 1).
      Files: `app/src/main/java/com/banshee/android/service/BansheeBeaconService.kt`
      Dep: items 1, 3 (este archivo ya se toca en 3; puede fusionarse en la misma edición).
      Verify: `.\gradlew.bat assembleDebug --no-configuration-cache` → `BUILD SUCCESSFUL`.

- [ ] 6. Añadir pantalla de consentimiento de privacidad y cablearla al NavHost y al onboarding. Crear `ui/consent/PrivacyConsentScreen.kt` (Compose, reutiliza `BansheeCard`/`PrimaryButton`, renderiza el texto de la política desde `R.string.privacy_*` con scroll; dos modos: `requireAction` con botón "Aceptar y continuar" que invoca `onAccept`, y solo-lectura con botón "Volver"). Registrar destino `consent?mode={mode}` en `BansheeNavHost.kt`. En `OnboardingScreen.kt`: el botón "Activar protección" debe **bloquearse hasta aceptar** — navegar a `consent` (modo acción) antes de lanzar el `permissionLauncher`; al aceptar, volver al onboarding y disparar el flujo de permisos+registro. Persistir la aceptación con `DataStore` (ya está `libs.datastore.preferences`) en `OnboardingViewModel` (`hasAcceptedPrivacy`) para no re-preguntar. Añadir un `TextButton` visible en el onboarding ("Política de privacidad") que navegue a `consent` en modo solo-lectura. No romper la navegación existente (splash→onboarding→beacon/rescuer/simulation).
      Files: `app/src/main/java/com/banshee/android/ui/consent/PrivacyConsentScreen.kt` (nuevo), `app/src/main/java/com/banshee/android/BansheeNavHost.kt`, `app/src/main/java/com/banshee/android/ui/onboarding/OnboardingScreen.kt`, `app/src/main/java/com/banshee/android/ui/onboarding/OnboardingViewModel.kt`
      Dep: item 1 (claves `consent_*`, `privacy_*`).
      Verify: `.\gradlew.bat assembleDebug --no-configuration-cache` → `BUILD SUCCESSFUL`.

- [ ] 7. Crear los documentos de política de privacidad bilingües en la raíz del repo: `PRIVACY.md` (inglés) y `PRIVACY.es.md` (español). Cubrir con precisión: ubicación GPS (intersección geográfica de alertas sísmicas), token FCM (push de alerta), datos de triaje de salud (consciente/respira/dolor de pecho/movilidad/otros cerca — compartidos con rescatistas para coordinación), autenticación anónima de Firebase, almacenamiento en Firestore/GCP. Para cada dato: propósito, base/ubicación de almacenamiento, retención, y marcar los datos de triaje como datos de emergencia compartidos con rescatistas. Incluir descargo: no es asesoría legal y producción real requiere revisión legal profesional. No usar "infrasónico/infrasound".
      Files: `PRIVACY.md` (nuevo), `PRIVACY.es.md` (nuevo)
      Verify: revisión manual de contenido (cubre los 5 tipos de dato + descargo). No afecta la build de Android.

- [ ] 8. READMEs bilingües: reescribir `README.md` con el inglés como idioma principal (mantener el contenido técnico actual: qué es, tabla de resurrección, por qué funciona, arquitectura, stack, licencia), con enlace a `README.es.md`; crear `README.es.md` con el contenido español actual. Enlazar `PRIVACY.md` (y `PRIVACY.es.md` desde el README en español) desde ambos READMEs. No usar "infrasónico/infrasound".
      Files: `README.md`, `README.es.md` (nuevo)
      Dep: item 7 (enlace a PRIVACY).
      Verify: revisión manual (README.md en inglés, enlaces a README.es.md y PRIVACY.md resuelven a archivos existentes).

---

## Digest

Comandos verificados durante exploración:
- Build: `.\gradlew.bat assembleDebug --no-configuration-cache` (de `context.json` de la tarea previa banshee-ui-polish; mismo proyecto). Esperado `BUILD SUCCESSFUL`.
- Tests: no hay tests JVM ni de UI hoy (`app/src/test/java/com/banshee/android` y `app/src/androidTest/java/com/banshee/android` están vacíos). La build es la verificación. No se añaden tests (el brief no los pide y no hay framework de test de recursos).
- No se corrió la build en esta fase de planeación (solo exploración).

### `app/src/main/res/values/strings.xml` (reescribir, inglés) y `app/src/main/res/values-es/strings.xml` (nuevo, español)
Hoy `values/strings.xml` tiene 8 claves en español: `app_name`, `beacon_channel_name`, `beacon_channel_desc`, `notification_alert_title`, `notification_beacon_active`, `mode_beacon`, `mode_rescuer`, `triage_start`. Hay que: traducir el default a inglés, mover el español a `values-es/`, y **añadir** todas las claves nuevas. No hay carpeta `values-es/` todavía.
Strings de usuario a cubrir (ubicación → significado español actual):
- Onboarding: subtítulo "Sistema de Baliza Sísmica de Rescate"; "MODO BALIZA"; "Estoy atrapado — activar transmisión"; "MODO RESCATISTA"; "Buscar víctimas con el geófono"; "Modo simulación DSP"; "Kiroween 2026 · Resurrection Category"; tarjeta registro: "Dispositivo protegido", "Recibirás alertas automáticas si se detecta un sismo en tu zona", "Registrando dispositivo...", "Protege tu dispositivo", "Regístrate para recibir alertas sísmicas automáticas", "Activar protección"; error default "Error al registrar" (en `OnboardingViewModel`).
- Beacon: "Volver" (texto + contentDescription), "MODO BALIZA", fases "Listo para activar"/"Evaluando estado..."/"Transmitiendo\nvía LRA", tarjeta técnica "Modulación: CSS Chirp 100→250 Hz"/"Preámbulo: Barker-13"/"Intervalo: cada 30 segundos"/"WakeLock: PARTIAL activo", botones "DETENER BALIZA"/"ACTIVAR BALIZA".
- Rescuer: "Volver", "MODO RESCATISTA", "DETENER GEÓFONO"/"INICIAR ESCUCHA", "MAPA DE VÍCTIMAS", "%d detectadas", EmptyState "Escuchando..."/"Sin víctimas"/"Apoya el teléfono contra los escombros"/"Sin víctimas detectadas todavía", "Estado"/"Consciente"/"Sin respuesta"/"SNR"/"Posición", estados "LOCALIZADA"/"EN RESCATE"/"RESCATADA".
- Simulation: "Volver", "SIMULACIÓN DSP", "Profundidad de escombros: %d m", "Ruido de fondo: %d dB SNR", "Malla de acero (jaula de Faraday)", "Simular"/"Barrido", "SEÑAL RECUPERADA"/"SEÑAL PERDIDA", "Preámbulo Barker"/"Detectado"/"No detectado", "Atenuación"/"SNR del canal"/"Tasa error de bits"/"Profundidad"/" + malla"/"Triaje decodificado", "CURVA DE RENDIMIENTO", leyenda "Verde = recuperada · Rojo = perdida · Altura = SNR · Eje X = profundidad (1–15 m)".
- Chips (StatusChip.kt): PriorityChip "CRÍTICA"/"MODERADA"/"ESTABLE"/"CRÍTICA MÁX."; RescueStatusChip "LOCALIZADA"/"EN RESCATE"/"RESCATADA".
- Triage (enum + anuncios en TriageEngine): 5 prompts (CONSCIOUS/BREATHING/CHEST_PAIN/CAN_MOVE/OTHERS_NEARBY), intro real, intro demo, 4 announceResult (GREEN/YELLOW/RED/BLACK), 4 `TriagePriority.label` ("VERDE — Caminante"/"AMARILLO — Diferido"/"ROJO — Inmediato"/"NEGRO — Sin respuesta").
- Servicio: "Alerta sísmica activa", "Modo demostración activo", "BANSHEE — Alerta Sísmica", "Baliza activa — %1$s", "Demo activa — %1$s", "BANSHEE Beacon de Emergencia", "Baliza sísmica activa durante emergencias sísmicas".
- Consentimiento/privacidad: `consent_*` (título, cuerpo breve, aceptar, volver, enlace onboarding) y `privacy_*` (cuerpo completo de la política para render in-app).
Test que lo cubre: ninguno; cubierto por el merge de recursos en `assembleDebug`.

### `app/src/main/java/com/banshee/android/core/triage/TriageEngine.kt`
Bloques a cambiar:
- `enum class TriageQuestion(val prompt: String)` → `(@StringRes val promptRes: Int)` con `R.string.triage_q_*`.
- `enum class TriagePriority(val code: Int, val label: String)` → `(val code: Int, @StringRes val labelRes: Int)`.
- `fun initializeTts(onReady)`: bloque `setLanguage(Locale("es","MX"))` → `Locale.getDefault()` + fallback `Locale.ENGLISH`.
- `startTriageSequence`: `speak("BANSHEE activado. ...")` → `speak(context.getString(R.string.triage_intro))`.
- `startScriptedTriage`: `speak("BANSHEE activado. Modo demostración...")` → `getString(R.string.triage_intro_demo)`.
- `askQuestion`/`runScriptedQuestion`: `speak(question.prompt)` → `speak(context.getString(question.promptRes))`.
- `announceResult`: `when (result.priority)` con 4 literales → `getString(R.string.triage_announce_*)`.
- Imports: añadir `androidx.annotation.StringRes` y `com.banshee.android.R`.
No tocar: `getNextQuestion`, `buildTriageResult`, `toBytes`, STA/LTA, `onSensorChanged`, constantes de golpes.
Test que lo cubre: ninguno; `assembleDebug`.

### `app/src/main/java/com/banshee/android/service/BansheeBeaconService.kt`
Bloques: 4 usos de `result.priority.label` (líneas ~100,102,122,124) → `getString(it.labelRes)`; `buildNotification("Alerta sísmica activa"/"Modo demostración activo"/...)` llamadas y literales en `setContentTitle`, `createNotificationChannel` → `getString`. Tiene `applicationContext`/`this` (Service) para `getString`. Importa ya `com.banshee.android.R`.
Test: ninguno; `assembleDebug`.

### `app/src/main/java/com/banshee/android/data/firebase/VictimSyncRepository.kt`
Bloque: `Timber.i("... prioridad ${triage.priority.label}")` (línea ~69) → usar `triage.priority.name` (log técnico, no UI) para evitar depender de Context. Verificar que la clase no tiene Context; si no lo tiene, usar `.name`.
Test: ninguno; `assembleDebug`.

### `app/src/main/java/com/banshee/android/ui/simulation/SimulationScreen.kt`
Bloque: `MetricRow("Triaje decodificado", it.priority.label)` (línea ~207) → `stringResource(it.priority.labelRes)`; más todos los literales de UI (ver item 4). Añadir import `androidx.compose.ui.res.stringResource`.
Test: ninguno; `assembleDebug`.

### `app/src/main/java/com/banshee/android/ui/beacon/BeaconViewModel.kt` y `BeaconScreen.kt`
Bloque VM: `currentQuestionPrompt = currentQuestion?.prompt` → `currentQuestionPromptRes = currentQuestion?.promptRes` (tipo `Int?` en `BeaconUiState`). Bloque Screen: `uiState.currentQuestionPrompt ?: "Evaluando estado..."` → `uiState.currentQuestionPromptRes?.let { stringResource(it) } ?: stringResource(R.string.beacon_phase_triage_default)`; fases READY/TRANSMITTING y demás literales → `stringResource`.
Test: ninguno; `assembleDebug`.

### `app/src/main/java/com/banshee/android/ui/components/StatusChip.kt`
Bloque: `PriorityChip` (Triple con "CRÍTICA"/...) y `RescueStatusChip` ("LOCALIZADA"/...) → `stringResource(...)`. Es `@Composable`, así que `stringResource` es directo. Añadir import.
Test: ninguno; `assembleDebug`.

### `app/src/main/java/com/banshee/android/ui/onboarding/OnboardingScreen.kt` + `OnboardingViewModel.kt`
Bloque Screen: todos los literales (ver item 4) → `stringResource`; añadir `TextButton` de política y gating del botón "Activar protección" vía navegación a `consent`. Bloque VM: añadir estado `hasAcceptedPrivacy` + persistencia DataStore; error default "Error al registrar" → `getString` (el VM no tiene Context hoy: inyectar `@ApplicationContext context` o mover el fallback a la Screen). Decisión del implementador: inyectar Context en el VM (patrón ya usado en RescuerViewModel/BeaconViewModel).
Test: ninguno; `assembleDebug`.

### `app/src/main/java/com/banshee/android/BansheeNavHost.kt`
Bloque: añadir `composable("consent?mode={mode}")` con `OnboardingScreen` pasando callbacks de navegación a consent. Mantener destinos existentes (splash/onboarding/beacon/rescuer/simulation) intactos.
Test: ninguno; `assembleDebug`.

### `PRIVACY.md`, `PRIVACY.es.md`, `README.md`, `README.es.md`
Docs nuevos/reescritos (items 7–8). Verificación: revisión manual de contenido; no afectan la build de Android.
