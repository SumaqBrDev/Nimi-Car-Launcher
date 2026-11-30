package com.antigravity.nimilauncher.ui

import android.app.Application
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.ContactsContract
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.antigravity.nimilauncher.App
import com.antigravity.nimilauncher.data.CallLogRepository
import com.antigravity.nimilauncher.data.Contact
import com.antigravity.nimilauncher.data.ContactsRepository
import com.antigravity.nimilauncher.data.RecentCall
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Holds the contact list and call history for the phone screen. */
class PhoneViewModel(application: Application) : AndroidViewModel(application) {

    private val contactsRepo = ContactsRepository(application.contentResolver)
    private val callLogRepo = CallLogRepository(application.contentResolver)

    private val _contacts = MutableStateFlow<List<Contact>>(emptyList())
    val contacts: StateFlow<List<Contact>> = _contacts.asStateFlow()

    private val _recents = MutableStateFlow<List<RecentCall>>(emptyList())
    val recents: StateFlow<List<RecentCall>> = _recents.asStateFlow()

    private val settingsRepo = (application as App).settings

    /** Keys ([Contact.favoriteKey]) of contacts the user starred inside the launcher. */
    val favoriteKeys: StateFlow<Set<String>> = settingsRepo.settings
        .map { it.favoriteContacts.toSet() }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())

    private var contactsLoaded = false
    private var contactsJob: Job? = null

    private val contactsObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) {
            if (contactsLoaded) reloadContacts(OBSERVER_DEBOUNCE_MS)
        }
    }

    init {
        try {
            application.contentResolver.registerContentObserver(
                ContactsContract.Contacts.CONTENT_URI,
                true,
                contactsObserver,
            )
        } catch (_: SecurityException) {
            // Without access the list is never loaded, so there is nothing to keep in sync.
        }
    }

    /** Loads contacts the first time only; later changes arrive through the contacts observer. Needs READ_CONTACTS. */
    fun ensureContactsLoaded() {
        if (!contactsLoaded) reloadContacts()
    }

    /** Reloads contacts unconditionally, e.g. right after the permission was granted. Needs READ_CONTACTS. */
    fun loadContacts() = reloadContacts()

    /** Adds [contact] to the launcher favorites, or removes it when it is already there. */
    fun toggleFavorite(contact: Contact) {
        val key = contact.favoriteKey
        if (key.isEmpty()) return
        viewModelScope.launch {
            val current = settingsRepo.current().favoriteContacts
            settingsRepo.setFavoriteContacts(if (key in current) current - key else current + key)
        }
    }

    /** Reloads the call history. Call only when READ_CALL_LOG is granted. */
    fun loadRecents() {
        viewModelScope.launch { _recents.value = callLogRepo.loadRecents() }
    }

    override fun onCleared() {
        getApplication<Application>().contentResolver.unregisterContentObserver(contactsObserver)
    }

    private fun reloadContacts(debounceMs: Long = 0L) {
        contactsLoaded = true
        contactsJob?.cancel()
        contactsJob = viewModelScope.launch {
            if (debounceMs > 0) delay(debounceMs)
            _contacts.value = contactsRepo.loadContacts()
        }
    }

    private companion object {
        const val OBSERVER_DEBOUNCE_MS = 1000L
    }
}
