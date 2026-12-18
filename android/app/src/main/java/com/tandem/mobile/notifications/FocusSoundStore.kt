package com.tandem.mobile.notifications

import android.content.Context
import android.media.MediaMetadataRetriever
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.provider.OpenableColumns
import java.io.File

enum class FocusSoundChoice(val label: String) {
    FOCUS_GENTLE("Gentle chime"), FOCUS_WOODLAND("Woodland tones"), FOCUS_RISING("Rising notes"), FOCUS_BRIGHT("Bright finish"),
    DEFAULT("Default notification"), MESSAGE("Message-style"), ALARM("Alarm-style"), SILENT("Silent"), CUSTOM("Custom audio")
}
internal fun normalizedFocusSoundChoice(choice: FocusSoundChoice): FocusSoundChoice =
    if (choice == FocusSoundChoice.DEFAULT || choice == FocusSoundChoice.MESSAGE || choice == FocusSoundChoice.ALARM) FocusSoundChoice.FOCUS_GENTLE else choice
data class FocusSoundSelection(val choice: FocusSoundChoice, val name: String, val path: String? = null)

object FocusSoundStore {
    private const val PREFS = "tandem_focus_sound_v1"
    private const val MAX_BYTES = 20L * 1024 * 1024

    fun read(context: Context): FocusSoundSelection {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val stored = runCatching { FocusSoundChoice.valueOf(prefs.getString("choice", "FOCUS_GENTLE") ?: "FOCUS_GENTLE") }.getOrDefault(FocusSoundChoice.FOCUS_GENTLE)
        // Migrate earlier system-tone selections to the new built-in Focus alarm set.
        val choice = normalizedFocusSoundChoice(stored)
        val path = prefs.getString("path", null)?.takeIf { File(it).isFile }
        return if (choice == FocusSoundChoice.CUSTOM && path == null) FocusSoundSelection(FocusSoundChoice.FOCUS_GENTLE, FocusSoundChoice.FOCUS_GENTLE.label)
        else FocusSoundSelection(choice, prefs.getString("name", choice.label) ?: choice.label, path)
    }

    fun select(context: Context, choice: FocusSoundChoice) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (choice != FocusSoundChoice.CUSTOM) {
            prefs.getString("path", null)?.let { File(it).delete() }
            check(prefs.edit().putString("choice", choice.name).putString("name", choice.label).remove("path").commit()) { "Focus sound preference could not be saved." }
        }
    }

    fun import(context: Context, uri: Uri): FocusSoundSelection {
        val resolver = context.contentResolver
        val displayName = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }?.take(120) ?: "Custom audio"
        val targetDir = File(context.filesDir, "focus-sounds").apply { mkdirs() }
        val target = File(targetDir, "focus-alarm-${System.currentTimeMillis()}.audio")
        var size = 0L
        try {
            resolver.openInputStream(uri)?.use { input -> target.outputStream().use { output ->
                val buffer = ByteArray(16 * 1024)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    size += count
                    require(size <= MAX_BYTES) { "Choose an audio file smaller than 20 MB." }
                    output.write(buffer, 0, count)
                }
            } } ?: error("The selected audio file could not be opened.")
        } catch (failure: Exception) {
            target.delete()
            throw failure
        }
        val metadata = MediaMetadataRetriever()
        try {
            metadata.setDataSource(target.absolutePath)
            require(!metadata.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION).isNullOrBlank()) { "This audio file is not supported." }
        } catch (failure: Exception) {
            target.delete()
            throw IllegalArgumentException("This audio file is unsupported or damaged.", failure)
        } finally { metadata.release() }
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val oldPath = prefs.getString("path", null)
        check(prefs.edit().putString("choice", FocusSoundChoice.CUSTOM.name).putString("name", displayName).putString("path", target.absolutePath).commit()) {
            target.delete()
            "Focus sound preference could not be saved."
        }
        oldPath?.takeIf { it != target.absolutePath }?.let { File(it).delete() }
        return FocusSoundSelection(FocusSoundChoice.CUSTOM, displayName, target.absolutePath)
    }

    fun removeCustom(context: Context) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs.getString("path", null)?.let { File(it).delete() }
        select(context, FocusSoundChoice.FOCUS_GENTLE)
    }

    fun systemUri(choice: FocusSoundChoice): Uri? = when (choice) {
        FocusSoundChoice.DEFAULT -> RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        FocusSoundChoice.MESSAGE -> null
        FocusSoundChoice.ALARM -> RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
        FocusSoundChoice.SILENT, FocusSoundChoice.CUSTOM, FocusSoundChoice.FOCUS_GENTLE, FocusSoundChoice.FOCUS_WOODLAND, FocusSoundChoice.FOCUS_RISING, FocusSoundChoice.FOCUS_BRIGHT -> null
    }

    fun createPlayer(context: Context, selection: FocusSoundSelection): MediaPlayer {
        val attributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()
        val rawId = when (selection.choice) {
            FocusSoundChoice.FOCUS_GENTLE, FocusSoundChoice.MESSAGE -> com.tandem.mobile.R.raw.focus_gentle
            FocusSoundChoice.FOCUS_WOODLAND -> com.tandem.mobile.R.raw.focus_woodland
            FocusSoundChoice.FOCUS_RISING -> com.tandem.mobile.R.raw.focus_rising
            FocusSoundChoice.FOCUS_BRIGHT -> com.tandem.mobile.R.raw.focus_bright
            else -> null
        }
        if (rawId != null) return MediaPlayer.create(context, rawId, attributes, 0)
            ?: throw IllegalStateException("The built-in Focus sound could not be prepared.")
        val player = MediaPlayer()
        try {
            player.setAudioAttributes(attributes)
            when (selection.choice) {
                FocusSoundChoice.CUSTOM -> player.setDataSource(requireNotNull(selection.path) { "The selected audio is missing." })
                FocusSoundChoice.FOCUS_GENTLE, FocusSoundChoice.FOCUS_WOODLAND, FocusSoundChoice.FOCUS_RISING, FocusSoundChoice.FOCUS_BRIGHT, FocusSoundChoice.MESSAGE -> error("Unexpected built-in sound path.")
                FocusSoundChoice.DEFAULT, FocusSoundChoice.ALARM -> player.setDataSource(context, requireNotNull(systemUri(selection.choice)) { "This system sound is unavailable." })
                FocusSoundChoice.SILENT -> error("Silent mode has no audio preview.")
            }
            player.prepare()
            return player
        } catch (failure: Exception) {
            player.release()
            throw failure
        }
    }
}
