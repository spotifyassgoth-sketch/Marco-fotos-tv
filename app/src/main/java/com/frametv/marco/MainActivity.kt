package com.frametv.marco

import android.content.Context
import android.content.Intent
import android.graphics.Color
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
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import android.net.Uri
import java.io.File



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
    private var elementoEnPantalla: ElementoMarco? = null
    private var limiteCacheBytes = 300L * 1024 * 1024
    private var cacheLlena = false
    private lateinit var carpetaCache: File
    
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
        cargarPreferencias()
        carpetaCache = File(filesDir, "cache_recuerdos").apply { if (!exists()) mkdirs() }
        cargarListaOffline()


        val contenedor = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }

        visorFoto = ImageView(this).apply {
            layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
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
            layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
        }
        contenedor.addView(visorVideo)

        panelInfo = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 32, 48, 48)
            setBackgroundColor(Color.parseColor("#66000000"))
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

        setContentView(contenedor)
        aplicarAjustesVisuales()
        iniciarSincronizacionNube()
        }
            override fun onResume() {
        super.onResume()
        cargarPreferencias()
        aplicarAjustesVisuales()
    }

        override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        when (keyCode) {
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_MENU -> {
                startActivity(Intent(this, SettingsActivity::class.java))
                return true
            }
            KeyEvent.KEYCODE_DPAD_UP -> {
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
        tiempoPorFotoSegundos = p.getInt(MainSettingsFragment.KEY_TIEMPO, 8)
        activarZoomSuave = p.getBoolean(MainSettingsFragment.KEY_ZOOM, true)
        silenciarVideos = p.getBoolean(MainSettingsFragment.KEY_SILENCIO, false)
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
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        cargarPreferencias()
        carpetaCache = File(filesDir, "cache_recuerdos").apply { if (!exists()) mkdirs() }

        val contenedor = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }

        visorFoto = ImageView(this).apply {
            layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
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
            layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
        }
        contenedor.addView(visorVideo)

        panelInfo = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 32, 48, 48)
            setBackgroundColor(Color.parseColor("#66000000"))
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

        setContentView(contenedor)
        aplicarAjustesVisuales()
        cargarListaOffline()
        iniciarSincronizacionNube()
    }

    override fun onResume() {
        super.onResume()
        cargarPreferencias()
        aplicarAjustesVisuales()
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        when (keyCode) {
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_MENU -> {
                startActivity(Intent(this, SettingsActivity::class.java))
                return true
            }
            KeyEvent.KEYCODE_DPAD_UP -> {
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
        tiempoPorFotoSegundos = p.getInt(MainSettingsFragment.KEY_TIEMPO, 8)
        activarZoomSuave = p.getBoolean(MainSettingsFragment.KEY_ZOOM, true)
        silenciarVideos = p.getBoolean(MainSettingsFragment.KEY_SILENCIO, false)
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
                PosicionInfo.ABAJO_IZQUIERDA -> Gravity.BOTTOM or Gravity.START
                PosicionInfo.ABAJO_DERECHA -> Gravity.BOTTOM or Gravity.END
                PosicionInfo.ARRIBA_IZQUIERDA -> Gravity.TOP or Gravity.START
                PosicionInfo.ARRIBA_DERECHA -> Gravity.TOP or Gravity.END
                else -> Gravity.BOTTOM or Gravity.START
            }
            panelInfo.layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, gravedad
            )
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
    if (listaMultimedia.isNotEmpty()) {
        mostrarSiguienteElemento()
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
            val estabaVacia = listaMultimedia.isEmpty()
            val nadaEnPantalla = visorFoto.drawable == null && visorVideo.visibility != View.VISIBLE
            if (nuevos.size != listaMultimedia.size || nadaEnPantalla) {
                listaMultimedia.clear(); listaMultimedia.addAll(nuevos)
                actualizarTextoEstado()
                if (listaMultimedia.isNotEmpty()) {
                    indiceActual = if (estabaVacia || nadaEnPantalla) 0 else listaMultimedia.size - 1
                    mostrarSiguienteElemento()
                }
            }
        }
        } catch (_: Exception) {}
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
                    val respuesta = conn.inputStream.bufferedReader().use { it.readText() }
                    procesarJsonRecuerdos(respuesta, true)
                }
            } catch (_: Exception) {}
        }
    }

    private fun descargarArchivosFaltantes(lista: List<ElementoMarco>) {
        thread {
            var espacioUsado = carpetaCache.listFiles()?.sumOf { it.length() } ?: 0L
            var huboLimite = false

            for (item in lista) {
                val archivo = File(carpetaCache, item.url.substringAfterLast("/"))
                if (!archivo.exists()) {
                    if (espacioUsado >= limiteCacheBytes) {
                        huboLimite = true
                        continue
                    }
                    try {
                        URL(item.url).openStream().use { input ->
                            archivo.outputStream().use { output -> input.copyTo(output) }
                        }
                        espacioUsado += archivo.length()
                        if (espacioUsado > limiteCacheBytes) huboLimite = true
                    } catch (_: Exception) {
                        archivo.delete()
                    }
                }
            }
            cacheLlena = huboLimite
            runOnUiThread { actualizarTextoEstado() }
        }
    }

    private fun confirmarBorrado(item: ElementoMarco) {
        handler.removeCallbacksAndMessages(null)
        reproductorVideo?.pause()

        AlertDialog.Builder(this)
            .setTitle("Eliminar recuerdo")
            .setMessage("¿Seguro que quieres borrar este elemento de la TV y de la nube?")
            .setPositiveButton("Sí, eliminar") { _, _ -> eliminarDeSupabase(item) }
            .setNegativeButton("Cancelar") { _, _ ->
                if (item.esVideo) reproductorVideo?.play() else mostrarSiguienteElemento()
            }
            .setOnCancelListener {
                if (item.esVideo) reproductorVideo?.play() else mostrarSiguienteElemento()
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
                }.respo    private fun cargarListaOffline() {
        val jsonGuardado = getSharedPreferences("MarcoCachePrefs", Context.MODE_PRIVATE).getString("lista_json", null) ?: return
        procesarJsonRecuerdos(jsonGuardado, false)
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
                val estabaVacia = listaMultimedia.isEmpty()
                val nadaEnPantalla = visorFoto.drawable == null && visorVideo.visibility != View.VISIBLE
                if (nuevos.size != listaMultimedia.size || nadaEnPantalla) {
                    listaMultimedia.clear(); listaMultimedia.addAll(nuevos)
                    actualizarTextoEstado()
                    if (listaMultimedia.isNotEmpty()) {
                        indiceActual = if (estabaVacia || nadaEnPantalla) 0 else listaMultimedia.size - 1
                        mostrarSiguienteElemento()
                    }
                }
            }
        } catch (_: Exception) {}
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
                    val respuesta = conn.inputStream.bufferedReader().use { it.readText() }
                    procesarJsonRecuerdos(respuesta, true)
                }
            } catch (_: Exception) {}
        }
    }

    private fun descargarArchivosFaltantes(lista: List<ElementoMarco>) {
        thread {
            var espacioUsado = carpetaCache.listFiles()?.sumOf { it.length() } ?: 0L
            var huboLimite = false

            for (item in lista) {
                val archivo = File(carpetaCache, item.url.substringAfterLast("/"))
                if (!archivo.exists() || archivo.length() <= 1024) {
                    if (espacioUsado >= limiteCacheBytes) {
                        huboLimite = true
                        continue
                    }
                    try {
                        URL(item.url).openStream().use { input ->
                            archivo.outputStream().use { output -> input.copyTo(output) }
                        }
                        espacioUsado += archivo.length()
                        if (espacioUsado > limiteCacheBytes) huboLimite = true
                    } catch (_: Exception) {
                        archivo.delete()
                    }
                }
            }
            cacheLlena = huboLimite
            runOnUiThread { actualizarTextoEstado() }
        }
    }

    private fun confirmarBorrado(item: ElementoMarco) {
        handler.removeCallbacksAndMessages(null)
        reproductorVideo?.pause()

        AlertDialog.Builder(this)
            .setTitle("Eliminar recuerdo")
            .setMessage("¿Seguro que quieres borrar este elemento de la TV y de la nube?")
            .setPositiveButton("Sí, eliminar") { _, _ -> eliminarDeSupabase(item) }
            .setNegativeButton("Cancelar") { _, _ ->
                if (item.esVideo) reproductorVideo?.play() else mostrarSiguienteElemento()
            }
            .setOnCancelListener {
                if (item.esVideo) reproductorVideo?.play() else mostrarSiguienteElemento()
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

    private fun mostrarSiguienteElemento() {
        if (listaMultimedia.isEmpty()) return
        handler.removeCallbacksAndMessages(null)
        if (indiceActual >= listaMultimedia.size) indiceActual = 0
        val item = listaMultimedia[indiceActual]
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
                visorFoto.load(archivoLocal) { crossfade(duracionDesvanecimientoMs) }
            } else {
                visorFoto.load(item.url) { crossfade(duracionDesvanecimientoMs) }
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

