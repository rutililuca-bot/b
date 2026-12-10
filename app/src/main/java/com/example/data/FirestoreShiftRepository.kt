package com.example.data

import android.content.Context
import com.example.R
import com.example.engine.AppThemeMode
import com.example.engine.Operator
import com.example.engine.ShiftCode
import com.example.engine.ShiftEngine
import com.example.engine.ShiftOverride
import com.example.engine.ShiftScheduleConfig
import com.example.engine.SwapRequest
import com.example.engine.SwapRequestStatus
import com.example.engine.SwapRequestType
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

data class CloudScheduleSnapshot(
    val config: ShiftScheduleConfig,
    val existsInCloud: Boolean,
)

class FirestoreShiftRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("L'utente deve accedere con Google prima di sincronizzare i turni.")
    }

    private fun scheduleDocRef(userId: String) =
        db.collection("users").document(userId).collection("schedules").document(DEFAULT_SCHEDULE_ID)

    private fun overridesCollection(userId: String) =
        db.collection("users").document(userId).collection("overrides")

    private fun overrideDocId(dateISO: String, operatorId: String): String =
        "${dateISO}_${operatorId}"

    fun observeSchedule(userId: String): Flow<CloudScheduleSnapshot> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Utente non corrispondente." }

        val schedulePath = "users/$uid/schedules/$DEFAULT_SCHEDULE_ID"
        val overridesPath = "users/$uid/overrides"

        val scheduleFlow = scheduleDocRef(uid)
            .snapshots()
            .map { snapshot -> parseScheduleSnapshot(snapshot) }
            .catch { error ->
                logStreamErrorIfActive(error, OperationType.GET, schedulePath, uid)
                throw error
            }

        val overridesFlow = overridesCollection(uid)
            .snapshots()
            .map { querySnapshot ->
                querySnapshot.documents.mapNotNull { doc -> parseOverrideDoc(doc) }
            }
            .catch { error ->
                logStreamErrorIfActive(error, OperationType.LIST, overridesPath, uid)
                throw error
            }

        emitAll(
            combine(scheduleFlow, overridesFlow) { (baseConfig, exists), overrides ->
                CloudScheduleSnapshot(
                    config = baseConfig.copy(overrides = overrides),
                    existsInCloud = exists,
                )
            }
        )
    }

    private fun logStreamErrorIfActive(
        error: Throwable,
        opType: OperationType,
        path: String,
        uid: String,
    ) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, opType, path)
        }
    }

    private fun parseScheduleSnapshot(snapshot: DocumentSnapshot): Pair<ShiftScheduleConfig, Boolean> {
        if (!snapshot.exists()) {
            return ShiftEngine.defaultConfig() to false
        }
        val data = snapshot.data ?: return ShiftEngine.defaultConfig() to true
        val defaults = ShiftEngine.defaultConfig()
        val anchorISO = (data["anchorISO"] as? String)?.takeIf { it.matches(ISO_DATE_REGEX) } ?: defaults.anchorISO
        val themeMode = AppThemeMode.fromId(data["themeMode"] as? String)

        @Suppress("UNCHECKED_CAST")
        val rawOps = data["operators"] as? List<Map<String, Any?>>
        val operators = rawOps?.mapNotNull { map ->
            val id = (map["id"] as? String)?.trim().orEmpty()
            if (id.isEmpty()) return@mapNotNull null
            val name = (map["name"] as? String)?.trim()?.ifEmpty { "Operatore" } ?: "Operatore"
            val offset = (((map["cycleOffset"] as? Number)?.toInt() ?: 0) % 8 + 8) % 8
            val isJolly = (map["isJolly"] as? Boolean) ?: id.startsWith("jolly")
            val enabled = (map["enabled"] as? Boolean) ?: true
            Operator(
                id = id,
                name = name,
                cycleOffset = offset,
                isJolly = isJolly,
                enabled = enabled,
            )
        }?.takeIf { it.isNotEmpty() } ?: defaults.operators

        @Suppress("UNCHECKED_CAST")
        val rawSwaps = data["swapRequests"] as? List<Map<String, Any?>>
        val swapRequests = parseSwapRequests(rawSwaps)

        return ShiftScheduleConfig(
            anchorISO = anchorISO,
            operators = operators,
            overrides = emptyList(),
            themeMode = themeMode,
            swapRequests = swapRequests,
        ) to true
    }

    private fun parseSwapRequests(rawSwaps: List<Map<String, Any?>>?): List<SwapRequest> {
        if (rawSwaps == null) return emptyList()
        return rawSwaps.mapNotNull { map ->
            val id = (map["id"] as? String)?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            val requesterId = (map["requesterId"] as? String)?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            val targetOperatorId = (map["targetOperatorId"] as? String)?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            val reqDate = (map["requesterDateISO"] as? String)?.takeIf { it.matches(ISO_DATE_REGEX) } ?: return@mapNotNull null
            val tgtDate = (map["targetDateISO"] as? String)?.takeIf { it.matches(ISO_DATE_REGEX) } ?: return@mapNotNull null
            val reqCode = ShiftCode.fromCode((map["requesterShiftCode"] as? String).orEmpty()) ?: return@mapNotNull null
            val tgtCode = ShiftCode.fromCode((map["targetShiftCode"] as? String).orEmpty()) ?: return@mapNotNull null
            SwapRequest(
                id = id,
                requesterId = requesterId,
                requesterName = (map["requesterName"] as? String)?.trim()?.ifEmpty { requesterId } ?: requesterId,
                targetOperatorId = targetOperatorId,
                targetOperatorName = (map["targetOperatorName"] as? String)?.trim()?.ifEmpty { targetOperatorId } ?: targetOperatorId,
                type = SwapRequestType.fromRaw(map["type"] as? String),
                requesterDateISO = reqDate,
                requesterShiftCode = reqCode,
                targetDateISO = tgtDate,
                targetShiftCode = tgtCode,
                note = (map["note"] as? String)?.takeIf { it.isNotBlank() },
                status = SwapRequestStatus.fromRaw(map["status"] as? String),
                createdAtEpochMs = (map["createdAtEpochMs"] as? Number)?.toLong() ?: 0L,
            )
        }
    }

    private fun serializeSwapRequests(swapRequests: List<SwapRequest>): List<Map<String, Any>> {
        return swapRequests.sortedByDescending { it.createdAtEpochMs }.take(100).map { swap ->
            buildMap {
                put("id", swap.id)
                put("requesterId", swap.requesterId)
                put("requesterName", swap.requesterName.take(60))
                put("targetOperatorId", swap.targetOperatorId)
                put("targetOperatorName", swap.targetOperatorName.take(60))
                put("type", swap.type.name)
                put("requesterDateISO", swap.requesterDateISO)
                put("requesterShiftCode", swap.requesterShiftCode.name)
                put("targetDateISO", swap.targetDateISO)
                put("targetShiftCode", swap.targetShiftCode.name)
                swap.note?.trim()?.takeIf { it.isNotEmpty() }?.take(200)?.let { put("note", it) }
                put("status", swap.status.name)
                put("createdAtEpochMs", swap.createdAtEpochMs)
            }
        }
    }

    private fun parseOverrideDoc(doc: DocumentSnapshot): ShiftOverride? {
        val data = doc.data ?: return null
        val dateISO = (data["dateISO"] as? String)?.takeIf { it.matches(ISO_DATE_REGEX) } ?: return null
        val operatorId = (data["operatorId"] as? String)?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val codeRaw = data["code"] as? String ?: return null
        val code = ShiftCode.fromCode(codeRaw) ?: return null
        val note = (data["note"] as? String)?.takeIf { it.isNotBlank() }
        val swappedWithId = (data["swappedWithId"] as? String)?.takeIf { it.isNotBlank() }
        val customStart = (data["customStart"] as? String)?.takeIf { it.matches(TIME_HHMM_REGEX) }
        val customEnd = (data["customEnd"] as? String)?.takeIf { it.matches(TIME_HHMM_REGEX) }
        val customHours = (data["customHours"] as? Number)?.toInt()?.takeIf { it in 1..24 }
        return ShiftOverride(
            dateISO = dateISO,
            operatorId = operatorId,
            code = code,
            note = note,
            swappedWithId = swappedWithId,
            customStart = customStart,
            customEnd = customEnd,
            customHours = customHours,
        )
    }

    private fun serializeOperators(operators: List<Operator>): List<Map<String, Any>> {
        return operators.take(MAX_OPERATORS).map { op ->
            mapOf(
                "id" to op.id,
                "name" to op.name.trim().ifEmpty { "Operatore" }.take(60),
                "cycleOffset" to (((op.cycleOffset % 8) + 8) % 8).toLong(),
                "isJolly" to op.isJolly,
                "enabled" to op.enabled,
            )
        }
    }

    suspend fun saveScheduleConfig(
        userId: String,
        anchorISO: String,
        operators: List<Operator>,
        themeMode: AppThemeMode,
    ): Result<Unit> {
        val path = "users/$userId/schedules/$DEFAULT_SCHEDULE_ID"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Utente autenticato cambiato." }
            require(anchorISO.matches(ISO_DATE_REGEX)) { "Data di ancoraggio non valida" }
            require(operators.isNotEmpty() && operators.size <= MAX_OPERATORS) { "Numero operatori non valido" }

            val docRef = scheduleDocRef(uid)
            val serializedOps = serializeOperators(operators)

            db.runTransaction { tx ->
                val snap = tx.get(docRef)
                if (snap.exists()) {
                    tx.update(
                        docRef,
                        mapOf(
                            "anchorISO" to anchorISO,
                            "themeMode" to themeMode.id,
                            "operators" to serializedOps,
                            "updatedAt" to FieldValue.serverTimestamp(),
                        ),
                    )
                } else {
                    tx.set(
                        docRef,
                        mapOf(
                            "userId" to uid,
                            "anchorISO" to anchorISO,
                            "themeMode" to themeMode.id,
                            "operators" to serializedOps,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp(),
                        ),
                    )
                }
            }.await()

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun seedInitialScheduleIfMissing(
        userId: String,
        seedConfig: ShiftScheduleConfig,
    ): Result<Unit> {
        val path = "users/$userId/schedules/$DEFAULT_SCHEDULE_ID"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Utente autenticato cambiato." }

            val docRef = scheduleDocRef(uid)
            val alreadyExists = db.runTransaction { tx ->
                val snap = tx.get(docRef)
                if (!snap.exists()) {
                    tx.set(
                        docRef,
                        mapOf(
                            "userId" to uid,
                            "anchorISO" to seedConfig.anchorISO,
                            "themeMode" to seedConfig.themeMode.id,
                            "operators" to serializeOperators(seedConfig.operators),
                            "swapRequests" to serializeSwapRequests(seedConfig.swapRequests),
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp(),
                        ),
                    )
                    false
                } else {
                    true
                }
            }.await()

            if (!alreadyExists && seedConfig.overrides.isNotEmpty()) {
                val batch = db.batch()
                seedConfig.overrides.forEach { ov ->
                    val ovRef = overridesCollection(uid).document(overrideDocId(ov.dateISO, ov.operatorId))
                    val payload = buildOverrideCreateMap(uid, ov)
                    batch.set(ovRef, payload)
                }
                batch.commit().await()
            }

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    private fun buildOverrideCreateMap(uid: String, ov: ShiftOverride): Map<String, Any> {
        val cleanNote = ov.note?.trim()?.takeIf { it.isNotEmpty() }?.take(200)
        val cleanSwap = ov.swappedWithId?.trim()?.takeIf { it.isNotEmpty() }?.take(64)
        val cleanStart = ov.customStart?.trim()?.takeIf { it.matches(TIME_HHMM_REGEX) }
        val cleanEnd = ov.customEnd?.trim()?.takeIf { it.matches(TIME_HHMM_REGEX) }
        val cleanHours = ov.customHours?.takeIf { it in 1..24 }?.toLong()
        return buildMap {
            put("userId", uid)
            put("dateISO", ov.dateISO)
            put("operatorId", ov.operatorId)
            put("code", ov.code.name)
            if (cleanNote != null) put("note", cleanNote)
            if (cleanSwap != null) put("swappedWithId", cleanSwap)
            if (cleanStart != null) put("customStart", cleanStart)
            if (cleanEnd != null) put("customEnd", cleanEnd)
            if (cleanHours != null) put("customHours", cleanHours)
            put("createdAt", FieldValue.serverTimestamp())
            put("updatedAt", FieldValue.serverTimestamp())
        }
    }

    private fun buildOverrideUpdateMap(ov: ShiftOverride): Map<String, Any> {
        val cleanNote = ov.note?.trim()?.takeIf { it.isNotEmpty() }?.take(200)
        val cleanSwap = ov.swappedWithId?.trim()?.takeIf { it.isNotEmpty() }?.take(64)
        val cleanStart = ov.customStart?.trim()?.takeIf { it.matches(TIME_HHMM_REGEX) }
        val cleanEnd = ov.customEnd?.trim()?.takeIf { it.matches(TIME_HHMM_REGEX) }
        val cleanHours = ov.customHours?.takeIf { it in 1..24 }?.toLong()
        return mapOf(
            "dateISO" to ov.dateISO,
            "operatorId" to ov.operatorId,
            "code" to ov.code.name,
            "note" to (cleanNote ?: FieldValue.delete()),
            "swappedWithId" to (cleanSwap ?: FieldValue.delete()),
            "customStart" to (cleanStart ?: FieldValue.delete()),
            "customEnd" to (cleanEnd ?: FieldValue.delete()),
            "customHours" to (cleanHours ?: FieldValue.delete()),
            "updatedAt" to FieldValue.serverTimestamp(),
        )
    }

    suspend fun upsertOverride(userId: String, override: ShiftOverride): Result<Unit> {
        val docId = overrideDocId(override.dateISO, override.operatorId)
        val path = "users/$userId/overrides/$docId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Utente autenticato cambiato." }
            require(override.dateISO.matches(ISO_DATE_REGEX)) { "Data non valida" }
            require(override.operatorId.matches(ID_REGEX) && override.operatorId.length <= 64) {
                "ID operatore non valido"
            }

            val docRef = overridesCollection(uid).document(docId)

            db.runTransaction { tx ->
                val snap = tx.get(docRef)
                if (snap.exists()) {
                    tx.update(docRef, buildOverrideUpdateMap(override))
                } else {
                    tx.set(docRef, buildOverrideCreateMap(uid, override))
                }
            }.await()

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteOverride(userId: String, dateISO: String, operatorId: String): Result<Unit> {
        val docId = overrideDocId(dateISO, operatorId)
        val path = "users/$userId/overrides/$docId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Utente autenticato cambiato." }
            overridesCollection(uid).document(docId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun clearMonthOverrides(userId: String, yearMonthPrefix: String): Result<Unit> {
        val path = "users/$userId/overrides"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Utente autenticato cambiato." }
            val docs = overridesCollection(uid).get().await().documents
            val toDelete = docs.filter { doc ->
                (doc.getString("dateISO") ?: "").startsWith(yearMonthPrefix)
            }
            if (toDelete.isNotEmpty()) {
                toDelete.chunked(400).forEach { chunk ->
                    val batch = db.batch()
                    chunk.forEach { batch.delete(it.reference) }
                    batch.commit().await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun applyCycleOverrides(
        userId: String,
        overridesToUpsert: List<ShiftOverride>,
    ): Result<Unit> {
        val path = "users/$userId/overrides"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Utente autenticato cambiato." }
            if (overridesToUpsert.isEmpty()) return Result.success(Unit)

            val existingIds = overridesCollection(uid).get().await().documents
                .map { it.id }
                .toHashSet()

            overridesToUpsert.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { ov ->
                    require(ov.dateISO.matches(ISO_DATE_REGEX)) { "Data non valida" }
                    require(ov.operatorId.matches(ID_REGEX) && ov.operatorId.length <= 64) {
                        "ID operatore non valido"
                    }
                    val docId = overrideDocId(ov.dateISO, ov.operatorId)
                    val docRef = overridesCollection(uid).document(docId)
                    if (docId in existingIds) {
                        batch.update(docRef, buildOverrideUpdateMap(ov))
                    } else {
                        batch.set(docRef, buildOverrideCreateMap(uid, ov))
                    }
                }
                batch.commit().await()
            }

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun upsertOverridesBatch(
        userId: String,
        overridesToUpsert: List<ShiftOverride>,
    ): Result<Unit> {
        val path = "users/$userId/overrides"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Utente autenticato cambiato." }
            if (overridesToUpsert.isEmpty()) return Result.success(Unit)

            val existingIds = overridesCollection(uid).get().await().documents
                .map { it.id }
                .toHashSet()

            overridesToUpsert.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { ov ->
                    require(ov.dateISO.matches(ISO_DATE_REGEX)) { "Data non valida" }
                    require(ov.operatorId.matches(ID_REGEX) && ov.operatorId.length <= 64) {
                        "ID operatore non valido"
                    }
                    val docId = overrideDocId(ov.dateISO, ov.operatorId)
                    val docRef = overridesCollection(uid).document(docId)
                    if (docId in existingIds) {
                        batch.update(docRef, buildOverrideUpdateMap(ov))
                    } else {
                        batch.set(docRef, buildOverrideCreateMap(uid, ov))
                    }
                }
                batch.commit().await()
            }

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun applyIndefiniteCycleReprogram(
        userId: String,
        anchorISO: String,
        updatedOperators: List<Operator>,
        themeMode: AppThemeMode,
        startISO: String,
        affectedOperatorIds: Set<String>,
    ): Result<Unit> {
        val path = "users/$userId/schedules/$DEFAULT_SCHEDULE_ID"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Utente autenticato cambiato." }
            require(startISO.matches(ISO_DATE_REGEX)) { "Data di inizio non valida" }

            saveScheduleConfig(uid, anchorISO, updatedOperators, themeMode).getOrThrow()

            if (affectedOperatorIds.isNotEmpty()) {
                val docs = overridesCollection(uid).get().await().documents
                val toDelete = docs.filter { doc ->
                    val dIso = doc.getString("dateISO") ?: ""
                    val opId = doc.getString("operatorId") ?: ""
                    dIso >= startISO && opId in affectedOperatorIds
                }
                if (toDelete.isNotEmpty()) {
                    toDelete.chunked(400).forEach { chunk ->
                        val batch = db.batch()
                        chunk.forEach { batch.delete(it.reference) }
                        batch.commit().await()
                    }
                }
            }

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun replaceAllFromConfig(userId: String, config: ShiftScheduleConfig): Result<Unit> {
        val path = "users/$userId/schedules/$DEFAULT_SCHEDULE_ID"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Utente autenticato cambiato." }

            saveScheduleConfig(uid, config.anchorISO, config.operators, config.themeMode).getOrThrow()
            saveSwapRequests(uid, config.swapRequests, config).getOrThrow()

            val existingDocs = overridesCollection(uid).get().await().documents
            val incomingKeys = config.overrides.associateBy { overrideDocId(it.dateISO, it.operatorId) }

            val batch = db.batch()
            existingDocs.forEach { doc ->
                if (doc.id !in incomingKeys) {
                    batch.delete(doc.reference)
                }
            }
            batch.commit().await()

            for (ov in config.overrides) {
                upsertOverride(uid, ov).getOrThrow()
            }

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun saveSwapRequests(
        userId: String,
        swapRequests: List<SwapRequest>,
        fallbackConfig: ShiftScheduleConfig = ShiftEngine.defaultConfig(),
    ): Result<Unit> {
        val path = "users/$userId/schedules/$DEFAULT_SCHEDULE_ID"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Utente autenticato cambiato." }

            val docRef = scheduleDocRef(uid)
            val serializedSwaps = serializeSwapRequests(swapRequests)

            db.runTransaction { tx ->
                val snap = tx.get(docRef)
                if (snap.exists()) {
                    tx.update(
                        docRef,
                        mapOf(
                            "swapRequests" to serializedSwaps,
                            "updatedAt" to FieldValue.serverTimestamp(),
                        ),
                    )
                } else {
                    tx.set(
                        docRef,
                        mapOf(
                            "userId" to uid,
                            "anchorISO" to fallbackConfig.anchorISO,
                            "themeMode" to fallbackConfig.themeMode.id,
                            "operators" to serializeOperators(fallbackConfig.operators),
                            "swapRequests" to serializedSwaps,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp(),
                        ),
                    )
                }
            }.await()

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun acceptSwapRequest(
        userId: String,
        updatedSwapRequests: List<SwapRequest>,
        overridesToApply: List<ShiftOverride>,
        fallbackConfig: ShiftScheduleConfig = ShiftEngine.defaultConfig(),
    ): Result<Unit> {
        val path = "users/$userId/schedules/$DEFAULT_SCHEDULE_ID"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Utente autenticato cambiato." }

            val scheduleRef = scheduleDocRef(uid)
            val serializedSwaps = serializeSwapRequests(updatedSwapRequests)
            val overrideRefs = overridesToApply.map { ov ->
                ov to overridesCollection(uid).document(overrideDocId(ov.dateISO, ov.operatorId))
            }

            db.runTransaction { tx ->
                // All reads BEFORE all writes
                val scheduleSnap = tx.get(scheduleRef)
                val existingOverrideFlags = overrideRefs.map { (ov, ref) ->
                    Triple(ov, ref, tx.get(ref).exists())
                }

                if (scheduleSnap.exists()) {
                    tx.update(
                        scheduleRef,
                        mapOf(
                            "swapRequests" to serializedSwaps,
                            "updatedAt" to FieldValue.serverTimestamp(),
                        ),
                    )
                } else {
                    tx.set(
                        scheduleRef,
                        mapOf(
                            "userId" to uid,
                            "anchorISO" to fallbackConfig.anchorISO,
                            "themeMode" to fallbackConfig.themeMode.id,
                            "operators" to serializeOperators(fallbackConfig.operators),
                            "swapRequests" to serializedSwaps,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp(),
                        ),
                    )
                }

                for ((ov, ovRef, exists) in existingOverrideFlags) {
                    if (exists) {
                        tx.update(ovRef, buildOverrideUpdateMap(ov))
                    } else {
                        tx.set(ovRef, buildOverrideCreateMap(uid, ov))
                    }
                }
            }.await()

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteOperatorOverrides(userId: String, operatorId: String): Result<Unit> {
        val path = "users/$userId/overrides"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Utente autenticato cambiato." }

            val snapshot = overridesCollection(uid)
                .whereEqualTo("operatorId", operatorId)
                .get()
                .await()

            if (!snapshot.isEmpty) {
                snapshot.documents.chunked(400).forEach { chunk ->
                    val batch = db.batch()
                    chunk.forEach { batch.delete(it.reference) }
                    batch.commit().await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    companion object {
        const val DEFAULT_SCHEDULE_ID = "default"
        const val MAX_OPERATORS = 50
        private val ISO_DATE_REGEX = Regex("^[0-9]{4}-[0-9]{2}-[0-9]{2}$")
        private val TIME_HHMM_REGEX = Regex("^([01][0-9]|2[0-3]):[0-5][0-9]$")
        private val ID_REGEX = Regex("^[a-zA-Z0-9_\\-]+$")
    }
}
