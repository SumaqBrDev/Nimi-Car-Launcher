package com.antigravity.nimilauncher.data

import android.util.Log
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import java.time.Instant

/**
 * Counts billable Navigation SDK destinations per signed-in user and UTC month in Firestore
 * (`navUsage/{uid}`, field `counts.{yyyy-MM}`). Counting only: nothing here blocks navigation.
 * Writes are server-side increments merged into the document, so they queue offline and a new
 * month simply starts a new key; `firestore.rules` accepts only +1 on the current month's key.
 */
class NavUsageRepository(private val auth: AuthRepository, scope: CoroutineScope) {

    private val db: FirebaseFirestore? by lazy {
        if (auth.available) FirebaseFirestore.getInstance() else null
    }

    /** Destinations counted for the current UTC month; 0 when signed out, on error or after a month rollover. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val monthCount: StateFlow<Int> = auth.user
        .flatMapLatest { user -> if (user == null) flowOf(0) else observeCount(user.uid) }
        .stateIn(scope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), 0)

    /** Emits the current month key now and again at every UTC month boundary (no polling). */
    private fun currentMonthFlow(): Flow<String> = flow {
        while (true) {
            val now = Instant.now()
            emit(NavUsageMonth.key(now))
            delay(NavUsageMonth.millisUntilNextMonth(now) + BOUNDARY_SLACK_MS)
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun observeCount(uid: String): Flow<Int> =
        currentMonthFlow().distinctUntilChanged().flatMapLatest { month -> observeMonth(uid, month) }

    private fun observeMonth(uid: String, month: String) = callbackFlow {
        val ref = document(uid)
        if (ref == null) {
            trySend(0)
            close()
            return@callbackFlow
        }
        val registration = ref.addSnapshotListener { snapshot, error ->
            if (error != null) {
                Log.e(TAG, "Usage listener failed", error)
                trySend(0)
                return@addSnapshotListener
            }
            trySend(NavUsageMonth.countFor(snapshot?.get(FIELD_COUNTS), month))
        }
        awaitClose { registration.remove() }
    }

    /**
     * Records [count] billable destinations for the signed-in user, one write each because
     * `firestore.rules` only accepts increments of one. A no-op when signed out. The writes are
     * queued locally when offline and are not awaited; failures are logged so navigation is never
     * affected.
     */
    fun recordBillableDestinations(count: Int) {
        val uid = auth.user.value?.uid ?: return
        val ref = document(uid) ?: return
        val data = mapOf(
            FIELD_COUNTS to mapOf(NavUsageMonth.key(Instant.now()) to FieldValue.increment(1)),
            FIELD_UPDATED_AT to FieldValue.serverTimestamp(),
        )
        repeat(count) {
            ref.set(data, SetOptions.merge()).addOnFailureListener { e ->
                Log.e(TAG, "Could not record destination", e)
            }
        }
    }

    private fun document(uid: String): DocumentReference? = db?.collection(COLLECTION)?.document(uid)

    private companion object {
        const val TAG = "NimiUsage"
        const val COLLECTION = "navUsage"
        const val FIELD_COUNTS = "counts"
        const val FIELD_UPDATED_AT = "updatedAt"
        const val STOP_TIMEOUT_MS = 5_000L
        const val BOUNDARY_SLACK_MS = 1_000L
    }
}
