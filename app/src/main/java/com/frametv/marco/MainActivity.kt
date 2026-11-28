package com.frametv.marco

import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextClock
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.load
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread

enum class ModoAjuste { LLENAR_PANTALLA, AJUSTAR_COMPLETA, ESTIRAR_ANCHO }
enum class PosicionInfo { ABAJO_IZQUIERDA, ABAJO_DERECHA, ARRIBA_IZQUIERDA, ARRIBA_DERECHA, OCULTO }
data class ElementoMarco(val id: Long, val url: String, val esVideo: Boolean = false, val mensaje: String = "")

class MainActivity : AppCompatActivity() {

    private val codigoEstaTV = "482-910"
    private val idProyecto = "jesarxuichbvhsbvjtkl"
    private val supabaseUrl = "https://$idProyecto.supabase.co"
    private val supabaseKey = "sb_publishable_8xBXU_ccHSARVhqAlSJqfA_4eQwbOE6"

    private var tiempoPorFotoSegundos: Int = 8
    private var duracionDesvanecimientoMs: Int = 1200
    private var activarZoomSuave: Boolean = true
    private var escalaZoomMaximo: Float = 1.12f
    private var modoAjusteVisual: ModoAjuste = ModoAjuste.AJUSTAR_COMPLETA
    private var silenciarVideos: Boolean = false
    private var posicionRelojYCodigo: PosicionInfo = PosicionInfo.ABAJO_IZQUIERDA

    private val listaMultimedia = mutableListOf<ElementoMarco>()
    private var indiceActual = 0
    private val handler = Handler(Looper.getMainLooper())
    private val handlerSync = Handler(Looper.getMainLooper())
    private var reproductorVideo: ExoPlayer? = null

    private lateinit var visorFoto: ImageView
    private lateinit var visorVideo: PlayerView
    private lateinit var textoMensaje: TextView
    private lateinit var textoEstado: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        val contenedor = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }

        visorFoto = ImageView(this).apply {
            scaleType = when (modoAjusteVisual) {
                ModoAjuste.LLENAR_PANTALLA -> ImageView.ScaleType.CENTER_CROP
                ModoAjuste.AJUSTAR_COMPLETA -> ImageView.ScaleType.FIT_CENTER
                ModoAjuste.ESTIRAR_ANCHO -> ImageView.ScaleType.FIT_XY
            }
            layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
        }
        contenedor.addView(visorFoto)

        reproductorVideo = ExoPlayer.Builder(this).build().apply {
            volume = if (silenciarVideos) 0f else 1f
            addListener(object : Player.Listener {
                override fun onPlaybackStateChanged(state: Int) {
                    if (state == Player.STATE_ENDED) mostrarSiguienteElemento()
                }
            })
        }

        visorVideo = PlayerView(this).apply {
            player = reproductorVideo
            useController = false
            resizeMode = when (modoAjusteVisual) {
                ModoAjuste.LLENAR_PANTALLA -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                ModoAjuste.AJUSTAR_COMPLETA -> AspectRatioFrameLayout.RESIZE_MODE_FIT
                ModoAjuste.ESTIRAR_ANCHO -> AspectRatioFrameLayout.RESIZE_MODE_FILL
            }
            visibility = View.GONE
            layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
        }
        contenedor.addView(visorVideo)
                if (posicionRelojYCodigo != PosicionInfo.OCULTO) {
            val gravedadPanel = when (posicionRelojYCodigo) {
                PosicionInfo.ABAJO_IZQUIERDA -> Gravity.BOTTOM or Gravity.START
                PosicionInfo.ABAJO_DERECHA -> Gravity.BOTTOM or Gravity.END
                PosicionInfo.ARRIBA_IZQUIERDA -> Gravity.TOP or Gravity.START
                PosicionInfo.ARRIBA_DERECHA -> Gravity.TOP or Gravity.END
                else -> Gravity.BOTTOM or Gravity.START
            }
            val panelInfo = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(48, 32, 48, 48)
                setBackgroundColor(Color.parseColor("#66000000"))
                layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, gravedadPanel)
            }
            val reloj = TextClock(this).apply {
                format12Hour = "hh:mm a"; format24Hour = "HH:mm"; textSize = 42f; setTextColor(Color.WHITE)
            }
            textoMensaje = TextView(this).apply {
                textSize = 24f; setTextColor(Color.WHITE); setPadding(0, 8, 0, 8); visibility = View.GONE
            }
            textoEstado = TextView(this).apply {
                text = "Código TV: $codigoEstaTV • Esperando fotos..."; textSize = 16f; setTextColor(Color.LTGRAY)
            }
            panelInfo.addView(reloj); panelInfo.addView(textoMensaje); panelInfo.addView(textoEstado)
            contenedor.addView(panelInfo)
        }
        setContentView(contenedor)
        iniciarSincronizacionNube()
    }

    private fun iniciarSincronizacionNube() {
        val tareaSync = object : Runnable {
            override fun run() {
                descargarListaDesdeSupabase()
                handlerSync.postDelayed(this, 10000)
            }
        }
        handlerSync.post(tareaSync)
    }

    private fun descargarListaDesdeSupabase() {
        thread {
            try {
                val endpoint = "$supabaseUrl/rest/v1/envios?codigo_tv=eq.$codigoEstaTV&order=created_at.asc"
                val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    setRequestProperty("apikey", supabaseKey)
                    setRequestProperty("Authorization", "Bearer $supabaseKey")
                    connectTimeout = 8000; readTimeout = 8000
                }
                if (conn.responseCode == 200) {
                    val jsonArray = JSONArray(conn.inputStream.bufferedReader().use { it.readText() })
                    val nuevos = mutableListOf<ElementoMarco>()
                    for (i in 0 until jsonArray.length()) {
                        val obj = jsonArray.getJSONObject(i)
                        nuevos.add(ElementoMarco(obj.optLong("id", i.toLong()), obj.getString("url"), obj.optBoolean("es_video", false), obj.optString("mensaje", "")))
                    }
                    runOnUiThread {
                        val estabaVacia = listaMultimedia.isEmpty()
                        if (nuevos.size != listaMultimedia.size) {
                            listaMultimedia.clear(); listaMultimedia.addAll(nuevos)
                            if (::textoEstado.isInitialized) textoEstado.text = "Código TV: $codigoEstaTV • ${listaMultimedia.size} recuerdos"
                            if (listaMultimedia.isNotEmpty()) {
                                indiceActual = if (estabaVacia) 0 else listaMultimedia.size - 1
                                mostrarSiguienteElemento()
                            }
                        }
                    }
                }
            } catch (_: Exception) {}
        }
    }

    private fun mostrarSiguienteElemento() {
        if (listaMultimedia.isEmpty()) return
        handler.removeCallbacksAndMessages(null)
        if (indiceActual >= listaMultimedia.size) indiceActual = 0
        val item = listaMultimedia[indiceActual]
        indiceActual = (indiceActual + 1) % listaMultimedia.size

        if (::textoMensaje.isInitialized) {
            textoMensaje.text = item.mensaje
            textoMensaje.visibility = if (item.mensaje.isEmpty()) View.GONE else View.VISIBLE
        }

        if (item.esVideo) {
            visorFoto.animate().cancel(); visorFoto.visibility = View.GONE; visorVideo.visibility = View.VISIBLE
            reproductorVideo?.apply { setMediaItem(MediaItem.fromUri(item.url)); prepare(); play() }
        } else {
            reproductorVideo?.stop(); visorVideo.visibility = View.GONE; visorFoto.visibility = View.VISIBLE
            val tiempoEnMs = tiempoPorFotoSegundos * 1000L
            visorFoto.animate().cancel(); visorFoto.scaleX = 1.0f; visorFoto.scaleY = 1.0f
            visorFoto.load(item.url) { crossfade(duracionDesvanecimientoMs) }
            if (activarZoomSuave && modoAjusteVisual == ModoAjuste.LLENAR_PANTALLA) {
                visorFoto.animate().scaleX(escalaZoomMaximo).scaleY(escalaZoomMaximo).setDuration(tiempoEnMs).start()
            }
            handler.postDelayed({ mostrarSiguienteElemento() }, tiempoEnMs)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        handler.removeCallbacksAndMessages(null); handlerSync.removeCallbacksAndMessages(null); reproductorVideo?.release()
    }
}
