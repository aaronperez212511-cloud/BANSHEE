# BANSHEE: demo video script (under 3:00)

> English first (the submission language), Spanish below.
> Only shows what exists today. Where a shot depends on a test that has not been done, the fallback is written next to it.

## Rules the video must meet

From the official Kiroween 2026 rules, section 4 (Submission requirements):

- Under 3 minutes. Judges are not required to watch more. Target: 2:50.
- Shows the project running on the device it is built for (Android phones).
- Uploaded to YouTube, public, link in the Devpost form.
- No third-party trademarks, no music or material you do not have permission to use. Use no music, or music you made.
- English, or an English translation.
- It must show what the project really does. The rules say the project has to work as shown in the video.

## Words not to say (they are wrong for this project)

| Do not say | Why |
|---|---|
| "infrasound" | 150–250 Hz is not infrasound (that is below 20 Hz) |
| "chirp" / "CSS" | The vibration motor cannot sweep frequency. The design is on-off keying |
| "C++" / "native" | The DSP is Kotlin. C++ is only a roadmap item |
| "10 m through concrete" or any range through concrete | Not measured. The estimate for 10–20 cm slabs is about 0 m |
| "guaranteed", "unbreakable", "absolutely stable" | Say "stable under condition X" instead |
| "the rescuer sees only X" | The rescuer card shows the triage priority and other fields. Describe what is on screen |

## Script

| Time | On screen | Voice-over |
|---|---|---|
| 0:00–0:10 | Black, then a phone lying on a concrete floor (your own footage) | "When a building collapses, the people inside can be cut off in seconds. No network. Nobody can see a screen." |
| 0:10–0:30 | The "Resurrection" table from the README: modems, telegraph, Barker, Manchester, CRC | "BANSHEE is a resurrection. Acoustic modems from the seventies. Telegraph on-off keying. A radar sync code. A 1949 line code. And a checksum from 1961. We bring them back inside an ordinary Android phone." |
| 0:30–0:50 | `docs/demo/banshee-trayectoria.html` (the wave path), or a slide with the same idea | "A speaker loses 99.9 percent of its energy at the boundary between air and concrete. So BANSHEE never uses the speaker. The phone's vibration motor presses against the structure and sends on-off pulses at its own resonance." |
| 0:50–1:10 | The Firestore `processed_earthquakes` list with real USGS quakes, then a phone receiving the alert | "In the cloud, an agent built with Kiro reads the USGS feed every minute. When a quake touches your zone, it wakes your phone with a high-priority message." |
| 1:10–1:40 | Victim phone on a table. A hand knocks once, then twice. The question changes on the screen. Then the phone vibrates | "The victim never touches the screen. The phone asks by voice. One knock is yes. Two knocks are no. If nobody answers, it asks again. It never guesses. Then it sends the triage as vibration: a sync pattern, three bytes, and a checksum." |
| 1:40–2:10 | Rescuer phone: the listening bar moves, a card appears with the priority color, then the shared map | "The rescuer's phone uses its accelerometer as a contact geophone. It finds the sync pattern, reads the bits, and shows the triage only if the checksum is valid. A misread packet is thrown away." |
| 2:10–2:30 | The simulator "case map" screen: green for wood, red for thick slabs | "We also show where it fails. In our simulator, wood works. Thick concrete does not, yet. We mark what we measured and what we only calculated." |
| 2:30–2:48 | The `.kiro` folder: specs, steering, hooks. Then `.agents/tasks/*/verdict.json` | "Kiro made this possible. Specs held the physics. A steering file banned the speaker and conventional FSK. A hook checked every saved file against those rules." |
| 2:48–2:58 | Title card: "When the network dies, physics survives." | "Next: rescuer accounts, and a dedicated unit that aims to reach farther. When the network dies, physics survives." |

## The shot at 1:40 depends on one test

| Situation | What to film | What to say and show |
|---|---|---|
| Two-phone test passes (3 of 3 frames with a valid CRC on the surface you show) | Phone A transmits against the surface, phone B listens against it | "The rescuer's phone…" as written, plus the name of the surface on screen |
| Only the single-phone self-test works | The same phone transmits and listens | Caption on screen: "Self-test: the same phone sends and listens." Voice-over: "In this self-test, the same phone sends and listens." |

Do not film the two-phone version on a surface where it did not pass 3 of 3. Show the surface where it did.

## Before recording

- Cover or avoid brand logos on the phones, and carrier or system-app icons in the status bar.
- Check that the poster art on the home screen is yours or licensed. The rules require the work to be original and free of third-party rights.
- Use only your test phones for the simulated quake. The demo alert goes to every active device in the zone (BANSHEE-OPS issue #7).
- Record the voice-over in English. Add Spanish subtitles if you want them.

---

# BANSHEE: guion del video de demostración (menos de 3:00)

> Solo muestra lo que existe hoy. Donde una toma depende de una prueba que aún no se hace, el plan B está escrito al lado.

## Reglas que debe cumplir el video

De las reglas oficiales de Kiroween 2026, sección 4 (Requisitos de presentación):

- Menos de 3 minutos. Los jueces no están obligados a ver más. Meta: 2:50.
- Muestra el proyecto funcionando en el dispositivo para el que fue hecho (teléfonos Android).
- Subido a YouTube, público, con el enlace en el formulario de Devpost.
- Sin marcas de terceros ni música o material sin permiso. Usa música propia o ninguna.
- En inglés, o con traducción al inglés.
- Debe mostrar lo que el proyecto hace de verdad. Las reglas piden que funcione como se ve en el video.

## Palabras que no se dicen

| No decir | Por qué |
|---|---|
| "infrasonido" | 150–250 Hz no es infrasonido (eso es menos de 20 Hz) |
| "chirp" / "CSS" | El motor de vibración no puede barrer frecuencia. El diseño es encendido/apagado |
| "C++" / "nativo" | El DSP es Kotlin. C++ es solo hoja de ruta |
| "10 m a través de concreto" ni ningún alcance en concreto | Sin medir. La estimación para losas de 10–20 cm es de unos 0 m |
| "garantizado", "inquebrantable", "estabilidad absoluta" | Decir "estable bajo la condición X" |
| "el rescatista solo ve X" | La tarjeta del rescatista muestra la prioridad de triaje y otros campos. Describe lo que hay en pantalla |

## Guion

| Tiempo | En pantalla | Voz en off (se graba en inglés) |
|---|---|---|
| 0:00–0:10 | Negro, luego un teléfono sobre un piso de concreto (tu propia toma) | Cuando un edificio colapsa, quienes están dentro pueden quedar incomunicados en segundos. Sin red. Nadie puede ver una pantalla. |
| 0:10–0:30 | La tabla "La Resurrección" del README | BANSHEE es una resurrección. Módems acústicos de los setenta. Encendido/apagado del telégrafo. Un código de sincronía de radar. Un código de línea de 1949. Y una verificación de 1961. Todo dentro de un teléfono Android común. |
| 0:30–0:50 | `docs/demo/banshee-trayectoria.html` o una lámina con la misma idea | Un altavoz pierde el 99.9 por ciento de su energía en el límite entre el aire y el concreto. Por eso BANSHEE nunca usa el altavoz. El motor de vibración se apoya en la estructura y envía pulsos encendido/apagado en su propia resonancia. |
| 0:50–1:10 | La lista `processed_earthquakes` de Firestore con sismos reales del USGS, y un teléfono que recibe el aviso | En la nube, un agente hecho con Kiro lee el feed del USGS cada minuto. Si un sismo toca tu zona, despierta tu teléfono con un mensaje de alta prioridad. |
| 1:10–1:40 | Teléfono de la víctima sobre una mesa. Una mano golpea una vez y luego dos. La pregunta cambia. Después el teléfono vibra | La víctima nunca toca la pantalla. El teléfono pregunta por voz. Un golpe es sí. Dos golpes son no. Si nadie responde, vuelve a preguntar. Nunca adivina. Luego envía el triaje como vibración: un patrón de sincronía, tres bytes y una verificación. |
| 1:40–2:10 | Teléfono del rescatista: la barra de escucha se mueve, aparece una tarjeta con el color de prioridad y luego el mapa compartido | El teléfono del rescatista usa su acelerómetro como geófono de contacto. Encuentra el patrón de sincronía, lee los bits y muestra el triaje solo si la verificación es válida. Un paquete mal leído se descarta. |
| 2:10–2:30 | La pantalla "mapa de casos" del simulador: verde la madera, rojo las losas gruesas | También mostramos dónde falla. En nuestro simulador la madera funciona. El concreto grueso todavía no. Marcamos lo que medimos y lo que solo calculamos. |
| 2:30–2:48 | La carpeta `.kiro`: specs, steering, hooks. Luego `.agents/tasks/*/verdict.json` | Kiro lo hizo posible. Las specs sostuvieron la física. Un archivo de steering prohibió el altavoz y el FSK convencional. Un hook revisó cada archivo guardado contra esas reglas. |
| 2:48–2:58 | Tarjeta: "When the network dies, physics survives." | Sigue: cuentas para rescatistas y una unidad dedicada que llegue más lejos. Cuando la red muere, la física sobrevive. |

## La toma de 1:40 depende de una prueba

| Situación | Qué filmar | Qué decir y mostrar |
|---|---|---|
| La prueba de dos teléfonos pasa (3 de 3 tramas con CRC válido en la superficie que muestras) | El teléfono A transmite contra la superficie y el B escucha contra ella | "El teléfono del rescatista…" tal como está, y el nombre de la superficie en pantalla |
| Solo funciona la autoprueba de un teléfono | El mismo teléfono transmite y escucha | Rótulo en pantalla: "Autoprueba: el mismo teléfono envía y escucha." Voz: "En esta autoprueba, el mismo teléfono envía y escucha." |

No filmes la versión de dos teléfonos en una superficie donde no pasó 3 de 3. Muestra la superficie donde sí pasó.

## Antes de grabar

- Tapa o evita los logotipos de marca en los teléfonos y los íconos del operador o de apps del sistema en la barra de estado.
- Confirma que el arte del cartel en la pantalla de inicio es tuyo o tiene licencia. Las reglas exigen que el trabajo sea original y sin derechos de terceros.
- Usa solo tus teléfonos de prueba para el sismo simulado. La alerta demo llega a todos los dispositivos activos de la zona (issue #7 de BANSHEE-OPS).
- Graba la voz en inglés. Agrega subtítulos en español si quieres.
