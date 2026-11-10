// Recorta el cartel aprobado (globo, teléfono, anillos, rocas, códigos y el título BANSHEE) de la imagen
// original y difumina sus bordes para que se funda con el fondo de la app. Usa los píxeles reales de la
// imagen: nada se redibuja.
//
//   node export-poster.js <imagen.jpg> <salida.webp> [vista-previa.png]
//
// La región empieza bajo el letrero superior y termina en la base del título, así que el letrero
// ("VARIANTE 6: RESONANCIA GLOBAL") queda fuera. El subtítulo tampoco se recorta: la app lo escribe como
// texto, para poder traducirlo y leerlo con lector de pantalla.
//
// Necesita Microsoft Edge o Chrome (variable EDGE_PATH para otra ruta).
const fs = require('fs');
const os = require('os');
const path = require('path');
const { spawnSync } = require('child_process');

const [inp, out, preview] = process.argv.slice(2);
if (!inp || !out) { console.error('Uso: node export-poster.js <imagen.jpg> <salida.webp> [vista-previa.png]'); process.exit(1); }

// Píxeles de la imagen original (1568 x 875)
const CROP = { x: 296, y: 80, w: 984, h: 714 };
// Difuminado de los bordes, en píxeles de la imagen. El lateral es ancho arriba (ahí el fondo de la imagen es casi negro y debe fundirse con el de la app) y angosto en las filas del título, que llega casi de borde a borde. 'narrowFrom' y 'narrowSpan' dan la fila donde el lateral pasa de ancho a angosto.
const FEATHER = { sideWide: 150, sideNarrow: 14, narrowFrom: 520, narrowSpan: 80, top: 26, bottom: 8 };
const BACKDROP = '#0B0320';   // color del fondo de la app, solo para la vista previa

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
var CROP = ${JSON.stringify(CROP)}, F = ${JSON.stringify(FEATHER)};
var img = new Image();
img.onload = function () {
  var W = CROP.w, H = CROP.h;
  var c = document.getElementById('c'); c.width = W; c.height = H;
  var g = c.getContext('2d'); g.imageSmoothingQuality = 'high';
  g.drawImage(img, CROP.x, CROP.y, CROP.w, CROP.h, 0, 0, W, H);

  function smooth(t) { t = Math.max(0, Math.min(1, t)); return t * t * (3 - 2 * t); }
  // Máscara de alfa: una rampa lateral por fila, más ancha arriba que en el título
  var m = document.createElement('canvas'); m.width = W; m.height = H;
  var mg = m.getContext('2d');
  for (var y = 0; y < H; y++) {
    var f = F.sideNarrow + (F.sideWide - F.sideNarrow) * (1 - smooth((y - F.narrowFrom) / F.narrowSpan));
    var gr = mg.createLinearGradient(0, 0, W, 0);
    [0, 0.25, 0.5, 0.75, 1].forEach(function (t) {
      var a = smooth(t);
      gr.addColorStop(t * f / W, 'rgba(0,0,0,' + a.toFixed(4) + ')');
      gr.addColorStop(1 - f / W + t * f / W, 'rgba(0,0,0,' + (1 - a).toFixed(4) + ')');
    });
    mg.fillStyle = gr; mg.fillRect(0, y, W, 1);
  }
  g.globalCompositeOperation = 'destination-in';
  g.drawImage(m, 0, 0);
  var v = g.createLinearGradient(0, 0, 0, H);
  [0, 0.25, 0.5, 0.75, 1].forEach(function (t) {
    var a = smooth(t);
    v.addColorStop(t * F.top / H, 'rgba(0,0,0,' + a.toFixed(4) + ')');
    v.addColorStop(1 - F.bottom / H + t * F.bottom / H, 'rgba(0,0,0,' + (1 - a).toFixed(4) + ')');
  });
  g.fillStyle = v; g.fillRect(0, 0, W, H);  g.globalCompositeOperation = 'source-over';

  document.getElementById('out').textContent = c.toDataURL('image/webp', 0.92);
  var p = document.getElementById('p'); p.width = W; p.height = H;
  var pg = p.getContext('2d'); pg.fillStyle = '${BACKDROP}'; pg.fillRect(0, 0, W, H); pg.drawImage(c, 0, 0);
  document.getElementById('prev').textContent = p.toDataURL('image/png');
};
img.src = 'data:image/jpeg;base64,${b64}';
</script>`;

const tmp = path.join(os.tmpdir(), 'banshee-poster-export.html');
fs.writeFileSync(tmp, html, 'utf8');
const r = spawnSync(edge, ['--headless=new', '--disable-gpu', '--dump-dom', '--virtual-time-budget=6000',
  'file:///' + tmp.replace(/\\/g, '/')], { maxBuffer: 512 * 1024 * 1024 });
const dom = r.stdout.toString('utf8');
const grab = (id) => { const m = new RegExp('<pre id="' + id + '">(data:image/[a-z]+;base64,[A-Za-z0-9+/=]+)</pre>').exec(dom); return m && Buffer.from(m[1].split(',')[1], 'base64'); };
const asset = grab('out');
if (!asset) { console.error('No se pudo leer la imagen exportada.', r.stderr.toString().slice(0, 300)); process.exit(1); }
fs.mkdirSync(path.dirname(path.resolve(out)), { recursive: true });
fs.writeFileSync(out, asset);
console.log(`escrito ${out}: ${asset.length} bytes, ${CROP.w}x${CROP.h} px, relación ${(CROP.w / CROP.h).toFixed(4)}`);
if (preview) { fs.writeFileSync(preview, grab('prev')); console.log(`vista previa ${preview}`); }
