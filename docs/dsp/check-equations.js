// Readable reference. Sections 1 and 2 are enforced as a JVM test in
// app/src/test/java/com/banshee/android/dsp/GoertzelReinschTest.kt (docs/investigacion-vibracion.md §10.2).
// Section 3 (Monte Carlo bound of §10.3) is not ported.
//
// Revision numerica de las ecuaciones pasadas (Goertzel-Reinsch y deteccion) con los
// parametros reales de BANSHEE: sensor a 200 Hz, ranura de 250 ms, ventana de decision
// de 150 ms = 30 muestras, resonancia del LRA 150-235 Hz (llega aliasada).
// Sin dependencias. Uso: node check-equations.js
const f32 = Math.fround;
const f64 = (x) => x;

// LCG determinista (el mismo del script pasado) y gaussiana Box-Muller con semilla
let seed = 12345;
const lcg = () => { seed = (1103515245 * seed + 12345) & 0x7fffffff; return seed / 0x7fffffff; };
const gauss = () => { const u = Math.max(lcg(), 1e-12), v = lcg(); return Math.sqrt(-2 * Math.log(u)) * Math.cos(2 * Math.PI * v); };

function dftBinAbs(x, w0) {
  let re = 0, im = 0;
  for (let n = 0; n < x.length; n++) { re += x[n] * Math.cos(w0 * n); im -= x[n] * Math.sin(w0 * n); }
  return Math.hypot(re, im);
}
function goertzelClassic(x, w0, R) {
  const coef = R(2 * Math.cos(w0));
  let s1 = 0, s2 = 0;
  for (const xn of x) { const s0 = R(R(xn) + R(R(coef * s1) - s2)); s2 = s1; s1 = s0; }
  return Math.sqrt(Math.max(s1 * s1 + s2 * s2 - 2 * Math.cos(w0) * s1 * s2, 0));
}
function goertzelReinsch(x, w0, R, epsOverride) {
  const eps = epsOverride !== undefined ? R(epsOverride) : R(4 * Math.sin(w0 / 2) ** 2);
  let v = 0, dv = 0, vPrev = 0;
  for (const xn of x) { dv = R(R(R(xn) - R(eps * v)) + dv); const vn = R(v + dv); vPrev = v; v = vn; }
  return Math.sqrt(Math.max(v * v + vPrev * vPrev - 2 * Math.cos(w0) * v * vPrev, 0));
}
const rel = (a, ref) => (ref === 0 ? Math.abs(a) : Math.abs(a - ref) / Math.abs(ref));
const sci = (x) => x.toExponential(2);

console.log('== 1. Reproduccion de las pruebas pasadas (float64 / float32) ==');
{ // A: N=1000, k=60, tono + ruido
  const N = 1000, k = 60, w0 = (2 * Math.PI * k) / N, x = [];
  for (let n = 0; n < N; n++) x.push(Math.cos(w0 * n) + (lcg() - 0.5) * 0.3);
  const ref = dftBinAbs(x, w0);
  console.log(`A  N=${N} k=${k}: DFT ${ref.toFixed(6)} | clasico ${goertzelClassic(x, w0, f64).toFixed(6)} | Reinsch ${goertzelReinsch(x, w0, f64).toFixed(6)}`);
}
{ // B: N=50000, k=1 (w0 = 1.26e-4, el regimen donde Reinsch SI ayuda)
  const N = 50000, k = 1, w0 = (2 * Math.PI * k) / N, x = [];
  for (let n = 0; n < N; n++) x.push(Math.cos(w0 * n));
  const ref = N / 2;
  console.log(`B  w0=${sci(w0)}: error float32  clasico ${sci(rel(goertzelClassic(x, w0, f32), ref))} | Reinsch ${sci(rel(goertzelReinsch(x, w0, f32), ref))}`);
}
{ // C: eps = 4202 literal
  let v = 0, dv = 0, n = 0;
  for (; n < 40; n++) { dv = f32(f32(1 - f32(4202 * v)) + dv); v = f32(v + dv); if (!Number.isFinite(v)) break; }
  console.log(`C  eps=4202: v[n] se desborda a ${v} en n=${n}`);
}

console.log('\n== 2. Regimen REAL de BANSHEE: fs = 200 Hz, el LRA llega aliasado ==');
console.log('f_LRA   alias   w0 (rad)   eps=4sin2(w0/2)   2cos(w0)   | error float32 clasico | error float32 Reinsch   (N=30 y N=300)');
for (const fr of [150, 175, 200, 235]) {
  const fa = Math.abs(fr - 200 * Math.round(fr / 200));
  const w0 = (2 * Math.PI * fa) / 200;
  const row = [];
  for (const N of [30, 300]) {
    const x = []; for (let n = 0; n < N; n++) x.push(Math.cos(w0 * n + 0.7) + 0.05 * gauss());
    const ref = dftBinAbs(x, w0);
    row.push(`${sci(rel(goertzelClassic(x, w0, f32), ref))} | ${sci(rel(goertzelReinsch(x, w0, f32), ref))}`);
  }
  console.log(`${String(fr).padStart(4)} Hz ${String(fa).padStart(4)} Hz  ${w0.toFixed(4).padStart(8)}   ${(4 * Math.sin(w0 / 2) ** 2).toFixed(4).padStart(8)}        ${(2 * Math.cos(w0)).toFixed(4).padStart(8)}   | ${row.join('   ||   ')}`);
}
console.log('(200 Hz: alias = 0 Hz, el tono se vuelve una constante y el pasa-altos de 5 Hz lo borra)');

console.log('\n== 3. Cuanto ayudaria Goertzel frente al receptor de energia actual ==');
// Una decision Manchester compara una mitad con vibracion contra una sin vibracion.
// Ventana de decision real: 150 ms = 30 muestras. Ruido blanco, sin ecos, frecuencia conocida: es una COTA.
const N = 30, fs = 200, TRIALS = 40000;
const bank = []; for (let f = 5; f <= 95; f += 5) bank.push((2 * Math.PI * f) / fs);
function power(x, w0) { const m = dftBinAbs(x, w0); return m * m; }
function trial(snrLin, fa) {
  const A = Math.sqrt(2 * snrLin), w = (2 * Math.PI * fa) / fs, ph = 2 * Math.PI * lcg();
  const on = [], off = [];
  for (let n = 0; n < N; n++) { on.push(A * Math.cos(w * n + ph) + gauss()); off.push(gauss()); }
  const eOn = on.reduce((s, v) => s + v * v, 0), eOff = off.reduce((s, v) => s + v * v, 0);
  const gOn = power(on, w), gOff = power(off, w);
  let bOn = 0, bOff = 0; for (const wb of bank) { bOn = Math.max(bOn, power(on, wb)); bOff = Math.max(bOff, power(off, wb)); }
  return [eOn > eOff, gOn > gOff, bOn > bOff];
}
const names = ['energia (receptor actual)', 'Goertzel, frecuencia conocida', 'Goertzel, banco de 19 bins (frecuencia desconocida)'];
const curve = names.map(() => []);
console.log('SNR por muestra (dB) | error por bit:  energia   Goertzel-conocida   Goertzel-banco');
for (let db = -18; db <= 6; db += 3) {
  const snr = 10 ** (db / 10), err = [0, 0, 0];
  for (let t = 0; t < TRIALS; t++) { const fa = 10 + 50 * lcg(); trial(snr, fa).forEach((ok, i) => { if (!ok) err[i]++; }); }
  err.forEach((e, i) => curve[i].push([db, e / TRIALS]));
  console.log(`${String(db).padStart(8)}             ${err.map((e) => (100 * e / TRIALS).toFixed(1).padStart(8) + '%').join('        ')}`);
}
// SNR necesario para que una trama de 40 bits (24 datos + 16 CRC) llegue sana el 50 % de las veces: (1-BER)^40 = 0.5 -> BER = 1.7 %
function snrFor(curveI, target) {
  for (let i = 1; i < curveI.length; i++) {
    const [d0, b0] = curveI[i - 1], [d1, b1] = curveI[i];
    if (b0 >= target && b1 <= target) return d0 + ((b0 - target) * (d1 - d0)) / (b0 - b1);
  }
  return NaN;
}
console.log('\nSNR por muestra para BER = 1.7 % (trama de 40 bits sana la mitad de las veces):');
names.forEach((nm, i) => console.log(`  ${nm.padEnd(52)} ${snrFor(curve[i], 0.017).toFixed(1)} dB`));
console.log('Formulas ideales: Goertzel P = 0.5*exp(-N*SNR/4);  energia P ~ Q(sqrt(N)*SNR/2)  (N = 30)');
