package com.hayeon.wakemission.mission

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.util.Log
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import com.hayeon.wakemission.model.Difficulty
import com.hayeon.wakemission.ui.Ui
import java.util.concurrent.Executors

/**
 * 색상 코드 맞추기 미션. CameraX 실시간 미리보기의 가운데 40% 영역을
 * 선형 RGB 로 평균 내 CIE Lab ΔE 로 판정한다. 촬영 이미지는 저장·전송하지 않는다.
 */
class ColorMissionView(
    context: Context,
    private val difficulty: Difficulty,
    private val targetHex: String,
    private val onPassed: (Double) -> Unit,
    private val onUnavailable: (String) -> Unit
) : LinearLayout(context) {

    private val target = ColorPalette.byHex(targetHex)
    private val targetLab = target.lab
    private val threshold = difficulty.deltaEThreshold

    private val previewView = PreviewView(context).apply {
        scaleType = PreviewView.ScaleType.FILL_CENTER
        implementationMode = PreviewView.ImplementationMode.COMPATIBLE
    }
    private val guide = GuideOverlay(context)
    private val statusText: TextView
    private val executor = Executors.newSingleThreadExecutor()
    private var provider: ProcessCameraProvider? = null
    private var lastLab: DoubleArray? = null
    private var lastUpdateAt = 0L
    private var passed = false
    private var started = false

    init {
        orientation = VERTICAL
        setPadding(Ui.dp(context, 16f), Ui.dp(context, 8f), Ui.dp(context, 16f), Ui.dp(context, 16f))

        addView(Ui.text(context, "이 색을 찾아 가운데 네모 안에 비춰 주세요", 15f, Ui.MUTED))

        val header = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        header.setPadding(0, Ui.dp(context, 8f), 0, Ui.dp(context, 10f))

        val swatch = View(context).apply {
            background = Ui.rounded(Color.parseColor(target.hex), 12f, context, strokeColor = 0xFFFFFFFF.toInt(), strokeDp = 2f)
            layoutParams = LinearLayout.LayoutParams(Ui.dp(context, 56f), Ui.dp(context, 56f))
        }
        header.addView(swatch)

        val labels = LinearLayout(context).apply {
            orientation = VERTICAL
            setPadding(Ui.dp(context, 14f), 0, 0, 0)
        }
        labels.addView(Ui.text(context, target.name, 20f, Ui.TEXT, bold = true))
        labels.addView(Ui.text(context, target.hex.uppercase(), 16f, Ui.ACCENT, bold = true))
        header.addView(labels)
        addView(header)

        val previewBox = FrameLayout(context)
        previewBox.addView(
            previewView,
            FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
        )
        previewBox.addView(
            guide,
            FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
        )
        previewBox.layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
        )
        addView(previewBox)

        statusText = Ui.text(
            context,
            "카메라를 준비하는 중이에요…",
            14f,
            Ui.MUTED,
            gravity = Gravity.CENTER
        )
        statusText.setPadding(0, Ui.dp(context, 10f), 0, Ui.dp(context, 6f))
        addView(statusText)

        val shoot = Ui.actionButton(context, "촬영", filled = true) { judge() }
        shoot.layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        )
        addView(shoot)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (!started) {
            started = true
            startCamera()
        }
    }

    override fun onDetachedFromWindow() {
        try {
            provider?.unbindAll()
        } catch (_: Exception) {
        }
        executor.shutdownNow()
        super.onDetachedFromWindow()
    }

    private fun startCamera() {
        val ctx = context
        val owner = ctx as? LifecycleOwner
        if (owner == null) {
            onUnavailable("카메라 화면을 열 수 없어 그림 미션으로 대체했어요")
            return
        }
        val future = ProcessCameraProvider.getInstance(ctx)
        future.addListener({
            try {
                val cameraProvider = future.get()
                provider = cameraProvider

                val preview = Preview.Builder().build().also {
                    it.setSurfaceProvider(previewView.surfaceProvider)
                }
                val analysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()
                analysis.setAnalyzer(executor) { proxy -> analyzeFrame(proxy) }

                cameraProvider.unbindAll()
                cameraProvider.bindToLifecycle(
                    owner,
                    CameraSelector.DEFAULT_BACK_CAMERA,
                    preview,
                    analysis
                )
                statusText.text = "가운데 네모 안에 색을 비추고 [촬영]을 누르세요"
            } catch (e: Exception) {
                Log.w(TAG, "camera start failed", e)
                onUnavailable("카메라를 시작하지 못해 그림 미션으로 대체했어요")
            }
        }, ContextCompat.getMainExecutor(ctx))
    }

    private fun analyzeFrame(proxy: ImageProxy) {
        try {
            val lab = centerAverageLab(proxy)
            val now = System.currentTimeMillis()
            if (lab != null && now - lastUpdateAt > 150) {
                lastUpdateAt = now
                post { updateLive(lab) }
            }
        } catch (e: Exception) {
            Log.w(TAG, "frame analyze failed: ${e.message}")
        } finally {
            proxy.close()
        }
    }

    /** 회전은 중심 기준이므로 가운데 40% 영역은 회전해도 같은 위치다. */
    private fun centerAverageLab(image: ImageProxy): DoubleArray? {
        val cropW = (image.width * 0.4f).toInt()
        val cropH = (image.height * 0.4f).toInt()
        if (cropW < 8 || cropH < 8) return null
        val left = (image.width - cropW) / 2
        val top = (image.height - cropH) / 2

        val planes = image.planes
        val yBuf = planes[0].buffer
        val uBuf = planes[1].buffer
        val vBuf = planes[2].buffer
        val yRow = planes[0].rowStride
        val yPix = planes[0].pixelStride
        val uRow = planes[1].rowStride
        val uPix = planes[1].pixelStride
        val vRow = planes[2].rowStride
        val vPix = planes[2].pixelStride

        var sumR = 0.0
        var sumG = 0.0
        var sumB = 0.0
        var count = 0

        val stepX = (cropW / 40).coerceAtLeast(2)
        val stepY = (cropH / 40).coerceAtLeast(2)

        var y = top
        while (y < top + cropH) {
            var x = left
            while (x < left + cropW) {
                val yi = y * yRow + x * yPix
                val ui = (y / 2) * uRow + (x / 2) * uPix
                val vi = (y / 2) * vRow + (x / 2) * vPix
                if (yi < yBuf.limit() && ui < uBuf.limit() && vi < vBuf.limit()) {
                    val yy = (yBuf.get(yi).toInt() and 0xFF).toDouble()
                    val u = (uBuf.get(ui).toInt() and 0xFF) - 128.0
                    val v = (vBuf.get(vi).toInt() and 0xFF) - 128.0
                    val yf = (yy - 16.0) * 1.164
                    val r = (yf + 1.596 * v).coerceIn(0.0, 255.0) / 255.0
                    val g = (yf - 0.391 * u - 0.813 * v).coerceIn(0.0, 255.0) / 255.0
                    val b = (yf + 2.018 * u).coerceIn(0.0, 255.0) / 255.0
                    sumR += ColorMath.srgbToLinear(r)
                    sumG += ColorMath.srgbToLinear(g)
                    sumB += ColorMath.srgbToLinear(b)
                    count++
                }
                x += stepX
            }
            y += stepY
        }
        if (count < 50) return null
        return ColorMath.labFromLinear(sumR / count, sumG / count, sumB / count)
    }

    private fun updateLive(lab: DoubleArray) {
        lastLab = lab
        val de = ColorMath.deltaE76(lab, targetLab)
        val pct = ColorMath.matchPercent(de)
        val brightness = ColorMath.brightnessProblem(lab)
        statusText.text = if (brightness != null) {
            "$brightness · 일치율 $pct%"
        } else {
            "색차 ΔE ${"%.1f".format(de)} · 일치율 $pct%"
        }
        statusText.setTextColor(if (de <= threshold) Ui.OK else Ui.MUTED)
        guide.deltaE = de
        guide.threshold = threshold
        guide.invalidate()
    }

    private fun judge() {
        if (passed) return
        val lab = lastLab
        if (lab == null) {
            statusText.text = "카메라 화면이 아직 준비되지 않았어요. 잠시 뒤 다시 눌러 주세요"
            statusText.setTextColor(Ui.DANGER)
            return
        }
        val verdict = ColorMath.judge(lab, targetLab, threshold, difficulty.requireSaturation)
        if (verdict.passed) {
            passed = true
            statusText.text = verdict.message
            statusText.setTextColor(Ui.OK)
            onPassed(verdict.deltaE)
        } else {
            statusText.text = verdict.message
            statusText.setTextColor(Ui.DANGER)
        }
    }

    /** 가운데 40% 가이드. 목표 색과 가까워지면 초록으로 바뀐다. */
    private class GuideOverlay(context: Context) : View(context) {
        var deltaE: Double = 999.0
        var threshold: Double = 9.0
        private val dim = Paint().apply { color = 0x66000000 }
        private val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = Ui.dp(context, 3f).toFloat()
        }
        private val rect = RectF()

        override fun onDraw(canvas: Canvas) {
            val size = minOf(width, height) * 0.4f
            val cx = width / 2f
            val cy = height / 2f
            rect.set(cx - size / 2f, cy - size / 2f, cx + size / 2f, cy + size / 2f)

            canvas.drawRect(0f, 0f, width.toFloat(), rect.top, dim)
            canvas.drawRect(0f, rect.bottom, width.toFloat(), height.toFloat(), dim)
            canvas.drawRect(0f, rect.top, rect.left, rect.bottom, dim)
            canvas.drawRect(rect.right, rect.top, width.toFloat(), rect.bottom, dim)

            border.color = if (deltaE <= threshold) Ui.OK else 0xFFFFFFFF.toInt()
            canvas.drawRect(rect, border)
        }
    }

    companion object {
        private const val TAG = "ColorMission"
    }
}
