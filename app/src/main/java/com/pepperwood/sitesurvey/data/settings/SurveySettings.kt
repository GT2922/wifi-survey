package com.pepperwood.sitesurvey.data.settings

import android.content.Context
import com.pepperwood.sitesurvey.domain.position.RttCalibration
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class SurveyPreferences(
    val phoneHeightM: Double,
    val wheelchair: Boolean,
    val handsFree: Boolean,
    val handsFreeSeconds: Int,
)

class SurveySettings(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(read())
    val state: StateFlow<SurveyPreferences> = _state.asStateFlow()

    val phoneHeightM: Double get() = _state.value.phoneHeightM
    val wheelchair: Boolean get() = _state.value.wheelchair
    val handsFree: Boolean get() = _state.value.handsFree
    val handsFreeSeconds: Int get() = _state.value.handsFreeSeconds

    fun setPhoneHeight(metres: Double) {
        val clamped = metres.coerceIn(0.3, 2.0)
        prefs.edit().putFloat(KEY_HEIGHT, clamped.toFloat()).apply()
        _state.value = _state.value.copy(phoneHeightM = clamped)
    }

    fun setWheelchair(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_WHEELCHAIR, enabled).apply()
        _state.value = _state.value.copy(wheelchair = enabled)
    }

    fun setHandsFree(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_HANDS_FREE, enabled).apply()
        _state.value = _state.value.copy(handsFree = enabled)
    }

    fun setHandsFreeSeconds(seconds: Int) {
        val clamped = seconds.coerceIn(3, 30)
        prefs.edit().putInt(KEY_SECONDS, clamped).apply()
        _state.value = _state.value.copy(handsFreeSeconds = clamped)
    }

    private fun read(): SurveyPreferences = SurveyPreferences(
        phoneHeightM = prefs.getFloat(KEY_HEIGHT, RttCalibration.DEFAULT_PHONE_HEIGHT_M.toFloat()).toDouble(),
        wheelchair = prefs.getBoolean(KEY_WHEELCHAIR, true),
        handsFree = prefs.getBoolean(KEY_HANDS_FREE, true),
        handsFreeSeconds = prefs.getInt(KEY_SECONDS, 10),
    )

    private companion object {
        const val FILE = "survey_settings"
        const val KEY_HEIGHT = "phone_height_m"
        const val KEY_WHEELCHAIR = "wheelchair"
        const val KEY_HANDS_FREE = "hands_free"
        const val KEY_SECONDS = "hands_free_seconds"
    }
}
