package com.antigravity.nimilauncher.data.plans

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.channels.FileChannel
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.nio.file.StandardOpenOption

/**
 * Result of reading the stored plans. [keptAside] names the copy of a damaged file, [restored] says
 * that the plans come from the backup, and [writable] is false when a file that is present could not
 * be read or moved away, so nothing may be written over it.
 */
data class LoadedPlans(
    val plans: TravelPlans,
    val keptAside: String? = null,
    val restored: Boolean = false,
    val writable: Boolean = true,
)

/**
 * Blocking storage of all plans in one JSON file, with the previous good version in a ".bak" file.
 * Callers serialize access and stay off the main thread.
 */
class PlanStore(private val file: File, private val now: () -> Long = System::currentTimeMillis) {

    private val backup = File(file.parentFile, "${file.name}.bak")

    private sealed interface Content {
        data class Good(val plans: TravelPlans) : Content
        data object Missing : Content
        data object Damaged : Content
        data object Unreadable : Content
    }

    /**
     * Reads the file, falling back to the backup when it is missing or damaged. A damaged file is
     * renamed, never overwritten; an unreadable one is left alone and makes the result read-only.
     */
    fun load(): LoadedPlans {
        var keptAside: String? = null
        var writable = true
        when (val main = read(file)) {
            is Content.Good -> return LoadedPlans(main.plans)
            Content.Missing -> Unit
            Content.Unreadable -> writable = false
            Content.Damaged -> {
                keptAside = keepAside(file)
                writable = keptAside != null
            }
        }
        return when (val copy = read(backup)) {
            is Content.Good -> LoadedPlans(copy.plans, keptAside, restored = true, writable = writable)
            Content.Missing -> LoadedPlans(TravelPlans(), keptAside, writable = writable)
            Content.Unreadable -> LoadedPlans(TravelPlans(), keptAside, writable = false)
            Content.Damaged -> {
                val moved = keepAside(backup)
                LoadedPlans(TravelPlans(), keptAside ?: moved, writable = writable && moved != null)
            }
        }
    }

    private fun read(source: File): Content {
        if (!source.exists()) return Content.Missing
        repeat(READ_ATTEMPTS) { attempt ->
            try {
                return Content.Good(PlanCodec.decode(source.readText()))
            } catch (_: IllegalArgumentException) {
                return Content.Damaged
            } catch (_: IOException) {
                // Flash storage that is still settling after power-on can fail once.
                if (attempt < READ_ATTEMPTS - 1) Thread.sleep(RETRY_DELAY_MS)
            }
        }
        return Content.Unreadable
    }

    private fun keepAside(source: File): String? {
        val copy = File(source.parentFile, "${source.nameWithoutExtension}.corrupt-${now()}.${source.extension}")
        return copy.name.takeIf { source.renameTo(copy) }
    }

    /**
     * Replaces the file atomically, after copying the previous good version to the backup the same
     * way. A complete file exists at every moment, so a power cut loses at most the last change.
     * Throws [IOException] on failure.
     */
    fun save(plans: TravelPlans) {
        val temp = File(file.parentFile, "${file.name}.tmp")
        writeSynced(temp, PlanCodec.encode(plans).toByteArray(Charsets.UTF_8))
        if (read(file) is Content.Good) {
            val copy = File(file.parentFile, "${backup.name}.tmp")
            writeSynced(copy, file.readBytes())
            replace(copy, backup)
        }
        replace(temp, file)
        syncDirectory()
    }

    private fun writeSynced(target: File, bytes: ByteArray) {
        FileOutputStream(target).use { out ->
            out.write(bytes)
            out.fd.sync()
        }
    }

    private fun replace(source: File, target: File) {
        Files.move(source.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
    }

    /** Makes the renames durable. Some file systems cannot open a directory; the data is still safe. */
    private fun syncDirectory() {
        val directory = file.absoluteFile.parentFile ?: return
        try {
            FileChannel.open(directory.toPath(), StandardOpenOption.READ).use { it.force(true) }
        } catch (_: IOException) {
            // Unsupported here.
        } catch (_: UnsupportedOperationException) {
            // Unsupported here.
        }
    }

    private companion object {
        const val READ_ATTEMPTS = 3
        const val RETRY_DELAY_MS = 100L
    }
}
