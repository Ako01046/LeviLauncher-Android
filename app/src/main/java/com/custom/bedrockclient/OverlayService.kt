package com.custom.bedrockclient

import android.app.Instrumentation
import android.app.Service
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.view.Choreographer
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.concurrent.thread

class OverlayService : Service() {

    private lateinit var windowManager: WindowManager
    private lateinit var menuLayout: LinearLayout
    private lateinit var modulesScroll: ScrollView
    private lateinit var f5FloatingBtn: Button
    private lateinit var zoomScopeView: View
    private lateinit var hudView: TextView
    private lateinit var hudBg: GradientDrawable
    private lateinit var crosshairView: TextView

    private var isMenuExpanded = false
    private var isF5ButtonVisible = true
    private var isZoomScopeActive = false
    private var crosshairIndex = 0
    private val crosshairs = listOf("KAPALI", "+", "◎", "×", "•", "⌖")
    private var isRgbEnabled = true

    private var frameCount = 0
    private var lastFpsTime = System.nanoTime()
    private var currentFps = 60
    private var rgbHue = 0f

    private val handler = Handler(Looper.getMainLooper())

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager

        val layoutType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        // 1. Zoom Dürbün Odak Çerçevesi
        val scopeBg = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.TRANSPARENT)
            setStroke(8, Color.parseColor("#CC000000"))
        }
        zoomScopeView = View(this).apply {
            background = scopeBg
            visibility = View.GONE
        }
        windowManager.addView(zoomScopeView, WindowManager.LayoutParams(
            650, 650, layoutType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.CENTER })

        // 2. Crosshair
        crosshairView = TextView(this).apply {
            text = ""
            textSize = 24f
            setTextColor(Color.GREEN)
            visibility = View.GONE
        }
        windowManager.addView(crosshairView, WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
            layoutType, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.CENTER })

        // 3. Üst RGB HUD
        hudBg = GradientDrawable().apply {
            setColor(Color.parseColor("#CC0D1117"))
            cornerRadius = 22f
            setStroke(3, Color.CYAN)
        }
        hudView = TextView(this).apply {
            text = "ULTRA LAUNCHER CLIENT"
            textSize = 11f
            setTextColor(Color.WHITE)
            background = hudBg
            setPadding(22, 10, 22, 10)
        }
        windowManager.addView(hudView, WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
            layoutType, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL; y = 12 })

        // 4. Sürüklenebilir F5 Butonu
        val f5Bg = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.parseColor("#CC1F6FEB"))
            setStroke(3, Color.WHITE)
        }
        f5FloatingBtn = Button(this).apply {
            text = "F5"
            textSize = 13f
            setTextColor(Color.WHITE)
            background = f5Bg
            setOnClickListener {
                thread { try { Instrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_F5) } catch (_: Exception) {} }
            }
        }
        val f5Params = WindowManager.LayoutParams(
            120, 120, layoutType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.CENTER_VERTICAL or Gravity.END; x = 30; y = -50 }

        makeDraggable(f5FloatingBtn, f5Params)
        windowManager.addView(f5FloatingBtn, f5Params)
        // 5. Açılır / Kapanır ClickGUI Menüsü
        val menuBg = GradientDrawable().apply {
            setColor(Color.parseColor("#EE161B22"))
            cornerRadius = 20f
            setStroke(2, Color.parseColor("#00F5D4"))
        }
        menuLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = menuBg
            setPadding(14, 10, 14, 10)
        }

        val toggleHeader = Button(this).apply {
            text = "⚡"
            textSize = 14f
            setBackgroundColor(Color.parseColor("#1F6FEB"))
            setTextColor(Color.WHITE)
            setOnClickListener {
                isMenuExpanded = !isMenuExpanded
                modulesScroll.visibility = if (isMenuExpanded) View.VISIBLE else View.GONE
                text = if (isMenuExpanded) "⚡ MENÜYÜ GİZLE" else "⚡"
            }
        }

        modulesScroll = ScrollView(this).apply {
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(420, 480)
        }

        val modulesContainer = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        modulesContainer.addView(createBtn("🎥 F5 Butonu: AÇIK") { btn ->
            isF5ButtonVisible = !isF5ButtonVisible
            f5FloatingBtn.visibility = if (isF5ButtonVisible) View.VISIBLE else View.GONE
            btn.text = if (isF5ButtonVisible) "🎥 F5 Butonu: AÇIK" else "🎥 F5 Butonu: KAPALI"
        })

        modulesContainer.addView(createBtn("🔭 Zoom Odak: KAPALI") { btn ->
            isZoomScopeActive = !isZoomScopeActive
            zoomScopeView.visibility = if (isZoomScopeActive) View.VISIBLE else View.GONE
            btn.text = if (isZoomScopeActive) "🔭 Zoom Odak: AÇIK" else "🔭 Zoom Odak: KAPALI"
        })

        modulesContainer.addView(createBtn("🎯 Crosshair: KAPALI") { btn ->
            crosshairIndex = (crosshairIndex + 1) % crosshairs.size
            if (crosshairIndex == 0) crosshairView.visibility = View.GONE
            else {
                crosshairView.visibility = View.VISIBLE
                crosshairView.text = crosshairs[crosshairIndex]
            }
            btn.text = "🎯 Crosshair: ${crosshairs[crosshairIndex]}"
        })

        modulesContainer.addView(createBtn("🌈 RGB Efekt: AÇIK") { btn ->
            isRgbEnabled = !isRgbEnabled
            btn.text = if (isRgbEnabled) "🌈 RGB Efekt: AÇIK" else "🌈 RGB Efekt: KAPALI"
        })

        modulesContainer.addView(createBtn("❌ HEPSİNİ KAPAT VE ÇIK") {
            stopSelf()
        }.apply { setTextColor(Color.parseColor("#FF7B72")) })

        modulesScroll.addView(modulesContainer)
        menuLayout.addView(toggleHeader)
        menuLayout.addView(modulesScroll)

        val menuParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
            layoutType, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.TOP or Gravity.START; x = 18; y = 110 }

        makeDraggable(menuLayout, menuParams)
        windowManager.addView(menuLayout, menuParams)
        startEngines()
    }

    private fun makeDraggable(view: View, params: WindowManager.LayoutParams) {
        view.setOnTouchListener(object : View.OnTouchListener {
            private var initialX = 0; private var initialY = 0
            private var initialTouchX = 0f; private var initialTouchY = 0f
            private var isDragging = false

            override fun onTouch(v: View, event: MotionEvent): Boolean {
                when (event.action) {
                    MotionEvent.ACTION_DOWN -> {
                        initialX = params.x; initialY = params.y
                        initialTouchX = event.rawX; initialTouchY = event.rawY
                        isDragging = false
                        return false
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = (event.rawX - initialTouchX).toInt()
                        val dy = (event.rawY - initialTouchY).toInt()
                        if (Math.abs(dx) > 12 || Math.abs(dy) > 12) {
                            isDragging = true
                            params.x = initialX + dx
                            params.y = initialY + dy
                            windowManager.updateViewLayout(view, params)
                        }
                        return isDragging
                    }
                }
                return false
            }
        })
    }

    private fun createBtn(label: String, onClick: (Button) -> Unit): Button {
        return Button(this).apply {
            text = label
            textSize = 11f
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.parseColor("#21262D"))
            setOnClickListener { onClick(this) }
        }
    }

    private fun startEngines() {
        Choreographer.getInstance().postFrameCallback(object : Choreographer.FrameCallback {
            override fun doFrame(frameTimeNanos: Long) {
                frameCount++
                val elapsed = frameTimeNanos - lastFpsTime
                if (elapsed >= 1_000_000_000L) {
                    currentFps = frameCount; frameCount = 0; lastFpsTime = frameTimeNanos
                }
                Choreographer.getInstance().postFrameCallback(this)
            }
        })

        handler.post(object : Runnable {
            override fun run() {
                if (isRgbEnabled) {
                    rgbHue = (rgbHue + 6f) % 360f
                    val rgbColor = Color.HSVToColor(floatArrayOf(rgbHue, 0.85f, 1f))
                    hudBg.setStroke(3, rgbColor)
                    crosshairView.setTextColor(rgbColor)
                }
                val timeStr = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
                hudView.text = "FPS: $currentFps  |  $timeStr  |  ULTRA LAUNCHER"
                handler.postDelayed(this, 100)
            }
        })
    }

    override fun onDestroy() {
        super.onDestroy()
        handler.removeCallbacksAndMessages(null)
        listOf(menuLayout, f5FloatingBtn, zoomScopeView, hudView, crosshairView).forEach {
            try { windowManager.removeView(it) } catch (_: Exception) {}
        }
    }
}
