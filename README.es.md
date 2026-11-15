# BANSHEE 🔊📡

> 🌐 English: [README.md](README.md) · Privacidad: [PRIVACY.es.md](PRIVACY.es.md) · Hecho con Kiro: [KIRO.md](KIRO.md)

> **Resurrection Category — Kiroween 2026**
>
> Reviviendo los módems acústicos de los años 70 para salvar vidas bajo escombros.

---

## ¿Qué es BANSHEE?

BANSHEE transforma smartphones Android comerciales en **transcetores sísmicos interactivos** para rescate en desastres. Cuando un edificio colapsa, las víctimas quedan incomunicadas en segundos. BANSHEE resuelve el problema desde la física: convierte el **vibrador LRA** en una bocina sísmica de baja frecuencia que transmite a través de la estructura de escombros.

Versión 0.3.0 · Android (Kotlin, Jetpack Compose) · backend en la nube en un segundo repositorio: [BANSHEE-OPS](https://github.com/aaronperez212511-cloud/BANSHEE-OPS).

## Para los jueces: cómo probarla

1. **Camino más rápido (recomendado): el APK de depuración ya compilado.** Está adjunto a un release en la [página de Releases](https://github.com/aaronperez212511-cloud/BANSHEE/releases) de este repositorio. Descárgalo e instálalo en un teléfono Android.
2. **Requisitos.** Android 8.0 (API 26) o más nuevo. Permite "instalar desde orígenes desconocidos" a la app con la que abras el archivo.
3. **Sin cuenta ni credenciales.** La app entra de forma anónima.
4. **Con un solo teléfono puedes probar:**
   - La pantalla del simulador DSP ("Modo simulación DSP" en la pantalla de inicio). Funciona sin conexión y no necesita backend.
   - El flujo de triaje de la víctima (modo baliza). El teléfono pregunta por voz y respondes golpeándolo: un golpe es sí, dos golpes son no.
5. **El enlace completo a través de una estructura necesita dos teléfonos:** uno como baliza (víctima) y otro como rescatista, ambos en contacto con la misma superficie dura. Hasta ahora solo una autoprueba con un teléfono ha decodificado tramas. El enlace con dos teléfonos y cualquier alcance a través de una superficie aún no están medidos; ver [Estado: qué está verificado y qué no](#estado-qué-está-verificado-y-qué-no).
6. **No dispares el sismo de demostración salvo con tus propios teléfonos de prueba.** La alerta demo llega a todos los dispositivos activos de la zona afectada.
7. **Backend.** El backend en la nube ([BANSHEE-OPS](https://github.com/aaronperez212511-cloud/BANSHEE-OPS)) está previsto que siga desplegado hasta el 29 ene 2027, la fecha hasta la que las reglas del concurso exigen que el proyecto siga disponible.
8. **Compilar desde el código** necesita tu propia configuración de Firebase (`app/google-services.json`, que no está en el repositorio); ver [Compilar y ejecutar](#compilar-y-ejecutar). Prefiere el APK ya compilado.

## La Resurrección

| Tecnología resucitada | Origen | Uso en BANSHEE |
|----------------------|--------|----------------|
| Módems acústicos FSK | 1970s | Principio base: datos via ondas mecánicas |
| Modulación OOK (encendido/apagado) | Telégrafo, 1840s | Datos como presencia/ausencia de vibración del LRA |
| Código Barker | Radar militar 1950s | Sincronización de paquetes en ruido sísmico |
| Codificación Manchester | 1949 (memoria de tambor de la Manchester Mark 1) | Cada bit es vibra+silencio o silencio+vibra: los datos nunca imitan al preámbulo |
| Detección de errores CRC | 1961 (W. W. Peterson) | Un paquete mal leído se descarta, nunca se muestra como triaje real |

## Por qué funciona donde otros fallan

Un altavoz convencional pierde **99.9% de su energía** al intentar penetrar concreto (Z_aire = 415 Rayls vs Z_concreto = 8×10⁶ Rayls). BANSHEE usa el **LRA** del smartphone a 150–250 Hz con acoplamiento estructural directo — sin pasar por el aire.

Un diseño anterior usaba un chirp (CSS) de 100→250 Hz y lo descartamos: el LRA no puede barrer frecuencia con la API de Android en teléfonos comunes, y un acelerómetro que muestrea a 200 Hz solo ve hasta 100 Hz (Nyquist), así que la vibración de 150–250 Hz llega aliasada; por eso BANSHEE ahora transmite encendido/apagado (vibra o silencio) y el receptor mide energía, que sobrevive al aliasing salvo si el LRA resuena a ~5 Hz de 200 Hz (el alias cae cerca de 0 Hz y lo borra el filtro pasa-altos; revisa `LRA: resonancia=` en Logcat).

## Arquitectura

```
BANSHEE-OPS Backend
    ↓ USGS GeoJSON feed (M≥4.5, cada 1 min)
    ↓ FCM Data Message priority=HIGH
    ↓
BANSHEE App (ForegroundService + WakeLock 72h)
    ↓ TTS árbol de triaje + detección de golpes físicos
    ↓ LRA: Barker-13 + OOK en la resonancia del LRA + payload Manchester + CRC-16
    ↓ ~~~ ondas sísmicas en estructura ~~~
    ↓ Acelerómetro MEMS como geófono de contacto
    ↓ Detector de energía + sincronía Barker-13 + comparación de mitades Manchester + verificación CRC-16
    ↓ Decode → estado de triaje de la víctima
```

Una trama es Barker-13 + 3 bytes + CRC-16 en Manchester: 93 símbolos × 250 ms = 23.25 s. La baliza la repite cada 30 s.

## Interfaz sin visibilidad

> 🔊 "¿Puedes escucharme? Golpea el teléfono UNA vez para SÍ, DOS veces para NO."

Sin pantalla. Sin visión. Sin red. Un golpe en el suelo es suficiente.

## Estado: qué está verificado y qué no

Separamos lo medido de lo estimado. Nada de lo siguiente es una suposición presentada como resultado.

| Área | Estado | Evidencia |
|------|--------|-----------|
| Trama, receptor y decodificación de triaje | **Verificado** con pruebas unitarias en JVM (65 pasaron el 10 nov 2026) | `app/src/test` |
| Motor de vibración → acelerómetro → CRC-16 válido | **Verificado en un teléfono** (autoprueba: el mismo teléfono transmite y escucha). 10 de 11 tramas decodificadas con CRC válido | NOTE 60 |
| Escucha con la pantalla apagada | **Medido**: hueco más largo de 2.0 s con el servicio en primer plano, 87.1 s sin él | [`docs/evidencia/2026-11-10-mediciones.md`](docs/evidencia/2026-11-10-mediciones.md) |
| Pipeline en la nube (consulta USGS cada minuto → aviso FCM) | **En producción** en Cloud Functions | BANSHEE-OPS |
| Un teléfono transmite y otro recibe a través de una superficie | **Aún sin medir** | Plan: [`docs/investigacion-vibracion.md`](docs/investigacion-vibracion.md) §9 |
| Alcance a través de concreto | **Sin medir.** La estimación para una losa de 10–20 cm con el hardware de hoy es de unos 0 m | Mismo documento, §6 |

En el simulador de canal, la madera llega a los 6 m probados (modelo no calibrado con concreto real). No afirmamos ningún alcance a través de concreto.

Cada número de este repositorio es medido (con su registro en `docs/evidencia/`), calculado (con su fuente) o está rotulado *diseño, no medido*. La auditoría está en [`docs/auditoria-datos-genericos.md`](docs/auditoria-datos-genericos.md).

## Qué sigue

BANSHEE es un prototipo. Los siguientes pasos, del más al menos diseñado:

1. **Medirlo de verdad.** Dos teléfonos, luego madera, luego una losa de 10 cm, luego 15–20 cm. Éxito: 3 de 3 tramas con CRC válido en cada superficie ([plan](docs/investigacion-vibracion.md)).
2. **App de rescatista con cuentas propias.** Hoy todos los teléfonos entran de forma anónima y cualquier instalación con sesión puede leer el mapa compartido de víctimas. La siguiente versión da al rescatista un inicio de sesión aparte, deja que solo las cuentas de rescatista aprobadas lean y actualicen el mapa, y guarda el detalle de salud en un documento privado. Las víctimas siguen anónimas. Diseño: [`docs/plan-cuentas-rescatista-y-reglas.md`](docs/plan-cuentas-rescatista-y-reglas.md).
3. **Un dispositivo prototipo dedicado**, hecho con lo que BANSHEE ya probó: el mismo formato de trama, con un actuador más fuerte y un sensor de menor ruido muestreado lo bastante rápido para no aliasar la portadora, para detectar una baliza antes y desde más lejos. **No está construido.** Detalles y límites: [`docs/entrega/whats-next.md`](docs/entrega/whats-next.md).

## Compilar y ejecutar

Necesitas Android Studio (o el SDK de Android y un JDK) y, para la prueba física, dos teléfonos Android (minSdk 26) con motor de vibración y acelerómetro.

`app/google-services.json` **no** está en el repositorio (está en `.gitignore`), y la compilación lo necesita porque se aplica el plugin de servicios de Google. Antes de compilar:

1. Crea un proyecto de Firebase y registra el paquete `com.banshee.android`.
2. Activa el inicio de sesión anónimo en Authentication.
3. Descarga `google-services.json` y ponlo en `app/`.
4. Despliega el backend de [BANSHEE-OPS](https://github.com/aaronperez212511-cloud/BANSHEE-OPS) (`firebase deploy`).

Después:

```
.\gradlew.bat testDebugUnitTest --no-configuration-cache
.\gradlew.bat assembleDebug --no-configuration-cache
```

El APK queda en `app/build/outputs/apk/debug/app-debug.apk`. La pantalla del simulador DSP funciona sin conexión al backend.

## Stack

- **Android:** Kotlin + Jetpack Compose + Hilt · minSdk 26
- **DSP:** SeismicFrame, BarkerCode, LraTransmitter, OokFrameReceiver, SeismicReceiver
- **Backend:** Firebase Cloud Functions + Firestore + FCM + Authentication anónima

## Privacidad

BANSHEE recopila solo los datos mínimos necesarios para coordinar un rescate. Consulta la [Política de Privacidad](PRIVACY.es.md) completa.

## Licencia

MIT License — Copyright (c) 2026 Aaron Perez
