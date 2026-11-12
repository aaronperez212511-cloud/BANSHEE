# Lista de entrega: Kiroween 2026

Revisada el 10 nov 2026 contra las reglas oficiales. Cada estado sale de un archivo o comando de ese día. Lo que no pude comprobar dice "sin verificar".

## Fechas que no se mueven

| Qué | Cuándo (hora del Pacífico) | Hora en México (centro) | Estado |
|---|---|---|---|
| Pedir los 4000 créditos de Kiro | Antes del 1 dic, 12:00 | 1 dic, 14:00 | Pendiente |
| Canjear los créditos | Antes del 4 dic | 4 dic | Pendiente |
| Cierre de la entrega | 4 dic, 14:00 | 4 dic, 16:00 | Pendiente |
| El proyecto debe seguir disponible | Hasta el 29 ene 2027 | Hasta el 29 ene 2027 | Ver "Backend" abajo |

La hora de México es un cálculo: el Pacífico va en UTC−8 en diciembre y el centro de México en UTC−6. No hay prórroga ni se aceptan entregas tarde.

Elegibilidad: México no está en la lista de países excluidos de la sección 3.

## Requisitos de la entrega

| # | Requisito (sección 4 de las reglas) | Estado | Qué falta |
|---|---|---|---|
| 1 | Proyecto hecho con Kiro | Hecho | Nada |
| 2 | Carpeta `/.kiro` en la raíz y fuera de `.gitignore` | Hecho en BANSHEE y BANSHEE-OPS | Nada |
| 3 | Repositorio público en GitHub con licencia de código abierto visible en "About" | La licencia MIT está detectada por GitHub en los dos. **Los dos repos son PRIVADOS** | Hacerlos públicos. Plan: el 3 dic, después de resolver los bloqueos de abajo |
| 4 | El repositorio trae todo el código, recursos e instrucciones para que funcione | README con pasos para compilar | Ver "APK" abajo |
| 5 | URL de la aplicación funcional | **No hay APK publicado** (sin releases ni tags). Sin `app/google-services.json` nadie puede compilar | Publicar un Release en GitHub con el APK de depuración y su enlace en el formulario |
| 6 | Descripción de texto de las funciones | El README es la base | Pegarla en Devpost |
| 7 | Video de menos de 3 minutos, en YouTube público | Guion listo en [`video-script.md`](video-script.md). **Sin grabar** | Grabar con la prueba de dos teléfonos o con la autoprueba, según el guion |
| 8 | Sin marcas de terceros ni música sin permiso en el video | Pendiente | Revisar la grabación |
| 9 | Materiales en inglés | README, PRIVACY y KIRO.md tienen versión en inglés. Voz del video en inglés | Nada |
| 10 | Categoría y categoría adicional | Resurrection | Elegirla en el formulario |
| 11 | Informe de uso de Kiro | [`KIRO.md`](../../KIRO.md) | Ver abajo |
| 12 | Credenciales para los jueces, si hacen falta | La app entra de forma anónima, sin credenciales | Decirlo en el formulario |
| 13 | Código previo al periodo de entrega, declarado | El repo empieza el 5 nov (el periodo abrió el 30 oct) | Confirmar que no se usó código anterior; si se usó, declararlo |

### Informe de uso de Kiro (requisito 11)

Las reglas piden estos puntos. `KIRO.md` cubre unos y no otros:

| Punto | En `KIRO.md` |
|---|---|
| Specs | Sí |
| Steering | Sí |
| Hooks | Sí |
| Agentes personalizados | Sí (`wf-coder`, `semantic_reviewer`) |
| MCP | Sí |
| Workflows, con evidencia en `.agents/tasks/` | Sí |
| Diferencias entre Kiro IDE, CLI, Web y Crew, si usaste varios | Sí (10 nov, sección "Which Kiro surfaces I used"). Revisa que describa bien tu uso del CLI |
| Pruebas basadas en propiedades (PBT) | Sí (10 nov): dice que no se usó el PBT de Kiro y nombra las 3 pruebas escritas a mano que se le parecen |
| Kiro Powers | Sí (10 nov): el panel del IDE no tiene ninguno instalado; la tabla de apps de Kiro Crew muestra qué hizo cada una |

El informe cubre ya todos los puntos que piden las reglas.

## Premios adicionales

| Premio | Qué pide | Estado |
|---|---|---|
| Mejor demo | Entra solo con una buena nota en "Presentación" | Depende del video |
| Blog | Entrada pública en una plataforma de terceros, publicada entre el 30 oct y el 4 dic, que diga que es parte de Kiroween 2026, con su URL en el formulario | Pendiente |
| Social Blitz | Publicación que **empiece** con `#KiroweenHackathon26`, dentro del periodo, con su enlace en el formulario | Pendiente |
| Mejor aplicación de Kiro Crew | Un repositorio de GitHub **independiente** con una aplicación de Kiro Crew, creada en el periodo de entrega | **Sin verificar si BANSHEE califica.** `KIRO.md` dice que BANSHEE-OPS es "conceptualmente" un agente de Kiro Crew; la regla pide una aplicación de Kiro Crew. Si no lo es, no lo marques |
| Startup, estudiante, Fantasma de Kiroween pasado | Requisitos de perfil | No aplican según lo que sé; sin verificar |

## Bloqueos antes de hacer públicos los repos

1. **El token demo está en el historial de git.** La función desplegada es la del 7 nov y acepta ese valor (verificado el 10 nov con `gcloud functions describe`; issue #4 de BANSHEE-OPS). Con el repo público, cualquiera puede llamar a `simulateEarthquake`, que manda la alerta a todos los dispositivos activos de la zona (issue #7). Antes del 3 dic: crear el secreto `BANSHEE_DEMO_TOKEN` y desplegar las funciones de la rama `fix/demo-token-secret` ([PR #11](https://github.com/aaronperez212511-cloud/BANSHEE-OPS/pull/11)).
2. **Los jueces ven `main`.** El [PR #23](https://github.com/aaronperez212511-cloud/BANSHEE/pull/23) y el PR #11 ya están fusionados (merges `d9665f3` y `4cebf65`). Los README, el guion y esta lista están en un commit local sobre `main` (`95a6a8a`) que **no se ha subido**: `main` no se empuja directo, así que hace falta una rama y un PR que tú fusionas.
3. **Buscar secretos en todo el historial** antes de publicar. `google-services.json` está fuera de git, pero el token demo sí está en el historial. Sin verificar si hay algo más.
4. **Resuelto en la auditoría de honestidad de los materiales (Tarea 4).** La política de privacidad decía "rescatistas autorizados", pero las reglas del repo dejan leer el mapa de víctimas a cualquier instalación con sesión. Decidiste dejar el acceso anónimo para la entrega. `PRIVACY.md`, `PRIVACY.es.md` y el texto de privacidad dentro de la app ahora lo dicen, y también que nada elimina los registros de forma automática. El README ya lo decía en "Qué sigue".

## Backend

Los jueces pueden probar hasta el 29 ene 2027. El proyecto `banshee-ops-514005` tiene que seguir desplegado y facturable hasta entonces. Sin verificar el plan de facturación ni las alertas de presupuesto.

## Orden sugerido (del 10 nov al 4 dic)

1. Prueba física de dos teléfonos (el 8 nov el Redmi A1 tenía la depuración USB apagada; sin revisar desde entonces).
2. Subir estos documentos a `main` con una rama y un PR.
3. Resolver el bloqueo 1 (token demo) y probar `simulateEarthquake`.
4. Publicar el Release con el APK.
5. Grabar el video.
6. Publicar el blog y la publicación de Social Blitz.
7. Hacer públicos los repos el 3 dic y revisar "About" y la licencia.
8. Enviar el 4 dic por la mañana, no a las 16:00.
