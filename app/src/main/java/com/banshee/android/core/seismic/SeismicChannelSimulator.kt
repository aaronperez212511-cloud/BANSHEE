package com.banshee.android.core.seismic

import com.banshee.android.core.acoustic.SeismicFrame
import kotlin.math.PI
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Material de una placa (losa o tabla) para la teoria de placa delgada.
 *
 * @property youngModulusPa Modulo de Young E (Pa)
 * @property densityKgM3    Densidad rho (kg/m^3)
 * @property poissonRatio   Coeficiente de Poisson nu
 * @property lossFactor     Factor de perdida eta = 2*zeta (amortiguamiento interno)
 */
data class PlateMaterial(
    val name: String,
    val youngModulusPa: Double,
    val densityKgM3: Double,
    val poissonRatio: Double,
    val lossFactor: Double
) {
    companion object {
        /**
         * Concreto sin grietas.
         * - E = 4700*sqrt(f'c) MPa con f'c = 30 MPa -> 25.7 GPa (ACI 318).
         * - rho = 2400 kg/m^3 y nu = 0.2: valores de la investigacion
         *   (docs/investigacion-vibracion.md §2, teoria de placas de Cremer/Heckl,
         *   https://link.springer.com/book/10.1007/978-3-662-10121-6).
         * - eta = 0.01: zeta = 0.1-1.0 % -> eta = 0.002-0.02
         *   (https://www.mdpi.com/2504-477X/9/6/254). Se toma el centro del rango.
         */
        val CONCRETE = PlateMaterial(
            name = "concreto",
            youngModulusPa = 4700.0 * sqrt(30.0) * 1e6,
            densityKgM3 = 2400.0,
            poissonRatio = 0.2,
            lossFactor = 0.01
        )

        /**
         * Madera (Douglas-fir, 12 % de humedad).
         * - E = 1.95e6 psi = 13.4 GPa y rho = 538 kg/m^3: Wood Handbook (USDA FPL),
         *   resumido en https://builderology.com/wood-species/douglas-fir/
         * - nu = 0.40 (nu_LT, madera de baja densidad):
         *   https://sonelastic.com/en/fundamentals/tables-of-materials-properties/woods
         * - eta = 0.01: Ashby da 0.01-0.1 para madera (citado en
         *   https://www.researchgate.net/figure/Determination-of-the-loss-factor-tan-d-from-the-storage-modulus-E-and-the-loss-modulus-E_fig4_325984656).
         *   Se toma el extremo bajo: la perdida por material casi no pesa a < 1 m.
         * shortcut: la madera es ortotropa y se modela isotropa con E a lo largo
         * de la fibra (sobreestima la rigidez -> subestima la senal); una tabla real
         * es finita, no infinita. Medir en telefono antes de creer el numero.
         */
        val WOOD = PlateMaterial(
            name = "madera",
            youngModulusPa = 13.4e9,
            densityKgM3 = 538.0,
            poissonRatio = 0.40,
            lossFactor = 0.01
        )
    }
}

/**
 * Simulador del canal sismico: lo que el acelerometro del rescatista mide
 * cuando el LRA de la victima transmite una trama OOK por una losa o tabla.
 *
 * Modela la senal REAL del hardware, no una idealizada:
 *   - El LRA vibra a su resonancia [lraResonanceHz] durante cada simbolo "1".
 *   - El acelerometro muestrea a [sampleRate]. Se muestrea la senal tal cual,
 *     asi que el aliasing ocurre igual que en el telefono.
 *   - El LRA vibra en el plano del telefono (eje X); la gravedad esta en Z.
 *
 * Geometria (dos conceptos distintos):
 *   - [slabThicknessMeters] = grosor de la losa h. Cruzar el grosor cuesta
 *     ~0 dB: h <= 0.2 m es mucho menor que la longitud de onda de flexion
 *     (~2.3 m a 175 Hz), asi que ambas caras se mueven juntas (placa delgada).
 *     El grosor cambia la rigidez de la placa y con ella k_B.
 *   - [horizontalDistanceMeters] = distancia r sobre la losa entre el punto bajo
 *     el LRA y el receptor. r = 0 es "un telefono justo encima del otro".
 *
 * Validez: el modelo es una placa INFINITA sin grietas (sin bordes, sin campo
 * reverberante, sin perdidas en vigas o muros). En r = 0 vale, porque la movilidad
 * de placa infinita es la movilidad media de punto de una placa finita. Una losa
 * real termina cada pocos metros; por eso la UI y el barrido llegan solo hasta
 * [MAX_DISTANCE_M]. Mas alla, el resultado es extrapolacion de placa infinita sin
 * validar: no es una prediccion de campo. Aun dentro del tope falta el campo
 * reverberante: medir en telefono.
 *
 * Canal:
 *   1. ATENUACION = dispersion geometrica + perdida por material + grietas.
 *      Ver [attenuationDb].
 *   2. MULTITRAYECTO: [echoCount] ecos de 1-20 muestras con ganancia 0.6/k.
 *      Sin fuente: medir en telefono (tiempo de caida tras el ultimo "1").
 *   3. RUIDO: piso ABSOLUTO por eje, en unidades del sensor: densidad
 *      [noiseDensityUgPerRtHz] (µg/√Hz) por la raiz del ancho de banda (fs/2).
 *      No depende de la distancia.
 *
 * Fuente en unidades fisicas (m/s^2, como SensorEvent.values):
 *   a0 = omega * F * Y_inf, con F = [lraForceN] * [perpendicularForceFraction] y
 *   Y_inf = 1/(8*sqrt(D*m'')) la movilidad de punto de una placa infinita
 *   (Cremer/Heckl). Es la aceleracion de la losa justo bajo el LRA, no la del
 *   chasis del telefono (que es ~1 g; en concreto quedan 0.15-0.6 mg por newton).
 */
class SeismicChannelSimulator(
    private val horizontalDistanceMeters: Double = 0.0,
    private val slabThicknessMeters: Double = 0.15,
    private val plate: PlateMaterial = PlateMaterial.CONCRETE,
    /** Perdida extra por grietas o uniones (dB). Escenario, sin fuente: medir en telefono. */
    private val crackLossDb: Double = 0.0,
    /**
     * Fuerza del LRA (N, amplitud). 1.0-1.7 N = 1-1.7 g medidos sobre una masa de
     * prueba de 100 g (https://pages.boreas.ca/blog/piezo-haptics/boreas-technologies-piezo-driver-ic-vs-linear-resonant-actuator-lra-haptic-technologies-showdown-part-2,
     * https://www.precisionmicrodrives.com/using-normalised-vibration-amplitudes).
     * Sin fuente si el dato es pico o RMS: se toma como pico (si es RMS la senal real es 3 dB mayor).
     */
    private val lraForceN: Double = DEFAULT_LRA_FORCE_N,
    /**
     * Fraccion de la fuerza perpendicular a la losa (0-1). El LRA vibra en el plano
     * del telefono. Sin fuente: medir en telefono (acostado vs de canto).
     * 1.0 = cota superior (mejor caso).
     */
    private val perpendicularForceFraction: Double = 1.0,
    /**
     * Densidad de ruido del acelerometro (µg/√Hz). 150 = ST LIS3DSH
     * (https://community.st.com/mems-sensors-48/lis3dsh-equivalent-model-and-noise-spectral-density-49614);
     * 60 = ST LSM6DSV (https://st.com/content/dam/ces23/pdf/new-imu-presentation-ces-2023.pdf).
     * MiraMEMS del NOTE 60: sin fuente, medir en telefono (60 s quieto, sigma por eje).
     */
    private val noiseDensityUgPerRtHz: Double = DEFAULT_NOISE_DENSITY_UG,
    private val lraResonanceHz: Double = DEFAULT_LRA_RESONANCE_HZ,
    private val sampleRate: Double = SeismicReceiver.SAMPLE_RATE,
    private val echoCount: Int = 8,
    private val seed: Long = 42L
) {

    companion object {
        // ~175 Hz es la resonancia tipica de un LRA de telefono
        // (https://www.precisionmicrodrives.com/quick-lra-debugging). La real se
        // registra en el log del transmisor (Vibrator.getResonantFrequency).
        const val DEFAULT_LRA_RESONANCE_HZ = 175.0
        const val GRAVITY = 9.81

        // Tope de distancia horizontal de la UI y del barrido (m), ~ un claro de losa.
        // Tope elegido por el equipo, sin fuente medida. Ver KDoc de la clase.
        const val MAX_DISTANCE_M = 6.0

        // Distancias del barrido de PipelineSweepTest (m). La pantalla del simulador usa la misma lista
        // para derivar sus semillas, de modo que el mapa de casos reproduzca app/sweep-result.txt.
        val SWEEP_DISTANCES_M = listOf(0.0, 0.25, 0.5, 1.0, 2.0, 4.0, MAX_DISTANCE_M)

        // Extremo bajo de 1.0-1.7 N (ver lraForceN)
        const val DEFAULT_LRA_FORCE_N = 1.0

        // ST LIS3DSH, 150 µg/√Hz (ver noiseDensityUgPerRtHz)
        const val DEFAULT_NOISE_DENSITY_UG = 150.0

        /**
         * Movilidad de punto de placa infinita Y = 1/(8*sqrt(D*m'')) en m/(N*s).
         * Calculo (Cremer/Heckl). Concreto 15 cm: 2.4e-6.
         */
        fun pointMobility(plate: PlateMaterial, thicknessM: Double): Double =
            1.0 / (8.0 * sqrt(bendingStiffness(plate, thicknessM) * plate.densityKgM3 * thicknessM))

        // 20*log10(e)/4: una onda de flexion con perdida eta pierde
        // exp(-eta*k_B*r/4) de amplitud. Calculo: 8.686/4 = 2.17 dB.
        private val BENDING_LOSS_DB_PER_ETA_K_M = 20.0 / ln(10.0) / 4.0

        /** Rigidez a flexion D = E*h^3 / (12*(1 - nu^2)) en N*m. Teoria de placa delgada. */
        fun bendingStiffness(plate: PlateMaterial, thicknessM: Double): Double =
            plate.youngModulusPa * thicknessM.pow(3) / (12.0 * (1.0 - plate.poissonRatio * plate.poissonRatio))

        /**
         * Numero de onda de flexion k_B = sqrt(omega) * (m''/D)^(1/4) en rad/m,
         * con m'' = rho*h. Calculo, teoria de placa delgada (Cremer/Heckl).
         * Concreto 15 cm a 175 Hz: 2.76 rad/m.
         */
        fun bendingWavenumber(plate: PlateMaterial, thicknessM: Double, frequencyHz: Double): Double {
            val omega = 2.0 * PI * frequencyHz
            val massPerArea = plate.densityKgM3 * thicknessM
            return sqrt(omega) * (massPerArea / bendingStiffness(plate, thicknessM)).pow(0.25)
        }

        /**
         * Caida geometrica de una placa infinita (onda cilindrica), relativa al punto
         * de excitacion: |H0(k*r)| ~ sqrt(2/(pi*k*r)) -> 10*log10(pi*k*r/2) dB,
         * -3 dB por cada vez que se duplica r. Calculo, campo lejano.
         * shortcut: se usa la asintota de campo lejano con piso en 0 dB; frente a la
         * funcion de Hankel exacta exagera la perdida hasta ~1 dB para k*r = 1-2
         * (calculo con J0, Y0, K0 tabulados). Cambiar a la exacta si r < 1 m importa.
         */
        fun geometricLossDb(wavenumber: Double, distanceM: Double): Double {
            val kr = wavenumber * distanceM
            return if (kr <= 2.0 / PI) 0.0 else 10.0 * log10(PI * kr / 2.0)
        }
    }

    private val rng = Random(seed)

    /** Numero de onda de flexion de esta placa a la resonancia del LRA (rad/m). */
    val bendingWavenumber: Double = bendingWavenumber(plate, slabThicknessMeters, lraResonanceHz)

    /**
     * Perdida entre el punto bajo el LRA y el receptor, en dB:
     *   - Dispersion geometrica: [geometricLossDb] (-3 dB por duplicar r).
     *   - Material: 2.17 * eta * k_B * r. Concreto 15 cm, 175 Hz, eta 0.002-0.02:
     *     0.01-0.12 dB/m (calculo con eta de https://www.mdpi.com/2504-477X/9/6/254).
     *     Reemplaza el modelo anterior f/100 dB/m, que no tenia fuente.
     *   - Grosor de la losa: 0 dB (placa delgada, ver KDoc de la clase).
     *   - Malla de acero: 0 dB, por eso no es parametro. Fuente: tesis
     *     (https://d-nb.info/1286979579/34), la varilla REDUCE el amortiguamiento
     *     del concreto sin grietas.
     *   - Grietas/uniones: [crackLossDb], escenario sin fuente.
     */
    val attenuationDb: Double
        get() = geometricLossDb(bendingWavenumber, horizontalDistanceMeters) +
            BENDING_LOSS_DB_PER_ETA_K_M * plate.lossFactor * bendingWavenumber * horizontalDistanceMeters +
            crackLossDb

    /**
     * Amplitud de aceleracion de la losa justo bajo el LRA (m/s^2): omega*F*Y_inf.
     * Concreto 15 cm, 175 Hz, 1 N: 2.64e-3 m/s^2 (269 µg).
     */
    val sourceAccelerationMs2: Double =
        2.0 * PI * lraResonanceHz * lraForceN * perpendicularForceFraction *
            pointMobility(plate, slabThicknessMeters)

    /** Desviacion del ruido por muestra y por eje (m/s^2) = densidad * sqrt(fs/2). */
    val noiseSigmaMs2: Double = noiseDensityUgPerRtHz * 1e-6 * GRAVITY * sqrt(sampleRate / 2.0)

    /** SNR por muestra en r = 0 (justo encima del LRA): (a0^2/2) / sigma^2. */
    val contactSnrDb: Double =
        10.0 * log10(sourceAccelerationMs2 * sourceAccelerationMs2 / 2.0 / (noiseSigmaMs2 * noiseSigmaMs2))

    /** SNR por muestra que llega al receptor por el camino directo. */
    val receivedSnrDb: Double get() = contactSnrDb - attenuationDb

    /**
     * Genera la grabacion del acelerometro para una trama.
     *
     * @param symbols Simbolos OOK de [SeismicFrame.symbols]
     * @param leadInMs Silencio antes de la trama (el receptor ya escuchaba)
     * @param tailMs   Silencio despues de la trama
     */
    fun propagate(symbols: IntArray, leadInMs: Long = 2_000L, tailMs: Long = 2_000L): ChannelRecording {
        val totalMs = leadInMs + symbols.size * SeismicFrame.SLOT_MS + tailMs
        val n = (totalMs * sampleRate / 1000.0).toInt()
        val phase = rng.nextDouble(0.0, 2 * PI)

        // 1. Senal del LRA en la fuente, muestreada (con aliasing real)
        val source = DoubleArray(n) { i ->
            val tMs = i * 1000.0 / sampleRate
            val rel = tMs - leadInMs
            if (rel < 0) return@DoubleArray 0.0
            val slot = (rel / SeismicFrame.SLOT_MS).toInt()
            if (slot >= symbols.size || symbols[slot] != 1) return@DoubleArray 0.0
            val local = rel - slot * SeismicFrame.SLOT_MS
            if (local >= SeismicFrame.SYMBOL_ON_MS) return@DoubleArray 0.0
            sourceAccelerationMs2 * sin(2 * PI * lraResonanceHz * (tMs / 1000.0) + phase)
        }

        // 2. Atenuacion
        val gain = 10.0.pow(-attenuationDb / 20.0)
        val attenuated = DoubleArray(n) { source[it] * gain }

        // 3. Multitrayecto. Sin fuente: numero, retardos y ganancias son de modelo.
        val received = attenuated.copyOf()
        for (echo in 1..echoCount) {
            val delay = rng.nextInt(1, 20)
            val g = 0.6 / echo * rng.nextDouble(0.5, 1.0)
            for (i in 0 until n - delay) received[i + delay] += attenuated[i] * g
        }

        // 4. Ruido absoluto por eje, en m/s^2
        val sigma = noiseSigmaMs2

        val dtNs = (1e9 / sampleRate).toLong()
        return ChannelRecording(
            timestampsNs = LongArray(n) { it * dtNs },
            ax = DoubleArray(n) { received[it] + gaussian() * sigma },
            ay = DoubleArray(n) { gaussian() * sigma },
            az = DoubleArray(n) { GRAVITY + gaussian() * sigma },
            frameStartNs = leadInMs * 1_000_000L,
            attenuationDb = attenuationDb,
            receivedSnrDb = receivedSnrDb
        )
    }

    /** Ruido gaussiano via Box-Muller. */
    private fun gaussian(): Double {
        val u1 = rng.nextDouble().coerceAtLeast(1e-12)
        val u2 = rng.nextDouble()
        return sqrt(-2.0 * ln(u1)) * kotlin.math.cos(2.0 * PI * u2)
    }
}

/** Muestras del acelerometro simulado (mismas unidades que SensorEvent.values). */
class ChannelRecording(
    val timestampsNs: LongArray,
    val ax: DoubleArray,
    val ay: DoubleArray,
    val az: DoubleArray,
    val frameStartNs: Long,
    val attenuationDb: Double,
    val receivedSnrDb: Double
)
