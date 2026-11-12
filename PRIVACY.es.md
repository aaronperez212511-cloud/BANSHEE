# BANSHEE — Política de Privacidad

> 🌐 English: [PRIVACY.md](PRIVACY.md) · Volver a [README.es.md](README.es.md)

**Última actualización:** 2026

BANSHEE es una baliza sísmica de rescate que convierte un teléfono Android comercial en un transceptor sísmico interactivo. Para coordinar el rescate durante un desastre, la app recopila una cantidad mínima de datos estrictamente ligada a ese propósito. Este documento explica, para cada tipo de dato, **qué** se recopila, **por qué**, **dónde** se almacena y **durante cuánto tiempo** se conserva.

> ⚠️ **Descargo:** Este documento se ofrece por transparencia y **no constituye asesoría legal**. Una puesta en producción real requiere revisión legal profesional para asegurar el cumplimiento de las leyes de protección de datos aplicables (RGPD, CCPA, normativa local, etc.).

---

## Datos que recopilamos

### 1. Ubicación GPS
- **Qué:** Las coordenadas geográficas aproximadas del dispositivo.
- **Por qué:** Para realizar una intersección geográfica con las alertas sísmicas entrantes (feeds de USGS), de modo que la app solo active su baliza cuando el dispositivo esté dentro de una zona afectada y los rescatistas puedan localizar a una víctima atrapada.
- **Dónde:** Se almacena en Google Firestore (Google Cloud Platform), asociada a la identidad anónima del dispositivo. La ubicación que se reporta de una víctima en el mapa compartido puede leerla cualquier instalación de la app con una sesión anónima (ver "Límites actuales de este prototipo" abajo).
- **Retención:** Se conserva solo mientras hay una alerta activa y durante la operación de rescate. Debe eliminarse al cerrar la operación.

### 2. Token push FCM
- **Qué:** El token de registro de Firebase Cloud Messaging asignado al dispositivo.
- **Por qué:** Para entregar mensajes push de alerta sísmica de alta prioridad que despiertan la app e inician el servicio de baliza en segundo plano.
- **Dónde:** Se almacena en Firestore (GCP), asociado a la identidad anónima del dispositivo.
- **Retención:** Se conserva mientras la app está instalada y registrada; FCM lo renueva y se elimina cuando el dispositivo cancela su registro.

### 3. Datos de triaje de salud
- **Qué:** Las respuestas a las preguntas de triaje de la víctima — consciente (sí/no), respira sin dificultad (sí/no), dolor de pecho (sí/no), puede mover extremidades (sí/no), hay otros cerca (sí/no) — y la clasificación de prioridad resultante (RED / YELLOW / GREEN / BLACK) más las banderas de estado.
- **Por qué:** Son **datos de emergencia compartidos con los rescatistas** para que puedan priorizar y coordinar el rescate de las víctimas atrapadas. Existen únicamente para ayudar a salvar vidas.
- **Dónde:** Se almacenan en Firestore (GCP), asociados a la identidad anónima del dispositivo, y se muestran en el mapa compartido de víctimas. En este prototipo ese mapa no se limita a rescatistas: cualquier instalación de la app con una sesión anónima puede leerlo (ver "Límites actuales de este prototipo" abajo).
- **Retención:** Deben conservarse solo durante la operación de rescate activa y eliminarse después (todavía no es automático; ver abajo).

### 4. Autenticación anónima de Firebase
- **Qué:** Una identidad de autenticación anónima de Firebase (no se requiere nombre, correo, número de teléfono ni cuenta personal).
- **Por qué:** Para asociar los datos anteriores a un único dispositivo durante una operación de rescate sin recopilar información de cuenta que identifique a la persona.
- **Dónde:** Gestionada por Firebase Authentication (GCP).
- **Retención:** Existe mientras la app está instalada y la sesión anónima es válida.

### 5. Almacenamiento en Firestore / GCP
- **Qué:** Los datos descritos arriba (ubicación, token FCM, triaje) se persisten en Google Firestore sobre Google Cloud Platform.
- **Por qué:** Para que el backend procese las alertas sísmicas y transmita el estado de la víctima a los rescatistas casi en tiempo real.
- **Dónde:** Google Cloud Platform (Firestore), sujeto a la seguridad de la infraestructura de Google y a las reglas de acceso del proyecto.
- **Retención:** Regida por la retención por dato descrita arriba; los datos ligados a una operación de rescate deben eliminarse una vez concluida la operación.

---

## Límites actuales de este prototipo

- **Quién puede leer el mapa de víctimas.** No hay cuentas de rescatista. El modo rescatista no pide inicio de sesión, y todos los teléfonos usan una sesión anónima de Firebase. Las reglas de la base de datos dejan que cualquier instalación con sesión (también anónima) lea todos los registros del mapa compartido: la prioridad de triaje, las respuestas sí/no, la ubicación y el estado del rescate. También dejan que cualquiera de esas instalaciones reporte una víctima y avance su estado de rescate. Un inicio de sesión aparte para rescatistas, reglas que limiten el mapa a cuentas de rescatista aprobadas y un documento privado para el detalle de salud están planeados y **no están construidos** ([qué sigue](docs/entrega/whats-next.md)).
- **Sin eliminación automática.** Los plazos de retención de arriba son la política prevista. Nada en la app ni en el código del backend elimina todavía los registros de víctimas o dispositivos, así que permanecen hasta que alguien los borre a mano en la base de datos.

---

## Lo que NO recopilamos

- Ningún nombre, correo electrónico ni número de teléfono.
- Ningún contacto, foto ni archivo multimedia.
- Ninguna grabación continua de audio. El micrófono/acelerómetro del dispositivo se usa solo para el procesamiento de señal sísmica en el propio dispositivo.
- Ningún identificador de publicidad o analítica de seguimiento.

## Tus datos, tu emergencia

BANSHEE está diseñado para la coordinación de rescate que salva vidas durante desastres. Todos los datos recopilados se minimizan, se ligan a la operación de rescate activa y están pensados para eliminarse cuando dicha operación termina.

---

> Este es un prototipo de hackathon (Kiroween 2026). **No** es un dispositivo médico ni de emergencia certificado. No lo uses como sustituto de los servicios oficiales de emergencia.
