package com.example.render

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.SurfaceTexture
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.opengl.GLES20
import android.util.Log
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.TextureView
import com.example.game.GameEngine
import com.example.game.GamePhase
import com.example.game.GraphicsQuality
import kotlin.math.hypot
import kotlin.math.min

/**
 * TextureView-backed OpenGL ES 2.0 viewport with a dedicated non-blocking EGL14 render thread.
 * Unlike GLSurfaceView (which creates a separate SurfaceFlinger child layer and stalls
 * ViewRootImpl's SurfaceSyncGroup for >1000ms during startup or rotation), TextureView
 * integrates directly with Compose/HardwareUI frames with zero SurfaceSyncGroup timeouts.
 */
@SuppressLint("ViewConstructor")
class GameSurfaceView(
    context: Context,
    private val engine: GameEngine,
) : TextureView(context), TextureView.SurfaceTextureListener {

    private var renderThread: EglRenderThread? = null
    private var lastStoppedThread: EglRenderThread? = null

    private var joyPointerId: Int = MotionEvent.INVALID_POINTER_ID
    private var joyOriginX = 0f
    private var joyOriginY = 0f
    private var lookPointerId: Int = MotionEvent.INVALID_POINTER_ID
    private var lookLastX = 0f
    private var lookLastY = 0f

    init {
        isOpaque = true
        surfaceTextureListener = this
        isFocusable = true
        isFocusableInTouchMode = true
    }

    fun onResume() {
        renderThread?.setPaused(false)
    }

    fun onPause() {
        renderThread?.setPaused(true)
    }

    override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
        val prev = renderThread?.also { it.requestStop(releaseSurface = false) } ?: lastStoppedThread
        lastStoppedThread = null
        val thread = EglRenderThread(
            surfaceTexture = surface,
            initialWidth = width,
            initialHeight = height,
            engine = engine,
            renderer = BattleGroundRenderer(engine, context.applicationContext.assets),
            previousThread = prev,
        )
        renderThread = thread
        thread.start()
    }

    override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) {
        renderThread?.setSize(width, height)
    }

    override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
        val thread = renderThread ?: return true
        renderThread = null
        if (!thread.isAlive) {
            return true
        }
        // Let the render thread tear down its EGLSurface before releasing the SurfaceTexture
        // so orientation changes never race or SIGSEGV on a destroyed native window.
        lastStoppedThread = thread
        thread.requestStop(releaseSurface = true)
        return false
    }

    override fun onSurfaceTextureUpdated(surface: SurfaceTexture) = Unit

    override fun onDetachedFromWindow() {
        val thread = renderThread
        renderThread = null
        if (thread != null) {
            thread.requestStop(releaseSurface = false)
            try {
                thread.join(200L)
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
            }
            if (thread.isAlive) {
                lastStoppedThread = thread
            }
        }
        super.onDetachedFromWindow()
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val action = event.actionMasked
        val idx = event.actionIndex
        val density = resources.displayMetrics.density
        val maxJoyRadius = 48f * density

        if (engine.phase != GamePhase.PLAY || engine.settingsOpen || engine.bagOpen || engine.devMapOpen) {
            if (joyPointerId != MotionEvent.INVALID_POINTER_ID) {
                joyPointerId = MotionEvent.INVALID_POINTER_ID
                engine.updateJoystick(false, 0f, 0f, 0f, 0f, 0f, 0f)
            }
            lookPointerId = MotionEvent.INVALID_POINTER_ID
            return true
        }

        when (action) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                val pid = event.getPointerId(idx)
                val x = event.getX(idx)
                val y = event.getY(idx)
                if (x < width * 0.46f && joyPointerId == MotionEvent.INVALID_POINTER_ID) {
                    joyPointerId = pid
                    joyOriginX = x
                    joyOriginY = y
                    engine.updateJoystick(true, x, y, 0f, 0f, 0f, 0f)
                } else if (lookPointerId == MotionEvent.INVALID_POINTER_ID) {
                    lookPointerId = pid
                    lookLastX = x
                    lookLastY = y
                }
            }

            MotionEvent.ACTION_MOVE -> {
                for (i in 0 until event.pointerCount) {
                    val pid = event.getPointerId(i)
                    val x = event.getX(i)
                    val y = event.getY(i)
                    if (pid == joyPointerId) {
                        val dx = x - joyOriginX
                        val dy = y - joyOriginY
                        val dist = hypot(dx, dy)
                        val clamped = min(dist, maxJoyRadius)
                        val mx = if (dist > 4f) (dx / dist) * (clamped / maxJoyRadius) else 0f
                        val my = if (dist > 4f) (dy / dist) * (clamped / maxJoyRadius) else 0f
                        val kx = if (dist > 0f) (dx / dist) * clamped else 0f
                        val ky = if (dist > 0f) (dy / dist) * clamped else 0f
                        engine.updateJoystick(true, joyOriginX, joyOriginY, kx, ky, mx, my)
                    } else if (pid == lookPointerId) {
                        val dx = x - lookLastX
                        val dy = y - lookLastY
                        lookLastX = x
                        lookLastY = y
                        val scale = 2.0f / density.coerceAtLeast(1f)
                        engine.addLookDelta(dx * scale, dy * scale)
                    }
                }
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                val pid = event.getPointerId(idx)
                if (pid == joyPointerId) {
                    joyPointerId = MotionEvent.INVALID_POINTER_ID
                    engine.updateJoystick(false, 0f, 0f, 0f, 0f, 0f, 0f)
                }
                if (pid == lookPointerId) {
                    lookPointerId = MotionEvent.INVALID_POINTER_ID
                }
            }

            MotionEvent.ACTION_CANCEL -> {
                joyPointerId = MotionEvent.INVALID_POINTER_ID
                lookPointerId = MotionEvent.INVALID_POINTER_ID
                engine.updateJoystick(false, 0f, 0f, 0f, 0f, 0f, 0f)
            }
        }
        return true
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (engine.phase != GamePhase.PLAY || engine.settingsOpen || engine.devMapOpen) return super.onKeyDown(keyCode, event)
        if (event.repeatCount == 0) {
            when (keyCode) {
                KeyEvent.KEYCODE_J -> { engine.doJump(); return true }
                KeyEvent.KEYCODE_C -> { engine.toggleCrouch(); return true }
                KeyEvent.KEYCODE_Q -> { engine.toggleScope(); return true }
                KeyEvent.KEYCODE_R -> { engine.triggerReload(); return true }
                KeyEvent.KEYCODE_H -> { engine.useMedkit(); return true }
                KeyEvent.KEYCODE_G -> { engine.throwFrag(); return true }
                KeyEvent.KEYCODE_E -> { engine.toggleVehicle(); return true }
                KeyEvent.KEYCODE_1 -> { engine.selectSlot(0); return true }
                KeyEvent.KEYCODE_2 -> { engine.selectSlot(1); return true }
                KeyEvent.KEYCODE_B -> { engine.setBagOpen(!engine.bagOpen); return true }
                KeyEvent.KEYCODE_V -> { engine.toggleFpp(); return true }
                KeyEvent.KEYCODE_F -> { if (engine.devToolsEnabled) { engine.toggleFreeCam(); return true } }
                KeyEvent.KEYCODE_M -> { if (engine.devToolsEnabled) { engine.setDevMapOpen(!engine.devMapOpen); return true } }
            }
        }
        when (keyCode) {
            KeyEvent.KEYCODE_W -> { engine.keyW = true; return true }
            KeyEvent.KEYCODE_S -> { engine.keyS = true; return true }
            KeyEvent.KEYCODE_A -> { engine.keyA = true; return true }
            KeyEvent.KEYCODE_D -> { engine.keyD = true; return true }
            KeyEvent.KEYCODE_SPACE -> { engine.keySpace = true; return true }
            KeyEvent.KEYCODE_DPAD_LEFT -> { engine.keyLeft = true; return true }
            KeyEvent.KEYCODE_DPAD_RIGHT -> { engine.keyRight = true; return true }
            KeyEvent.KEYCODE_DPAD_UP -> { engine.keyUp = true; return true }
            KeyEvent.KEYCODE_DPAD_DOWN -> { engine.keyDown = true; return true }
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean {
        when (keyCode) {
            KeyEvent.KEYCODE_W -> { engine.keyW = false; return true }
            KeyEvent.KEYCODE_S -> { engine.keyS = false; return true }
            KeyEvent.KEYCODE_A -> { engine.keyA = false; return true }
            KeyEvent.KEYCODE_D -> { engine.keyD = false; return true }
            KeyEvent.KEYCODE_SPACE -> { engine.keySpace = false; return true }
            KeyEvent.KEYCODE_DPAD_LEFT -> { engine.keyLeft = false; return true }
            KeyEvent.KEYCODE_DPAD_RIGHT -> { engine.keyRight = false; return true }
            KeyEvent.KEYCODE_DPAD_UP -> { engine.keyUp = false; return true }
            KeyEvent.KEYCODE_DPAD_DOWN -> { engine.keyDown = false; return true }
        }
        return super.onKeyUp(keyCode, event)
    }

    private class EglRenderThread(
        private val surfaceTexture: SurfaceTexture,
        initialWidth: Int,
        initialHeight: Int,
        private val engine: GameEngine,
        private val renderer: BattleGroundRenderer,
        private val previousThread: EglRenderThread?,
    ) : Thread("BattleGroundGL") {

        private val stateLock = Object()
        @Volatile private var running = true
        @Volatile private var paused = false
        @Volatile private var releaseSurfaceOnExit = false
        private var rawWidth = initialWidth.coerceAtLeast(1)
        private var rawHeight = initialHeight.coerceAtLeast(1)
        private var width = 1
        private var height = 1
        private var lastQuality: GraphicsQuality = engine.config.graphicsQuality
        private var sizeDirty = true

        private var eglDisplay: EGLDisplay = EGL14.EGL_NO_DISPLAY
        private var eglContext: EGLContext = EGL14.EGL_NO_CONTEXT
        private var eglSurface: EGLSurface = EGL14.EGL_NO_SURFACE

        init {
            updateScaledDims(initialWidth, initialHeight, lastQuality)
        }

        private fun maxAllowedForQuality(q: GraphicsQuality): Float = when (q) {
            GraphicsQuality.LOW -> 960f
            GraphicsQuality.MEDIUM -> 1280f
            GraphicsQuality.HIGH -> 1600f
        }

        private fun updateScaledDims(rawW: Int, rawH: Int, quality: GraphicsQuality) {
            val safeW = rawW.coerceAtLeast(1)
            val safeH = rawH.coerceAtLeast(1)
            rawWidth = safeW
            rawHeight = safeH
            val maxDim = kotlin.math.max(safeW, safeH).toFloat()
            val maxAllowed = maxAllowedForQuality(quality)
            if (maxDim > maxAllowed) {
                val scale = maxAllowed / maxDim
                width = (safeW * scale).toInt().coerceAtLeast(320)
                height = (safeH * scale).toInt().coerceAtLeast(240)
            } else {
                width = safeW
                height = safeH
            }
        }

        fun setSize(w: Int, h: Int) {
            synchronized(stateLock) {
                val prevW = width
                val prevH = height
                updateScaledDims(w, h, engine.config.graphicsQuality)
                if (width != prevW || height != prevH) {
                    sizeDirty = true
                    stateLock.notifyAll()
                }
            }
        }

        fun setPaused(value: Boolean) {
            synchronized(stateLock) {
                paused = value
                stateLock.notifyAll()
            }
        }

        fun requestStop(releaseSurface: Boolean) {
            synchronized(stateLock) {
                if (releaseSurface) releaseSurfaceOnExit = true
                running = false
                stateLock.notifyAll()
            }
        }

        override fun run() {
            try {
                // Serialize EGL lifecycle off the UI thread so rapid landscape rotations
                // never overlap two render threads on the same SurfaceTexture/EGL state.
                if (previousThread != null && previousThread !== currentThread()) {
                    try {
                        previousThread.join(4000L)
                    } catch (_: InterruptedException) {
                        return
                    }
                }
                if (!running) return

                synchronized(stateLock) {
                    try {
                        surfaceTexture.setDefaultBufferSize(width, height)
                    } catch (t: Throwable) {
                        Log.w(TAG, "setDefaultBufferSize failed", t)
                    }
                }
                if (!initEgl()) {
                    return
                }
                if (!running) return

                val initOk = renderer.initGl()
                if (!initOk) {
                    Log.e(TAG, "Renderer initGl returned false; clearing fallback frame")
                    try {
                        GLES20.glViewport(0, 0, width, height)
                        GLES20.glClearColor(0.32f, 0.56f, 0.78f, 1f)
                        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
                        EGL14.eglSwapBuffers(eglDisplay, eglSurface)
                    } catch (_: Throwable) {
                    }
                    return
                }

                var contextLostRetries = 0
                while (true) {
                    var w = 1
                    var h = 1
                    var resized = false
                    synchronized(stateLock) {
                        while (running && paused) {
                            stateLock.wait(200L)
                        }
                        if (!running) return
                        val curQ = engine.config.graphicsQuality
                        if (curQ != lastQuality) {
                            lastQuality = curQ
                            updateScaledDims(rawWidth, rawHeight, curQ)
                            sizeDirty = true
                        }
                        if (sizeDirty) {
                            w = width
                            h = height
                            sizeDirty = false
                            resized = true
                        }
                    }
                    if (resized) {
                        try {
                            surfaceTexture.setDefaultBufferSize(w, h)
                        } catch (t: Throwable) {
                            Log.w(TAG, "Resize setDefaultBufferSize failed", t)
                        }
                        renderer.onResize(w, h)
                    }
                    renderer.drawFrame()
                    if (!EGL14.eglSwapBuffers(eglDisplay, eglSurface)) {
                        val err = EGL14.eglGetError()
                        if (err == EGL14.EGL_CONTEXT_LOST) {
                            Log.w(TAG, "EGL context lost, attempting recovery (${contextLostRetries + 1}/3)")
                            releaseEgl()
                            if (contextLostRetries >= 3 || !running) break
                            contextLostRetries++
                            sleep(60L)
                            if (!running) break
                            if (!initEgl() || !renderer.initGl()) {
                                Log.e(TAG, "EGL context recovery failed")
                                break
                            }
                            synchronized(stateLock) { sizeDirty = true }
                            continue
                        } else if (err == EGL14.EGL_BAD_SURFACE || err == EGL14.EGL_BAD_NATIVE_WINDOW) {
                            Log.w(TAG, "EGL surface invalid (err=0x${err.toString(16)}), exiting render loop")
                            break
                        }
                    } else if (contextLostRetries > 0) {
                        contextLostRetries = 0
                    }
                    yield()
                }
            } catch (_: InterruptedException) {
                // Clean exit
            } catch (t: Throwable) {
                Log.e(TAG, "Unhandled render loop error", t)
            } finally {
                releaseEgl()
                if (releaseSurfaceOnExit) {
                    try {
                        surfaceTexture.release()
                    } catch (_: Throwable) {
                    }
                }
            }
        }

        private fun buildConfigAttempts(): Array<IntArray> {
            fun cfg(r: Int, g: Int, b: Int, a: Int, depth: Int, samples: Int): IntArray {
                val base = mutableListOf(
                    EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                    EGL14.EGL_RED_SIZE, r,
                    EGL14.EGL_GREEN_SIZE, g,
                    EGL14.EGL_BLUE_SIZE, b,
                )
                if (a > 0) {
                    base.add(EGL14.EGL_ALPHA_SIZE); base.add(a)
                }
                base.add(EGL14.EGL_DEPTH_SIZE); base.add(depth)
                if (samples > 0) {
                    base.add(EGL14.EGL_SAMPLE_BUFFERS); base.add(1)
                    base.add(EGL14.EGL_SAMPLES); base.add(samples)
                }
                base.add(EGL14.EGL_NONE)
                return base.toIntArray()
            }
            return when (engine.config.graphicsQuality) {
                GraphicsQuality.HIGH -> arrayOf(
                    cfg(8, 8, 8, 8, 24, 4),
                    cfg(8, 8, 8, 8, 24, 2),
                    cfg(8, 8, 8, 8, 16, 4),
                    cfg(8, 8, 8, 8, 16, 2),
                    cfg(8, 8, 8, 8, 24, 0),
                    cfg(8, 8, 8, 8, 16, 0),
                    cfg(8, 8, 8, 0, 16, 0),
                    cfg(5, 6, 5, 0, 16, 0),
                )
                GraphicsQuality.MEDIUM -> arrayOf(
                    cfg(8, 8, 8, 8, 24, 2),
                    cfg(8, 8, 8, 8, 16, 2),
                    cfg(8, 8, 8, 8, 24, 0),
                    cfg(8, 8, 8, 8, 16, 0),
                    cfg(8, 8, 8, 0, 16, 0),
                    cfg(5, 6, 5, 0, 16, 0),
                )
                GraphicsQuality.LOW -> arrayOf(
                    cfg(8, 8, 8, 8, 24, 0),
                    cfg(8, 8, 8, 8, 16, 0),
                    cfg(8, 8, 8, 0, 16, 0),
                    cfg(5, 6, 5, 0, 16, 0),
                )
            }
        }

        private fun cleanupPartialEgl() {
            if (eglDisplay === EGL14.EGL_NO_DISPLAY) return
            EGL14.eglMakeCurrent(eglDisplay, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
            if (eglSurface !== EGL14.EGL_NO_SURFACE) {
                EGL14.eglDestroySurface(eglDisplay, eglSurface)
                eglSurface = EGL14.EGL_NO_SURFACE
            }
            if (eglContext !== EGL14.EGL_NO_CONTEXT) {
                EGL14.eglDestroyContext(eglDisplay, eglContext)
                eglContext = EGL14.EGL_NO_CONTEXT
            }
        }

        private fun initEgl(): Boolean {
            eglDisplay = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
            if (eglDisplay === EGL14.EGL_NO_DISPLAY) {
                Log.e(TAG, "eglGetDisplay failed")
                return false
            }
            val version = IntArray(2)
            if (!EGL14.eglInitialize(eglDisplay, version, 0, version, 1)) {
                Log.e(TAG, "eglInitialize failed")
                eglDisplay = EGL14.EGL_NO_DISPLAY
                return false
            }
            val ctxAttribs = intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE)
            val surfAttribs = intArrayOf(EGL14.EGL_NONE)
            val configs = arrayOfNulls<EGLConfig>(1)
            val numConfigs = IntArray(1)
            for (attribs in buildConfigAttempts()) {
                numConfigs[0] = 0
                configs[0] = null
                if (!EGL14.eglChooseConfig(eglDisplay, attribs, 0, configs, 0, 1, numConfigs, 0) ||
                    numConfigs[0] <= 0 || configs[0] == null
                ) {
                    continue
                }
                val config = configs[0] ?: continue
                eglContext = EGL14.eglCreateContext(eglDisplay, config, EGL14.EGL_NO_CONTEXT, ctxAttribs, 0)
                if (eglContext === EGL14.EGL_NO_CONTEXT) {
                    Log.w(TAG, "eglCreateContext failed (err=0x${EGL14.eglGetError().toString(16)}); trying fallback")
                    continue
                }
                eglSurface = EGL14.eglCreateWindowSurface(eglDisplay, config, surfaceTexture, surfAttribs, 0)
                if (eglSurface === EGL14.EGL_NO_SURFACE) {
                    Log.w(TAG, "eglCreateWindowSurface failed (err=0x${EGL14.eglGetError().toString(16)}); trying fallback")
                    cleanupPartialEgl()
                    continue
                }
                if (!EGL14.eglMakeCurrent(eglDisplay, eglSurface, eglSurface, eglContext)) {
                    Log.w(TAG, "eglMakeCurrent failed (err=0x${EGL14.eglGetError().toString(16)}); trying fallback")
                    cleanupPartialEgl()
                    continue
                }
                EGL14.eglSwapInterval(eglDisplay, 1)
                return true
            }
            Log.e(TAG, "Failed to initialize EGL with all fallback configs")
            return false
        }

        private fun releaseEgl() {
            try {
                if (eglDisplay !== EGL14.EGL_NO_DISPLAY) {
                    EGL14.eglMakeCurrent(eglDisplay, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
                    if (eglSurface !== EGL14.EGL_NO_SURFACE) {
                        EGL14.eglDestroySurface(eglDisplay, eglSurface)
                        eglSurface = EGL14.EGL_NO_SURFACE
                    }
                    if (eglContext !== EGL14.EGL_NO_CONTEXT) {
                        EGL14.eglDestroyContext(eglDisplay, eglContext)
                        eglContext = EGL14.EGL_NO_CONTEXT
                    }
                    EGL14.eglTerminate(eglDisplay)
                    eglDisplay = EGL14.EGL_NO_DISPLAY
                }
            } catch (t: Throwable) {
                Log.w(TAG, "releaseEgl failed", t)
            }
        }

        companion object {
            private const val TAG = "GameSurfaceView"
        }
    }
}
