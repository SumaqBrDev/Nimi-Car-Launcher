package com.antigravity.nimilauncher.ui

import android.app.Application
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.antigravity.nimilauncher.App
import com.antigravity.nimilauncher.R
import com.antigravity.nimilauncher.data.plans.ImportError
import com.antigravity.nimilauncher.data.plans.ImportResult
import com.antigravity.nimilauncher.data.plans.PlanImporter
import com.antigravity.nimilauncher.data.plans.PlansState
import com.antigravity.nimilauncher.data.plans.TravelPlans
import com.antigravity.nimilauncher.data.plans.add
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Outcome of the last import attempt, shown until dismissed. */
sealed interface PlanMessage {
    data class Imported(val stops: Int, val skipped: Int) : PlanMessage
    data class Failed(val messageRes: Int) : PlanMessage
}

/** State and actions of the travel plans screen. */
class TravelPlansViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = (application as App).travelPlans
    private val _message = MutableStateFlow<PlanMessage?>(null)

    val state: StateFlow<PlansState> = repository.state
    val message: StateFlow<PlanMessage?> = _message.asStateFlow()

    /** Changes the stored plans. */
    fun edit(transform: (TravelPlans) -> TravelPlans) = repository.update(transform)

    /** Reads the picked file off the main thread and adds it as a new, active plan. */
    fun import(uri: Uri) {
        // A read-only repository would drop the plan, so do not report it as imported.
        if (state.value.readOnly) return
        viewModelScope.launch {
            when (val result = withContext(Dispatchers.IO) { read(uri) }) {
                is ImportResult.Success -> {
                    edit { it.add(result.plan) }
                    _message.value = PlanMessage.Imported(result.stops, result.skipped)
                }
                is ImportResult.Failure -> _message.value = PlanMessage.Failed(errorText(result.error))
            }
        }
    }

    /** Retries reading or saving the plans. */
    fun retry() = repository.retry()

    /** Neither system file picker exists on this device. */
    fun reportNoPicker() {
        _message.value = PlanMessage.Failed(R.string.plans_no_picker)
    }

    /** Hides the import message and the storage notices. */
    fun dismissNotices() {
        _message.value = null
        repository.clearNotices()
    }

    private fun read(uri: Uri): ImportResult = try {
        val name = displayName(uri).substringBeforeLast('.')
            .ifBlank { getApplication<App>().getString(R.string.plans_title) }
        getApplication<App>().contentResolver.openInputStream(uri)?.use { PlanImporter.import(it, name) }
            ?: ImportResult.Failure(ImportError.UNREADABLE)
    } catch (_: Exception) {
        // Content providers of other apps can fail in any way; an import must never crash the launcher.
        ImportResult.Failure(ImportError.UNREADABLE)
    }

    private fun displayName(uri: Uri): String =
        getApplication<App>().contentResolver
            .query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
            ?: uri.lastPathSegment?.substringAfterLast('/').orEmpty()

    private fun errorText(error: ImportError): Int = when (error) {
        ImportError.TOO_LARGE -> R.string.plans_import_too_large
        ImportError.TOO_MANY_STOPS -> R.string.plans_import_too_many
        ImportError.UNSAFE -> R.string.plans_import_unsafe
        ImportError.UNREADABLE -> R.string.plans_import_unreadable
        ImportError.NO_STOPS -> R.string.plans_import_no_stops
        ImportError.ONLINE_LINK -> R.string.plans_import_online_link
    }
}
