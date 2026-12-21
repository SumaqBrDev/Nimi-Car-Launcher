package com.antigravity.nimilauncher.data

import android.util.Log
import com.google.firebase.FirebaseException
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.tasks.await
import java.time.ZoneOffset
import java.time.ZonedDateTime

/**
 * Counts billable Navigation SDK destinations per signed-in user and UTC month in Firestore
 * (`navUsage/{uid}`). Counting only: nothing here blocks navigation. Every write follows
 * `firestore.rules`: +1 within the current month, reset to 1 on a new month, server timestamp.
 */
class NavUsageRepository(private val auth: AuthRepository, scope: CoroutineScope) {

    private val db: FirebaseFirestore? by lazy {
        if (auth.available) FirebaseFirestore.getInstance() else null
    }

    /** Destinations counted for the current UTC month; 0 when signed out, offline or stale. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val monthCount: StateFlow<Int> = auth.user
        .flatMapLatest { user -> if (user == null) flowOf(0) else observeCount(user.uid) }
        .stateIn(scope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), 0)

    private fun observeCount(uid: String) = callbackFlow {
        val ref = document(uid)
        if (ref == null) {
            trySend(0)
            close()
            return@callbackFlow
        }
        val registration = ref.addSnapshotListener { snapshot, error ->
            if (error != null) {
                Log.e(TAG, "Usage listener failed", error)
                return@addSnapshotListener
            }
            val month = snapshot?.getString(FIELD_MONTH)
            val count = snapshot?.getLong(FIELD_COUNT)?.toInt() ?: 0
            trySend(if (month == currentMonth()) count else 0)
        }
        awaitClose { registration.remove() }
    }

    /**
     * Records one billable destination for the signed-in user. A no-op when signed out; failures
     * are logged and swallowed so navigation is never affected.
     */
    suspend fun recordBillableDestination() {
        val uid = auth.user.value?.uid ?: return
        val firestore = db ?: return
        val ref = document(uid) ?: return
        val month = currentMonth()
        try {
            firestore.runTransaction { tx ->
                val snapshot = tx.get(ref)
                val storedMonth = snapshot.getString(FIELD_MONTH)
                val storedCount = snapshot.getLong(FIELD_COUNT)
                val next = if (storedMonth == month && storedCount != null) storedCount + 1 else 1L
                val data = mapOf(
                    FIELD_MONTH to month,
                    FIELD_COUNT to next,
                    FIELD_UPDATED_AT to FieldValue.serverTimestamp(),
                )
                if (snapshot.exists()) tx.update(ref, data) else tx.set(ref, data)
            }.await()
        } catch (e: FirebaseFirestoreException) {
            Log.e(TAG, "Could not record destination: ${e.code}", e)
        } catch (e: FirebaseException) {
            Log.e(TAG, "Could not record destination", e)
        }
    }

    private fun document(uid: String): DocumentReference? = db?.collection(COLLECTION)?.document(uid)

    private fun currentMonth(): String {
        val now = ZonedDateTime.now(ZoneOffset.UTC)
        return "%04d-%02d".format(now.year, now.monthValue)
    }

    private companion object {
        const val TAG = "NimiUsage"
        const val COLLECTION = "navUsage"
        const val FIELD_MONTH = "month"
        const val FIELD_COUNT = "count"
        const val FIELD_UPDATED_AT = "updatedAt"
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
