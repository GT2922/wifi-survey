package com.pepperwood.sitesurvey.domain.registry

import com.pepperwood.sitesurvey.domain.wifi.isBssid
import org.json.JSONArray
import org.json.JSONObject

data class ApRegistryDocument(
    val ssids: List<String>,
    val bandRule: String,
    val frameNote: String,
    val fieldNotes: String,
    val accessPoints: List<SeededAp>,
)

data class SeededAp(
    val name: String,
    val model: String,
    val bssids: List<String>,
    val aliasBssids: List<String>,
    val zM: Double,
    val xM: Double?,
    val yM: Double?,
    val imageX: Double?,
    val imageY: Double?,
    val lat: Double?,
    val lon: Double?,
    val mount: String,
    val positionConfirmed: Boolean,
    val xyApproximate: Boolean,
    val notes: String,
    val active: Boolean,
    val sortOrder: Int,
)

data class ApDraft(
    val id: Long,
    val name: String,
    val model: String,
    val bssid1: String,
    val bssid2: String,
    val bssid3: String,
    val aliasBssids: String,
    val zM: String,
    val xM: String,
    val yM: String,
    val mount: String,
    val positionConfirmed: Boolean,
    val xyApproximate: Boolean,
    val notes: String,
    val active: Boolean,
    val sortOrder: Int,
)

data class ApWrite(
    val id: Long,
    val name: String,
    val model: String,
    val bssid1: String?,
    val bssid2: String?,
    val bssid3: String?,
    val aliasBssids: List<String>,
    val zM: Double,
    val xM: Double?,
    val yM: Double?,
    val mount: String,
    val positionConfirmed: Boolean,
    val xyApproximate: Boolean,
    val notes: String,
    val active: Boolean,
    val sortOrder: Int,
)

object ApRegistryParser {
    fun parse(json: String): ApRegistryDocument {
        val root = JSONObject(json)
        val frame = root.optJSONObject("coordinate_frame")
        val aps = root.getJSONArray("access_points").objects().map { parseAp(it) }
        if (aps.isEmpty()) error("AP registry is empty")
        val names = aps.map { it.name }
        if (names.size != names.toSet().size) error("Duplicate AP names in registry")
        val bssids = aps.flatMap { it.bssids + it.aliasBssids }
        if (bssids.size != bssids.toSet().size) error("Duplicate BSSIDs in registry")
        return ApRegistryDocument(
            ssids = root.getJSONArray("ssids").strings(),
            bandRule = root.optString("band_rule"),
            frameNote = frame?.optString("note").orEmpty(),
            fieldNotes = root.optString("field_notes"),
            accessPoints = aps,
        )
    }

    private fun parseAp(obj: JSONObject): SeededAp {
        val name = obj.getString("name").trim()
        if (name.isEmpty()) error("AP name is blank")
        val bssids = obj.getJSONArray("bssids").strings().map { it.trim().lowercase() }.filter { it.isNotEmpty() }
        val aliases = if (obj.has("alias_bssids") && !obj.isNull("alias_bssids")) {
            obj.getJSONArray("alias_bssids").strings().map { it.trim().lowercase() }.filter { it.isNotEmpty() }
        } else {
            emptyList()
        }
        if (bssids.isEmpty()) error("$name needs at least one BSSID")
        (bssids + aliases).forEach { bssid ->
            if (!isBssid(bssid)) error("$name has an invalid BSSID: $bssid")
        }
        if ((bssids + aliases).size != (bssids + aliases).toSet().size) {
            error("$name lists the same BSSID as a radio and an alias")
        }
        if (!obj.has("z_m") || obj.isNull("z_m")) error("$name is missing z_m")
        val z = obj.getDouble("z_m")
        if (!z.isFinite() || z < 0.0 || z > 30.0) error("$name z_m is out of range")
        val mount = obj.getString("mount").trim().lowercase()
        if (mount.isEmpty()) error("$name is missing a mount")
        return SeededAp(
            name = name,
            model = obj.getString("model").trim(),
            bssids = bssids,
            aliasBssids = aliases,
            zM = z,
            xM = obj.optionalDouble("x_m"),
            yM = obj.optionalDouble("y_m"),
            imageX = obj.optionalDouble("image_x"),
            imageY = obj.optionalDouble("image_y"),
            lat = obj.optionalDouble("lat"),
            lon = obj.optionalDouble("lon"),
            mount = mount,
            positionConfirmed = obj.getBoolean("position_confirmed"),
            xyApproximate = if (obj.has("xy_approximate")) obj.getBoolean("xy_approximate") else true,
            notes = obj.optString("notes"),
            active = if (obj.has("active")) obj.getBoolean("active") else true,
            sortOrder = obj.getInt("sort_order"),
        )
    }
}

fun validateApDraft(draft: ApDraft, otherBssids: Set<String>): List<String> {
    val errors = mutableListOf<String>()
    if (draft.name.isBlank()) errors += "Name is required."
    if (draft.model.isBlank()) errors += "Model is required."
    val radios = listOf(draft.bssid1, draft.bssid2, draft.bssid3)
        .map { it.trim().lowercase() }
        .filter { it.isNotEmpty() }
    val aliases = draft.aliasBssids.split(',', ' ', '\n')
        .map { it.trim().lowercase() }
        .filter { it.isNotEmpty() }
    val bssids = radios + aliases
    if (radios.isEmpty()) errors += "Enter at least one BSSID."
    if (bssids.size != bssids.toSet().size) errors += "The same BSSID is listed twice."
    bssids.forEach { bssid ->
        if (!isBssid(bssid)) errors += "$bssid is not a BSSID."
        if (bssid in otherBssids) errors += "$bssid is already on another AP."
    }
    val z = draft.zM.trim().toDoubleOrNull()
    if (z == null || !z.isFinite() || z < 0.0 || z > 30.0) {
        errors += "Height must be between 0 and 30 metres."
    }
    checkAxis("x", draft.xM, errors)
    checkAxis("y", draft.yM, errors)
    if (draft.mount.isBlank()) errors += "Mount is required."
    return errors
}

fun ApDraft.toWriteOrNull(): ApWrite? {
    val structural = validateApDraft(this, emptySet())
    if (structural.isNotEmpty()) return null
    val bssids = listOf(bssid1, bssid2, bssid3).map { it.trim().lowercase() }.filter { it.isNotEmpty() }
    val aliases = aliasBssids.split(',', ' ', '\n').map { it.trim().lowercase() }.filter { it.isNotEmpty() }
    return ApWrite(
        id = id,
        name = name.trim(),
        model = model.trim(),
        bssid1 = bssids.getOrNull(0),
        bssid2 = bssids.getOrNull(1),
        bssid3 = bssids.getOrNull(2),
        aliasBssids = aliases,
        zM = zM.trim().toDouble(),
        xM = xM.trim().toDoubleOrNull(),
        yM = yM.trim().toDoubleOrNull(),
        mount = mount.trim().lowercase(),
        positionConfirmed = positionConfirmed,
        xyApproximate = xyApproximate,
        notes = notes.trim(),
        active = active,
        sortOrder = sortOrder,
    )
}

private fun checkAxis(axis: String, raw: String, errors: MutableList<String>) {
    if (raw.isBlank()) return
    val value = raw.trim().toDoubleOrNull()
    if (value == null || !value.isFinite() || value !in -5000.0..5000.0) {
        errors += "$axis must be a finite number of metres."
    }
}

private fun JSONArray.objects(): List<JSONObject> = buildList {
    for (i in 0 until length()) add(getJSONObject(i))
}

private fun JSONArray.strings(): List<String> = buildList {
    for (i in 0 until length()) add(getString(i))
}

private fun JSONObject.optionalDouble(key: String): Double? {
    if (!has(key) || isNull(key)) return null
    return getDouble(key)
}
