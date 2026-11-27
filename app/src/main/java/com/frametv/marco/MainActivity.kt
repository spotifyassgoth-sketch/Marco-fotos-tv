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

// Opciones de ajuste para fotos y videos
enum class ModoAjuste {
    LLENAR_PANTALLA,  // Recorta bordes para llenar toda la TV sin barras negras (Center Crop)
    AJUSTAR_COMPLETA, // Muestra toda la foto/video completa sin recortar (Fit Center)
    ESTIRAR_ANCHO     // Estira la imagen para ocupar el ancho y alto exacto (Fit XY)
}

// Opciones de posición para el reloj y código
enum class PosicionInfo {
    ABAJO_IZQUIERDA,
    ABAJO_DERECHA,
    ARRIBA_IZQUIERDA,
    ARRIBA_DERECHA,
    OCULTO
}

// Estructura de cada elemento multimedia
data class ElementoMarco(
    val url: String,
    val esVideo: Boolean = false,
    val mensaje: String = ""
)

class MainActivity : AppCompatActivity() {

    // =========================================================
    // PARÁMETROS AJUSTABLES (Fotos, Videos y Transiciones)
    // =========================================================
    private var tiempoPorFotoSegundos: Int = 8
    private var duracionDesvanecimientoMs: Int = 1200
    private var activarZoomSuave: Boolean = true
    private var escalaZoomMaximo: Float = 1.12f

    // Ajustes de imagen y video
    private var modoAjusteVisual: ModoAjuste = ModoAjuste.LLENAR_PANTALLA
    private var silenciarVideos: Boolean = false
    private var posicionRelojYCodigo: PosicionInfo = PosicionInfo.ABAJO_IZQUIERDA
    // =========================================================

    // Lista de prueba mezclando fotos y un video corto
    private val contenidoPrueba = listOf(
        ElementoMarco(
            url = "https://unsplash.com",
            esVideo = false,
            mensaje = "Vacaciones en el lago • Enviado por Mamá"
        ),
        ElementoMarco(
            url = "https://googleapis.com",
            esVideo = true,
            mensaje = "Video de prueba en movimiento"
        ),
        ElementoMarco(
            url = "https://unsplash.com",
            esVideo = false,
            mensaje = "Atardecer en la montaña"
        )
    )

    private var indiceActual = 0
    private val handler = Handler(Looper.getMainLooper())
    private var reproductorVideo: ExoPlayer? = null

    private lateinit var visorFoto: ImageView
    private lateinit var visorVideo: PlayerView
    private lateinit var textoMensaje: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        val contenedor = FrameLayout(this).apply {
            setBackgroundColor(Color.BLACK)
        }

        // 1. Configurar visor de FOTOS
        visorFoto = ImageView(this).apply {
            scaleType = when (modoAjusteVisual) {
                ModoAjuste.LLENAR_PANTALLA -> ImageView.ScaleType.CENTER_CROP
                ModoAjuste.AJUSTAR_COMPLETA -> ImageView.ScaleType.FIT_CENTER
                ModoAjuste.ESTIRAR_ANCHO -> ImageView.ScaleType.FIT_XY
            }
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }
        contenedor.addView(visorFoto)

        // 2. Configurar visor de VIDEOS
        reproductorVideo = ExoPlayer.Builder(this).build().apply {
            volume = if (silenciarVideos) 0f else 1f
            addListener(object : Player.Listener {
                override fun onPlaybackStateChanged(state: Int) {
                    // Cuando el video termina, pasa automáticamente al siguiente elemento
                    if (state == Player.STATE_ENDED) {
                        mostrarSiguienteElemento()
                    }
                }
            })
        }

        visorVideo = PlayerView(this).apply {
            player = reproductorVideo
            useController = false // Oculta botones de pausa/play en pantalla
            resizeMode = when (modoAjusteVisual) {
                ModoAjuste.LLENAR_PANTALLA -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                ModoAjuste.AJUSTAR_COMPLETA -> AspectRatioFrameLayout.RESIZE_MODE_FIT
                ModoAjuste.ESTIRAR_ANCHO -> AspectRatioFrameLayout.RESIZE_MODE_FILL
            }
            visibility = View.GONE
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }
        contenedor.addView(visorVideo)

        // 3. Panel de Reloj, Mensaje y Código de TV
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
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    gravedadPanel
                )
            }

            val reloj = TextClock(this).apply {
                format12Hour = "hh:mm a"
                format24Hour = "HH:mm"
                textSize = 42f
                setTextColor(Color.WHITE)
            }

            textoMensaje = TextView(this).apply {
                textSize = 22f
                setTextColor(Color.WHITE)
                setPadding(0, 8, 0, 8)
            }

            val textoCodigo = TextView(this).apply {
                text = "Código TV: 482-910 • Listo para recibir fotos"
                textSize = 16f
                setTextColor(Color.LTGRAY)
            }

            panelInfo.addView(reloj)
            panelInfo.addView(textoMensaje)
            panelInfo.addView(textoCodigo)
            contenedor.addView(panelInfo)
        }

        setContentView(contenedor)
        mostrarSiguienteElemento()
    }

    private fun mostrarSiguienteElemento() {
        handler.removeCallbacksAndMessages(null)
        val item = contenidoPrueba[indiceActual]
        indiceActual = (indiceActual + 1) % contenidoPrueba.size

        if (::textoMensaje.isInitialized) {
            textoMensaje.text = item.mensaje
            textoMensaje.visibility = if (item.mensaje.isEmpty()) View.GONE else View.VISIBLE
        }

        if (item.esVideo) {
            // Modo Video
            visorFoto.animate().cancel()
            visorFoto.visibility = View.GONE
            visorVideo.visibility = View.VISIBLE

            reproductorVideo?.apply {
                setMediaItem(MediaItem.fromUri(item.url))
                prepare()
                play()
            }
        } else {
            // Modo Foto
            reproductorVideo?.stop()
            visorVideo.visibility = View.GONE
            visorFoto.visibility = View.VISIBLE

            val tiempoEnMs = tiempoPorFotoSegundos * 1000L
            visorFoto.animate().cancel()
            visorFoto.scaleX = 1.0f
            visorFoto.scaleY = 1.0f

            visorFoto.load(item.url) {
                crossfade(duracionDesvanecimientoMs)
            }

            if (activarZoomSuave && modoAjusteVisual == ModoAjuste.LLENAR_PANTALLA) {
                visorFoto.animate()
                    .scaleX(escalaZoomMaximo)
                    .scaleY(escalaZoomMaximo)
                    .setDuration(tiempoEnMs)
                    .start()
            }

            handler.postDelayed({ mostrarSiguienteElemento() }, tiempoEnMs)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        handler.removeCallbacksAndMessages(null)
        reproductorVideo?.release()
    }
}
