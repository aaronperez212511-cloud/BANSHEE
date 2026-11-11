# Plan: cuentas de rescatista y reglas de Firestore

**Estado:** solo plan, 10 nov 2026. **No aprobado para la entrega del hackathon.** El dueño decidió dejar todo como está. Se conserva como hoja de ruta ("Qué sigue", [`entrega/whats-next.md`](entrega/whats-next.md)). No se cambió código y no se desplegó nada.

**Repos y ramas:** BANSHEE `feat/ook-pivot` ([PR #23](https://github.com/aaronperez212511-cloud/BANSHEE/pull/23)) y BANSHEE-OPS `fix/demo-token-secret` ([PR #11](https://github.com/aaronperez212511-cloud/BANSHEE-OPS/pull/11)). Una rama y un PR por repo. El merge a `main` lo hace el dueño. Hoy BANSHEE-OPS está parado en `main`; el trabajo de este plan va en `fix/demo-token-secret`.

**Regla del proyecto:** nada genérico ni supuesto, y toda corrección se prueba con evidencia real (`.kiro/steering/project.md`). Cada hecho de este plan trae su fuente. Lo que no pude verificar está en la sección 3.

## 1. Qué se quiere

El estado de salud de una persona no se puede mostrar sin su consentimiento. Por eso el rescatista tiene una cuenta aparte y solo esas cuentas ven la salud. Después el dato va a "la carpeta de secretos" (palabras del dueño, 10 nov).

El issue [S1 (#2)](https://github.com/aaronperez212511-cloud/BANSHEE-OPS/issues/2) propone una marca `rescuer == true` en el token de la cuenta, para leer, crear y actualizar. Deja abierto cómo se da esa marca. Este plan lo resuelve en D3.

## 2. Estado verificado

| # | Hecho | Fuente |
|---|---|---|
| 1 | Las reglas dejan leer `detected_victims` a cualquier sesión, anónima incluida. Eso incluye la prioridad y las respuestas de triaje. | Issue S1 (línea 38 en `main`); `firestore.rules:83` en la rama del PR #11 |
| 2 | Cualquier sesión puede avanzar el estado de una víctima. Las reglas solo validan el orden LOCATED → RESCUING → RESCUED. | `firestore.rules:97` y su comentario (rama del PR #11) |
| 3 | La app solo usa sesión anónima. El botón del modo rescatista no pide cuenta. | `DeviceRegistrationRepository.kt:45`; `BansheeNavHost.kt:73` y `:120` |
| 4 | La víctima no sube nada a Firestore. Lo sube el teléfono del rescatista: `location` es el GPS del rescatista y `reportedBy` es su uid. | `VictimSyncRepository.kt:54` y `:82` |
| 5 | La app del PR #23 ya manda `reportedBy`. | Commit `96376ed`, ancestro de `HEAD` |
| 6 | Se suben 8 campos de prioridad o salud. El modelo del mapa trae 4: `priority`, `priorityCode`, `conscious` y `stoppedResponding`. Ninguna pantalla muestra `breathing`, `chestPain`, `canMove` ni `othersNearby`, y el modelo del mapa no los trae. | Se escriben en `VictimSyncRepository.kt:53-77` y se leen en `:121-127`. `git grep` de los 4 nombres: solo se suben (`:65-68`); `TriageDecoder.kt:139` usa `breathing` para revisar coherencia en el teléfono |
| 7 | La política dice "rescatistas autorizados" y que los datos "se eliminan después". Ninguna regla ni función borra: `delete` es `false` y `functions/src` no tiene código de borrado. | `PRIVACY.es.md:30-31`; `firestore.rules:101`; `git grep` de `.delete(`, `ttl` y `expire` en `functions/src` (solo aparece el TTL de 60 s del mensaje FCM, `alertDispatcher.ts:68`) |
| 8 | `onNewToken` actualiza el token si hay cualquier sesión (`isRegistered()`). La función `updateDeviceToken` hace `update()` sobre `devices/{uid}`. | `BansheeMessagingService.kt:64`; `DeviceRegistrationRepository.kt:126`; `deviceRegistry.ts:116` |
| 9 | No existe ninguna marca (claim) ni script de administración. `scripts/` y `docs/` de BANSHEE-OPS están vacías. | Revisión de carpetas y `git grep` |
| 10 | Hay 29 pruebas de reglas en 3 grupos (crear, avanzar estado, devices). Ninguna usa marcas. | `rules-tests/firestore.rules.test.js` |
| 11 | Secret Manager solo guarda el token demo `BANSHEE_DEMO_TOKEN`. | `simulateEarthquake.ts:27` (rama del PR #11) |
| 12 | `FirebaseFirestore` solo lo usa `VictimSyncRepository`. `FirebaseAuth` lo usan `DeviceRegistrationRepository` (identidad del dispositivo) y `VictimSyncRepository` (`reportedBy`). | `git grep` en `app/src/main/java` |
| 13 | Hay Node v26.4.0 y Java 17. El comando `firebase` existe, pero PowerShell bloquea su archivo `.ps1`: se usa `npm run` o `cmd`. | Comandos del 10 nov |

## 3. Lo que no verifiqué

- Qué reglas y funciones están desplegadas hoy en `banshee-ops-514005`. Solo leí el código de los repos.
- Qué documentos hay hoy en `detected_victims`. El hallazgo H9 de `docs/auditoria-datos-genericos.md` sigue abierto.
- Si el proveedor Correo/Contraseña está activo en Authentication.
- Si una segunda app de Firebase (Auth y Firestore) funciona en los dos teléfonos junto a la sesión anónima. Es la fase 0.
- Qué es "la carpeta de secretos". No hay carpeta, colección ni archivo con ese nombre en los dos repos. Busqué `secret` y `secreto` en el contenido, y `secret`, `secreto`, `private`, `privad`, `credential` y `keys` en los nombres de carpeta. Lo más parecido es Secret Manager (fila 11).

## 4. Decisiones del dueño, con recomendación

| # | Decisión | Opciones | Recomiendo | Motivo |
|---|---|---|---|---|
| D1 | Quién ve el mapa de víctimas (S1) | Solo rescatistas aprobados. O cualquiera con sesión ve la ubicación sin la salud. | Solo rescatistas | La ubicación de una persona atrapada también es sensible. Las reglas leen documentos enteros, no campos [3]. Ver "solo ubicación" obliga a separar documentos. |
| D2 | Cómo entra el rescatista | Correo y contraseña. Teléfono con SMS. Código de invitación con token propio. | Correo y contraseña | Ya existe en Firebase Auth, no suma librerías y se sabe de quién es la cuenta. Pide activar el proveedor en la consola. |
| D3 | Cómo se da la marca (lo que S1 dejó abierto) | Script del dueño. Código de invitación de un solo uso. Solicitud y aprobación. | Script del dueño | Es lo más pequeño y no abre un punto de entrada público. Las reglas no cambian si luego se pasa a código o a solicitud, porque solo miran la marca. |
| D4 | Dónde vive la salud (la "carpeta de secretos") | Documento privado en Firestore. O Secret Manager, con una función en medio. | Documento privado en Firestore | Firestore recomienda un documento aparte para ocultar campos [3]. Secret Manager es para claves y contraseñas [6], y su cuota de escrituras es baja para este uso (detalle abajo). |
| D5 | Sesiones | Una sola. O una segunda app de Firebase para el rescatista. | Segunda app | Es una cuenta aparte de verdad y no toca el aviso de sismo (sección 5.3). |
| D6 | Al quitar una marca | La pérdida de acceso llega en hasta 1 hora. O al instante, con una lectura extra por consulta. | Hasta 1 hora | El token de acceso dura 1 hora [4]. Lo inmediato exige guardar la hora de revocación y revisarla en las reglas. La guía de Firebase lo muestra para Realtime Database [4]; en Firestore no lo probé. Ahí `get()` se cobra como lectura [2]. |

Detalle de D4 (Secret Manager):

- Guarda claves, contraseñas y certificados [6]. Hoy solo guarda el token demo (fila 11).
- Cada valor admite 64 KiB y el proyecto admite 600 escrituras por minuto y 600 lecturas de lista por minuto [5].
- Un secreto por víctima son 2 escrituras (crear el secreto y agregar su versión). El tope sería 300 víctimas por minuto en todo el proyecto. La cuota se puede pedir más grande [5].
- Sus permisos son de Google Cloud (IAM) [6], no cuentas de Firebase Auth. El teléfono del rescatista necesitaría una función intermedia que revise la marca y lea el secreto.
- A su favor: guarda quién cambió cada versión y admite cifrado con llave propia [6].

Lo que necesito saber, no es una decisión:

1. ¿Qué es la "carpeta de secretos"? (D4)
2. ¿Qué correo usará cada teléfono de prueba como cuenta de rescatista?
3. ¿Los documentos que hoy hay en `detected_victims` son de prueba?

## 5. Diseño

### 5.1 Quién puede qué

| Quién | Hoy | Con el plan |
|---|---|---|
| Sesión anónima (cualquier instalación) | Lee el mapa, reporta víctimas, avanza estados | Nada de `detected_victims` |
| Cuenta de correo sin marca | No existe | Nada de `detected_victims` |
| Rescatista aprobado (con marca) | No existe | Lee, reporta y avanza estados |
| Dueño (Admin SDK) | Todo | Todo. Pone y quita las marcas |

La víctima sigue anónima y sin registro. Eso respeta la decisión de autenticación de `.kiro/steering/project.md`: anónimo primero, sin muro de registro para quien está bajo escombros.

### 5.2 La marca y la regla (borrador, sin probar)

El dueño pone `rescuer: true` en la cuenta con el Admin SDK. La marca llega al token de la app al iniciar sesión, al renovar el token después de que vence el anterior, o al forzar la renovación con `getIdToken(true)` [1]. Tope: 1000 bytes [1]. En las reglas, `request.auth.token.firebase.sign_in_provider` dice con qué método entró la sesión, y uno de los valores es `anonymous` [7].

```
function isRescuer() {
  return request.auth != null
      && request.auth.token.firebase.sign_in_provider != 'anonymous'
      && request.auth.token.get('email_verified', false) == true   // solo si D2 = correo
      && request.auth.token.get('rescuer', false) == true;
}
```

Cambios en `detected_victims`:

- `read` y `update` piden `isRescuer()`. Se conserva el orden LOCATED → RESCUING → RESCUED.
- `create` pide `isRescuer()` y `reportedBy == request.auth.uid` obligatorio. La transición de S4 ya no hace falta: una app vieja no puede entrar como rescatista.
- `delete` sigue en `false`.
- `devices`, `processed_earthquakes` y `sent_alerts` no cambian.
- Opcional: guardar quién avanzó el estado (`statusBy == request.auth.uid`). El KDoc de `VictimSyncRepository` dice que busca trazabilidad de la operación.

Las dos copias de las reglas (`firestore.rules` y `firestore/rules/firestore.rules`) deben quedar iguales. Una prueba ya lo exige.

### 5.3 App: segunda sesión para el rescatista

Hoy hay una sola sesión de Firebase, anónima. Si el rescatista entrara con esa misma sesión, el teléfono dejaría de ser la cuenta anónima que registró en `devices`. El token FCM nuevo iría al uid del rescatista, que no tiene documento en `devices` (fila 8), y `update()` falla si el documento no existe. Al cerrar la sesión de rescatista, `signInAnonymously()` (`DeviceRegistrationRepository.kt:45`) crearía un uid nuevo, y `registerDevice` guarda un documento por uid: quedarían dos documentos con el mismo token. Esto sale de leer el código; no lo probé.

Propuesta: una segunda app de Firebase con nombre `rescuer`, creada con las mismas opciones: `Firebase.initialize(context, Firebase.app.options, "rescuer")`. Es el patrón de la guía de Firebase para varias apps [9]; la guía lo muestra con Realtime Database y dice que el resto de las APIs siguen el mismo patrón. Con ella:

- La sesión anónima sigue igual: registro del dispositivo, avisos de sismo, baliza.
- La sesión de rescatista solo sirve para `detected_victims` y para el candado de la pantalla.
- Cerrar la sesión de rescatista no toca la sesión anónima.

Alternativa descartada: vincular el correo a la sesión anónima con `linkWithCredential` [10]. Conserva el uid, pero no es una cuenta aparte y ata el correo a la identidad de la baliza.

Piezas de la app:

- `FirebaseModule`: instancias de Auth y Firestore con calificador `@Rescuer`.
- Repositorio de sesión de rescatista: entrar, crear cuenta, reenviar el correo de verificación, salir, leer la marca (`getIdToken(false)`) y forzar la renovación (`getIdToken(true)`).
- Pantalla de entrada. Sin animaciones (la única animación permitida es la onda del teléfono en el inicio), con los colores y la niebla de la marca, y textos simples en EN y ES con las mismas claves.
- Candado: `RescuerScreen` solo se abre con sesión de rescatista y marca. Con sesión y sin marca: "Tu cuenta aún no está aprobada" y un botón "Revisar de nuevo".
- `VictimSyncRepository` usa las instancias `@Rescuer`. `DeviceRegistrationRepository` no cambia.
- Prueba en Kotlin puro de la decisión del candado.

Sin red: Firebase conserva la sesión en el teléfono, y el geófono y la decodificación local no necesitan red (comentario en `RescuerViewModel.handleDetectedPacket`). La primera entrada sí necesita red.

### 5.4 Herramientas del dueño (BANSHEE-OPS)

Un script con tres órdenes, sin llaves en el repo (usa las credenciales por defecto del dueño):

- `grant <correo>`: busca la cuenta, revisa que `emailVerified` sea `true` y pone `rescuer: true`.
- `revoke <correo>`: quita la marca y revoca los tokens de renovación (`revokeRefreshTokens`) [4].
- `list`: lista las cuentas con la marca.

Se prueba primero contra el emulador de Auth. `firebase-admin` ya está en `functions/package.json`.

### 5.5 La salud en un documento privado (fase 2)

Las reglas leen documentos enteros. No se puede ocultar un campo dentro de un documento [3]. Firestore recomienda poner lo oculto en otro documento, en una subcolección privada [3]. Propuesta:

- `detected_victims/{id}`: lo que el mapa necesita para ordenar y ubicar. Es `priorityCode`, `priority`, `location`, `detectedAt`, `status`, `earthquakeId`, `signalSnrDb`, `reportedBy` y `stoppedResponding`. La consulta del mapa ordena por `priorityCode`, y Firestore no ordena por un campo de otro documento.
- `detected_victims/{id}/private/health`: las respuestas. `conscious` hoy, y `breathing`, `chestPain`, `canMove`, `othersNearby` solo cuando una pantalla las use (hoy ninguna).
- Se escriben en un lote (`WriteBatch`). La regla del documento privado usa `getAfter()` para exigir que el documento del mapa exista en el mismo lote con el mismo `reportedBy` [2].
- Esto no cambia hoy quién lee, porque todos los lectores son rescatistas. Cambia dónde está el dato y permite reglas más estrictas después, sin tocar el mapa.
- Documentos viejos: ya tienen la salud adentro. El dueño decide si se borran (si son de prueba) o se migran con un script. No leí cuáles son.

## 6. Fases

| Fase | Repo | Trabajo | Cierra | Cómo se prueba |
|---|---|---|---|---|
| 0 | Los dos | Emulador local de Auth y Firestore (agregar Auth a `firebase.json`). App debug apuntando al emulador, con `adb reverse` o la IP de la PC. Dos sesiones a la vez en un teléfono. | La duda de la segunda app (sección 3) | Registro de logcat con las dos sesiones activas, el token con `rescuer: true` y la lectura aceptada o rechazada según las reglas. Se guarda en `docs/evidencia/` |
| 1a | BANSHEE-OPS (PR #11) | Reglas con `isRescuer()` en las dos copias. `reportedBy` obligatorio. Adaptar las 29 pruebas. Casos nuevos de la sección 8. Script `grant`, `revoke`, `list` | S1 y S2 en las reglas. S4 endurecido | `npm run test:rules`: todas pasan |
| 1b | BANSHEE (PR #23) | Segunda sesión, pantalla de entrada, candado, `VictimSyncRepository` con la sesión de rescatista, textos EN y ES, prueba del candado | Que el modo rescatista pida cuenta | `testDebugUnitTest` y `lintDebug` sin errores. Pruebas A a G de la sección 8 en los dos teléfonos contra el emulador |
| 1c | Producción | Orden de la sección 7 | El hueco de S1 en producción | Pruebas A a G contra producción. Revocación medida |
| 2 | Los dos | Documento privado de salud. Dejar de subir lo que nadie lee. Decidir qué hacer con los documentos viejos | La carpeta de secretos (D4) | Casos 19 a 23. El mapa sigue ordenando por prioridad en los dos teléfonos |
| 3 | BANSHEE | `PRIVACY.md`, `PRIVACY.es.md`, `privacy_body` y `consent_body` EN y ES. Registrar la decisión de autenticación en `.kiro/steering/project.md`. `SESSION-STATE.md` | Que la política diga lo que hacen las reglas | Revisión línea por línea contra las reglas |

Las fases 0 y 1a se pueden empezar a la vez, cada una en su repo. La lectura que prueba la 0 usa las reglas de la 1a cuando estén listas. La 1b espera el resultado de la 0.

Qué pasa con los issues de BANSHEE-OPS: S1 (#2) y S2 (#3) se cierran en la 1c. S4 (#5) queda obligatorio. S3 (#4), S6 (#7) y S8 (#9) no cambian.

La fase 3 corrige tres cosas de la política: define "autorizado" como cuenta aprobada por el dueño, agrega el correo del rescatista y su ubicación con su uid (datos nuevos, fila 4), y deja de prometer un borrado que nada hace (fila 7) hasta que exista.

## 7. Orden de despliegue y reversa

1. Dueño: activar Correo/Contraseña en Authentication (consola de Firebase).
2. Dueño: copiar de la consola las reglas que hoy están desplegadas y guardarlas en un archivo fuera del repo. Es la reversa, porque no sé si producción es igual a `main`.
3. Instalar la app del PR #23 en los dos teléfonos.
4. En cada teléfono: crear la cuenta de rescatista y verificar el correo.
5. Dueño: `grant` para cada cuenta. En el teléfono, "Revisar de nuevo", y comprobar en el registro que el token trae `rescuer: true`.
6. Dueño: `firebase deploy --only firestore:rules`. Solo reglas: no despliega las funciones del PR #11. Esas declaran el secreto `BANSHEE_DEMO_TOKEN` (`simulateEarthquake.ts:50`) y dependen de S3.
7. Correr las pruebas A a G contra producción.
8. Si algo falla: volver a desplegar el archivo del paso 2.

Instalar la app nueva antes de las reglas es obligatorio. Con las reglas nuevas, una app vieja no puede entrar como rescatista y el mapa queda vacío.

## 8. Casos de prueba

Emulador, reglas (`rules-tests`). `authenticatedContext(uid, claims)` permite simular marcas [8].

| # | Quién | Hace | Debe |
|---|---|---|---|
| 1 | Sin sesión | Leer víctimas | Fallar |
| 2 | Sesión anónima | Leer víctimas | Fallar |
| 3 | Correo sin marca | Leer víctimas | Fallar |
| 4 | Correo con `rescuer: true` | Leer víctimas | Pasar |
| 5 | Marca como texto `"true"` | Leer víctimas | Fallar |
| 6 | Marca `true` con proveedor `anonymous` | Leer víctimas | Fallar |
| 7 | Marca `true` con correo sin verificar | Leer víctimas | Fallar |
| 8 | Rescatista | Crear con `reportedBy` igual a su uid | Pasar |
| 9 | Rescatista | Crear sin `reportedBy` | Fallar |
| 10 | Rescatista | Crear con `reportedBy` de otro | Fallar |
| 11 | Sesión anónima | Crear una víctima válida | Fallar |
| 12 | Rescatista | LOCATED → RESCUING → RESCUED | Pasar |
| 13 | Rescatista | Saltar o retroceder el estado | Fallar |
| 14 | Sesión anónima | Avanzar el estado | Fallar |
| 15 | Todos | Borrar | Fallar |
| 16 | Las 29 pruebas actuales | Con marca de rescatista donde haga falta | Siguen pasando |
| 17 | Las dos copias de las reglas | Comparar | Iguales |
| 18 | Rescatista | Cambiar otro campo que no sea `status` | Fallar |
| 19 | Rescatista | Leer el documento privado (fase 2) | Pasar |
| 20 | Sesión anónima | Leer el documento privado | Fallar |
| 21 | Rescatista | Crear el privado sin el del mapa en el mismo lote | Fallar |
| 22 | Rescatista | Crear el privado con campos de más | Fallar |
| 23 | Todos | Actualizar o borrar el privado | Fallar |

En los teléfonos:

| # | Prueba | Debe |
|---|---|---|
| A | Instalación nueva, sin cuenta, entra al modo rescatista | Pide cuenta y no lista víctimas |
| B | Cuenta creada y sin marca | Dice que no está aprobada y ofrece "Revisar de nuevo" |
| C | El dueño da la marca y el rescatista toca "Revisar de nuevo" | Entra y lista el mapa |
| D | Modo avión con la sesión ya iniciada | El geófono escucha y decodifica; la subida queda pendiente |
| E | El dueño quita la marca | Se anota cuántos minutos pasan hasta que falla. Es un dato medido, no una suposición |
| F | Aviso de sismo (FCM) con la sesión de rescatista activa | Sigue llegando |
| G | Cambio de token FCM con la sesión de rescatista activa | `updateDeviceToken` funciona con la sesión anónima |

## 9. Riesgos y límites

1. **El canal físico es abierto.** La trama es Barker-13, 3 bytes y CRC-16 (`.kiro/steering/project.md`), sin llave. Cualquier teléfono con BANSHEE apoyado en la estructura puede decodificarla. Las cuentas protegen la nube y la pantalla, no la vibración. Cifrar la trama exigiría que los rescatistas tuvieran llaves antes del sismo. Este plan no lo propone.
2. **Quitar una marca no es instantáneo.** Un token ya emitido vale hasta 1 hora [4]. En la prueba E se mide el tiempo real.
3. **Un rescatista aprobado ve todas las operaciones.** No hay alcance por sismo ni por equipo.
4. **La primera entrada necesita red.** Hay que iniciar sesión antes del desastre. La sesión se conserva.
5. **Una contraseña robada da acceso hasta que se revoque.** El segundo factor no está en este plan.
6. **Datos nuevos de personas.** El correo del rescatista (en Firebase Auth) y su ubicación con su uid (`location`, `reportedBy`). La fase 3 los agrega a la política.
7. **Las reglas solo se confían con pruebas.** El borrador de la sección 5.2 no se probó.
8. **Documentos viejos.** Siguen en `detected_victims` con la salud adentro hasta que el dueño decida.

## 10. Fuera de este plan

- S3 (rotar el token demo) y S6 (alerta demo): siguen como están.
- Borrado automático de los datos al cerrar la operación. La política lo promete y nada lo hace. Falta definir cuándo termina una operación.
- App Check y segundo factor.

## 11. Fuentes

Texto parafraseado de las fuentes (rephrased for compliance with licensing restrictions).

1. [Firebase: custom claims](https://firebase.google.com/docs/auth/admin/custom-claims). Tope de 1000 bytes y cómo llegan al token.
2. [Firestore: condiciones de las reglas](https://firebase.google.com/docs/firestore/security/rules-conditions). Límites de `get()` y `exists()`, cobro como lectura y `getAfter()`.
3. [Firestore: reglas por campo](https://firebase.google.com/docs/firestore/security/rules-fields). No se puede ocultar un campo con reglas; se usa un documento aparte.
4. [Firebase: sesiones](https://firebase.google.com/docs/auth/admin/manage-sessions). El token de acceso dura 1 hora y cómo revocar.
5. [Secret Manager: cuotas](https://docs.cloud.google.com/secret-manager/quotas). 64 KiB por valor y 600 escrituras por minuto por proyecto.
6. [Secret Manager: descripción](https://docs.cloud.google.com/secret-manager/docs/overview). Guarda claves, contraseñas y certificados; permisos con IAM.
7. [Reglas: `request.auth`](https://firebase.google.com/docs/reference/rules/rules.firestore.Request). Valores de `sign_in_provider`.
8. [Pruebas de reglas](https://firebase.google.com/docs/rules/unit-tests). `authenticatedContext` con marcas.
9. [Varias apps de Firebase](https://firebase.google.com/docs/projects/multiprojects). App secundaria con nombre.
10. [Sesión anónima en Android](https://firebase.google.com/docs/auth/android/anonymous-auth). `linkWithCredential`.
