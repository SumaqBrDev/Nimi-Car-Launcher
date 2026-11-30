package com.antigravity.nimilauncher.data

import android.content.ContentResolver
import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.provider.CallLog.Calls
import android.provider.ContactsContract
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** An audio file on the device. */
data class Track(
    val id: Long,
    val title: String,
    val artist: String,
    val album: String,
    val albumId: Long,
    val durationMs: Long,
    val uri: Uri,
)

/** A contact phone number with an optional thumbnail URI (decoded lazily by the UI) and starred flag. */
data class Contact(
    val name: String,
    val number: String,
    val photoUri: Uri? = null,
    val starred: Boolean = false,
) {
    /** Stable identity used to persist launcher favorites: the digits of the number. */
    val favoriteKey: String
        get() = number.filter(Char::isDigit)
}

/** Reads device audio from MediaStore. */
class MusicRepository(private val context: Context) {

    /** Loads all music tracks sorted by title. Requires READ_MEDIA_AUDIO. */
    suspend fun loadTracks(): List<Track> = withContext(Dispatchers.IO) {
        val collection = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.DURATION,
        )
        val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0"
        val order = "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC"
        val tracks = mutableListOf<Track>()
        context.contentResolver.query(collection, projection, selection, null, order)?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
            val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
            val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
            val albumIdCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
            val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
            while (cursor.moveToNext()) {
                val id = cursor.getLong(idCol)
                val artist = cursor.getString(artistCol).orEmpty()
                tracks += Track(
                    id = id,
                    title = cursor.getString(titleCol).orEmpty(),
                    artist = if (artist == MediaStore.UNKNOWN_STRING) "" else artist,
                    album = cursor.getString(albumCol).orEmpty(),
                    albumId = cursor.getLong(albumIdCol),
                    durationMs = cursor.getLong(durationCol),
                    uri = ContentUris.withAppendedId(collection, id),
                )
            }
        }
        tracks
    }

    /** Content URI of the album artwork used by notifications and the player UI. */
    fun albumArtUri(albumId: Long): Uri =
        ContentUris.withAppendedId(Uri.parse("content://media/external/audio/albumart"), albumId)
}

/** Reads contacts that have a phone number. */
class ContactsRepository(private val contentResolver: ContentResolver) {

    /** Loads contacts sorted by name. Requires READ_CONTACTS. */
    suspend fun loadContacts(): List<Contact> = withContext(Dispatchers.IO) {
        val projection = arrayOf(
            Phone.DISPLAY_NAME,
            Phone.NUMBER,
            Phone.PHOTO_THUMBNAIL_URI,
            Phone.STARRED,
        )
        val order = "${Phone.DISPLAY_NAME} COLLATE NOCASE ASC"
        val contacts = mutableListOf<Contact>()
        try {
            contentResolver.query(Phone.CONTENT_URI, projection, null, null, order)?.use { cursor ->
                val nameCol = cursor.getColumnIndexOrThrow(Phone.DISPLAY_NAME)
                val numberCol = cursor.getColumnIndexOrThrow(Phone.NUMBER)
                val photoCol = cursor.getColumnIndexOrThrow(Phone.PHOTO_THUMBNAIL_URI)
                val starredCol = cursor.getColumnIndexOrThrow(Phone.STARRED)
                while (cursor.moveToNext()) {
                    val number = cursor.getString(numberCol).orEmpty()
                    if (number.isBlank()) continue
                    contacts += Contact(
                        name = cursor.getString(nameCol).orEmpty(),
                        number = number,
                        photoUri = cursor.getString(photoCol)?.takeIf { it.isNotBlank() }?.let(Uri::parse),
                        starred = cursor.getInt(starredCol) == 1,
                    )
                }
            }
        } catch (_: SecurityException) {
            return@withContext emptyList()
        }
        contacts.distinctBy { it.name to it.number.filter(Char::isDigit) }
    }

}

/** One entry of the device call history. */
data class RecentCall(
    val number: String,
    val name: String,
    val type: Int,
    val dateMs: Long,
)

/** Reads the most recent calls from the call log. */
class CallLogRepository(private val contentResolver: ContentResolver) {

    /** Loads up to [limit] calls, newest first. Requires READ_CALL_LOG; returns empty when denied. */
    suspend fun loadRecents(limit: Int = RECENTS_LIMIT): List<RecentCall> = withContext(Dispatchers.IO) {
        val projection = arrayOf(Calls.NUMBER, Calls.CACHED_NAME, Calls.TYPE, Calls.DATE)
        val args = Bundle().apply {
            putString(ContentResolver.QUERY_ARG_SQL_SORT_ORDER, "${Calls.DATE} DESC")
            putInt(ContentResolver.QUERY_ARG_LIMIT, limit)
        }
        val result = mutableListOf<RecentCall>()
        try {
            contentResolver.query(Calls.CONTENT_URI, projection, args, null)?.use { cursor ->
                val numberCol = cursor.getColumnIndexOrThrow(Calls.NUMBER)
                val nameCol = cursor.getColumnIndexOrThrow(Calls.CACHED_NAME)
                val typeCol = cursor.getColumnIndexOrThrow(Calls.TYPE)
                val dateCol = cursor.getColumnIndexOrThrow(Calls.DATE)
                while (cursor.moveToNext()) {
                    val number = cursor.getString(numberCol).orEmpty()
                    if (number.isBlank()) continue
                    result += RecentCall(
                        number = number,
                        name = cursor.getString(nameCol).orEmpty(),
                        type = cursor.getInt(typeCol),
                        dateMs = cursor.getLong(dateCol),
                    )
                }
            }
        } catch (_: SecurityException) {
            return@withContext emptyList()
        }
        result
    }

    private companion object {
        const val RECENTS_LIMIT = 100
    }
}
