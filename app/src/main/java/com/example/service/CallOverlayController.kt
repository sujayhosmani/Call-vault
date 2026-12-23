package com.example.service

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import com.example.R
import com.example.data.CallType
import com.example.util.Formatters
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Displays a clearly visible, draggable native CallVault "Call connected" floating menu
 * during calls when the user grants "Display over other apps" permission.
 */
class CallOverlayController(private val context: Context) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val uiScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var windowManager: WindowManager? = null
    private var overlayView: View? = null
    private var layoutParams: WindowManager.LayoutParams? = null
    private var stateCollectorJob: Job? = null

    private var currentTitle: String = ""
    private var currentPhone: String = ""
    private var currentCallType: CallType = CallType.INCOMING

    fun canShowOverlay(): Boolean = Settings.canDrawOverlays(context)

    @SuppressLint("ClickableViewAccessibility")
    fun showCallConnectedMenu(
        title: String,
        phoneNumber: String,
        callType: CallType,
        autoStartRecording: Boolean
    ) {
        if (!canShowOverlay()) return

        mainHandler.post {
            currentTitle = title
            currentPhone = phoneNumber
            currentCallType = callType

            if (overlayView != null) {
                if (autoStartRecording) {
                    val active = CallRecordingService.activeState.value
                    if (!active.isRecording && !active.isPendingDelay) {
                        CallRecordingService.startRecording(
                            context = context.applicationContext,
                            title = currentTitle,
                            phoneNumber = currentPhone,
                            callType = currentCallType,
                            isAuto = true
                        )
                    }
                }
                return@post
            }

            val wm = context.getSystemService(WindowManager::class.java) ?: return@post
            windowManager = wm

            val root = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(14), dp(10), dp(6), dp(10))
                elevation = dp(10).toFloat()
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(24).toFloat()
                    setColor(Color.parseColor("#F0111820"))
                    setStroke(dp(1), Color.parseColor("#334456"))
                }
            }

            // Status indicator dot
            val statusDot = View(context).apply {
                layoutParams = LinearLayout.LayoutParams(dp(10), dp(10)).apply {
                    marginEnd = dp(10)
                }
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(Color.parseColor("#00C2B2"))
                }
            }
            root.addView(statusDot)

            // Title & status text container
            val textColumn = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    marginEnd = dp(12)
                }
            }

            val statusLabel = TextView(context).apply {
                text = context.getString(R.string.overlay_call_connected)
                setTextColor(Color.parseColor("#F2F7FA"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                setTypeface(Typeface.DEFAULT_BOLD)
                maxLines = 1
            }

            val subLabel = TextView(context).apply {
                text = context.getString(R.string.app_name)
                setTextColor(Color.parseColor("#9EB0BE"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                maxLines = 1
            }

            textColumn.addView(statusLabel)
            textColumn.addView(subLabel)
            root.addView(textColumn)

            // Action button (Record / Stop) with >= 48dp accessible height
            val actionButton = TextView(context).apply {
                text = context.getString(R.string.overlay_action_record)
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                setTypeface(Typeface.DEFAULT_BOLD)
                gravity = Gravity.CENTER
                minHeight = dp(48)
                minWidth = dp(68)
                setPadding(dp(14), dp(8), dp(14), dp(8))
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(16).toFloat()
                    setColor(Color.parseColor("#00897B"))
                }
                setOnClickListener {
                    val active = CallRecordingService.activeState.value
                    if (active.isRecording || active.isPendingDelay) {
                        CallRecordingService.stopRecording(context.applicationContext, discard = false)
                    } else {
                        CallRecordingService.startRecording(
                            context = context.applicationContext,
                            title = currentTitle,
                            phoneNumber = currentPhone,
                            callType = currentCallType,
                            isAuto = true
                        )
                    }
                }
            }
            root.addView(actionButton)

            // Dismiss button (48dp touch target)
            val closeButton = TextView(context).apply {
                text = "✕"
                setTextColor(Color.parseColor("#B5C4D0"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                gravity = Gravity.CENTER
                contentDescription = context.getString(R.string.action_close)
                layoutParams = LinearLayout.LayoutParams(dp(48), dp(48)).apply {
                    marginStart = dp(2)
                }
                setOnClickListener {
                    dismiss()
                }
            }
            root.addView(closeButton)

            val windowType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            } else {
                @Suppress("DEPRECATION")
                WindowManager.LayoutParams.TYPE_PHONE
            }

            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                windowType,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
                x = 0
                y = dp(96)
            }

            // Allow smooth dragging across screen
            var startX = 0
            var startY = 0
            var touchStartX = 0f
            var touchStartY = 0f
            root.setOnTouchListener { _, event ->
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        startX = params.x
                        startY = params.y
                        touchStartX = event.rawX
                        touchStartY = event.rawY
                        false
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = (event.rawX - touchStartX).toInt()
                        val dy = (event.rawY - touchStartY).toInt()
                        if (abs(dx) > dp(4) || abs(dy) > dp(4)) {
                            params.x = startX + dx
                            params.y = (startY + dy).coerceAtLeast(dp(24))
                            runCatching { wm.updateViewLayout(root, params) }
                            true
                        } else {
                            false
                        }
                    }
                    else -> false
                }
            }

            val attached = runCatching {
                wm.addView(root, params)
            }.isSuccess

            if (!attached) return@post

            overlayView = root
            layoutParams = params

            // Sync UI state live with CallRecordingService
            stateCollectorJob?.cancel()
            stateCollectorJob = uiScope.launch {
                CallRecordingService.activeState.collect { active ->
                    val dotBg = statusDot.background as? GradientDrawable
                    val btnBg = actionButton.background as? GradientDrawable
                    if (active.isRecording || active.isPendingDelay) {
                        dotBg?.setColor(Color.parseColor("#FF4D57"))
                        statusLabel.text = if (active.isPendingDelay) {
                            context.getString(R.string.overlay_call_connected)
                        } else {
                            "${context.getString(R.string.overlay_recording_live)} · ${Formatters.formatDuration(active.elapsedMs)}"
                        }
                        subLabel.text = "${context.getString(R.string.app_name)} · ${currentTitle}"
                        actionButton.text = context.getString(R.string.overlay_action_stop)
                        btnBg?.setColor(Color.parseColor("#E53946"))
                    } else {
                        dotBg?.setColor(Color.parseColor("#00C2B2"))
                        statusLabel.text = context.getString(R.string.overlay_call_connected)
                        subLabel.text = context.getString(R.string.app_name)
                        actionButton.text = context.getString(R.string.overlay_action_record)
                        btnBg?.setColor(Color.parseColor("#00897B"))
                    }
                }
            }

            // Once the visible menu is rendered on screen, attempt automatic recording start
            if (autoStartRecording) {
                root.postDelayed({
                    if (overlayView != null) {
                        val active = CallRecordingService.activeState.value
                        if (!active.isRecording && !active.isPendingDelay) {
                            CallRecordingService.startRecording(
                                context = context.applicationContext,
                                title = currentTitle,
                                phoneNumber = currentPhone,
                                callType = currentCallType,
                                isAuto = true
                            )
                        }
                    }
                }, 250L)
            }
        }
    }

    fun dismiss() {
        mainHandler.post {
            stateCollectorJob?.cancel()
            stateCollectorJob = null
            val view = overlayView ?: return@post
            runCatching {
                windowManager?.removeView(view)
            }
            overlayView = null
            layoutParams = null
        }
    }

    private fun dp(value: Int): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            context.resources.displayMetrics
        ).toInt()
    }
}
