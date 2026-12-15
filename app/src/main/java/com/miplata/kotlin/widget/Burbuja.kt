package com.miplata.kotlin.widget

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.TextView
import androidx.compose.runtime.mutableStateOf
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.miplata.kotlin.R

/* 💱 El botón flotante "¿Cuánto me sale?": un círculo chiquito encima de cualquier app.
   Se arrastra a donde no moleste; al tocarlo abre el conversor (DivisasActivity) y al cerrarlo seguís donde estabas.
   Android pide el permiso "Mostrar sobre otras apps" y un aviso fijo mientras está prendido.
   Viene prendido de fábrica: la primera vez que abrís la app se pide el permiso (una sola vez). */
object Burbuja {
    private val estado = mutableStateOf<Boolean?>(null)
    internal fun prefs(ctx: Context) = ctx.applicationContext.getSharedPreferences("burbuja", Context.MODE_PRIVATE)

    fun permitida(ctx: Context): Boolean = Settings.canDrawOverlays(ctx)
    /** Viene prendida de fábrica: solo se apaga si la apagás vos (en Ajustes o en el aviso). */
    fun prendida(ctx: Context): Boolean = (estado.value ?: prefs(ctx).getBoolean("on", true)) && permitida(ctx)

    /** Está prendida pero Android todavía no dio el permiso, y no lo pedimos nunca: hay que pedirlo una sola vez al abrir la app. */
    fun faltaPedirPermiso(ctx: Context): Boolean =
        prefs(ctx).getBoolean("on", true) && !permitida(ctx) && !prefs(ctx).getBoolean("permiso_pedido", false)

    fun marcarPermisoPedido(ctx: Context) { prefs(ctx).edit().putBoolean("permiso_pedido", true).apply() }

    fun poner(ctx: Context, on: Boolean) {
        prefs(ctx).edit().putBoolean("on", on).apply(); estado.value = on
        val i = Intent(ctx, ServicioBurbuja::class.java)
        if (on) runCatching { ContextCompat.startForegroundService(ctx, i) } else ctx.stopService(i)
    }

    /** Al abrir la app o prender el teléfono: si estaba prendida, vuelve a aparecer. */
    fun reanudar(ctx: Context) {
        if (prendida(ctx) && ServicioBurbuja.actual == null) runCatching { ContextCompat.startForegroundService(ctx, Intent(ctx, ServicioBurbuja::class.java)) }
    }
}

class ServicioBurbuja : Service() {
    private var boton: View? = null
    private lateinit var lugar: WindowManager.LayoutParams
    private val ventanas by lazy { getSystemService(WindowManager::class.java) }
    private fun dp(n: Int) = (n * resources.displayMetrics.density).toInt()

    override fun onBind(i: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        actual = this
        val enPrimerPlano = runCatching {
            getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel(CANAL, "Botón flotante", NotificationManager.IMPORTANCE_LOW).apply { setShowBadge(false) })
            ServiceCompat.startForeground(this, 8, aviso(), if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0)
        }.isSuccess
        if (intent?.action == APAGAR) { Burbuja.poner(this, false); stopSelf(); return START_NOT_STICKY }
        if (!enPrimerPlano || !Burbuja.prendida(this)) { stopSelf(); return START_NOT_STICKY }
        if (boton == null) runCatching { mostrar() }.onFailure { stopSelf(); return START_NOT_STICKY }
        return START_STICKY
    }

    private fun aviso() = NotificationCompat.Builder(this, CANAL).setSmallIcon(R.drawable.ic_noti)
        .setContentTitle("💱 ¿Cuánto me sale?").setContentText("El botón flotante está prendido. Tocá para convertir un precio")
        .setContentIntent(PendingIntent.getActivity(this, 80, abrir(), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        .addAction(0, "Apagar el botón", PendingIntent.getService(this, 81, Intent(this, ServicioBurbuja::class.java).setAction(APAGAR), PendingIntent.FLAG_IMMUTABLE))
        .setPriority(NotificationCompat.PRIORITY_LOW).setSilent(true).setOngoing(true).build()

    private fun abrir() = Intent(this, DivisasActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    @SuppressLint("ClickableViewAccessibility")
    private fun mostrar() {
        val p = Burbuja.prefs(this); val lado = dp(52)
        val v = TextView(this).apply {
            text = "💱"; textSize = 24f; gravity = Gravity.CENTER; contentDescription = "¿Cuánto me sale? Abrir el conversor"
            background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(0xFFFF8A4C.toInt(), 0xFFFF5E7E.toInt(), 0xFF6A5CFF.toInt()))
                .apply { shape = GradientDrawable.OVAL; setStroke(dp(2), 0xFFFFFFFF.toInt()) }
            alpha = 0.92f
            setOnClickListener { startActivity(abrir()) }
        }
        lugar = WindowManager.LayoutParams(lado, lado, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT).apply {
            gravity = Gravity.TOP or Gravity.START
            x = p.getInt("x", resources.displayMetrics.widthPixels - lado - dp(8)); y = p.getInt("y", resources.displayMetrics.heightPixels / 3)
        }
        acomodar()
        val minimo = ViewConfiguration.get(this).scaledTouchSlop
        var x0 = 0; var y0 = 0; var tx = 0f; var ty = 0f; var movio = false
        v.setOnTouchListener { _, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { x0 = lugar.x; y0 = lugar.y; tx = e.rawX; ty = e.rawY; movio = false }
                MotionEvent.ACTION_MOVE -> {
                    val dx = e.rawX - tx; val dy = e.rawY - ty
                    if (!movio && Math.hypot(dx.toDouble(), dy.toDouble()) > minimo) movio = true
                    if (movio) { lugar.x = x0 + dx.toInt(); lugar.y = y0 + dy.toInt(); acomodar(); runCatching { ventanas.updateViewLayout(v, lugar) } }
                }
                MotionEvent.ACTION_UP -> if (movio) p.edit().putInt("x", lugar.x).putInt("y", lugar.y).apply() else v.performClick()
            }
            true
        }
        ventanas.addView(v, lugar); boton = v
    }

    /** Que nunca quede fuera de la pantalla. */
    private fun acomodar() {
        val m = resources.displayMetrics
        lugar.x = lugar.x.coerceIn(0, (m.widthPixels - lugar.width).coerceAtLeast(0))
        lugar.y = lugar.y.coerceIn(0, (m.heightPixels - lugar.height).coerceAtLeast(0))
    }

    override fun onConfigurationChanged(c: Configuration) {
        super.onConfigurationChanged(c)
        boton?.let { acomodar(); runCatching { ventanas.updateViewLayout(it, lugar) } }
    }

    /** Mientras el conversor está abierto, el botón se esconde. */
    fun esconder(si: Boolean) { boton?.visibility = if (si) View.GONE else View.VISIBLE }

    override fun onDestroy() {
        boton?.let { runCatching { ventanas.removeView(it) } }; boton = null
        if (actual === this) actual = null
        super.onDestroy()
    }

    companion object {
        private const val CANAL = "burbuja"
        const val APAGAR = "com.miplata.kotlin.burbuja.APAGAR"
        @Volatile var actual: ServicioBurbuja? = null
    }
}
