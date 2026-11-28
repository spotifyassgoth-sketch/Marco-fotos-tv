package com.frametv.marco

import android.content.Context
import android.os.Bundle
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
        const val KEY_AJUSTE = "ajuste_imagen"
        const val KEY_SILENCIO = "silenciar_video"
        const val KEY_RELOJ = "mostrar_reloj"

        private const val ID_TIEMPO = 1L
        private const val ID_AJUSTE = 2L
        private const val ID_SILENCIO = 3L
        private const val ID_RELOJ = 4L
        private const val ID_CERRAR = 5L
    }

    private val tiempos = listOf(5, 10, 20, 30, 60)

    override fun onCreateGuidance(savedInstanceState: Bundle?): GuidanceStylist.Guidance {
        return GuidanceStylist.Guidance(
            "Ajustes del Marco",
            "Usa las flechas y OK para cambiar",
            "Marco Fotos TV v3.0",
            null
        )
    }

    override fun onCreateActions(actions: MutableList<GuidedAction>, savedInstanceState: Bundle?) {
        val prefs = requireContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val tiempoActual = prefs.getInt(KEY_TIEMPO, 10)
        val llenarPantalla = prefs.getBoolean(KEY_AJUSTE, false)
        val silenciado = prefs.getBoolean(KEY_SILENCIO, false)
        val verReloj = prefs.getBoolean(KEY_RELOJ, true)

        actions.add(crearAccion(ID_TIEMPO, "Tiempo por foto", "$tiempoActual segundos"))
        actions.add(crearAccion(ID_AJUSTE, "Ajuste de imagen", if (llenarPantalla) "Llenar pantalla (Recortar)" else "Ajustar completa (Sin recortes)"))
        actions.add(crearAccion(ID_SILENCIO, "Audio de videos", if (silenciado) "Silenciado" else "Con sonido"))
        actions.add(crearAccion(ID_RELOJ, "Reloj y mensajes", if (verReloj) "Visible" else "Oculto"))
        actions.add(crearAccion(ID_CERRAR, "Guardar y volver", "Regresar a las fotos"))
    }
        private fun crearAccion(id: Long, titulo: String, desc: String): GuidedAction {
        return GuidedAction.Builder(requireContext())
            .id(id)
            .title(titulo)
            .description(desc)
            .build()
    }

    override fun onGuidedActionClicked(action: GuidedAction) {
        val prefs = requireContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val editor = prefs.edit()

        when (action.id) {
            ID_TIEMPO -> {
                val actual = prefs.getInt(KEY_TIEMPO, 10)
                val siguiente = tiempos[(tiempos.indexOf(actual) + 1) % tiempos.size]
                editor.putInt(KEY_TIEMPO, siguiente).apply()
                action.description = "$siguiente segundos"
                notifyActionChanged(findActionPositionById(ID_TIEMPO))
            }
            ID_AJUSTE -> {
                val nuevo = !prefs.getBoolean(KEY_AJUSTE, false)
                editor.putBoolean(KEY_AJUSTE, nuevo).apply()
                action.description = if (nuevo) "Llenar pantalla (Recortar)" else "Ajustar completa (Sin recortes)"
                notifyActionChanged(findActionPositionById(ID_AJUSTE))
            }
            ID_SILENCIO -> {
                val nuevo = !prefs.getBoolean(KEY_SILENCIO, false)
                editor.putBoolean(KEY_SILENCIO, nuevo).apply()
                action.description = if (nuevo) "Silenciado" else "Con sonido"
                notifyActionChanged(findActionPositionById(ID_SILENCIO))
            }
            ID_RELOJ -> {
                val nuevo = !prefs.getBoolean(KEY_RELOJ, true)
                editor.putBoolean(KEY_RELOJ, nuevo).apply()
                action.description = if (nuevo) "Visible" else "Oculto"
                notifyActionChanged(findActionPositionById(ID_RELOJ))
            }
            ID_CERRAR -> activity?.finish()
        }
    }
}
