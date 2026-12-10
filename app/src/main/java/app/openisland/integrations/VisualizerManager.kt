package app.openisland.integrations

import android.content.Context
import android.media.audiofx.Visualizer
import app.openisland.core.IslandStore
import app.openisland.util.Permissions
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min

/**
 * Real audio visualiser using android.media.audiofx.Visualizer on the global output mix (session 0).
 * Android requires RECORD_AUDIO for this. Some devices / OEM ROMs refuse session 0 — then we report
 * failure and the UI falls back to the animated bars.
 */
object VisualizerManager {
    private var visualizer: Visualizer? = null
    private val smoothed = FloatArray(BANDS)
    var failed = false
        private set

    private const val BANDS = 5

    fun start(context: Context) {
        if (visualizer != null || failed) return
        if (!Permissions.hasRecordAudio(context)) return
        try {
            val v = Visualizer(0)
            v.setEnabled(false)
            val range = Visualizer.getCaptureSizeRange()
            v.setCaptureSize(min(max(256, range[0]), range[1]))
            v.setDataCaptureListener(object : Visualizer.OnDataCaptureListener {
                override fun onWaveFormDataCapture(vis: Visualizer?, waveform: ByteArray?, samplingRate: Int) {}
                override fun onFftDataCapture(vis: Visualizer?, fft: ByteArray?, samplingRate: Int) {
                    if (fft != null) process(fft)
                }
            }, min(Visualizer.getMaxCaptureRate(), 20_000), false, true)
            v.setEnabled(true)
            visualizer = v
        } catch (t: Throwable) {
            failed = true
            stop()
        }
    }

    fun stop() {
        runCatching { visualizer?.setEnabled(false) }
        runCatching { visualizer?.release() }
        visualizer = null
        smoothed.fill(0f)
        IslandStore.setVisualizer(FloatArray(BANDS))
    }

    fun resetFailure() { failed = false }

    private fun process(fft: ByteArray) {
        val n = fft.size / 2
        if (n < 8) return
        val out = FloatArray(BANDS)
        // Logarithmic band edges over the lower half of the spectrum (where music energy is).
        val edges = IntArray(BANDS + 1) { i ->
            val f = i.toFloat() / BANDS
            (1 + (Math.pow((n / 2).toDouble(), f.toDouble()) - 1)).toInt().coerceIn(1, n - 1)
        }
        for (b in 0 until BANDS) {
            var sum = 0f
            var count = 0
            for (k in edges[b] until max(edges[b] + 1, edges[b + 1])) {
                val re = fft[2 * k].toFloat()
                val im = fft[2 * k + 1].toFloat()
                sum += hypot(re, im)
                count++
            }
            val mag = if (count > 0) sum / count else 0f
            val db = (ln(1f + mag) / ln(129f)).coerceIn(0f, 1f)
            smoothed[b] = if (db > smoothed[b]) db * 0.7f + smoothed[b] * 0.3f else smoothed[b] * 0.82f + db * 0.18f
            out[b] = smoothed[b]
        }
        IslandStore.setVisualizer(out)
    }
}
