package com.sarotech.imgart.engine

import android.content.Context
import android.graphics.Bitmap
import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.opengl.GLUtils
import android.opengl.Matrix
import com.sarotech.imgart.R
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

class ImgArtGLRenderer(private val context: Context) : GLSurfaceView.Renderer {

    @Volatile
    var renderConfig: RenderConfig = RenderConfig()

    @Volatile
    var snapseedState: ImgArtSnapseedState = ImgArtSnapseedState()

    @Volatile
    private var pendingBitmap: Bitmap? = null

    private var programId = 0
    private var sourceTexId = 0
    private var curveLutTexId = 0
    private var imageWidth = 1080
    private var imageHeight = 1080
    private var hasTexture = false

    private val mvpMatrix = FloatArray(16)

    private val quadCoords = floatArrayOf(
        -1f, -1f, 0f, 1f,
         1f, -1f, 1f, 1f,
        -1f,  1f, 0f, 0f,
         1f,  1f, 1f, 0f
    )

    private val vertexBuffer: FloatBuffer = ByteBuffer
        .allocateDirect(quadCoords.size * 4)
        .order(ByteOrder.nativeOrder())
        .asFloatBuffer()
        .apply {
            put(quadCoords)
            position(0)
        }

    fun setBitmap(bitmap: Bitmap) {
        pendingBitmap = bitmap
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES30.glClearColor(0.055f, 0.055f, 0.063f, 1f) // #0E0E10
        val vertSrc = context.resources.openRawResource(R.raw.imgart_vertex)
            .bufferedReader().use { it.readText() }
        val fragSrc = context.resources.openRawResource(R.raw.imgart_snapseed_frag)
            .bufferedReader().use { it.readText() }
        programId = linkProgram(vertSrc, fragSrc)
        sourceTexId = createTexture()
        curveLutTexId = createTexture()
        uploadCurveLut(1.0f)
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        GLES30.glViewport(0, 0, width, height)
    }

    override fun onDrawFrame(gl: GL10?) {
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)

        pendingBitmap?.let { bmp ->
            imageWidth = bmp.width.coerceAtLeast(1)
            imageHeight = bmp.height.coerceAtLeast(1)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, sourceTexId)
            GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, bmp, 0)
            hasTexture = true
            pendingBitmap = null
        }

        if (!hasTexture || programId == 0) return

        val cfg = renderConfig
        val st = snapseedState
        uploadCurveLut(st.curveGamma)

        Matrix.setIdentityM(mvpMatrix, 0)
        if (st.rotateDeg != 0f) {
            Matrix.rotateM(mvpMatrix, 0, st.rotateDeg, 0f, 0f, 1f)
        }
        if (st.tiltX != 0f || st.tiltY != 0f) {
            Matrix.scaleM(mvpMatrix, 0, 1f + st.tiltX * 0.15f, 1f + st.tiltY * 0.15f, 1f)
        }

        GLES30.glUseProgram(programId)
        GLES30.glUniformMatrix4fv(
            GLES30.glGetUniformLocation(programId, "uPerspectiveMatrix"),
            1, false, mvpMatrix, 0
        )

        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, sourceTexId)
        GLES30.glUniform1i(GLES30.glGetUniformLocation(programId, "uSourceTex"), 0)

        GLES30.glActiveTexture(GLES30.GL_TEXTURE1)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, curveLutTexId)
        GLES30.glUniform1i(GLES30.glGetUniformLocation(programId, "uCurveLutTex"), 1)

        GLES30.glUniform2f(GLES30.glGetUniformLocation(programId, "uTexel"), 1f / imageWidth, 1f / imageHeight)
        GLES30.glUniform1i(GLES30.glGetUniformLocation(programId, "uBypass"), if (cfg.bypassEffects) 1 else 0)

        // Lens Bokeh
        GLES30.glUniform2f(GLES30.glGetUniformLocation(programId, "uFocusUv"), cfg.focusU, cfg.focusV)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(programId, "uApertureRadius"), DepthMapHelper.fStopToApertureRadius(cfg.fStop))
        GLES30.glUniform1i(GLES30.glGetUniformLocation(programId, "uBokehShape"), cfg.bokehShape.id)

        // Snapseed Uniforms
        GLES30.glUniform1f(GLES30.glGetUniformLocation(programId, "uBrightness"), st.brightness)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(programId, "uContrast"), st.contrast)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(programId, "uSaturation"), st.saturation)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(programId, "uAmbiance"), st.ambiance)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(programId, "uHighlights"), st.highlights)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(programId, "uShadows"), st.shadows)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(programId, "uWarmth"), st.warmth)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(programId, "uToneHigh"), st.toneHigh)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(programId, "uToneMid"), st.toneMid)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(programId, "uToneLow"), st.toneLow)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(programId, "uVibrance"), st.vibrance)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(programId, "uSkinProtect"), cfg.warmSkinProtection)
        GLES30.glUniform3fv(GLES30.glGetUniformLocation(programId, "uShadowTint"), 1, st.shadowTint, 0)
        GLES30.glUniform3fv(GLES30.glGetUniformLocation(programId, "uMidTint"), 1, st.midTint, 0)
        GLES30.glUniform3fv(GLES30.glGetUniformLocation(programId, "uHighlightTint"), 1, st.highlightTint, 0)
        GLES30.glUniform1i(GLES30.glGetUniformLocation(programId, "uPinCount"), st.selectivePins.size.coerceAtMost(4))
        GLES30.glUniform1f(GLES30.glGetUniformLocation(programId, "uDenoise"), st.denoiseStrength)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(programId, "uBloomStrength"), st.bloomStrength)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(programId, "uBloomThreshold"), st.bloomThreshold)

        vertexBuffer.position(0)
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 2, GLES30.GL_FLOAT, false, 16, vertexBuffer)

        vertexBuffer.position(2)
        GLES30.glEnableVertexAttribArray(1)
        GLES30.glVertexAttribPointer(1, 2, GLES30.GL_FLOAT, false, 16, vertexBuffer)

        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)

        GLES30.glDisableVertexAttribArray(0)
        GLES30.glDisableVertexAttribArray(1)
    }

    private fun uploadCurveLut(gamma: Float) {
        val bytes = ImgArtSnapseedState.buildCurveLutBytes(gamma = gamma)
        val buf = ByteBuffer.allocateDirect(bytes.size).put(bytes).apply { position(0) }
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, curveLutTexId)
        GLES30.glTexImage2D(
            GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA,
            256, 1, 0, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, buf
        )
    }

    private fun createTexture(): Int {
        val ids = IntArray(1)
        GLES30.glGenTextures(1, ids, 0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, ids[0])
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
        return ids[0]
    }

    private fun compileShader(type: Int, src: String): Int {
        val id = GLES30.glCreateShader(type)
        GLES30.glShaderSource(id, src)
        GLES30.glCompileShader(id)
        return id
    }

    private fun linkProgram(vertSrc: String, fragSrc: String): Int {
        val v = compileShader(GLES30.GL_VERTEX_SHADER, vertSrc)
        val f = compileShader(GLES30.GL_FRAGMENT_SHADER, fragSrc)
        val p = GLES30.glCreateProgram()
        GLES30.glAttachShader(p, v)
        GLES30.glAttachShader(p, f)
        GLES30.glLinkProgram(p)
        return p
    }
}
