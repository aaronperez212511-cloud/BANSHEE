# Pantalla de inicio de BANSHEE

Decisión (10 nov 2026): se programó la **opción A, "Cartel"**, de `inicio-opciones.html`. Reglas del dueño del proyecto:

1. La pantalla se ve **igual que la imagen** `referencia-cartel.jpg`, con efectos realistas y minuciosos.
2. **La interfaz no se anima**, con una sola excepción: las **ondas que salen del teléfono**.
3. Las demás pantallas llevan solo los **colores de fondo y la niebla**: sin telarañas, sin chispas y sin globo.

## Qué es imagen y qué es texto

| Parte | Cómo se hace | Por qué |
|---|---|---|
| Globo, teléfono con anillos, rocas, chispas, códigos (`#FF5500`, `#9D4EDD`, ondas) y título BANSHEE en 3D | Imagen: `app/src/main/res/drawable-nodpi/hero_poster.webp` (984 × 714 px, 190 280 bytes). Son los píxeles de la imagen original, no un dibujo nuevo | El título tiene relieve metálico, contorno neón y líneas internas en la A y la H. Eso no se logra con una fuente |
| Ondas que salen del teléfono | Dibujo animado encima de la imagen (`PhoneWaves` en `BrandHero.kt`): tres anillos rojos que nacen detrás del teléfono, avanzan hasta el anillo más externo del dibujo y se apagan | Es lo único que se mueve |
| Subtítulo "SISTEMA MUNDIAL SÍSMICO DE RESCATE" | Texto (`BrandSubtitle`), Rajdhani Bold, ámbar `#FFB447`, del mismo ancho que el título como en la imagen | Se traduce al inglés y lo lee el lector de pantalla |
| Niebla morada | Dos franjas de la imagen original (`fog_left.webp`, `fog_right.webp`, 320 × 875 px) | Es la niebla real de la imagen, en todas las pantallas |
| Telarañas y chispas | Dibujo con degradados y trazos (`BrandBackdrop`) | Solo en inicio y arranque |
| Registro, botones y pie | Compose (`OnboardingScreen`, `ModeButton`) | Son controles |

El letrero superior de la imagen ("VARIANTE 6: RESONANCIA GLOBAL") **no** está en la app: se pidió quitarlo. El recorte empieza debajo de él.

Los códigos pequeños de la imagen (`#FF5500`, `#9D4EDD`, `65OGEE`, números) son decoración de la imagen. El lector de pantalla no los lee.

## Fondo por pantalla

| Pantalla | Colores de fondo | Niebla | Telarañas y chispas | Globo y cartel |
|---|---|---|---|---|
| Arranque e inicio | Sí | Sí | Sí | Sí |
| Baliza, rescatista, simulación, privacidad | Sí | Sí | No | No |

`BansheeNavHost` pone `BrandBackdrop(decorated = false)` detrás de todas las pantallas; el inicio y el arranque ponen encima su fondo completo.

## Cómo regenerar las imágenes

Necesita Microsoft Edge o Chrome (variable `EDGE_PATH` para otra ruta) y Node. Desde la raíz del repo:

    node tools/hero-art/export-poster.js docs/diseno/referencia-cartel.jpg app/src/main/res/drawable-nodpi/hero_poster.webp
    node tools/hero-art/export-fog.js    docs/diseno/referencia-cartel.jpg app/src/main/res/drawable-nodpi/fog_left.webp left
    node tools/hero-art/export-fog.js    docs/diseno/referencia-cartel.jpg app/src/main/res/drawable-nodpi/fog_right.webp right

- **Cartel:** el recorte (`CROP`) y el difuminado (`FEATHER`) están al inicio del script. El lateral se difumina más arriba, donde el fondo de la imagen es casi negro, y muy poco en las filas del título, que llega casi de borde a borde.
- **Niebla:** las telarañas de la imagen están en las esquinas, así que solo se toma la banda central (filas 310 a 640) y se extiende hacia arriba y abajo reflejándola. Se excluyen también los códigos y la llamarada del título.
- **Ondas:** el centro del teléfono (486, 325), su silueta y el radio del anillo más externo (215 px) se midieron sobre la imagen recortada; están como constantes en `BrandHero.kt`. Si se cambia el recorte, hay que medirlos de nuevo.

## Paleta

Comprobación del 10 nov 2026 sobre `referencia-cartel.jpg` (1568 × 875 px): se contaron los píxeles a distancia RGB ≤ 12 de cada color. Los nueve existen en la imagen (distancia mínima de 0 a 6). `VioletHi` y `Muted` aparecen en pocos píxeles (38 y 114): son los de menor respaldo. Las relaciones de contraste son WCAG calculadas contra `BansheeNight` (el color base); sobre la niebla no están medidas.

| Token | Valor | Píxeles cercanos en la imagen | Uso |
|---|---|---|---|
| `BansheeOrange` | `#FF5500` | 11 014 | Acción principal |
| `BansheeOrangeHi` | `#FA7A05` | 8 320 | Texto naranja sobre `BansheeNight` (7.77:1) |
| `BansheeBrandAmber` | `#FFB447` | 1 924 | Subtítulo |
| `BansheeViolet` | `#9D4EDD` | 757 | Acción secundaria |
| `BansheeVioletHi` | `#C9A0F5` | 38 | Texto sobre violeta |
| `BansheeMuted` / `BansheeMutedDim` | `#A58ACB` / `#8F78B3` | 114 / 114 | Texto de apoyo (7.02:1) y pie (5.45:1) |
| `BansheeNight` | `#020108` | 222 606 | Fondo base |
| `BansheeInkOnOrange` | `#1A0600` | 5 409 | Texto sobre el botón naranja (6.12:1; el blanco daría 3.21:1) |

Los colores de triaje (verde, amarillo, rojo y negro) **no cambian** y no se usan como acento de marca.

## Tipografías

| Fuente | Uso | Licencia |
|---|---|---|
| Orbitron (variable, pesos 700–900) | Títulos de los botones | SIL OFL 1.1, `docs/licencias/Orbitron-OFL.txt` |
| Rajdhani Bold | Subtítulo, textos de apoyo, enlaces | SIL OFL 1.1, `docs/licencias/Rajdhani-OFL.txt` |

## Qué se anima y qué no

- **Se anima:** solo las ondas que salen del teléfono. Si el usuario quitó las animaciones del sistema (Ajustes > Accesibilidad), las ondas no se dibujan y el cartel queda fijo.
- **Se quitó:** entradas con desvanecido y deslizamiento del inicio, indicador giratorio del registro (ahora reloj de arena fijo), pulso del nombre en el arranque y transiciones entre pantallas (`BansheeNavHost`: el cambio es inmediato).
- **Siguen con animación, fuera de esta pantalla:** pulso de la baliza activa (`BeaconScreen`) y entradas del simulador y del rescatista. Se quitan si se pide.

## Accesibilidad

- El cartel se anuncia como encabezado "BANSHEE". El resto de su contenido es decorativo.
- Botones y enlaces miden al menos 48 dp de alto y crecen con la letra grande del sistema. El nombre y el subtítulo no crecen: forman un bloque con la imagen.
- Con "texto de alto contraste" activado (como en el NOTE 60 de pruebas), Android pinta todo el texto en blanco o negro con borde. Es del sistema, no un error de la app. Los colores de texto se ven en un teléfono sin ese ajuste.
