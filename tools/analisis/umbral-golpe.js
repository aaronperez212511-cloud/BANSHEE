// Analisis del piso de golpe (TriageEngine.TAP_MIN_DYNAMIC_MS2) a partir de un registro real.
//
// Uso:  node tools/analisis/umbral-golpe.js <logcat.txt> [<logcat2.txt> ...]
// Guardar el registro con:  adb logcat -d -v time > logcat.txt   (acepta UTF-8 o UTF-16LE).
//
// Lee tres tipos de linea de TriageEngine y no inventa nada: solo resume lo que quedo escrito.
//   "DIAG estado: dynamic=.. sta=.. lta=.. ratio=.. awaiting=true"  -> senal cada 0.5 s mientras escucha
//   "golpe ignorado (BELOW_FLOOR|WARMUP) pico=.. fondo=.."         -> eventos que NO contaron
//   "golpe detectado #N (STA/LTA ratio=..)"                         -> golpes que SI contaron
//
// Limite: con la app tal como esta, el registro no guarda el pico de los golpes contados ni muestras
// crudas; sin eso no se pueden fijar REARM_SAMPLES ni RECENT_SAMPLES de TapDetector.
const fs = require('fs');

const files = process.argv.slice(2);
if (files.length === 0) {
  console.error('Uso: node tools/analisis/umbral-golpe.js <logcat.txt> [<logcat2.txt> ...]');
  process.exit(1);
}

const estadoRe = /DIAG estado: dynamic=([\d.]+) sta=([\d.]+) lta=([\d.]+) ratio=([\d.]+) awaiting=(true|false)/;
const ignoradoRe = /golpe ignorado \((\w+)\) pico=([\d.]+) fondo=([\d.]+)/;
const detectadoRe = /golpe detectado #\d+ \(STA\/LTA ratio=([\d.]+)\)/;

function leer(ruta) {
  const buf = fs.readFileSync(ruta);
  const utf16 = buf.length > 1 && buf[0] === 0xff && buf[1] === 0xfe;
  return buf.toString(utf16 ? 'utf16le' : 'utf8').split(/\r?\n/);
}

const quieto = [];
const ignorados = [];
const contados = [];
for (const ruta of files) {
  for (const linea of leer(ruta)) {
    let m;
    if (linea.indexOf('DIAG estado') >= 0 && (m = estadoRe.exec(linea)) && m[5] === 'true') {
      quieto.push({ dyn: +m[1], lta: +m[3] });
    } else if (linea.indexOf('golpe ignorado') >= 0 && (m = ignoradoRe.exec(linea))) {
      ignorados.push({ motivo: m[1], pico: +m[2], fondo: +m[3] });
    } else if (linea.indexOf('golpe detectado') >= 0 && (m = detectadoRe.exec(linea))) {
      contados.push({ ratio: +m[1] });
    }
  }
}

const pct = (a, p) => {
  const s = [...a].sort((x, y) => x - y);
  return s.length ? s[Math.min(s.length - 1, Math.floor(p * s.length))] : NaN;
};

// Reposo = fondo (LTA) bajo: telefono quieto. El corte 0.06 m/s2 es el del analisis del 10 nov 2026.
const reposo = quieto.filter((q) => q.lta < 0.06);
const dyn = reposo.map((q) => q.dyn);
console.log(`archivos: ${files.join(', ')}`);
console.log(`muestras de reposo (escuchando, LTA < 0.06 m/s2): ${dyn.length}`);
if (dyn.length) {
  console.log(`  senal: mediana ${pct(dyn, 0.5).toFixed(3)}  p90 ${pct(dyn, 0.9).toFixed(3)}  p99 ${pct(dyn, 0.99).toFixed(3)}  max ${Math.max(...dyn).toFixed(3)} m/s2`);
  const ltas = reposo.map((q) => q.lta);
  console.log(`  fondo (LTA): mediana ${pct(ltas, 0.5).toFixed(3)}  p90 ${pct(ltas, 0.9).toFixed(3)}  max ${Math.max(...ltas).toFixed(3)} m/s2`);
}

const bajo = ignorados.filter((e) => e.motivo === 'BELOW_FLOOR').sort((a, b) => a.pico - b.pico);
console.log(`\neventos que dispararon STA/LTA y no llegaron al piso (BELOW_FLOOR): ${bajo.length}`);
console.log('  picos (m/s2) [fondo previo]: ' + bajo.map((e) => `${e.pico.toFixed(2)}[${e.fondo.toFixed(3)}]`).join('  '));
const warm = ignorados.filter((e) => e.motivo === 'WARMUP').map((e) => e.pico.toFixed(2));
console.log(`  durante el warmup: ${warm.join(' ')}`);
console.log(`\ngolpes contados: ${contados.length}` + (contados.length ? `, razon STA/LTA minima ${Math.min(...contados.map((c) => c.ratio)).toFixed(1)}` : ''));
