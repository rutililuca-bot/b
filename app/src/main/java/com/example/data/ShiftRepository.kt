package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.engine.AppThemeMode
import com.example.engine.Operator
import com.example.engine.ShiftCode
import com.example.engine.ShiftEngine
import com.example.engine.ShiftOverride
import com.example.engine.ShiftScheduleConfig
import com.example.engine.SwapRequest
import com.example.engine.SwapRequestStatus
import com.example.engine.SwapRequestType
import com.example.engine.UtcDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.shiftDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "turni_h24_store"
)

class ShiftRepository(private val context: Context) {

    private val configJsonKey = stringPreferencesKey("schedule_config_json")
    private val olimpicoDarkMigratedKey = booleanPreferencesKey("olimpico_dark_default_migrated_v1")
    private val multiJollyMigratedKey = booleanPreferencesKey("multi_jolly_default_migrated_v1")

    val configFlow: Flow<ShiftScheduleConfig> = context.shiftDataStore.data.map { prefs ->
        val raw = prefs[configJsonKey]
        if (raw.isNullOrBlank()) {
            ShiftEngine.defaultConfig()
        } else {
            ShiftJsonCodec.decode(raw).getOrElse { ShiftEngine.defaultConfig() }
        }
    }

    suspend fun hasAppliedOlimpicoDarkDefault(): Boolean {
        return context.shiftDataStore.data.map { prefs ->
            prefs[olimpicoDarkMigratedKey] ?: false
        }.firstOrNull() ?: false
    }

    suspend fun markOlimpicoDarkDefaultApplied() {
        context.shiftDataStore.edit { prefs ->
            prefs[olimpicoDarkMigratedKey] = true
        }
    }

    suspend fun hasAppliedMultiJollyDefault(): Boolean {
        return context.shiftDataStore.data.map { prefs ->
            prefs[multiJollyMigratedKey] ?: false
        }.firstOrNull() ?: false
    }

    suspend fun markMultiJollyDefaultApplied() {
        context.shiftDataStore.edit { prefs ->
            prefs[multiJollyMigratedKey] = true
        }
    }

    suspend fun saveConfig(config: ShiftScheduleConfig) {
        val encoded = ShiftJsonCodec.encode(config)
        context.shiftDataStore.edit { prefs ->
            prefs[configJsonKey] = encoded
        }
    }

    suspend fun resetToDefault(): ShiftScheduleConfig {
        val fresh = ShiftEngine.defaultConfig()
        saveConfig(fresh)
        return fresh
    }
}

object ShiftJsonCodec {

    private const val CURRENT_SCHEMA_VERSION = 2

    fun encode(config: ShiftScheduleConfig): String {
        val root = JSONObject().apply {
            put("schemaVersion", CURRENT_SCHEMA_VERSION)
            put("anchorISO", config.anchorISO)
            put("themeMode", config.themeMode.id)

            val opsArray = JSONArray()
            for (op in config.operators) {
                opsArray.put(
                    JSONObject().apply {
                        put("id", op.id)
                        put("name", op.name)
                        put("cycleOffset", ((op.cycleOffset % 8) + 8) % 8)
                        put("isJolly", op.isJolly)
                        put("enabled", op.enabled)
                    }
                )
            }
            put("operators", opsArray)

            val overridesArray = JSONArray()
            for (ov in config.overrides.sortedWith(compareBy({ it.dateISO }, { it.operatorId }))) {
                overridesArray.put(
                    JSONObject().apply {
                        put("dateISO", ov.dateISO)
                        put("operatorId", ov.operatorId)
                        put("code", ov.code.name)
                        if (!ov.note.isNullOrBlank()) put("note", ov.note)
                        if (!ov.swappedWithId.isNullOrBlank()) put("swappedWithId", ov.swappedWithId)
                        if (!ov.customStart.isNullOrBlank()) put("customStart", ov.customStart)
                        if (!ov.customEnd.isNullOrBlank()) put("customEnd", ov.customEnd)
                        if (ov.customHours != null) put("customHours", ov.customHours)
                    }
                )
            }
            put("overrides", overridesArray)

            val swapsArray = JSONArray()
            for (swap in config.swapRequests.sortedByDescending { it.createdAtEpochMs }) {
                swapsArray.put(
                    JSONObject().apply {
                        put("id", swap.id)
                        put("requesterId", swap.requesterId)
                        put("requesterName", swap.requesterName)
                        put("targetOperatorId", swap.targetOperatorId)
                        put("targetOperatorName", swap.targetOperatorName)
                        put("type", swap.type.name)
                        put("requesterDateISO", swap.requesterDateISO)
                        put("requesterShiftCode", swap.requesterShiftCode.name)
                        put("targetDateISO", swap.targetDateISO)
                        put("targetShiftCode", swap.targetShiftCode.name)
                        if (!swap.note.isNullOrBlank()) put("note", swap.note)
                        put("status", swap.status.name)
                        put("createdAtEpochMs", swap.createdAtEpochMs)
                    }
                )
            }
            put("swapRequests", swapsArray)
        }
        return root.toString(2)
    }

    fun decode(rawJson: String): Result<ShiftScheduleConfig> = runCatching {
        val root = JSONObject(rawJson)
        val anchorRaw = root.optString("anchorISO", root.optString("anchorDate", ""))
        val anchorDate = UtcDate.parseIso(anchorRaw)
            ?: throw IllegalArgumentException("Data di ancoraggio non valida: $anchorRaw")

        val themeMode = AppThemeMode.fromId(root.optString("themeMode", AppThemeMode.DARK.id))

        val opsArray = root.optJSONArray("operators")
            ?: throw IllegalArgumentException("Elenco operatori mancante nel file JSON.")

        val operators = mutableListOf<Operator>()
        val seenIds = mutableSetOf<String>()
        for (i in 0 until opsArray.length()) {
            val obj = opsArray.getJSONObject(i)
            val id = obj.optString("id", "").trim()
            val name = obj.optString("name", "").trim().ifEmpty { "Operatore ${i + 1}" }
            if (id.isEmpty() || !seenIds.add(id)) continue
            val rawOffset = if (obj.has("cycleOffset")) obj.optInt("cycleOffset", 0) else obj.optInt("offsetDays", 0)
            val offset = ((rawOffset % 8) + 8) % 8
            val isJolly = obj.optBoolean("isJolly", id.startsWith("jolly"))
            val enabled = obj.optBoolean("enabled", true)
            operators += Operator(
                id = id,
                name = name,
                cycleOffset = offset,
                isJolly = isJolly,
                enabled = enabled,
            )
        }

        if (operators.isEmpty()) {
            throw IllegalArgumentException("Nessun operatore valido trovato nel JSON.")
        }

        val overrides = mutableListOf<ShiftOverride>()
        val overridesArr = root.optJSONArray("overrides")
        if (overridesArr != null) {
            for (i in 0 until overridesArr.length()) {
                val obj = overridesArr.optJSONObject(i) ?: continue
                val dateISO = obj.optString("dateISO", "")
                val parsedDate = UtcDate.parseIso(dateISO) ?: continue
                val opId = obj.optString("operatorId", "").trim()
                if (opId !in seenIds) continue
                val shift = ShiftCode.fromCode(obj.optString("code", "")) ?: continue
                val note = obj.optString("note", "").takeIf { it.isNotBlank() }
                val swappedWithId = obj.optString("swappedWithId", "").takeIf { it.isNotBlank() }
                val customStart = obj.optString("customStart", "").takeIf { it.matches(Regex("^([01][0-9]|2[0-3]):[0-5][0-9]$")) }
                val customEnd = obj.optString("customEnd", "").takeIf { it.matches(Regex("^([01][0-9]|2[0-3]):[0-5][0-9]$")) }
                val customHours = if (obj.has("customHours")) obj.optInt("customHours", 0).takeIf { it in 1..24 } else null
                overrides.removeAll { it.dateISO == parsedDate.toIsoString() && it.operatorId == opId }
                overrides += ShiftOverride(
                    dateISO = parsedDate.toIsoString(),
                    operatorId = opId,
                    code = shift,
                    note = note,
                    swappedWithId = swappedWithId,
                    customStart = customStart,
                    customEnd = customEnd,
                    customHours = customHours,
                )
            }
        } else {
            // Backward compatibility with legacy map-based overrides
            val overridesObj = root.optJSONObject("overrides")
            if (overridesObj != null) {
                val keys = overridesObj.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    val parts = key.split("|")
                    if (parts.size != 2) continue
                    val opId = parts[0]
                    val date = UtcDate.parseIso(parts[1]) ?: continue
                    if (opId !in seenIds) continue
                    val shift = ShiftCode.fromCode(overridesObj.optString(key, "")) ?: continue
                    overrides += ShiftOverride(
                        dateISO = date.toIsoString(),
                        operatorId = opId,
                        code = shift,
                    )
                }
            }
        }

        val swapRequests = mutableListOf<SwapRequest>()
        val swapsArr = root.optJSONArray("swapRequests")
        if (swapsArr != null) {
            for (i in 0 until swapsArr.length()) {
                val obj = swapsArr.optJSONObject(i) ?: continue
                val id = obj.optString("id", "").trim().takeIf { it.isNotEmpty() } ?: continue
                val reqId = obj.optString("requesterId", "").trim()
                val tgtId = obj.optString("targetOperatorId", "").trim()
                if (reqId.isEmpty() || tgtId.isEmpty()) continue
                val reqDate = UtcDate.parseIso(obj.optString("requesterDateISO", "")) ?: continue
                val tgtDate = UtcDate.parseIso(obj.optString("targetDateISO", "")) ?: continue
                val reqCode = ShiftCode.fromCode(obj.optString("requesterShiftCode", "")) ?: continue
                val tgtCode = ShiftCode.fromCode(obj.optString("targetShiftCode", "")) ?: continue
                swapRequests += SwapRequest(
                    id = id,
                    requesterId = reqId,
                    requesterName = obj.optString("requesterName", reqId),
                    targetOperatorId = tgtId,
                    targetOperatorName = obj.optString("targetOperatorName", tgtId),
                    type = SwapRequestType.fromRaw(obj.optString("type", "")),
                    requesterDateISO = reqDate.toIsoString(),
                    requesterShiftCode = reqCode,
                    targetDateISO = tgtDate.toIsoString(),
                    targetShiftCode = tgtCode,
                    note = obj.optString("note", "").takeIf { it.isNotBlank() },
                    status = SwapRequestStatus.fromRaw(obj.optString("status", "")),
                    createdAtEpochMs = obj.optLong("createdAtEpochMs", 0L),
                )
            }
        }

        ShiftScheduleConfig(
            anchorISO = anchorDate.toIsoString(),
            operators = operators,
            overrides = overrides,
            themeMode = themeMode,
            swapRequests = swapRequests,
        )
    }
}
