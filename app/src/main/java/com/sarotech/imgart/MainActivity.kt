package com.sarotech.imgart

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.opengl.GLSurfaceView
import android.os.Bundle
import android.view.MotionEvent
import android.view.View
import android.widget.ImageButton
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import com.sarotech.imgart.engine.ImgArtGLRenderer
import com.sarotech.imgart.engine.ImgArtSnapseedState
import com.sarotech.imgart.engine.RenderConfig
import com.sarotech.imgart.ui.BokehShape
import com.sarotech.imgart.ui.ExportFormat
import com.sarotech.imgart.ui.ImgArtTool
import com.sarotech.imgart.ui.LensRingSliderView
import com.sarotech.imgart.ui.SubToolBarController
import com.sarotech.imgart.ui.ToolDockAdapter
import com.sarotech.imgart.work.ImgArtQueueWorker

class MainActivity : AppCompatActivity() {

    private lateinit var rootEditor: View
    private lateinit var glPhotoCanvas: GLSurfaceView
    private lateinit var glRenderer: ImgArtGLRenderer
    private lateinit var btnOpenPhoto: TextView
    private lateinit var depthShimmerBar: View
    private lateinit var focusReticle: View
    private lateinit var btnClose: ImageButton
    private lateinit var btnBeforeAfter: TextView
    private lateinit var btnExport: ImageButton
    private lateinit var lensControlGroup: View
    private lateinit var tvApertureReadout: TextView
    private lateinit var lensRingSlider: LensRingSliderView
    private lateinit var rvToolDock: RecyclerView
    private lateinit var subController: SubToolBarController

    private var currentPhotoUri: Uri? = null
    private var renderConfig = RenderConfig()
    private var snapseedState = ImgArtSnapseedState()
    private var isComparingOriginal = false

    private val pickPhotoLauncher = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        uri ?: return@registerForActivityResult
        currentPhotoUri = uri
        loadProxyBitmap(uri)?.let { bmp ->
            btnOpenPhoto.visibility = View.GONE
            glRenderer.setBitmap(bmp)
            glPhotoCanvas.requestRender()
            playDepthShimmer()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_editor)

        bindViews()
        setupGLCanvas()
        setupToolDock()
        setupApertureSlider()
        setupTapToFocus()
        setupHoldToCompare()
        setupTopBarActions()
    }

    private fun bindViews() {
        rootEditor = findViewById(R.id.rootEditor)
        glPhotoCanvas = findViewById(R.id.glPhotoCanvas)
        btnOpenPhoto = findViewById(R.id.btnOpenPhoto)
        depthShimmerBar = findViewById(R.id.depthShimmerBar)
        focusReticle = findViewById(R.id.focusReticle)
        btnClose = findViewById(R.id.btnClose)
        btnBeforeAfter = findViewById(R.id.btnBeforeAfter)
        btnExport = findViewById(R.id.btnExport)
        lensControlGroup = findViewById(R.id.lensControlGroup)
        tvApertureReadout = findViewById(R.id.tvApertureReadout)
        lensRingSlider = findViewById(R.id.lensRingSlider)
        rvToolDock = findViewById(R.id.rvToolDock)

        subController = SubToolBarController(
            findViewById(R.id.subToolBar),
            findViewById(R.id.tvSubToolTitle),
            findViewById(R.id.seekSubIntensity)
        ) { tool, value ->
            applyToolIntensity(tool, value)
        }
    }

    private fun setupGLCanvas() {
        glRenderer = ImgArtGLRenderer(this)
        glPhotoCanvas.setEGLContextClientVersion(3)
        glPhotoCanvas.setRenderer(glRenderer)
        glPhotoCanvas.renderMode = GLSurfaceView.RENDERMODE_WHEN_DIRTY
    }

    private fun setupToolDock() {
        rvToolDock.layoutManager =
            LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false)
        rvToolDock.adapter = ToolDockAdapter { tool ->
            lensControlGroup.visibility = if (tool == ImgArtTool.LENS) View.VISIBLE else View.GONE
            subController.showForTool(tool, 0.5f)
        }
    }

    private fun applyToolIntensity(tool: ImgArtTool, value: Float) {
        val centered = (value - 0.5f) * 2f // -1..1
        snapseedState = when (tool) {
            ImgArtTool.ENHANCE -> snapseedState.copy(ambiance = value * 0.8f, shadows = value * 0.35f)
            ImgArtTool.FILTERS -> snapseedState.copy(warmth = centered * 0.5f, contrast = 1f + centered * 0.25f)
            ImgArtTool.TUNE -> snapseedState.copy(brightness = centered * 0.35f, contrast = 1f + centered * 0.4f)
            ImgArtTool.TONAL -> snapseedState.copy(toneMid = value * 0.8f, toneHigh = value * 0.4f)
            ImgArtTool.CURVES -> snapseedState.copy(curveGamma = 0.5f + value)
            ImgArtTool.COLOR -> snapseedState.copy(vibrance = centered * 0.8f, saturation = 1f + centered * 0.4f)
            ImgArtTool.GRADE -> snapseedState.copy(
                shadowTint = floatArrayOf(0f, value * 0.1f, value * 0.2f),
                highlightTint = floatArrayOf(value * 0.2f, value * 0.12f, 0f)
            )
            ImgArtTool.PERSPECTIVE -> snapseedState.copy(rotateDeg = centered * 15f)
            ImgArtTool.DENOISE -> snapseedState.copy(denoiseStrength = value)
            ImgArtTool.BLOOM -> snapseedState.copy(bloomStrength = value * 0.7f)
            else -> snapseedState
        }
        glRenderer.snapseedState = snapseedState
        glPhotoCanvas.requestRender()
    }

    private fun setupApertureSlider() {
        lensRingSlider.onApertureChanged = { fStop ->
            renderConfig = renderConfig.copy(fStop = fStop)
            tvApertureReadout.text = "f/${"%.1f".format(fStop)}  •  50mm"
            glRenderer.renderConfig = renderConfig
            glPhotoCanvas.requestRender()
        }
        findViewById<TextView>(R.id.pill50mm)?.setOnClickListener { applyPreset(1.2f, BokehShape.ROUND, "50mm") }
        findViewById<TextView>(R.id.pill85mm)?.setOnClickListener { applyPreset(1.8f, BokehShape.ROUND, "85mm") }
        findViewById<TextView>(R.id.pillZeissSwirl)?.setOnClickListener { applyPreset(1.4f, BokehShape.ZEISS_SWIRL, "ZEISS") }
        findViewById<TextView>(R.id.pillAnamorphic)?.setOnClickListener { applyPreset(2.0f, BokehShape.HEX, "Anamorphic") }
    }

    private fun applyPreset(fStop: Float, shape: BokehShape, tag: String) {
        renderConfig = renderConfig.copy(fStop = fStop, bokehShape = shape)
        tvApertureReadout.text = "f/${"%.1f".format(fStop)}  •  $tag"
        glRenderer.renderConfig = renderConfig
        glPhotoCanvas.requestRender()
        playDepthShimmer(140L)
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun setupTapToFocus() {
        glPhotoCanvas.setOnTouchListener { view, event ->
            if (event.action == MotionEvent.ACTION_UP && !isComparingOriginal && currentPhotoUri != null) {
                focusReticle.x = event.x - focusReticle.width / 2f
                focusReticle.y = event.y - focusReticle.height / 2f
                focusReticle.visibility = View.VISIBLE
                val normX = (event.x / view.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                val normY = (event.y / view.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                renderConfig = renderConfig.copy(focusU = normX, focusV = normY)
                glRenderer.renderConfig = renderConfig
                glPhotoCanvas.requestRender()
            }
            false
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun setupHoldToCompare() {
        btnBeforeAfter.setOnTouchListener { v, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    isComparingOriginal = true
                    btnBeforeAfter.text = "ORIGINAL (BEFORE)"
                    glRenderer.renderConfig = renderConfig.copy(bypassEffects = true)
                    glPhotoCanvas.requestRender()
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    isComparingOriginal = false
                    btnBeforeAfter.text = "HOLD : BEFORE / AFTER"
                    glRenderer.renderConfig = renderConfig.copy(bypassEffects = false)
                    glPhotoCanvas.requestRender()
                    v.performClick()
                    true
                }
                else -> false
            }
        }
    }

    private fun setupTopBarActions() {
        btnOpenPhoto.setOnClickListener { pickPhotoLauncher.launch("image/*") }
        btnClose.setOnClickListener {
            if (currentPhotoUri == null) pickPhotoLauncher.launch("image/*") else finish()
        }
        btnExport.setOnClickListener { enqueueExifExport(ExportFormat.JPG) }
    }

    private fun loadProxyBitmap(uri: Uri, maxSidePx: Int = 1080): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        val maxDim = maxOf(bounds.outWidth, bounds.outHeight).coerceAtLeast(1)
        var sample = 1
        while (maxDim / sample > maxSidePx) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        return contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
    }

    private fun enqueueExifExport(format: ExportFormat) {
        val uri = currentPhotoUri ?: run {
            pickPhotoLauncher.launch("image/*")
            return
        }
        val jobId = "imgart_${System.currentTimeMillis()}"
        val inputData = Data.Builder()
            .putString(ImgArtQueueWorker.KEY_JOB_ID, jobId)
            .putString(ImgArtQueueWorker.KEY_MODE, format.ext.uppercase())
            .putString(ImgArtQueueWorker.KEY_SOURCE_URI, uri.toString())
            .putBoolean(ImgArtQueueWorker.KEY_PRESERVE_EXIF, renderConfig.preserveExif)
            .putInt(ImgArtQueueWorker.KEY_TOTAL_TILES, 4)
            .build()
        val request = OneTimeWorkRequestBuilder<ImgArtQueueWorker>()
            .setInputData(inputData)
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .build()
        WorkManager.getInstance(applicationContext).enqueueUniqueWork(
            "imgart_export_queue",
            ExistingWorkPolicy.APPEND_OR_REPLACE,
            request
        )
        Toast.makeText(this, "Export queued (${format.ext.uppercase()}, EXIF kept)", Toast.LENGTH_SHORT).show()
    }

    private fun playDepthShimmer(durationMs: Long = 160L) {
        depthShimmerBar.translationX = -depthShimmerBar.width.toFloat()
        depthShimmerBar.alpha = 0.9f
        depthShimmerBar.animate()
            .translationX(rootEditor.width.toFloat())
            .setDuration(durationMs)
            .withEndAction {
                depthShimmerBar.animate().alpha(0f).setDuration(120L).start()
            }
            .start()
    }

    override fun onResume() {
        super.onResume()
        glPhotoCanvas.onResume()
    }

    override fun onPause() {
        glPhotoCanvas.onPause()
        super.onPause()
    }
}
