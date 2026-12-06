package com.frametv.marco

import android.app.AlertDialog
import android.content.Context
import android.os.Bundle
import android.widget.EditText
import androidx.fragment.app.FragmentActivity
import androidx.leanback.app.GuidedStepSupportFragment
import androidx.leanback.widget.GuidanceStylist
import androidx.leanback.widget.GuidedAction

class SettingsActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) {
            GuidedStepSupportFragment.addAsRoot(this, MainSettingsFragment(), android.R.id.content)
        }
    }
}

class MainSettingsFragment : GuidedStepSupportFragment() {

    companion object {
        const val PREFS_NAME = "MarcoTvPrefs"
        const val KEY_TIEMPO = "tiempo_foto"
        const val KEY_ZOOM = "zoom_suave"
        const val KEY_AJUSTE = "modo_ajuste"
        const val KEY_POSICION = "posicion_reloj"
        const val KEY_SILENCIO = "silenciar_video"
        const val KEY_CACHE_MB = "limite_cache_mb"
        const val KEY_ALEATORIO = "modo_aleatorio"
        const val KEY_CODIGO_TV = "codigo_unico_tv"

        private const val ID_TIEMPO = 1L
        private const val ID_ZOOM = 2L
        private const val ID_AJUSTE = 3L
        private const val ID_POSICION = 4L
        private const val ID_SILENCIO = 5L
        private const val ID_CERRAR = 6L
        private const val ID_CACHE = 7L
        private const val ID_PROTECTOR = 8L
        private const val ID_ALEATORIO = 9L
        private const val ID_CODIGO_TV = 10L
        private const val ID_GUIA_ADB = 11L
    }

    private val tiempos = listOf(5, 8, 15, 30, 60)
    private val limitesCache = listOf(300, 500, 1024, 2048)
    private val ajustes = listOf("AJUSTAR_COMPLETA", "LLENAR_PANTALLA", "ESTIRAR_ANCHO")
    private val nombresAjuste = listOf("Ajustar completa", "Llenar pantalla", "Estirar ancho")
    private val posiciones = listOf("ABAJO_IZQUIERDA", "ABAJO_DERECHA", "ARRIBA_IZQUIERDA", "ARRIBA_DERECHA", "OCULTO")
    private val nombresPosicion = listOf("Abajo izquierda", "Abajo derecha", "Arriba izquierda", "Arriba derecha", "Oculto")

    override fun onCreateGuidance(savedInstanceState: Bundle?): GuidanceStylist.Guidance {
        return GuidanceStylist.Guidance("Ajustes del Marco", "Usa flechas y OK para cambiar", "Marco Fotos TV v4.5", null)
    }

    override fun onCreateActions(actions: MutableList<GuidedAction>, savedInstanceState: Bundle?) {
        val p = requireContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val cod = p.getString(KEY_CODIGO_TV, "482-910") ?: "482-910"
        val t = p.getInt(KEY_TIEMPO, 8)
        val z = p.getBoolean(KEY_ZOOM, true)
        val a = p.getString(KEY_AJUSTE, "AJUSTAR_COMPLETA")
        val pos = p.getString(KEY_POSICION, "ABAJO_IZQUIERDA")
        val sil = p.getBoolean(KEY_SILENCIO, false)
        val aleat = p.getBoolean(KEY_ALEATORIO, false)
        val mb = p.getInt(KEY_CACHE_MB, 300)

        actions.add(crearAccion(ID_CODIGO_TV, "Código de esta TV", "$cod (OK para cambiar)"))
        actions.add(crearAccion(ID_TIEMPO, "Tiempo por foto", "$t segundos"))
        actions.add(crearAccion(ID_ALEATORIO, "Orden de reproducción", if (aleat) "Aleatorio" else "Cronológico"))
        actions.add(crearAccion(ID_ZOOM, "Zoom suave en fotos", if (z) "Activado" else "Desactivado"))
        actions.add(crearAccion(ID_AJUSTE, "Modo de ajuste", nombresAjuste[ajustes.indexOf(a).coerceAtLeast(0)]))
        actions.add(crearAccion(ID_POSICION, "Posición reloj y código", nombresPosicion[posiciones.indexOf(pos).coerceAtLeast(0)]))
        actions.add(crearAccion(ID_SILENCIO, "Audio de videos", if (sil) "Silenciado" else "Con sonido"))
        actions.add(crearAccion(ID_CACHE, "Límite caché offline", "$mb MB"))
        actions.add(crearAccion(ID_PROTECTOR, "Protector de pantalla TV", "Activar Marco Fotos en Android TV"))
        actions.add(crearAccion(ID_GUIA_ADB, "Guía: Salvapantallas y ADB", "Ver comandos para Android TV y Fire TV"))
        actions.add(crearAccion(ID_CERRAR, "Guardar y volver", "Regresar a las fotos"))
    }

    private fun crearAccion(id: Long, titulo: String, desc: String): GuidedAction {
        return GuidedAction.Builder(requireContext()).id(id).title(titulo).description(desc).build()
    }

    override fun onGuidedActionClicked(action: GuidedAction) {
        val p = requireContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val ed = p.edit()

        when (action.id) {
            ID_CODIGO_TV -> {
                val input = EditText(requireContext()).apply {
                    setText(p.getString(KEY_CODIGO_TV, ""))
                    hint = "Ej. 482-910"
                }
                AlertDialog.Builder(requireContext())
                    .setTitle("Código de esta pantalla")
                    .setMessage("Escribe un código único para esta TV o genera uno nuevo:")
                    .setView(input)
                    .setPositiveButton("Guardar") { _, _ ->
                        val nuevo = input.text.toString().trim()
                        if (nuevo.isNotEmpty()) {
                            ed.putString(KEY_CODIGO_TV, nuevo).apply()
                            action.description = "$nuevo (OK para cambiar)"
                            notifyActionChanged(findActionPositionById(action.id))
                        }
                    }
                    .setNeutralButton("Generar nuevo") { _, _ ->
                        val p1 = (100..999).random()
                        val p2 = (100..999).random()
                        val generado = "$p1-$p2"
                        ed.putString(KEY_CODIGO_TV, generado).apply()
                        action.description = "$generado (OK para cambiar)"
                        notifyActionChanged(findActionPositionById(action.id))
                    }
                    .setNegativeButton("Cancelar", null)
                    .show()
                return
            }
            ID_TIEMPO -> {
                val sig = tiempos[(tiempos.indexOf(p.getInt(KEY_TIEMPO, 8)) + 1) % tiempos.size]
                ed.putInt(KEY_TIEMPO, sig).apply()
                action.description = "$sig segundos"
            }
            ID_ALEATORIO -> {
                val nuevo = !p.getBoolean(KEY_ALEATORIO, false)
                ed.putBoolean(KEY_ALEATORIO, nuevo).apply()
                action.description = if (nuevo) "Aleatorio" else "Cronológico"
            }
            ID_ZOOM -> {
                val nuevo = !p.getBoolean(KEY_ZOOM, true)
                ed.putBoolean(KEY_ZOOM, nuevo).apply()
                action.description = if (nuevo) "Activado" else "Desactivado"
            }
            ID_AJUSTE -> {
                val idx = (ajustes.indexOf(p.getString(KEY_AJUSTE, "AJUSTAR_COMPLETA")) + 1) % ajustes.size
                ed.putString(KEY_AJUSTE, ajustes[idx]).apply()
                action.description = nombresAjuste[idx]
            }
            ID_POSICION -> {
                val idx = (posiciones.indexOf(p.getString(KEY_POSICION, "ABAJO_IZQUIERDA")) + 1) % posiciones.size
                ed.putString(KEY_POSICION, posiciones[idx]).apply()
                action.description = nombresPosicion[idx]
            }
            ID_SILENCIO -> {
                val nuevo = !p.getBoolean(KEY_SILENCIO, false)
                ed.putBoolean(KEY_SILENCIO, nuevo).apply()
                action.description = if (nuevo) "Silenciado" else "Con sonido"
            }
            ID_CACHE -> {
                val actual = p.getInt(KEY_CACHE_MB, 300)
                val sig = limitesCache[(limitesCache.indexOf(actual) + 1) % limitesCache.size]
                ed.putInt(KEY_CACHE_MB, sig).apply()
                action.description = "$sig MB"
            }
            ID_PROTECTOR -> {
                try {
                    startActivity(android.content.Intent(android.provider.Settings.ACTION_DREAM_SETTINGS))
                } catch (_: Exception) {
                    startActivity(android.content.Intent(android.provider.Settings.ACTION_SETTINGS))
                }
                return
            }
            ID_GUIA_ADB -> {
                val instrucciones = """
                    1. Activa 'Depuración USB / ADB' en Opciones para desarrolladores de tu TV.
                    2. Conéctate por app ADB (ej. ADB TV o Bugjaeger) a la IP de tu TV.
                    3. Ejecuta los comandos sin escribir 'adb shell':

                    📺 ANDROID TV / GOOGLE TV:
                    settings put secure screensaver_enabled 1
                    settings put secure screensaver_components com.frametv.marco/.MarcoDreamService
                    settings put system screen_off_timeout 300000
                    settings put secure sleep_timeout 2147483647

                    🔥 AMAZON FIRE TV STICK:
                    settings put secure screensaver_enabled 1
                    settings put secure screensaver_components com.frametv.marco/.MarcoDreamService
                    settings put system screen_off_timeout 300000
                    settings put secure sleep_timeout 0

                    (300000 ms = 5 minutos de espera antes de iniciar el marco).
                """.trimIndent()

                AlertDialog.Builder(requireContext())
                    .setTitle("Configurar Salvapantallas")
                    .setMessage(instrucciones)
                    .setPositiveButton("Entendido", null)
                    .show()
                return
            }
            ID_CERRAR -> { activity?.finish(); return }
        }
        notifyActionChanged(findActionPositionById(action.id))
    }
}
