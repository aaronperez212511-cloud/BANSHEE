# What's next for BANSHEE

> Answer for the Devpost question "What's next?". English first, Spanish below.
> Status: roadmap. Nothing in this file is built unless it says so.

## Where BANSHEE is today

A working Android prototype (v0.3.0) that sends a 3-byte triage packet with the phone's vibration motor and reads it with the accelerometer of another phone, with a CRC-16 that discards misread packets. What is measured and what is not is listed in the [README](../../README.md#status-what-is-verified-and-what-is-not).

The honest limit: with today's phone hardware, the estimated signal through a 10–20 cm concrete slab is below what the receiver needs ([`docs/investigacion-vibracion.md`](../investigacion-vibracion.md) §6). The two next steps below answer that limit.

## 1. Rescuer app with its own accounts

**Today.** Rescuer mode is a screen inside the same APK. It needs no account. Every phone signs in anonymously, and any signed-in install can read the shared victim map.

**Next.**

- Rescuers sign in with a separate account. Victims stay anonymous.
- An approved rescuer account carries a marker (a custom claim). Firestore rules let only accounts with that marker read, report and update victims.
- The health detail moves to a private document that only rescuers can read, because Firestore rules cannot hide one field inside a document ([source](https://firebase.google.com/docs/firestore/security/rules-fields)).
- The privacy policy is brought in line with what the rules do, including how long data is kept.

The full design, with the decisions still open, is in [`docs/plan-cuentas-rescatista-y-reglas.md`](../plan-cuentas-rescatista-y-reglas.md). It is a design only. It was not approved for this submission, so the prototype keeps anonymous access.

## 2. A dedicated prototype unit

**Idea.** Build a small unit around what BANSHEE already proved (the frame format, the Barker-13 sync, the CRC-16) but with hardware chosen for the job instead of whatever sits inside a phone, so it can detect a beacon sooner and from farther away.

**Why it should help.** The research document estimates, for a 15 cm slab with the phone in contact, a signal of −17.9 dB (1 N force, 150 µg/√Hz sensor noise) or −5.4 dB (1.7 N, 60 µg/√Hz), against about +5 to +8 dB that the current receiver needs. Each lever below is arithmetic from that model, not a measurement:

| Lever | Effect | Basis |
|---|---|---|
| Doubling the actuator force | +6 dB (amplitude doubles) | 20·log10(2) |
| Halving the sensor noise density | +6 dB | same |
| Doubling the symbol duration | +3 dB | `docs/investigacion-vibracion.md` §10.3 |
| Sampling at 400–500 Hz or more | The 150–250 Hz carrier stops aliasing | §8, point 7. The permission is already declared in the app |

**What "at once" means.** One frame lasts 23.25 s (93 symbols × 250 ms). A dedicated unit that listens all the time would detect the first valid frame, not an instant signal.

**Limits.** The unit is **not built**. It is **not part of this submission**. No range figure is promised. Its targets come from the measurement plan (§9 of the research document), and the success rule stays the same: 3 of 3 frames with a valid CRC on each surface.

## 3. The measurement campaign

Before any hardware, run the plan in §9 of the research document: a phone pair on wood, then 10 cm, then 15–20 cm of concrete, then lateral distance. The results replace the "design, not measured" labels in the simulator and decide whether the dedicated unit (section 2) is needed.

---

# Qué sigue para BANSHEE

> Respuesta para la pregunta de Devpost "¿Qué sigue?".
> Estado: hoja de ruta. Nada de este archivo está construido salvo que lo diga.

## Dónde está BANSHEE hoy

Un prototipo Android funcional (v0.3.0) que envía un paquete de triaje de 3 bytes con el motor de vibración del teléfono y lo lee con el acelerómetro de otro teléfono, con un CRC-16 que descarta los paquetes mal leídos. Lo medido y lo no medido está en el [README](../../README.es.md#estado-qué-está-verificado-y-qué-no).

El límite honesto: con el hardware de los teléfonos de hoy, la señal estimada a través de una losa de concreto de 10–20 cm queda por debajo de lo que pide el receptor ([`docs/investigacion-vibracion.md`](../investigacion-vibracion.md) §6). Los dos pasos siguientes responden a ese límite.

## 1. App de rescatista con cuentas propias

**Hoy.** El modo rescatista es una pantalla dentro de la misma APK. No pide cuenta. Todos los teléfonos entran de forma anónima, y cualquier instalación con sesión puede leer el mapa compartido de víctimas.

**Siguiente.**

- Los rescatistas entran con una cuenta aparte. Las víctimas siguen anónimas.
- Una cuenta de rescatista aprobada lleva una marca (un custom claim). Las reglas de Firestore dejan leer, reportar y actualizar víctimas solo a las cuentas con esa marca.
- El detalle de salud pasa a un documento privado que solo leen los rescatistas, porque las reglas de Firestore no pueden ocultar un campo dentro de un documento ([fuente](https://firebase.google.com/docs/firestore/security/rules-fields)).
- La política de privacidad se ajusta a lo que hacen las reglas, incluido cuánto tiempo se guardan los datos.

El diseño completo, con las decisiones aún abiertas, está en [`docs/plan-cuentas-rescatista-y-reglas.md`](../plan-cuentas-rescatista-y-reglas.md). Es solo diseño. No se aprobó para esta entrega, así que el prototipo conserva el acceso anónimo.

## 2. Un dispositivo prototipo dedicado

**Idea.** Construir una unidad pequeña alrededor de lo que BANSHEE ya probó (el formato de trama, la sincronía Barker-13, el CRC-16) pero con hardware elegido para la tarea y no lo que trae un teléfono por dentro, para detectar una baliza antes y desde más lejos.

**Por qué debería ayudar.** El documento de investigación estima, para una losa de 15 cm con el teléfono en contacto, una señal de −17.9 dB (1 N de fuerza, sensor de 150 µg/√Hz) o −5.4 dB (1.7 N, 60 µg/√Hz), frente a unos +5 a +8 dB que pide el receptor actual. Cada palanca es aritmética de ese modelo, no una medición:

| Palanca | Efecto | Base |
|---|---|---|
| Duplicar la fuerza del actuador | +6 dB (la amplitud se duplica) | 20·log10(2) |
| Reducir a la mitad el ruido del sensor | +6 dB | igual |
| Duplicar la duración del símbolo | +3 dB | `docs/investigacion-vibracion.md` §10.3 |
| Muestrear a 400–500 Hz o más | La portadora de 150–250 Hz deja de aliasarse | §8, punto 7. El permiso ya está declarado en la app |

**Qué significa "de inmediato".** Una trama dura 23.25 s (93 símbolos × 250 ms). Una unidad dedicada que escuche todo el tiempo detectaría la primera trama válida, no una señal instantánea.

**Límites.** La unidad **no está construida**. **No es parte de esta entrega.** No se promete ningún alcance. Sus metas salen del plan de medición (§9 del documento de investigación), y la regla de éxito no cambia: 3 de 3 tramas con CRC válido en cada superficie.

## 3. La campaña de medición

Antes de cualquier hardware, correr el plan del §9 del documento de investigación: un par de teléfonos sobre madera, luego 10 cm, luego 15–20 cm de concreto, luego distancia lateral. Los resultados reemplazan las etiquetas "diseño, no medido" del simulador y deciden si hace falta la unidad dedicada (sección 2).
