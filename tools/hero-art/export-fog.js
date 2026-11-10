// Recorta de la imagen original las dos franjas laterales con la niebla morada, SIN las telarañas de
// las esquinas, y difumina el borde interior para que se fundan con el fondo de la app. Son los
// píxeles reales de la imagen: nada se redibuja.
//
//   node export-fog.js <imagen.jpg> <salida.webp> <left|right> [vista-previa.png]
//
// Las telarañas están en las esquinas (arriba y abajo). Se toma solo la banda central, sin telarañas,
// y se extiende hacia arriba y hacia abajo reflejándola, así que no hay costura. Las telarañas de la
// pantalla de inicio se dibujan aparte (BrandBackdrop) y las demás pantallas no llevan.
//
// Necesita Microsoft Edge o Chrome (variable EDGE_PATH para otra ruta).
const fs = require('fs');
const os = require('os');
const path = require('path');
const { spawnSync } = require('child_process');

const [inp, out, side, preview] = process.argv.slice(2);
if (!inp || !out || (side !== 'left' && side !== 'right')) {
  console.error('Uso: node export-fog.js <imagen.jpg> <salida.webp> <left|right> [vista-previa.png]');
  process.exit(1);
}

// Píxeles de la imagen original (1568 x 875). La franja izquierda empieza en x = 0 y la derecha termina en x = 1568.
const STRIP = { w: 320, h: 875 };
const BAND = { y0: 310, y1: 640 };   // filas sin telarañas, sin la llamarada del título ni los códigos
const FEATHER = 110;                 // píxeles del borde interior que se desvanecen
const BACKDROP = '#06010F';          // solo para la vista previa

const edge = process.env.EDGE_PATH || [
  'C:\\Program Files (x86)\\Microsoft\\Edge\\Application\\msedge.exe',
  'C:\\Program Files\\Microsoft\\Edge\\Application\\msedge.exe',
  'C:\\Program Files\\Google\\Chrome\\Application\\chrome.exe'
].find((p) => fs.existsSync(p));
if (!edge) { console.error('No se encontró Edge ni Chrome. Defina EDGE_PATH.'); process.exit(1); }

const b64 = fs.readFileSync(inp).toString('base64');
const html = `<!doctype html><meta charset="utf-8"><body style="margin:0">
<canvas id="c"></canvas><canvas id="p"></canvas><pre id="out"></pre><pre id="prev"></pre>
<script>
var S = ${JSON.stringify(STRIP)}, B = ${JSON.stringify(BAND)}, F = ${FEATHER}, SIDE = '${side}';
var img = new Image();
img.onload = function () {
  var c = document.getElementById('c'); c.width = S.w; c.height = S.h;
  var g = c.getContext('2d'); g.imageSmoothingQuality = 'high';
  var x0 = SIDE === 'left' ? 0 : img.naturalWidth - S.w;

  // 1. Banda central tal cual
  g.drawImage(img, x0, B.y0, S.w, B.y1 - B.y0, 0, B.y0, S.w, B.y1 - B.y0);
  // 2. Arriba: filas B.y0 .. B.y0 + B.y0 de la imagen, reflejadas (la fila B.y0 queda pegada a la banda)
  g.save(); g.translate(0, B.y0); g.scale(1, -1);
  g.drawImage(img, x0, B.y0, S.w, B.y0, 0, 0, S.w, B.y0);
  g.restore();
  // 3. Abajo: filas B.y1 - (S.h - B.y1) .. B.y1, reflejadas (la fila B.y1 queda pegada a la banda)
  var below = S.h - B.y1;
  g.save(); g.translate(0, S.h); g.scale(1, -1);
  g.drawImage(img, x0, B.y1 - below, S.w, below, 0, 0, S.w, below);
  g.restore();

  // Borde interior: la franja izquierda se desvanece hacia la derecha y la derecha hacia la izquierda
  var gr = SIDE === 'left' ? g.createLinearGradient(S.w - F, 0, S.w, 0) : g.createLinearGradient(F, 0, 0, 0);
  [0, 0.25, 0.5, 0.75, 1].forEach(function (t) {
    gr.addColorStop(t, 'rgba(0,0,0,' + (1 - t * t * (3 - 2 * t)).toFixed(4) + ')');
  });
  g.globalCompositeOperation = 'destination-in';
  g.fillStyle = gr; g.fillRect(0, 0, S.w, S.h);
  g.globalCompositeOperation = 'source-over';

  document.getElementById('out').textContent = c.toDataURL('image/webp', 0.9);
  var p = document.getElementById('p'); p.width = S.w; p.height = S.h;
  var pg = p.getContext('2d'); pg.fillStyle = '${BACKDROP}'; pg.fillRect(0, 0, S.w, S.h); pg.drawImage(c, 0, 0);
  document.getElementById('prev').textContent = p.toDataURL('image/png');
};
img.src = 'data:image/jpeg;base64,${b64}';
</script>`;

const tmp = path.join(os.tmpdir(), 'banshee-fog-export-' + side + '.html');
fs.writeFileSync(tmp, html, 'utf8');
const r = spawnSync(edge, ['--headless=new', '--disable-gpu', '--dump-dom', '--virtual-time-budget=6000',
  'file:///' + tmp.replace(/\\/g, '/')], { maxBuffer: 512 * 1024 * 1024 });
const dom = r.stdout.toString('utf8');
const grab = (id) => { const m = new RegExp('<pre id="' + id + '">(data:image/[a-z]+;base64,[A-Za-z0-9+/=]+)</pre>').exec(dom); return m && Buffer.from(m[1].split(',')[1], 'base64'); };
const asset = grab('out');
if (!asset) { console.error('No se pudo leer la imagen exportada.', r.stderr.toString().slice(0, 300)); process.exit(1); }
fs.mkdirSync(path.dirname(path.resolve(out)), { recursive: true });
fs.writeFileSync(out, asset);
console.log(`escrito ${out}: ${asset.length} bytes, ${STRIP.w}x${STRIP.h} px, franja ${side}`);
if (preview) { fs.writeFileSync(preview, grab('prev')); console.log(`vista previa ${preview}`); }
