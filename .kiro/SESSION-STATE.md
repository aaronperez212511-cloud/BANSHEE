# BANSHEE - SESSION STATE / HANDOFF

> Documento de continuidad. Cualquier sesion o agente futuro LEE ESTO para continuar
> sin perder contexto ni reiniciar. La memoria conversacional no es portable; este
> archivo ES la memoria del proyecto. Mantenerlo actualizado tras cada avance.
> Ultima actualizacion: 10 nov 2026 (ver §14). Codigo en v0.3.0 (OOK + CRC-16), verificado en JVM.
> v0.3.0 esta instalada en el NOTE 60 y en el Realme desde el 10 nov (la nota de v0.2.0 de §6/§8 ya no aplica).

---

## 0. PRINCIPIO INQUEBRANTABLE (gobierna todo)

- PROHIBIDO dirigir cualquier solucion hacia un "MVP" o version minima. La vision NO es un MVP.
- Cada bug se resuelve EN SU RAIZ. Prohibido parchear con atajos, placeholders o datos genericos.
- Ante cada problema el diseno EVOLUCIONA hacia algo mejor, no hacia lo minimo que "ya funciona".
- PROHIBIDO producir datos genericos, asumidos o inventados, sobre todo en logica de seguridad de
  vida (triaje, deteccion de golpes, decodificacion). Sin evidencia real, el sistema repite/reintenta;
  nunca inventa.
- Toda correccion se verifica con evidencia real (hardware fisico cuando aplique) antes de darse por buena.

---

## 1. QUE ES BANSHEE

Sistema de dos repos que convierte smartphones Android comerciales en transceptores sismicos de
rescate en desastres. Revive los modems acusticos de los 70 con fisica moderna: el motor de
vibracion LRA transmite datos a 150-250 Hz por acoplamiento estructural a traves del concreto; el
acelerometro MEMS del rescatista los recibe como geofono de contacto.

- BANSHEE: app Android (Kotlin + Jetpack Compose + Hilt). applicationId com.banshee.android,
  minSdk 26, version actual 0.2.0 (versionCode 2). APK unica con modo Baliza (victima) y Rescatista.
- BANSHEE-OPS: backend GCP/Firebase. Cloud Functions TypeScript, Firestore, FCM. Agente que vigila
  sismos y despierta dispositivos antes del colapso de red.

Hackathon Kiroween 2026. Categoria principal: RESURRECTION. Bonus: Best Kiro Crew App.
Deadline submission: 4 dic 2026 14:00 Pacifico. Periodo de submission inicio: 30 oct 2026.
Autor: Aaron Perez (Irapuato, GTO, Mexico). Motivacion: sismo Venezuela 24 jun 2026 (M7.05,
Maracay/costa central, ~50,000 desaparecidos). 3 anos de investigacion.

Repos GitHub: github.com/aaronperez212511-cloud/BANSHEE y /BANSHEE-OPS.
Privados hasta 3 dic 2026, luego PUBLICOS (requisito). Licencia MIT (OSI) en ambos.

Premios objetivo: Best Resurrection 5000 USD; Best Kiro Crew App 1000 USD; Blog Prize 2000 creditos;
Social Blitz (3 meses sub); Best Demo 1000 USD.

---

## 2. FUNDAMENTO FISICO (fuente de verdad del diseno)

Tres fenomenos que degradan ondas acusticas aereas en escombros:
1. Desajuste de impedancia: Z = densidad * velocidad. Z_aire=415 Rayls, Z_concreto=8e6 Rayls.
   Coef. reflexion R = ((Z_aire - Z_concreto)/(Z_aire + Z_concreto))^2 = 0.999. Mas del 99.9% de la
   energia del altavoz se refleja. -> PROHIBIDO usar el altavoz para transmision sismica.
2. Atenuacion crece casi exponencial con la frecuencia. FSK de audio 1.5-4.5 kHz sufre >3 dB/m en
   concreto. -> usar frecuencias bajas (banda LRA).
3. Multitrayecto extremo -> interferencia intersimbolica masiva en FSK. -> PROHIBIDO FSK convencional.

Solucion: transceptor sismico de banda estrecha con acoplamiento estructural.
- Transmisor: motor LRA (actuador resonante lineal), resonancia 150-250 Hz, como bocina sismica.
- Modulacion: OOK sobre la resonancia del LRA (vibra / silencio). [8 nov 2026: reemplaza CSS.
  El LRA no puede barrer frecuencia con la API en hardware comun, y el sensor de 200 Hz tiene
  Nyquist de 100 Hz: el chirp 100-250 Hz nunca llegaba como tal. Decision del usuario.]
- Sincronizacion: preambulo codigo Barker-13 (en OOK: Pearson de la envolvente de energia).
- Receptor: acelerometro MEMS triaxial a 200 Hz como geofono de contacto + detector de ENERGIA
  (inmune al aliasing de f_r) + CRC-16 que descarta paquetes mal leidos.
- Limite fisico conocido: si la resonancia del LRA esta a ~5 Hz de 200 Hz, el alias cae en DC y
  se pierde (simulador: f_r=200 Hz = 0 exitos). Hay que medir f_r real de cada telefono.

TERMINOLOGIA PROHIBIDA: "infrasonico"/"infrasound". 150 Hz es banda sismica-baja/audible-baja,
NO infrasonido (infrasonido es <20 Hz). No usar esa palabra en codigo, comentarios, UI, docs ni video.

---

## 3. RESTRICCIONES CRITICAS (del steering)

- NO altavoz para transmision sismica (solo LRA via VibrationEffect).
- NO FSK convencional (solo OOK + Barker-13 + CRC-16).
- NO afirmar chirp/CSS en codigo, UI, docs ni video (el hardware no lo produce).
- NO mostrar triaje sin CRC-16 valido.
- ForegroundService con startForegroundService() para arranque (startService solo para enviar STOP
  a un servicio ya corriendo).
- WakeLock no se libera con alerta activa (solo al detener la baliza).
- Comentarios en espanol, identificadores en ingles.
- FCM data-only, priority=high (bypass Doze mode).
- La decodificacion vibracion->datos debe VERIFICARSE end-to-end en hardware antes de darse por cierta.

---

## 4. DECISIONES REGISTRADAS (con razon)

- Barker-13 implementado (mejor relacion pico/lobulo 13:1). Fallback a Barker-11
  (1,1,1,-1,-1,-1,1,-1,-1,1,-1) SOLO si el 13 falla en pruebas fisicas.
- DSP en Kotlin para el hackathon (funciona a 200 Hz en dispositivos modernos). Migracion a C++
  NDK/JNI documentada como ROADMAP de produccion. PROHIBIDO afirmar C++ en el video o materiales
  (el repo es Kotlin; afirmar C++ seria discrepancia descalificable).
- Autenticacion: ANONIMO-FIRST + vinculacion opcional de email/telefono (linkWithCredential).
  NO email-first (seria regresion de diseno para app de emergencia). El anonimo es cimiento
  permanente, no atajo. Razon: email no mejora seguridad (reglas aislan por uid==userId) ni la
  funcion central (interseccion geografica + token FCM).
- Triaje EXTENSO (5 preguntas: consciente, respira, dolor pecho, mueve extremidades, otros cerca).
  NO reducir a una sola. + ACOMPANAMIENTO PSICOLOGICO por TTS (frases de calma entre preguntas).
- Contador de inactividad: extender a 60s o mas (victima puede estar inconsciente). Sin respuesta ->
  apaga pantalla -> al terminar contador vuelve a preguntar, indefinidamente. NUNCA asume respuesta.
- Activacion AUTOMATICA por alerta FCM. El boton manual de baliza es solo para pruebas/demo.
- Arquitectura 3 fases: (1) Instalacion = readiness check una vez (permisos, bateria, vibracion,
  acelerometro); (2) Alerta FCM = auto-configuracion sin interaccion; (3) Post-colapso = baliza
  autonoma, o victima sana activa modo Rescatista.
- Versionado: v0.2.0 (versionCode 2) para que Crashlytics distinga build rota (v1) de corregida.

---

## 5. BACKEND BANSHEE-OPS (EN PRODUCCION, verificado)

- Proyecto GCP/Firebase: banshee-ops-514005 (numero 777965895369). SIN ORGANIZACION (el proyecto
  anterior banshee-ops con org tenia Organization Policies que bloqueaban Artifact Registry y
  hacian fallar el deploy; se resolvio migrando a proyecto sin org).
- 4 Cloud Functions (Node 22, us-central1): pollUsgsFeed (scheduler cada 1 min, feeds USGS),
  simulateEarthquake (inyecta sismo demo por el pipeline real), registerDevice, updateDeviceToken.
- Token demo de simulateEarthquake: en `main` (PR #11, 10 nov) se lee solo de Secret Manager, sin valor por defecto. La version
  DESPLEGADA es del 7 nov: no tiene el secreto BANSHEE_DEMO_TOKEN y acepta el valor fijo que quedo en el historial de git
  (verificado el 10 nov con `gcloud functions describe`; issue S3, #4 de BANSHEE-OPS).
- Firestore colecciones: devices, processed_earthquakes, sent_alerts, detected_victims
  (mapa compartido LOCATED->RESCUING->RESCUED). Reglas desplegadas: las del 7 nov. Las de `main` (PR #11) NO estan desplegadas.
- processed_earthquakes se esta poblando con sismos REALES del USGS (Japon, Nicaragua, Ecuador,
  Filipinas, etc.). 1.6K invocaciones/7dias, 0 errores. Esto es verificable en vivo para el demo.
- Autenticacion anonima HABILITADA (+ Google, que no usamos).
- PENDIENTE: GDACS como segunda fuente de sismos (ademas de USGS).
- Deploy: cd functions; npm run build; firebase deploy. (Nota: node-fetch v2 CommonJS, no v3 ESM.)

---

## 6. APP BANSHEE - ESTADO

QUE FUNCIONA (verificado):
- UI completa pulida bilingue (EN default + ES), splash, iconos vectoriales material-icons-extended,
  libreria de componentes ui/components/, navegacion con transiciones.
- i18n: values/strings.xml (EN) + values-es/strings.xml (ES), 97 claves con paridad. TTS sigue
  Locale del dispositivo con fallback a ingles.
- Modo simulacion DSP (SimulationScreen + PipelineSimulator + SeismicChannelSimulator).
- Registro de dispositivo (anon auth + ubicacion + token FCM) -> registerDevice.
- Consentimiento de privacidad bilingue con gating (PrivacyConsentScreen, DataStore clave privacy_accepted).
- Mapa compartido de victimas (VictimSyncRepository, Firestore tiempo real).
- Modo demo guionizado en Baliza: long-press en el header del modo baliza. DEMO_SCRIPT=[true,true,true,
  false,true] -> prioridad RED. Dispara transmision LRA real.

CORREGIDO EN CODIGO (ver bitacora de incidentes):
- Crash detener/volver (WakeLock) ✅
- Timeout que inventaba respuestas ✅
- Permiso sampling rate ✅

PENDIENTE DE VERIFICAR EN HARDWARE (v0.2.0):
- Vibracion LRA real (tren de pulsos createOneShot).
- Deteccion de golpes limpia (sin fantasmas).
- Decodificacion Barker end-to-end (test JVM del barrido pendiente de correr).
- Que los 2 crashes NO reaparezcan en v0.2.0.

---

## 7. BITACORA DE INCIDENTES (causa raiz -> fix -> estado)

1. Crash en Modo Rescatista "iniciar escucha".
   SecurityException: "sampling rate of 0 microseconds needs HIGH_SAMPLING_RATE_SENSORS".
   Causa: SENSOR_DELAY_FASTEST pide 0 us; API 31+ exige el permiso.
   Fix: permiso HIGH_SAMPLING_RATE_SENSORS en manifest + muestreo explicito 5000 us (200 Hz).
   Estado: CODIGO OK. Verificar en v0.2.0. (Crashlytics v1: 7 fallas.)

2. LRA no vibra durante transmision.
   Causa: createWaveform(timings,amplitudes) se ignora silenciosamente en chips sin
   hasAmplitudeControl (NOTE 60 = Unisoc/MiraMems acc_mir3da). Ademas pulsos PWM de 1-5 ms a
   frecuencia de chirp son fisicamente imposibles para el actuador. Un segmento de 0 ms invalidaba
   todo el patron on/off.
   Fix: tren de pulsos manual con createOneShot por segmento + VibrationAttributes USAGE_ALARM
   (API 33+, sobrevive a vibracion haptica desactivada) + duracion minima 1 ms + amplitud minima 160.
   Estado: CODIGO OK. ⏳ Verificar vibracion real en v0.2.0. (La confirmacion de golpe con
   createOneShot SI vibro, lo que valida el camino.)

3. El triaje decidia respuesta por timeout (~10s) sin golpes -> falso positivo catastrofico.
   Causa: awaitTapResponse llamaba callback(false) al expirar.
   Fix: onTimeout REPITE la pregunta; nunca asume. Cada golpe confirma con vibracion corta.
   Estado: ✅ RESUELTO (verificado: ahora repite en bucle en vez de inventar).

4. Crash al detener transmision / boton volver.
   RuntimeException "WakeLock under-locked BANSHEE:BeaconWakeLock".
   Causa: shutdown() llamado 2 veces (ACTION_STOP + onDestroy); segundo release() sobre lock ya
   liberado.
   Fix: shutdown() idempotente (flag isShutdown) + release solo si wakeLock.isHeld.
   Estado: CODIGO OK. Verificar en v0.2.0. (Crashlytics v1: 10 fallas. Usuario confirmo que ya no
   expulsa violentamente.)

5. Preguntas avanzaban solas / golpes fantasma.
   Causa: el acelerometro captaba la vibracion del PROPIO altavoz TTS por el chasis y se
   auto-disparaba el detector. Ademas flujos de triaje duplicados al activar 2 veces.
   Fix: compuerta isSpeaking (no escuchar mientras TTS habla) + piso absoluto 2.0 g (spec) +
   margen de asentamiento 400 ms tras locucion + guardas de sesion (triageSession) que invalidan
   callbacks de flujos anteriores. Muestreo del triaje subido a 200 Hz (5000 us).
   Estado: CODIGO OK. ⏳ Verificar en v0.2.0 (regla de prueba: telefono QUIETO sobre la mesa, activar
   UNA sola vez, golpear la mesa con el puno).

6. Simulador DSP: 100% de perdida a TODA profundidad, incluso 1 m (fisicamente imposible).
   Causa RAIZ: BarkerCode.detect() deslizaba el codigo de 13 ELEMENTOS muestra a muestra, pero el
   preambulo real son 13 CHIRPS de ~40 muestras cada uno (520 muestras). Nunca correlacionaba.
   Fix: BarkerCode.detectChirpEncoded() segmenta en ventanas de un chirp, aplica filtro adaptado por
   simbolo (+1/-1) y luego correlaciona la secuencia de 13 simbolos. Corregidas las 2 llamadas
   (PipelineSimulator y SeismicReceiver; este ultimo tenia ademas payloadStart en muestras, no +13).
   Estado: CODIGO OK. ⏳ Verificar con test JVM del barrido (app/src/test/.../PipelineSweepTest.kt).
   ESTE es el fix mas importante: si el barrido da verde en profundidades bajas, el decodificador
   funciona de verdad.

7. Error al tocar "Autorizar" en la politica de privacidad.
   FirebaseException CONFIGURATION_NOT_FOUND.
   Causa: autenticacion anonima no habilitada en el proyecto nuevo.
   Fix: habilitar Anonimo en Firebase Console -> Authentication -> Sign-in method.
   Estado: ✅ RESUELTO (usuario lo habilito; se ve Google + Anonimo habilitados).

8. Barrido Barker: 0/5 exitos aun con BER 0% (barker=true en casi todas las profundidades).
   Causa RAIZ: TriageResult.toBytes() usaba timestamp de 16 bits y hacia OR de sus 8 bits altos
   sobre el byte de prioridad. Una victima RED se decodificaba como BLACK. Afectaba tambien a la
   app real (TriageDecoder), no solo al simulador.
   Fix: timestamp de 14 bits (TIMESTAMP_MASK=0x3FFF), igual que lee el decoder.
   Test de regresion: app/src/test/.../TriagePacketTest.kt (ida y vuelta, todas las prioridades).
   Estado: ✅ VERIFICADO en JVM (8 nov 2026). Barrido: <=5 m sin malla = 4/5.

9. Ruido del simulador escalado a la senal ya atenuada: SNR fijo (~-7.5 dB) a toda profundidad,
   la malla no cambiaba nada. Fix: piso de ruido ABSOLUTO por eje; parametro sourceSnrDb = SNR
   en contacto (0 m). Ahora SNR recibido = fuente - atenuacion. ✅ VERIFICADO JVM (9 nov 2026).

10. Sin deteccion de errores: un bit mal leido se aceptaba como triaje real. Fix: CRC-16/CCITT-
    FALSE en SeismicFrame; el receptor solo emite tramas con CRC valido. Exito del simulador =
    paquete EXACTO. ✅ VERIFICADO JVM: 0 errores no detectados en 1600 tramas; todo error de 1
    bit rechazado; 10 min de ruido puro = 0 sincronias falsas, 0 paquetes.

11. Modulacion fisicamente imposible (chirp CSS) + desalineacion TX/RX. Causas: el LRA no barre
    frecuencia; sensor 200 Hz aliasa 100-250 Hz; el TX metia gaps (50 ms por simbolo, 100 ms
    tras Barker) que el RX no contaba; el RX no quitaba la gravedad (DC de 9.8 aplastaba la
    correlacion); el RX usaba solo |a| (el LRA vibra en el plano, no en el eje de gravedad);
    buffer de 5 s para una trama de ~9 s; delay() relativos acumulaban deriva.
    Fix (decision del usuario: OOK): SeismicFrame (formato unico), LraTransmitter OOK con
    createOneShot por simbolo y reloj absoluto, OokFrameReceiver en Kotlin puro (pasa-altos 5 Hz,
    energia por eje, bins de 25 ms por timestamp, sincronia Pearson Barker-13, pesos por eje
    medidos en el preambulo, guarda de 50 ms contra ecos, CRC-16). App y simulador usan el MISMO
    receptor. ChirpGenerator eliminado. Version 0.3.0 (versionCode 3), incompatible por aire con 0.2.0.
    Estado: ✅ VERIFICADO JVM. ✅ v0.3.0 instalada en NOTE 60 (9 nov 00:18); Simulacion DSP a 5 m,
    fuente 20 dB: Barker detectado, BER 0%, decodifica ROJO (antes NEGRO). ⏳ Falta prueba fisica
    LRA -> acelerometro entre dos telefonos. Emulador congelado: v0.3.0 NO instalada ahi.
    Resultado del barrido (5 intentos, profundidad con 100% exito, f_r=175 Hz sin malla):
      fuente -6 dB = 0 m | 0 dB = 0 m | 10 dB = 1 m | 20 dB = 6 m. f_r=200 Hz = nunca.
    Los coeficientes de atenuacion (f/100 dB/m, +6 dB malla) y el multitrayecto (8 ecos, 5-100 ms)
    son de MODELO, sin medir. El SNR real en la fuente es DESCONOCIDO: lo da la prueba fisica.
    Respaldo del trabajo previo sin commit: build/pre-ook-backup.patch.

12. Geofono "muerto" en modo rescatista. Causa: la barra dibujaba una onda SINTETICA cuya
    amplitud solo cambiaba al decodificar una trama completa. Fix: SeismicReceiver.liveLevelDb
    (energia real por bin de 25 ms en dB sobre el piso = percentil 20 de 10 s; el minimo no sirve
    porque el sensor cuantiza). Log "SeismicReceiver: piso=... pico4s=..." cada 2 s.
    ✅ Visto en NOTE 60: mesa quieta ~15 dB de pico.

13. Triaje regresaba de la 3ra a la 2da pregunta en bucle. Causa: el timeout de 10 s de una
    pregunta YA respondida seguia vivo y disparaba durante la siguiente (la sesion solo cambiaba
    por flujo, no por pregunta). Ademas un golpe se perdia si el disparo STA/LTA caia en la
    subida (<2) y el pico llegaba despues. Fix: questionToken por pregunta, decisionToken por
    golpe (decide 800 ms tras el ULTIMO golpe), timeout no corre si hay golpes pendientes, y un
    golpe = un evento STA/LTA cuyo pico pasa el piso. ⏳ Verificar en NOTE 60.
    Nota: TAP_MIN_DYNAMIC_G=2.0 se compara contra m/s^2 (SensorEvent), no g: son ~0.2 g.

14. Toque largo del demo no respondia y el boton solo mandaba STOP tras detener. Causa:
    TriageEngine.shutdown() no regresaba el estado a Idle; la pantalla quedaba "activa".
    Fix: shutdown() invalida temporizadores y pone Idle. ⏳ Verificar en NOTE 60.

15. Tramas con CRC invalido en la autoprueba (un telefono transmite y escucha). Evidencia: el HAL
    del vibrador (vendor.sprd...vibrator-service, "vibra_on") confirma que el TX es EXACTO slot a
    slot; el RX se sincronizaba 17 slots tarde porque el payload "1111110111010..." contiene un
    Barker-13 casi perfecto. Fix: payload en MANCHESTER (93 slots, 23.25 s); el bit se decide por
    la mitad con mas energia. Simulador: fuente 20 dB llega a 8 m (antes 6 m); 0 falsos.
    ✅ Primera trama real con CRC valido: 9 nov 01:50:01 (autoprueba, SNR 15.6 dB, antes de este fix).
    ⏳ Verificar Manchester en NOTE 60.

16. "Golpes" que eran el telefono moviendose; golpes reales no detectados al tenerlo en la mano.
    Causa: el detector usaba |a| - 9.81: el offset de calibracion (~1.07 m/s^2 segun orientacion) y
    el movimiento lento entraban como senal, inflaban la LTA y ahogaban los golpes. Fix: pasa-altos
    de 15 Hz por eje antes del STA/LTA. ⏳ Verificar en NOTE 60.

17. ✅ MANCHESTER VERIFICADO EN HARDWARE (9 nov 02:00:49): autoprueba en NOTE 60, trama con CRC
    valido, r=0.79, SNR 24.5 dB. (La de 02:00:37 con CRC invalido era una trama a medias: el
    geofono se encendio a mitad de la transmision; el CRC la descarto correctamente.)
    Pero la pantalla seguia en "0 detectadas": solo listaba el mapa de Firestore, y Firestore
    respondia PERMISSION_DENIED (sin sesion anonima). Fix: la victima decodificada se muestra
    LOCAL e inmediata (LocalVictimCard), agrupada por bytes (la baliza repite cada 30 s), con el
    estado de subida al mapa. ⏳ Verificar en NOTE 60.
    PENDIENTE DEL USUARIO: "Activar proteccion" falla con "restricted to administrators only" =
    proveedor Anonimo deshabilitado en banshee-ops-514005 (Authentication -> Sign-in method).

Logcat en el NOTE 60 (CUBOT): los logs I/D de la app no aparecen hasta correr
`adb shell setprop log.tag V`. El buffer es chico: usar `adb logcat -G 8M`.

---

## 8. BUILD Y DISPOSITIVOS

- APK actual: v0.2.0 (versionCode 2) en app/build/outputs/apk/debug/app-debug.apk.
  Build: cd c:\Users\ferna\BANSHEE; .\gradlew.bat assembleDebug --no-configuration-cache
- Instalada en NOTE 60 (serial NOTE60250928005384). Chip Unisoc, acelerometro acc_mir3da MiraMems,
  minDelay 5000 us (= 200 Hz exactos). El USB de este telefono es INESTABLE (se desconecta/
  des-autoriza seguido; reconectar y aceptar depuracion USB).
- Emulador Pixel_10_Pro_XL (emulator-5554): FRECUENTEMENTE CONGELADO, poco fiable para shell/install.
  Solo util para capturas de UI. El simulador DSP se verifica mejor por test JVM.
- Android SDK: C:\Users\ferna\AppData\Local\Android\Sdk (adb en platform-tools, emulator en emulator).
- SHA-1 debug: 90:AA:F8:B0:16:1E:C9:94:E1:3B:C9:A4:5D:8F:7F:D5:96:12:98:CE
- google-services.json en app/ apunta a banshee-ops-514005. NO esta en git (contiene claves).

---

## 9. VERIFICACIONES PENDIENTES (orden recomendado)

1. (B) Correr test JVM del barrido Barker: cd c:\Users\ferna\BANSHEE;
   .\gradlew.bat testDebugUnitTest --tests "com.banshee.android.PipelineSweepTest" --no-configuration-cache
   Resultado en app/sweep-result.txt. Esperado: profundidades bajas (<=5 m sin malla) = success=true.
   Si todo sale lost, el decodificador aun falla -> depurar DSP (NO conformarse).
   [9 nov 2026] HECHO. Incidentes 8-11 resueltos en JVM. Tests: PipelineSweepTest (4) y
   TriagePacketTest (1) en verde. Siguiente: compilar APK 0.3.0 e instalar en NOTE 60.
   NUEVO PRIMER PASO EN HARDWARE: abrir Logcat, filtrar "LRA: resonancia=" al transmitir. Si
   f_r esta entre ~195 y ~205 Hz, el receptor de 200 Hz NO puede verla: anotarlo antes de grabar.
   Con poca RAM correr con: --max-workers=1 "-Dorg.gradle.jvmargs=-Xmx2g"
   "-Pkotlin.compiler.execution.strategy=in-process" (tarda ~1 min).
2. Confirmar en NOTE 60 v0.2.0 que los 2 crashes NO reaparecen (rescuer escucha; beacon stop/back).
   Crashlytics debe quedar en 0 para esos en v0.2.0.
3. En NOTE 60: golpes limpios (telefono quieto, 1 activacion, golpe fuerte) + vibracion LRA en demo
   (long-press header). Sin fantasmas, debe avanzar pregunta por pregunta.
4. Pruebas fisicas end-to-end: madera -> concreto sin malla -> concreto con malla. Dos telefonos
   fisicos (uno en cisterna, otro en techo/losa). CERO emuladores para la prueba fisica.
   Battery drain 24 h en ForegroundService. Cero falsos positivos (un camion pasando NO es golpe).

---

## 10. MATERIALES DEL SUBMISSION (listos, en artefactos de sesion / repo)

- Guion del video (menos de 3 min, EN y ES): `docs/entrega/video-script.md` (reescrito el 10 nov: OOK + Barker-13 + CRC-16, sin chirp, sin
  rangos en concreto). Lista de entrega: `docs/entrega/checklist.md`. "Que sigue": `docs/entrega/whats-next.md`.
  Cierre: "cuando la red muere, la fisica sobrevive".
- KIRO.md: write-up del uso de Kiro (specs, steering, hooks, crew, workflows, MCP) + seccion que
  apunta a .agents/tasks/ como evidencia.
- Descripcion Devpost, post Social Blitz (empieza con #KiroweenHackathon26), articulo de Blog
  (menciona Kiroween 2026). (Estaban como artefacto de sesion; re-generar en repo si se necesitan.)
- docs/demo/banshee-trayectoria.html: artefacto animado de la trayectoria de la onda + pipeline.
- PRIVACY.md / PRIVACY.es.md, README.md (EN) / README.es.md.
- .agents/tasks/banshee-ui-polish/ y /i18n-privacy/: planes y verdicts de los workflows (evidencia Kiro).

---

## 11. ELEGIBILIDAD HACKATHON (estado)

- .kiro en la raiz, NO en .gitignore: OK en ambos repos (steering, specs, hooks).
- Licencia MIT (OSI) versionada en ambos: OK. Verificar que GitHub la muestre en "About" al hacer publico.
- Repos publicos al submission: PENDIENTE (3 dic).
- Video <3 min en YouTube publico: PENDIENTE (grabar con 2 telefonos fisicos).
- Write-up de uso de Kiro: OK (KIRO.md).
- Materiales en ingles (o traduccion): OK (bilingue).
- Proyecto nuevo post 30 oct 2026: OK.
- Categoria: Resurrection + bonus Best Kiro Crew App. (Dos repos separados = OK, no es Skeleton Crew.)

---

## 12. PENDIENTES DEL USUARIO (no codigo)

- Guion del video: REESCRITO el 10 nov (`docs/entrega/video-script.md`). Falta reescribir la descripcion de Devpost y el blog: si dicen
  "CSS chirp" o "SNR negativo" estan mal; ahora es OOK + Barker-13 + CRC-16 y no hay alcance medido en concreto.

- Grabar el video (2 telefonos + cisterna/concreto real).
- Publicar post Social Blitz (#KiroweenHackathon26) y articulo de blog DURANTE el periodo de submission.
- Llenar formulario de Devpost.
- Hacer publicos ambos repos el 3 dic.
- Solicitar los 4000 creditos Kiro ANTES del 1 dic 2026.

---

## 13. ARCHIVOS CLAVE

App DSP: core/acoustic/SeismicFrame.kt (trama + CRC-16), BarkerCode.kt, LraTransmitter.kt
(OOK, reloj absoluto, log de resonancia), core/seismic/OokFrameReceiver.kt (receptor unico),
SeismicReceiver.kt, StaLtaDetector.kt, SeismicChannelSimulator.kt, PipelineSimulator.kt,
Tests: app/src/test/.../PipelineSweepTest.kt, TriagePacketTest.kt, core/triage/TriageEngine.kt (isSpeaking, triageSession, 2.0g), TriageDecoder.kt.
Servicios: service/BansheeBeaconService.kt (shutdown idempotente), BansheeMessagingService.kt.
UI: ui/onboarding, beacon (BeaconViewModel), rescuer, simulation, splash, components, theme.
Backend: functions/src/usgs/usgsPoller.ts, simulateEarthquake.ts, fcm/alertDispatcher.ts,
deviceRegistry.ts, geo/geoIntersect.ts, model/types.ts.
Config Kiro: .kiro/steering/project.md (incluye principio no-MVP y arquitectura auth),
.kiro/hooks/dsp-physics-check.json, .kiro/specs/banshee-core.md.

---

## 14. ACTUALIZACION 10 NOV 2026 (verificada hoy; lo anterior de §6/§8 sobre versiones instaladas ya no aplica)

Cada dato de este bloque sale de un comando o archivo; el detalle esta en `docs/evidencia/2026-11-10-mediciones.md`.
Auditoria de datos genericos: `docs/auditoria-datos-genericos.md` (aplica §0).

ESTADO
- Rama `main` (PR #23 fusionado el 10 nov, merge `d9665f3`; `feat/ook-pivot` ya esta dentro). v0.3.0 (versionCode 3) instalada en NOTE 60 (Android 15) y Realme RMX2195 (Android 11).
- Pantalla de inicio opcion A con el cartel real de la imagen, niebla en todas las pantallas, unica animacion: ondas del telefono.
- `TapDetector` (Kotlin puro) con piso de golpe `TAP_MIN_DYNAMIC_MS2 = 0.25` m/s2 (antes 2.0).
- `BansheeRescuerService` EXISTE (estaba declarado en el manifiesto y nunca se habia escrito): servicio en primer plano + WakeLock
  del modo rescatista. Su notificacion es generica y NO lleva triaje, prioridad ni ubicacion (decision de consentimiento: el estado de
  salud solo debe verlo quien tenga cuenta de rescatista). `SeismicReceiver.isListening` es la unica fuente de verdad de la escucha.
- `lintDebug`: 0 errores (antes 2: `MissingClass` de este servicio y una llamada API 34 protegida con API 31). Pruebas unitarias: 65, 0 fallos, en `8a6c39d` (testDebugUnitTest, 10 nov).

MEDIDO HOY
- Sensores: NOTE 60 = `acc_mir3da` MiraMems, resolucion 0.00957 m/s2, +-8 g; Realme = `KX120` Kionix, 0.00239 m/s2, +-8 g.
- `minDelay`: BANSHEE ve 4000 us en el NOTE 60 (tiene `HIGH_SAMPLING_RATE_SENSORS`); una app sin el permiso ve 5000 us. Lo de
  "minDelay 5000 us (= 200 Hz exactos)" de §8 era la vista sin el permiso. La cadencia real con la escucha activa: 5.005 ms (NOTE 60).
- El acelerometro es compartido: otra app (`com.facebook.stella`) mantiene una conexion a 30 ms. Sin BANSHEE conectado el sensor
  entrega a 20 ms; conectado, el hardware elige 5 ms.
- Ruido en reposo del NOTE 60 (60 s, 12 015 muestras): `dynamic` mediana 0.0071, p99 0.0490, maximo 0.0541 m/s2; 0 muestras >= 0.25.
- Motor del NOTE 60: `dumpsys vibrator_manager` reporta capacidades `[ON_CALLBACK]` y resonancia `NaN`. Su frecuencia real SIGUE
  SIN MEDIRSE.
- Pantalla apagada: sin el servicio el receptor se corto 35 s despues (hueco de 87.1 s, Realme); con el servicio, hueco maximo 2.0 s.

PENDIENTE DE MEDIR (no hay dato; no se inventa)
- Golpes reales: `REARM_SAMPLES`, `RECENT_SAMPLES` y los parametros STA/LTA de `TapDetector` no tienen medida. Falta ademas un registro
  de muestras crudas en la app (docs/investigacion-vibracion.md, §9 paso 8).
- Frecuencia, Q, amplitud y tiempo de caida del motor de cada telefono (§9 pasos 2 y 6).
- Latencia del vibrador (una sola observacion, registro perdido) y ruido en reposo limpio del KX120 del Realme.
- Falsos golpes en campo con el piso de 0.25.

SEGURIDAD/CONSENTIMIENTO (hallazgo, sin cambiar)
- `firestore.rules` de BANSHEE-OPS deja leer `detected_victims` (con prioridad y respuestas de triaje) a cualquier usuario autenticado,
  y la autenticacion es anonima: cualquier instalacion de la app puede leer el estado de salud de las victimas. Esto contradice el
  plan de cuentas aparte para rescatistas. El modo rescatista hoy no exige ninguna cuenta.
- DECISION DEL DUEÑO (10 nov, noche): NO aprobar el plan de cuentas; dejar todo como esta para la entrega del hackathon. El plan queda en
  `docs/plan-cuentas-rescatista-y-reglas.md` como hoja de ruta ("Que sigue"), junto con la idea de un dispositivo prototipo dedicado
  (`docs/entrega/whats-next.md`). No se cambio codigo ni se desplego nada. Sigue sin saberse que es "la carpeta de secretos" (no existe una
  con ese nombre en los repos; lo mas parecido es Secret Manager).
- ENTREGA: README (EN/ES), guion del video, lista de entrega y "Que sigue" estan en `docs/entrega/` y en los README (10 nov). Bloqueos
  antes de hacer publicos los repos: token demo en el historial (S3), `main` desactualizado, APK sin publicar. Ver `docs/entrega/checklist.md`.

INTEGRACION (10 nov, tarde; cada dato sale de gh, git o gcloud)
- BANSHEE: PR #23 fusionado en `main` (merge `d9665f3`) despues de correr `testDebugUnitTest` sobre `8a6c39d`: 65 pruebas,
  0 fallos. El arbol de `main` es identico al de `8a6c39d`.
- BANSHEE-OPS: PR #11 fusionado en `main` (merge `4cebf65`) despues de `tsc --noEmit` sin errores y `npm run test:rules` sobre
  `60841cf`: 29 pruebas, 0 fallos, en el emulador de Firestore. El emulador exige JDK 21 y aqui JAVA_HOME es JDK 17: para esa
  corrida usar `C:\Users\ferna\.gradle\jdks\eclipse_adoptium-21-amd64-windows.2`.
- NADA DESPLEGADO. Produccion sigue con funciones y reglas del 7 nov. Para desplegar `main` primero tiene que existir el secreto
  BANSHEE_DEMO_TOKEN con un valor nuevo (el viejo esta en el historial, issue S3, #4). Decision pendiente del dueño.
- Siguen abiertos los issues de la app (#4 a #21) y del backend (#2 a #10). Los marcados `arreglado-en-rama` ya estan en `main`;
  varios piden verificarse en el telefono antes de cerrarse (§0).

---

## 15. UPDATE 11 NOV 2026 - Goertzel-Reinsch JVM test (task 1 of 5)

- Branch `test/goertzel-reinsch-jvm` from `origin/main`, one PR, not merged. Detail in `.kiro/KIRO_JOURNAL.md`.
- New `core/seismic/Goertzel.kt` (classic + Reinsch, float64/float32, guard: eps must be in [0, 4]) and
  `app/src/test/java/com/banshee/android/dsp/GoertzelReinschTest.kt`: 4 tests, 0 failures. Figures match
  `docs/investigacion-vibracion.md` §10.2. Receiver unchanged.
- Local `main` has 5 docs commits not on `origin/main` (aae60d6..391de3f: KIRO.md, README, docs/entrega).
  They are NOT in this branch.
- Next tasks (owner's order): 2) hook `dsp-physics-check` also runs GoertzelReinschTest on core/seismic or
  core/acoustic changes; 3) Goertzel bank detector behind a flag in OokFrameReceiver, real BER vs energy
  detector in PipelineSweepTest's sweep, written to §10.3; 4) apply §10.4 wording to the materials;
  5) audit that nothing claims BANSHEE "uses stochastic resonance".

---

## 16. UPDATE 11 NOV 2026 - guardrail hook runs GoertzelReinschTest (task 2 of 5)

- PR #24 (Goertzel-Reinsch JVM test) is merged in `main`. Task 2 is on branch `chore/hook-goertzel-test`, one PR, not merged.
- `.kiro/hooks/dsp-physics-check.json` now has 2 hooks. The first (5 physics checks, agent action) is unchanged. The second is a
  `command` hook on `PostFileSave` for `.kt`/`.java` under `core/seismic` or `core/acoustic` that runs
  `.\gradlew.bat testDebugUnitTest --tests "com.banshee.android.dsp.GoertzelReinschTest" --no-configuration-cache` (timeout 600 s).
- That exact command was run: BUILD SUCCESSFUL, 4 tests, 0 failures.
- NOT verified: a real save in Kiro IDE/CLI firing the hook, the shell Kiro uses on Windows, whether hand-made saves fire
  `PostFileSave`. Details in `.kiro/KIRO_JOURNAL.md`.
- Next: task 3 (Goertzel bank behind a flag in OokFrameReceiver, real BER vs energy detector, written to §10.3), then 4 and 5.

---

## 17. UPDATE 12 NOV 2026 - Goertzel bank vs energy detector, measured in the simulator (task 3 of 5)

- Branch `study/goertzel-bank-vs-energy`, one PR, not merged. Cut from `origin/main` (`a080acf`); PR #25 (hook) was still open.
- `OokFrameReceiver(useGoertzel = false)` is the default and unchanged (`PipelineSweepTest` output byte-identical to the
  pre-change one). `useGoertzel = true` replaces the per-slot energy by a 19-bin Goertzel-bank maximum (5 to 95 Hz);
  synchronisation stays on energy. Nothing in the app sets the flag.
- Result, simulator only: no measurable threshold gain (<= 0.1 dB at 50 % and 90 % exact packets; ideal bound was 0.8 dB).
  Synchronisation sets the threshold. After sync the energy receiver loses 15 of 2974 frames (0.5 %), the bank 1. 0 undetected errors in both variants. Details: `docs/investigacion-vibracion.md` §10.3,
  `docs/evidencia/2026-11-12-goertzel-vs-energy-*.txt`.
- Full unit suite: 74 tests, 0 failures. The energy detector remains the default.
- Next: task 4 (apply §10.4 wording to materials), task 5 (audit "stochastic resonance"). Open question for the owner: whether a
  Goertzel-based or matched-filter synchroniser is worth a separate study, since sync is the measured bottleneck.

---

## 18. UPDATE 12 NOV 2026 - honesty audit of the materials (task 4 of 5)

- Branch `docs/honesty-audit-materials`, one PR, not merged. Cut from `origin/main` (`ec2f065`; PRs #24 and #25 merged, #26 open).
- Privacy text now states the truth: any installation with an anonymous session can read the whole victim map (priority, answers, location,
  status) and advance rescue status, there are no rescuer accounts, and nothing deletes records automatically. Changed in
  `PRIVACY.md`, `PRIVACY.es.md` and the in-app `privacy_body` (EN and ES). Verified against `BANSHEE-OPS/firestore.rules` on `main`.
- Rescuer accounts and the dedicated unit stay "what's next" only. README, README.es, whats-next and KIRO.md already complied.
- Open for the owner: TTS says "Help is on the way" / "Rescuers alerted"; "Device protected" wording; README heading "Why it works where
  others fail"; stale blocker 2 in `docs/entrega/checklist.md`. Details in `.kiro/KIRO_JOURNAL.md`.
- Not in the repo, not audited: Devpost description, blog, Social Blitz post, video.
- Next: task 5 (audit that nothing claims BANSHEE "uses stochastic resonance").

---

## 19. UPDATE 12 NOV 2026 - stochastic-resonance audit (task 5 of 5)

- Branch `docs/stochastic-resonance-audit`, stacked on `study/goertzel-bank-vs-energy` (PR #26 still open), one PR, not merged. Retarget to `main`
  after #26 merges.
- No file claims BANSHEE uses stochastic resonance; it is only "evaluated, not applicable" (`KIRO.md`, `docs/investigacion-vibracion.md` §10). No
  file says Goertzel or Goertzel-Reinsch fixes the lost signal.
- `KIRO.md`: "None of them is in the receiver yet." replaced by an exact sentence (bank behind an off-by-default flag, energy detector active,
  no measurable threshold gain).
- All five planned tasks have a PR: #24, #25 and #27 merged, #26 and this one open.

---

## 20. UPDATE 12 NOV 2026 - UI strings that overpromised (extra task)

- Branch `fix/ui-overpromise-strings`, one PR, not merged. Cut from `origin/main` (`7ea38b5`; #26 merged).
- The spoken triage result no longer says "help is on the way" or "rescuers alerted"; it says the beacon is active. Onboarding says "Alerts enabled" /
  "Enable alerts" instead of "protection" (registration = alerts only).
- Still open: `triage_announce_black` says "Transmitting location" but the beacon sends priority only; "Protect your device" and `consent_body` still say
  protection; spec line in `.kiro/specs/banshee-core.md`; mock-ups in `docs/diseno/`. Listed in `.kiro/KIRO_JOURNAL.md`.
- Build: `testDebugUnitTest` 74 tests, 0 failures; `assembleDebug` BUILD SUCCESSFUL.

---

## 21. UPDATE 12 NOV 2026 - "For judges" section in the READMEs (extra task)

- Branch `docs/readme-for-judges`, one PR, not merged. Cut from `origin/main` (`c9ee118`; PRs #24 to #29 all merged).
- `README.md` and `README.es.md` have a new section after "What is BANSHEE?" (8 points, same in both). It links to the Releases page; **no Release exists
  yet**, so publish the debug APK there before making the repos public (checklist row 5).
- Backend availability is worded as planned, not guaranteed (billing and budget alerts unverified).
