package com.frametv.marco

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextClock
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.load
import org.json.JSONArray
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread

enum class ModoAjuste { LLENAR_PANTALLA, AJUSTAR_COMPLETA, ESTIRAR_ANCHO }
enum class PosicionInfo { ABAJO_IZQUIERDA, ABAJO_DERECHA, ARRIBA_IZQUIERDA, ARRIBA_DERECHA, OCULTO }
data class ElementoMarco(val id: Long, val url: String, val esVideo: Boolean = false, val mensaje: String = "")

class MainActivity : AppCompatActivity() {

    private var codigoEstaTV = "482-910"
    private val idProyecto = "jesarxuichbvhsbvjtkl"
    private val supabaseUrl = "https://$idProyecto.supabase.co"
    private val supabaseKey = "sb_publishable_8xBXU_ccHSARVhqAlSJqfA_4eQwbOE6"

    private var tiempoPorFotoSegundos: Int = 8
    private var duracionDesvanecimientoMs: Int = 1200
    private var activarZoomSuave: Boolean = true
    private var escalaZoomMaximo: Float = 1.12f
    private var modoAjusteVisual: ModoAjuste = ModoAjuste.AJUSTAR_COMPLETA
    private var silenciarVideos: Boolean = false
    private var modoAleatorio: Boolean = false
    private var posicionRelojYCodigo: PosicionInfo = PosicionInfo.ABAJO_IZQUIERDA

    private val listaOriginal = mutableListOf<ElementoMarco>()
    private val listaMultimedia = mutableListOf<ElementoMarco>()
    private var indiceActual = 0
    private var elementoEnPantalla: ElementoMarco? = null
    private var limiteCacheBytes = 300L * 1024 * 1024
    private var cacheLlena = false
    private lateinit var carpetaCache: File
    private var estaPausado = false

    private val handler = Handler(Looper.getMainLooper())
    private val handlerSync = Handler(Looper.getMainLooper())
    private var reproductorVideo: ExoPlayer? = null

    private lateinit var visorFoto: ImageView
    private lateinit var visorVideo: PlayerView
    private lateinit var panelInfo: LinearLayout
    private lateinit var textoMensaje: TextView
    private lateinit var textoEstado: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        }

        cargarPreferencias()
        carpetaCache = File(filesDir, "cache_recuerdos").apply { if (!exists()) mkdirs() }

        val contenedor = FrameLayout(this).apply {
            setBackgroundColor(Color.BLACK)
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }

        visorFoto = ImageView(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }
        contenedor.addView(visorFoto)

        reproductorVideo = ExoPlayer.Builder(this).build().apply {
            addListener(object : Player.Listener {
                override fun onPlaybackStateChanged(state: Int) {
                    if (state == Player.STATE_ENDED) mostrarSiguienteElemento()
                }
            })
        }

        visorVideo = PlayerView(this).apply {
            player = reproductorVideo
            useController = false
            visibility = View.GONE
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }
        contenedor.addView(visorVideo)

        panelInfo = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(40, 24, 40, 24)
            setBackgroundColor(Color.parseColor("#66000000"))
        }
        val reloj = TextClock(this).apply {
            format12Hour = "hh:mm a"; format24Hour = "HH:mm"; textSize = 42f; setTextColor(Color.WHITE)
        }
        textoMensaje = TextView(this).apply {
            textSize = 24f
            setTextColor(Color.WHITE)
            setPadding(0, 8, 0, 8)
            maxWidth = 750
            visibility = View.GONE
        }
        textoEstado = TextView(this).apply {
            text = "Código TV: $codigoEstaTV • Esperando fotos..."; textSize = 16f; setTextColor(Color.LTGRAY)
        }
        panelInfo.addView(reloj); panelInfo.addView(textoMensaje); panelInfo.addView(textoEstado)
        contenedor.addView(panelInfo)

        setContentView(contenedor)
        aplicarAjustesVisuales()
        cargarListaOffline()
        iniciarSincronizacionNube()
    }
    override fun onResume() {
        super.onResume()
        val aleatorioAnterior = modoAleatorio
        val codigoAnterior = codigoEstaTV
        cargarPreferencias()
        aplicarAjustesVisuales()
        if (codigoAnterior != codigoEstaTV) {
            carpetaCache.listFiles()?.forEach { it.delete() }
            getSharedPreferences("MarcoCachePrefs", Context.MODE_PRIVATE).edit().clear().apply()
            cacheLlena = false
            listaOriginal.clear()
            listaMultimedia.clear()
            visorFoto.setImageDrawable(null)
            visorVideo.visibility = View.GONE
            textoMensaje.visibility = View.GONE
            actualizarTextoEstado()
            descargarListaDesdeSupabase()
        } else if (aleatorioAnterior != modoAleatorio && listaOriginal.isNotEmpty()) {
            reconstruirListaReproduccion(mantenerActual = true)
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        when (keyCode) {
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_MENU -> {
                startActivity(Intent(this, SettingsActivity::class.java))
                return true
            }
            KeyEvent.KEYCODE_DPAD_RIGHT -> {
                estaPausado = false
                if (listaMultimedia.isNotEmpty()) mostrarSiguienteElemento()
                return true
            }
            KeyEvent.KEYCODE_DPAD_LEFT -> {
                estaPausado = false
                if (listaMultimedia.isNotEmpty()) mostrarElementoAnterior()
                return true
            }
            KeyEvent.KEYCODE_DPAD_UP -> {
                if (listaMultimedia.isEmpty()) return true
                estaPausado = !estaPausado
                if (estaPausado) {
                    Toast.makeText(this, "⏸️ Pausado", Toast.LENGTH_SHORT).show()
                    handler.removeCallbacksAndMessages(null)
                    visorFoto.animate().cancel()
                    reproductorVideo?.pause()
                } else {
                    Toast.makeText(this, "▶️ Reanudado", Toast.LENGTH_SHORT).show()
                    if (elementoEnPantalla?.esVideo == true) {
                        reproductorVideo?.play()
                    } else {
                        handler.postDelayed({ mostrarSiguienteElemento() }, tiempoPorFotoSegundos * 1000L)
                    }
                }
                return true
            }
            KeyEvent.KEYCODE_DPAD_DOWN -> {
                elementoEnPantalla?.let { confirmarBorrado(it) }
                return true
            }
            KeyEvent.KEYCODE_BACK -> {
                if (intent.getBooleanExtra("MODO_PROTECTOR", false)) {
                    finish()
                    return true
                }
            }
        }
        return super.onKeyDown(keyCode, event)
    }

    private fun cargarPreferencias() {
        val p = getSharedPreferences(MainSettingsFragment.PREFS_NAME, Context.MODE_PRIVATE)
        var codGuardado = p.getString(MainSettingsFragment.KEY_CODIGO_TV, null)
        if (codGuardado.isNullOrEmpty()) {
            val p1 = (100..999).random()
            val p2 = (100..999).random()
            codGuardado = "$p1-$p2"
            p.edit().putString(MainSettingsFragment.KEY_CODIGO_TV, codGuardado).apply()
        }
        codigoEstaTV = codGuardado

        tiempoPorFotoSegundos = p.getInt(MainSettingsFragment.KEY_TIEMPO, 8)
        activarZoomSuave = p.getBoolean(MainSettingsFragment.KEY_ZOOM, true)
        silenciarVideos = p.getBoolean(MainSettingsFragment.KEY_SILENCIO, false)
        modoAleatorio = p.getBoolean(MainSettingsFragment.KEY_ALEATORIO, false)
        modoAjusteVisual = ModoAjuste.valueOf(p.getString(MainSettingsFragment.KEY_AJUSTE, "AJUSTAR_COMPLETA")!!)
        posicionRelojYCodigo = PosicionInfo.valueOf(p.getString(MainSettingsFragment.KEY_POSICION, "ABAJO_IZQUIERDA")!!)
        val mb = p.getInt(MainSettingsFragment.KEY_CACHE_MB, 300)
        limiteCacheBytes = mb.toLong() * 1024 * 1024
    }

    private fun aplicarAjustesVisuales() {
        visorFoto.scaleType = when (modoAjusteVisual) {
            ModoAjuste.LLENAR_PANTALLA -> ImageView.ScaleType.CENTER_CROP
            ModoAjuste.AJUSTAR_COMPLETA -> ImageView.ScaleType.FIT_CENTER
            ModoAjuste.ESTIRAR_ANCHO -> ImageView.ScaleType.FIT_XY
        }
        visorVideo.resizeMode = when (modoAjusteVisual) {
            ModoAjuste.LLENAR_PANTALLA -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
            ModoAjuste.AJUSTAR_COMPLETA -> AspectRatioFrameLayout.RESIZE_MODE_FIT
            ModoAjuste.ESTIRAR_ANCHO -> AspectRatioFrameLayout.RESIZE_MODE_FILL
        }
        reproductorVideo?.volume = if (silenciarVideos) 0f else 1f

        if (posicionRelojYCodigo == PosicionInfo.OCULTO) {
            panelInfo.visibility = View.GONE
        } else {
            panelInfo.visibility = View.VISIBLE
            val gravedad = when (posicionRelojYCodigo) {
                PosicionInfo.ABAJO_IZQUIERDA -> Gravity.BOTTOM or Gravity.LEFT
                PosicionInfo.ABAJO_DERECHA -> Gravity.BOTTOM or Gravity.RIGHT
                PosicionInfo.ARRIBA_IZQUIERDA -> Gravity.TOP or Gravity.LEFT
                PosicionInfo.ARRIBA_DERECHA -> Gravity.TOP or Gravity.RIGHT
                else -> Gravity.BOTTOM or Gravity.LEFT
            }
            val params = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                gravedad
            ).apply {
                setMargins(48, 36, 48, 36)
            }
            panelInfo.layoutParams = params
        }
    }
    private fun reconstruirListaReproduccion(mantenerActual: Boolean = false) {
        listaMultimedia.clear()
        listaMultimedia.addAll(listaOriginal)
        if (modoAleatorio && listaMultimedia.size > 1) {
            listaMultimedia.shuffle()
        }
        if (mantenerActual && elementoEnPantalla != null) {
            val pos = listaMultimedia.indexOfFirst { it.id == elementoEnPantalla?.id }
            indiceActual = if (pos >= 0) (pos + 1) % listaMultimedia.size else 0
        }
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

    private fun actualizarTextoEstado() {
        val aviso = if (cacheLlena) " • ⚠️ Caché llena" else ""
        textoEstado.text = "Código TV: $codigoEstaTV • ${listaMultimedia.size} recuerdos$aviso"
    }

    private fun cargarListaOffline() {
        val jsonGuardado = getSharedPreferences("MarcoCachePrefs", Context.MODE_PRIVATE).getString("lista_json", null) ?: return
        procesarJsonRecuerdos(jsonGuardado, false)
    }

    private fun descargarArchivosFaltantes(lista: List<ElementoMarco>) {
        thread {
            var espacioUsado = carpetaCache.listFiles()?.sumOf { it.length() } ?: 0L
            for (item in lista) {
                val nombre = item.url.substringAfterLast("/")
                val destino = File(carpetaCache, nombre)
                if (!destino.exists() || destino.length() <= 1024) {
                    if (espacioUsado >= limiteCacheBytes) {
                        cacheLlena = true
                        runOnUiThread { actualizarTextoEstado() }
                        break
                    }
                    try {
                        URL(item.url).openStream().use { input ->
                            destino.outputStream().use { output -> input.copyTo(output) }
                        }
                        espacioUsado += destino.length()
                    } catch (_: Exception) {
                        destino.delete()
                    }
                }
            }
        }
    }

    private fun procesarJsonRecuerdos(jsonStr: String, guardarEnDisco: Boolean) {
        try {
            val jsonArray = JSONArray(jsonStr)
            val nuevos = mutableListOf<ElementoMarco>()
            for (i in 0 until jsonArray.length()) {
                val obj = jsonArray.getJSONObject(i)
                nuevos.add(ElementoMarco(obj.optLong("id", i.toLong()), obj.getString("url"), obj.optBoolean("es_video", false), obj.optString("mensaje", "")))
            }
            if (guardarEnDisco) {
                getSharedPreferences("MarcoCachePrefs", Context.MODE_PRIVATE).edit().putString("lista_json", jsonStr).apply()
                descargarArchivosFaltantes(nuevos)
            }
            runOnUiThread {
                val estabaVacia = listaOriginal.isEmpty()
                val nadaEnPantalla = visorFoto.drawable == null && visorVideo.visibility != View.VISIBLE
                if (nuevos.size != listaOriginal.size || nadaEnPantalla) {
                    listaOriginal.clear()
                    listaOriginal.addAll(nuevos)
                    reconstruirListaReproduccion(mantenerActual = false)
                    actualizarTextoEstado()
                    if (listaMultimedia.isNotEmpty()) {
                        if (estabaVacia || nadaEnPantalla) {
                            indiceActual = 0
                        } else if (!modoAleatorio) {
                            indiceActual = listaMultimedia.size - 1
                        } else {
                            val nuevoReciente = nuevos.last()
                            val idxNuevo = listaMultimedia.indexOfFirst { it.id == nuevoReciente.id }
                            indiceActual = if (idxNuevo >= 0) idxNuevo else 0
                        }
                        mostrarSiguienteElemento()
                    }
                }
            }
        } catch (_: Exception) {}
    }

    private fun descargarListaDesdeSupabase() {
        thread {
            try {
                limpiarExpiradosEnSupabase()
                val endpoint = "$supabaseUrl/rest/v1/envios?codigo_tv=eq.$codigoEstaTV&order=created_at.asc"
                val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    setRequestProperty("apikey", supabaseKey)
                    setRequestProperty("Authorization", "Bearer $supabaseKey")
                    connectTimeout = 8000; readTimeout = 8000
                }
                if (conn.responseCode == 200) {
                    val respuesta = conn.inputStream.bufferedReader().use { it.readText() }
                    procesarJsonRecuerdos(respuesta, true)
                }
            } catch (_: Exception) {}
        }
    }

    private fun limpiarExpiradosEnSupabase() {
        try {
            val hace6MesesMs = System.currentTimeMillis() - (180L * 24 * 60 * 60 * 1000)
            val sdf = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", java.util.Locale.US).apply {
                timeZone = java.util.TimeZone.getTimeZone("UTC")
            }
            val fechaLimite = sdf.format(java.util.Date(hace6MesesMs))

            val urlViejos = "$supabaseUrl/rest/v1/envios?created_at=lt.$fechaLimite"
            val conn = (URL(urlViejos).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                setRequestProperty("apikey", supabaseKey)
                setRequestProperty("Authorization", "Bearer $supabaseKey")
            }
            if (conn.responseCode == 200) {
                val arr = JSONArray(conn.inputStream.bufferedReader().use { it.readText() })
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val id = obj.getLong("id")
                    val nombreArchivo = obj.getString("url").substringAfterLast("/")

                    (URL("$supabaseUrl/rest/v1/envios?id=eq.$id").openConnection() as HttpURLConnection).apply {
                        requestMethod = "DELETE"
                        setRequestProperty("apikey", supabaseKey)
                        setRequestProperty("Authorization", "Bearer $supabaseKey")
                    }.responseCode

                    (URL("$supabaseUrl/storage/v1/object/multimedia/$nombreArchivo").openConnection() as HttpURLConnection).apply {
                        requestMethod = "DELETE"
                        setRequestProperty("apikey", supabaseKey)
                        setRequestProperty("Authorization", "Bearer $supabaseKey")
                    }.responseCode
                }
            }
        } catch (_: Exception) {}
    }
    private fun confirmarBorrado(item: ElementoMarco) {
        handler.removeCallbacksAndMessages(null)
        reproductorVideo?.pause()

        AlertDialog.Builder(this)
            .setTitle("Eliminar recuerdo")
            .setMessage("¿Seguro que quieres borrar este elemento de la TV y de la nube?")
            .setPositiveButton("Sí, eliminar") { _, _ -> eliminarDeSupabase(item) }
            .setNegativeButton("Cancelar") { _, _ ->
                estaPausado = false
                if (item.esVideo) reproductorVideo?.play() else handler.postDelayed({ mostrarSiguienteElemento() }, tiempoPorFotoSegundos * 1000L)
            }
            .setOnCancelListener {
                estaPausado = false
                if (item.esVideo) reproductorVideo?.play() else handler.postDelayed({ mostrarSiguienteElemento() }, tiempoPorFotoSegundos * 1000L)
            }
            .show()
    }

    private fun eliminarDeSupabase(item: ElementoMarco) {
        Toast.makeText(this, "Eliminando...", Toast.LENGTH_SHORT).show()
        thread {
            try {
                val urlDb = "$supabaseUrl/rest/v1/envios?id=eq.${item.id}"
                (URL(urlDb).openConnection() as HttpURLConnection).apply {
                    requestMethod = "DELETE"
                    setRequestProperty("apikey", supabaseKey)
                    setRequestProperty("Authorization", "Bearer $supabaseKey")
                }.responseCode

                val nombreArchivo = item.url.substringAfterLast("/")
                val urlStorage = "$supabaseUrl/storage/v1/object/multimedia/$nombreArchivo"
                (URL(urlStorage).openConnection() as HttpURLConnection).apply {
                    requestMethod = "DELETE"
                    setRequestProperty("apikey", supabaseKey)
                    setRequestProperty("Authorization", "Bearer $supabaseKey")
                }.responseCode

                runOnUiThread {
                    File(carpetaCache, nombreArchivo).delete()
                    listaOriginal.removeAll { it.id == item.id }
                    listaMultimedia.removeAll { it.id == item.id }
                    actualizarTextoEstado()
                    Toast.makeText(this, "Recuerdo eliminado", Toast.LENGTH_SHORT).show()
                    if (listaMultimedia.isNotEmpty()) {
                        if (indiceActual > 0) indiceActual--
                        mostrarSiguienteElemento()
                    } else {
                        elementoEnPantalla = null
                        visorFoto.setImageDrawable(null)
                        visorVideo.visibility = View.GONE
                        textoMensaje.visibility = View.GONE
                    }
                }
            } catch (_: Exception) {
                runOnUiThread { Toast.makeText(this, "Error al eliminar", Toast.LENGTH_SHORT).show() }
            }
        }
    }

    private fun mostrarElementoAnterior() {
        if (listaMultimedia.isEmpty()) return
        val total = listaMultimedia.size
        indiceActual = ((indiceActual - 2) % total + total) % total
        mostrarSiguienteElemento()
    }

    private fun mostrarSiguienteElemento() {
        if (listaMultimedia.isEmpty()) return
        estaPausado = false
        handler.removeCallbacksAndMessages(null)
        if (indiceActual >= listaMultimedia.size) {
            if (modoAleatorio && listaMultimedia.size > 1) {
                listaMultimedia.shuffle()
            }
            indiceActual = 0
        }
        val item = listaMultimedia[indiceActual % listaMultimedia.size]
        elementoEnPantalla = item
        indiceActual = (indiceActual + 1) % listaMultimedia.size

        val archivoLocal = File(carpetaCache, item.url.substringAfterLast("/"))
        val tieneCopiaLocal = archivoLocal.exists() && archivoLocal.length() > 1024

        textoMensaje.text = item.mensaje
        textoMensaje.visibility = if (item.mensaje.isNotEmpty()) View.VISIBLE else View.GONE

        if (item.esVideo) {
            visorFoto.animate().cancel()
            visorFoto.visibility = View.GONE
            visorVideo.visibility = View.VISIBLE
            val mediaItem = if (tieneCopiaLocal) MediaItem.fromUri(Uri.fromFile(archivoLocal)) else MediaItem.fromUri(item.url)
            reproductorVideo?.apply {
                volume = if (silenciarVideos) 0f else 1f
                setMediaItem(mediaItem)
                prepare()
                play()
            }
        } else {
            reproductorVideo?.stop()
            visorVideo.visibility = View.GONE
            visorFoto.visibility = View.VISIBLE
            visorFoto.animate().cancel()
            visorFoto.scaleX = 1f; visorFoto.scaleY = 1f
            if (tieneCopiaLocal) {
                visorFoto.load(archivoLocal) {
                    size(1920, 1080)
                    crossfade(duracionDesvanecimientoMs)
                }
            } else {
                visorFoto.load(item.url) {
                    size(1920, 1080)
                    crossfade(duracionDesvanecimientoMs)
                }
            }
            if (activarZoomSuave) {
                visorFoto.animate().scaleX(escalaZoomMaximo).scaleY(escalaZoomMaximo)
                    .setDuration(tiempoPorFotoSegundos * 1000L).start()
            }
            handler.postDelayed({ mostrarSiguienteElemento() }, tiempoPorFotoSegundos * 1000L)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        handler.removeCallbacksAndMessages(null)
        handlerSync.removeCallbacksAndMessages(null)
        reproductorVideo?.release()
    }
}
