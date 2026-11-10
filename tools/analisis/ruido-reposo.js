// Ruido del acelerometro en reposo, MEDIDO en el telefono con las muestras reales del sensor.
//
// Uso:  node tools/analisis/ruido-reposo.js <serial-adb> <nombre-del-sensor> [segundos=60] [salida.csv]
//   <nombre-del-sensor>: texto del sensor en `dumpsys sensorservice`, p. ej. acc_mir3da (NOTE 60)
//                        o "KX120 Accelerometer Non-wakeup" (Realme RMX2195).
//
// Requisitos:
//   - Telefono QUIETO sobre una superficie firme durante toda la medicion.
//   - App escuchando (modo rescatista -> INICIAR ESCUCHA): `dumpsys sensorservice` solo guarda las
//     ultimas 50 muestras (250 ms a 200 Hz) de un sensor ACTIVO. El script pide un volcado cada
//     ~190 ms, junta las muestras, descarta duplicados por marca de tiempo y las agrupa en tramos
//     continuos. Si un volcado tarda mas de 250 ms quedan huecos: el script informa el tiempo
//     cubierto frente al transcurrido.
//   - adb en PATH, o ADB_PATH con la ruta.
//
// Que calcula:
//   - sigma por eje, quitando la media de cada tramo.
//   - La magnitud "dynamic" de TapDetector: pasa-altos de 1 polo a 15 Hz por eje
//     (TriageEngine.TAP_HIGH_PASS_HZ) y raiz de la suma de cuadrados. Mediana, p90, p99 y maximo.
//     Se descartan las primeras 5 muestras de cada tramo (transitorio del filtro).
//   - Que fraccion de esas muestras supera el piso de golpe (TriageEngine.TAP_MIN_DYNAMIC_MS2 = 0.25).
//
// LIMITES: el volcado redondea a 0.01 m/s2 (el paso real del NOTE 60 es 0.00957 y el del Realme
// 0.00239 m/s2; ver `SeismicReceiver: geofono activo`), asi que en el Realme el ruido medido incluye
// ese redondeo. Es ruido ambiental con USB conectado, no el de un rescate real.
const { execFileSync } = require('child_process');
const fs = require('fs');
const path = require('path');

const [serial, nombre, nSeg = '60', salida] = process.argv.slice(2);
if (!serial || !nombre) {
  console.error('Uso: node tools/analisis/ruido-reposo.js <serial-adb> <nombre-del-sensor> [segundos=60] [salida.csv]');
  process.exit(1);
}
const segundos = parseFloat(nSeg);
const adb = process.env.ADB_PATH || (process.env.LOCALAPPDATA
  ? path.join(process.env.LOCALAPPDATA, 'Android', 'Sdk', 'platform-tools', 'adb.exe') : 'adb');

const HP_HZ = 15.0;       // TriageEngine.TAP_HIGH_PASS_HZ
const PISO = 0.25;        // TriageEngine.TAP_MIN_DYNAMIC_MS2
const DESCARTE = 5;       // muestras iniciales de cada tramo, por el transitorio del filtro
// Cada volcado trae las ultimas 50 muestras (250 ms); un volcado tarda ~90 ms. Con 100 ms de pausa el
// ciclo (~190 ms) es menor que la ventana y las muestras quedan SIN huecos (se descartan los duplicados).
const PAUSA_MS = parseInt(process.env.PAUSA_MS || '100', 10);

const dormir = (ms) => Atomics.wait(new Int32Array(new SharedArrayBuffer(4)), 0, 0, ms);

function volcado() {
  const out = execFileSync(adb, ['-s', serial, 'shell', 'dumpsys', 'sensorservice'], { maxBuffer: 64 * 1024 * 1024 });
  return out.toString('utf8').split(/\r?\n/);
}

function ventana(lineas) {
  const ini = lineas.findIndex((l) => l.includes('Recent Sensor events'));
  if (ini < 0) return [];
  let sec = -1;
  for (let i = ini; i < lineas.length; i++) {
    if (lineas[i].includes(nombre) && /last \d+ events/.test(lineas[i])) { sec = i; break; }
  }
  if (sec < 0) return [];
  const re = /^\s*\d+ \(ts=([\d.]+), wall=[\d:.]+\)\s+(-?[\d.]+),\s*(-?[\d.]+),\s*(-?[\d.]+),/;
  const res = [];
  for (let i = sec + 1; i < lineas.length; i++) {
    if (/last \d+ events/.test(lineas[i])) break;
    const m = re.exec(lineas[i]);
    if (m) res.push({ t: +m[1], v: [+m[2], +m[3], +m[4]] });
  }
  return res;
}

// 1. Recoger muestras durante [segundos], sin repetir ninguna (clave = marca de tiempo del sensor)
const vistos = new Map();
const t0 = Date.now();
let volcados = 0;
while ((Date.now() - t0) / 1000 < segundos) {
  for (const m of ventana(volcado())) vistos.set(m.t, m);
  volcados++;
  dormir(PAUSA_MS);
}
const todas = [...vistos.values()].sort((a, b) => a.t - b.t);
if (todas.length < 20) { console.error('Sin datos suficientes (esta la app escuchando?).'); process.exit(2); }

// 2. Tramos continuos: se corta cuando el intervalo supera 1.5 veces la mediana
const difs = [];
for (let i = 1; i < todas.length; i++) difs.push(todas[i].t - todas[i - 1].t);
const dtMed = [...difs].sort((a, b) => a - b)[Math.floor(difs.length / 2)];
const tramos = [[todas[0]]];
for (let i = 1; i < todas.length; i++) {
  if (todas[i].t - todas[i - 1].t > 1.5 * dtMed) tramos.push([]);
  tramos[tramos.length - 1].push(todas[i]);
}

// 3. sigma por eje y magnitud tras el pasa-altos de TapDetector
const rc = 1 / (2 * Math.PI * HP_HZ);
const sumSq = [0, 0, 0];
let nSigma = 0;
const dyn = [];
const dynT = [];
for (const s of tramos) {
  if (s.length < DESCARTE + 5) continue;
  const media = [0, 1, 2].map((a) => s.reduce((acc, m) => acc + m.v[a], 0) / s.length);
  for (const m of s) { for (let a = 0; a < 3; a++) sumSq[a] += (m.v[a] - media[a]) ** 2; nSigma++; }
  const prevIn = s[0].v.slice();
  const prevOut = [0, 0, 0];
  for (let n = 1; n < s.length; n++) {
    const alpha = rc / (rc + (s[n].t - s[n - 1].t));
    let q = 0;
    for (let a = 0; a < 3; a++) {
      const y = alpha * (prevOut[a] + s[n].v[a] - prevIn[a]);
      prevIn[a] = s[n].v[a]; prevOut[a] = y; q += y * y;
    }
    if (n >= DESCARTE) { const v = Math.sqrt(q); dyn.push(v); dynT.push({ t: s[n].t, v }); }
  }
}
if (!dyn.length) { console.error('Sin tramos utilizables.'); process.exit(3); }

// Episodios: muestras seguidas con dynamic >= PISO (separadas menos de 100 ms). Con golpes reales
// son los golpes; en reposo, las perturbaciones. Se lista el pico, la duracion y el momento.
const episodios = [];
for (const m of dynT) {
  if (m.v < PISO) continue;
  const ult = episodios[episodios.length - 1];
  if (ult && m.t - ult.fin < 0.1) { ult.fin = m.t; ult.pico = Math.max(ult.pico, m.v); ult.n++; }
  else episodios.push({ ini: m.t, fin: m.t, pico: m.v, n: 1 });
}

const ord = [...dyn].sort((a, b) => a - b);
const pct = (p) => ord[Math.min(ord.length - 1, Math.floor(p * ord.length))];
const sobre = dyn.filter((v) => v >= PISO).length;
const durMed = (todas[todas.length - 1].t - todas[0].t);
console.log(`sensor: ${nombre}  serial: ${serial}  volcados: ${volcados}  muestras unicas: ${todas.length}  tramos: ${tramos.length}`);
console.log(`intervalo mediano entre muestras: ${(dtMed * 1000).toFixed(3)} ms; tiempo transcurrido: ${durMed.toFixed(1)} s; tiempo cubierto: ${(todas.length * dtMed).toFixed(1)} s`);
console.log(`sigma por eje (m/s2, sin la media de cada tramo): x ${Math.sqrt(sumSq[0] / nSigma).toFixed(4)}  y ${Math.sqrt(sumSq[1] / nSigma).toFixed(4)}  z ${Math.sqrt(sumSq[2] / nSigma).toFixed(4)}`);
console.log(`dynamic tras pasa-altos de ${HP_HZ} Hz (m/s2): mediana ${pct(0.5).toFixed(4)}  p90 ${pct(0.9).toFixed(4)}  p99 ${pct(0.99).toFixed(4)}  max ${ord[ord.length - 1].toFixed(4)}  (n=${dyn.length})`);
console.log(`muestras con dynamic >= ${PISO}: ${sobre} de ${dyn.length} (${(100 * sobre / dyn.length).toFixed(2)} %)`);
console.log(`episodios con dynamic >= ${PISO}: ${episodios.length}` + (episodios.length ? ' (segundo desde el inicio, duracion, pico):' : ''));
for (const e of episodios.slice(0, 25)) {
  console.log(`  t=${(e.ini - todas[0].t).toFixed(2)} s  dur=${((e.fin - e.ini + dtMed) * 1000).toFixed(0)} ms  muestras=${e.n}  pico=${e.pico.toFixed(3)} m/s2`);
}
if (salida) {
  fs.writeFileSync(salida, ['t_s,x,y,z', ...todas.map((m) => `${m.t},${m.v.join(',')}`)].join('\n') + '\n');
  console.log(`muestras crudas guardadas en ${salida}`);
}
