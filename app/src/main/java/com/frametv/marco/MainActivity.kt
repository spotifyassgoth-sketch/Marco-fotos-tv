package com.frametv.marco

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.widget.ImageView
import android.widget.TextClock
import android.widget.TextView
import androidx.fragment.app.FragmentActivity
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import coil.load
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread

class MainActivity : FragmentActivity() {

    private val supabaseId = "jesarxuichbvhsbvjtkl"
    private val supabaseKey = "sb_publishable_8xBXU_ccHSARVhqAlSJqfA_4eQwbOE6"
    private val codigoTv = "482-910"

    private lateinit var imageView: ImageView
    private lateinit var playerView: PlayerView
    private lateinit var textMensaje: TextView
    private lateinit var textClock: TextClock
    private var player: ExoPlayer? = null

    data class Recuerdo(val url: String, val esVideo: Boolean, val mensaje: String)
    private var listaRecuerdos = mutableListOf<Recuerdo>()
    private var indiceActual = 0

    private val handler = Handler(Looper.getMainLooper())
    private var tiempoFotoMs = 10000L
    private var llenarPantalla = false
    private var silenciarVideo = false
    private var mostrarReloj = true
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContentView(R.layout.activity_main)

        imageView = findViewById(R.id.imageView)
        playerView = findViewById(R.id.playerView)
        textMensaje = findViewById(R.id.textMensaje)
        textClock = findViewById(R.id.textClock)

        player = ExoPlayer.Builder(this).build().also {
            playerView.player = it
            it.addListener(object : Player.Listener {
                override fun onPlaybackStateChanged(state: Int) {
                    if (state == Player.STATE_ENDED) siguienteRecuerdo()
                }
            })
        }

        cargarPreferencias()
        obtenerRecuerdosDeSupabase()
        iniciarSincronizacionPeriodica()
    }

    override fun onResume() {
        super.onResume()
        cargarPreferencias()
        aplicarAjustesVisuales()
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_DPAD_CENTER || keyCode == KeyEvent.KEYCODE_ENTER || keyCode == KeyEvent.KEYCODE_MENU) {
            startActivity(Intent(this, SettingsActivity::class.java))
            return true
        }
        return super.onKeyDown(keyCode, event)
    }
        private fun cargarPreferencias() {
        val prefs = getSharedPreferences(MainSettingsFragment.PREFS_NAME, Context.MODE_PRIVATE)
        tiempoFotoMs = prefs.getInt(MainSettingsFragment.KEY_TIEMPO, 10) * 1000L
        llenarPantalla = prefs.getBoolean(MainSettingsFragment.KEY_AJUSTE, false)
        silenciarVideo = prefs.getBoolean(MainSettingsFragment.KEY_SILENCIO, false)
        mostrarReloj = prefs.getBoolean(MainSettingsFragment.KEY_RELOJ, true)
    }

    private fun aplicarAjustesVisuales() {
        imageView.scaleType = if (llenarPantalla) ImageView.ScaleType.CENTER_CROP else ImageView.ScaleType.FIT_CENTER
        player?.volume = if (silenciarVideo) 0f else 1f
        val visibilidad = if (mostrarReloj) View.VISIBLE else View.GONE
        textClock.visibility = visibilidad
        if (textMensaje.text.isNotEmpty()) textMensaje.visibility = visibilidad
    }

    private fun mostrarRecuerdoActual() {
        handler.removeCallbacksAndMessages(null)
        if (listaRecuerdos.isEmpty()) return

        val item = listaRecuerdos[indiceActual % listaRecuerdos.size]
        textMensaje.text = item.mensaje
        textMensaje.visibility = if (mostrarReloj && item.mensaje.isNotEmpty()) View.VISIBLE else View.GONE

        if (item.esVideo) {
            imageView.visibility = View.GONE
            playerView.visibility = View.VISIBLE
            player?.apply {
                volume = if (silenciarVideo) 0f else 1f
                setMediaItem(MediaItem.fromUri(Uri.parse(item.url)))
                prepare()
                play()
            }
        } else {
            player?.stop()
            playerView.visibility = View.GONE
            imageView.visibility = View.VISIBLE
            imageView.scaleType = if (llenarPantalla) ImageView.ScaleType.CENTER_CROP else ImageView.ScaleType.FIT_CENTER
            imageView.load(item.url) { crossfade(800) }
            handler.postDelayed({ siguienteRecuerdo() }, tiempoFotoMs)
        }
    }

    private fun siguienteRecuerdo() {
        indiceActual++
        mostrarRecuerdoActual()
    }
        private fun iniciarSincronizacionPeriodica() {
        handler.postDelayed(object : Runnable {
            override fun run() {
                obtenerRecuerdosDeSupabase()
                handler.postDelayed(this, 30000L)
            }
        }, 30000L)
    }

    private fun obtenerRecuerdosDeSupabase() {
        thread {
            try {
                val baseUrl = "https://$supabaseId.supabase.co"
                val endpoint = "$baseUrl/rest/v1/envios?codigo_tv=eq.$codigoTv&order=created_at.desc"
                val conn = URL(endpoint).openConnection() as HttpURLConnection
                conn.setRequestProperty("apikey", supabaseKey)
                conn.setRequestProperty("Authorization", "Bearer $supabaseKey")

                if (conn.responseCode == 200) {
                    val json = JSONArray(conn.inputStream.bufferedReader().readText())
                    val nuevaLista = mutableListOf<Recuerdo>()
                    for (i in 0 until json.length()) {
                        val obj = json.getJSONObject(i)
                        nuevaLista.add(Recuerdo(obj.getString("url"), obj.getBoolean("es_video"), obj.optString("mensaje", "")))
                    }
                    runOnUiThread {
                        val estabaVacia = listaRecuerdos.isEmpty()
                        if (nuevaLista != listaRecuerdos) {
                            listaRecuerdos = nuevaLista
                            if (estabaVacia) mostrarRecuerdoActual()
                        }
                    }
                }
            } catch (e: Exception) { e.printStackTrace() }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        handler.removeCallbacksAndMessages(null)
        player?.release()
    }
}
