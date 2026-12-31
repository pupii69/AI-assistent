package ai.assistent.phone

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.content.Context
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/** Center-crops the portrait by 5% zoom to hide the thin black bands at its edges. */
private fun zoomPupiiPortrait(source: android.graphics.Bitmap): android.graphics.Bitmap {
    val cropWidth = (source.width / 1.05f).toInt().coerceIn(1, source.width)
    val cropHeight = (source.height / 1.05f).toInt().coerceIn(1, source.height)
    val left = (source.width - cropWidth) / 2
    val top = (source.height - cropHeight) / 2
    return android.graphics.Bitmap.createBitmap(source, left, top, cropWidth, cropHeight)
}


/** User-started floating chat head. It never listens to the microphone in the background. */
class FloatingAssistantService : Service() {
    private lateinit var windows: WindowManager
    private lateinit var engine: LocalAssistantEngine
    private var bubble: View? = null
    private var panel: View? = null
    private var expanded = false
    private var bubbleParams: WindowManager.LayoutParams? = null
    private var panelParams: WindowManager.LayoutParams? = null
    private lateinit var conversation: LinearLayout
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onCreate() {
        super.onCreate()
        engine = LocalAssistantEngine.shared(applicationContext)
        if (engine.modelFile.isFile) {
            serviceScope.launch { engine.loadModel() }
        }
        windows = getSystemService(WINDOW_SERVICE) as WindowManager
        startForeground(NOTIFICATION_ID, notification())
        showBubble()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    private fun notification(): Notification {
        val channelId = "pupii_floating_assistant"
        val manager = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26) {
            manager.createNotificationChannel(NotificationChannel(channelId, "Pupii floating assistant", NotificationManager.IMPORTANCE_LOW))
        }
        val builder = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(this, channelId) else Notification.Builder(this)
        return builder.setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("Pupii is ready")
            .setContentText("Your floating chat bubble is active. Tap it to chat.")
            .setOngoing(true).build()
    }

    private fun layoutParams(width: Int, height: Int, flags: Int): WindowManager.LayoutParams =
        WindowManager.LayoutParams(
            width, height, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            flags, PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.TOP or Gravity.LEFT; x = dp(8); y = dp(180) }

    private fun showBubble() {
        if (bubble != null) return
        val image = ImageView(this).apply {
            val source = assets.open("anima/file_00000000d43481fa82e97f8c15562e5f.png").use { BitmapFactory.decodeStream(it) }
            setImageBitmap(zoomPupiiPortrait(source))
            scaleType = ImageView.ScaleType.CENTER_CROP
            background = android.graphics.drawable.GradientDrawable().apply {
                shape = android.graphics.drawable.GradientDrawable.OVAL
                setColor(Color.WHITE); setStroke(dp(3), Color.WHITE)
            }
            clipToOutline = true
            contentDescription = "Open Pupii chat"
            setPadding(dp(2), dp(2), dp(2), dp(2))
        }
        val size = dp(68)
        val params = layoutParams(size, size, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN)
        bubbleParams = params
        var startX = 0; var startY = 0; var downRawX = 0f; var downRawY = 0f; var dragged = false
        image.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    startX = params.x; startY = params.y
                    downRawX = event.rawX; downRawY = event.rawY; dragged = false; true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - downRawX).toInt(); val dy = (event.rawY - downRawY).toInt()
                    if (kotlin.math.abs(dx) + kotlin.math.abs(dy) > dp(6)) dragged = true
                    params.x = (startX + dx).coerceAtLeast(0); params.y = (startY + dy).coerceAtLeast(0)
                    windows.updateViewLayout(image, params); true
                }
                MotionEvent.ACTION_UP -> { if (!dragged) togglePanel(); true }
                else -> true
            }
        }
        bubble = image
        windows.addView(image, params)
    }

    private fun togglePanel() {
        if (expanded) {
            panel?.let { windows.removeView(it) }; panel = null; expanded = false
            bubbleParams?.flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
            bubble?.let { windows.updateViewLayout(it, bubbleParams) }
            return
        }
        expanded = true
        bubbleParams?.flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
        bubble?.let { windows.updateViewLayout(it, bubbleParams) }
        panel = buildPanel()
        panelParams = layoutParams(dp(330), dp(440), WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL)
        panelParams?.x = dp(8); panelParams?.y = dp(260)
        windows.addView(panel, panelParams)
    }

    private fun buildPanel(): View {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(10), dp(12), dp(10))
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(Color.rgb(250, 248, 252)); cornerRadius = dp(22).toFloat()
                setStroke(dp(1), Color.LTGRAY)
            }
        }
        val header = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val title = TextView(this).apply { text = "Pupii Solís"; textSize = 19f; setTextColor(Color.BLACK); setPadding(dp(6), 0, 0, 0) }
        val close = Button(this).apply { text = "—"; setOnClickListener { togglePanel() } }
        header.addView(title, LinearLayout.LayoutParams(0, dp(44), 1f)); header.addView(close)
        root.addView(header)
        val scroll = ScrollView(this)
        conversation = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(2), dp(6), dp(2), dp(6)) }
        scroll.addView(conversation)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        addMessage("Hi! I'm Pupii. What's on your mind?", false)
        val composer = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val input = EditText(this).apply {
            hint = "Message Pupii"; setSingleLine(true)
            imeOptions = EditorInfo.IME_ACTION_SEND
        }
        val send = Button(this).apply { text = "Send" }
        fun submit() {
            val message = input.text?.toString().orEmpty().trim()
            if (message.isNotEmpty()) {
                addMessage(message, true); input.setText("")
                addMessage("Thinking…", false)
                serviceScope.launch {
                    val answer = engine.replyWithModel(message)
                    if (conversation.childCount > 0) conversation.removeViewAt(conversation.childCount - 1)
                    addMessage(answer, false)
                    scroll.post { scroll.fullScroll(View.FOCUS_DOWN) }
                }
                scroll.post { scroll.fullScroll(View.FOCUS_DOWN) }
            }
        }
        send.setOnClickListener { submit() }
        input.setOnEditorActionListener { _, action, _ ->
            if (action == EditorInfo.IME_ACTION_SEND || action == EditorInfo.IME_ACTION_DONE) { submit(); true } else false
        }
        composer.addView(input, LinearLayout.LayoutParams(0, dp(52), 1f)); composer.addView(send)
        root.addView(composer)
        return root
    }

    private fun addMessage(message: String, fromUser: Boolean) {
        val line = TextView(this).apply {
            text = (if (fromUser) "You\n" else "Pupii\n") + message
            textSize = 15f; setTextColor(Color.rgb(30, 30, 35))
            setPadding(dp(12), dp(9), dp(12), dp(9))
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(if (fromUser) Color.rgb(222, 232, 255) else Color.WHITE)
                cornerRadius = dp(15).toFloat()
            }
        }
        val params = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) }
        conversation.addView(line, params)
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    override fun onDestroy() {
        serviceScope.cancel()
        panel?.let { windows.removeView(it) }; panel = null
        bubble?.let { windows.removeView(it) }; bubble = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object { private const val NOTIFICATION_ID = 4107 }
}
