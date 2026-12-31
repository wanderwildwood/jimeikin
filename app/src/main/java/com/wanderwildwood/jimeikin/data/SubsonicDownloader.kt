package com.wanderwildwood.jimeikin.data

import android.content.Context
import android.os.Environment
import com.wanderwildwood.jimeikin.CalmMusic
import com.wanderwildwood.jimeikin.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Downloads a song from a music server to the phone, so it plays away from the network.
 *
 * The file lands in Music/Music Box (see [PublicDownloads]), and the song's row changes source: it stops
 * being a pointer to the server and becomes a file, which is what makes its rule solid and
 * what lets it play with the wifi off. It is still the same row — the library does not gain a
 * second copy — and forgetting the server or a later sync leaves it alone.
 */
object SubsonicDownloader {

    const val SOURCE_TYPE = "SUBSONIC_DOWNLOAD"

    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .addNetworkInterceptor(ServerLogin.noPlainRedirectWithLogin)
        .build()

    /**
     * The app's own folder. Downloads lived here until 2.18.0 and still do on Android 9 and 10;
     * the address each kept song streamed from is written here beside it either way, since it
     * is the app's to remember and no business of a music folder.
     */
    private fun folder(context: Context): File? =
        context.getExternalFilesDir(Environment.DIRECTORY_MUSIC)?.resolve("server")?.apply { mkdirs() }

    fun fileFor(context: Context, songRowId: String): File? {
        // The row id is namespaced and can carry characters a filesystem will not take.
        val safe = songRowId.replace(Regex("[^A-Za-z0-9_.-]"), "_")
        return folder(context)?.resolve("$safe.audio")
    }

    private fun streamFileFor(context: Context, songRowId: String): File? =
        fileFor(context, songRowId)?.let { File(it.path + STREAM_SUFFIX) }

    /**
     * Fetches one song. Downloads to a temporary name and moves it into place only once it is
     * whole, so an interrupted download cannot leave a file that looks playable and is not.
     */
    suspend fun download(
        context: Context,
        song: SongEntity,
        onProgress: (Float) -> Unit = {},
    ): SubsonicResult<File> = withContext(Dispatchers.IO) {
        val target = fileFor(context, song.id)
            ?: return@withContext SubsonicResult.Failure(context.getString(R.string.service_subsonic_download_no_storage))
        // Where the song streams from, kept beside its copy so removing the copy can put the
        // song back as it was. Keeping rewrites the row to point at the file, and nothing else
        // remembers the address.
        if (song.sourceType == SubsonicSync.SOURCE_TYPE) {
            runCatching { File(target.path + STREAM_SUFFIX).writeText(ServerLogin.strip(song.audioUri)) }
        }
        if (target.exists() && target.length() > 0) return@withContext SubsonicResult.Success(target)
        // Another app (or an earlier install) may already have this track in
        // Music/<Artist>/<Album>/<Artist> - <Title>.<ext>: reuse it.
        findSharedCopy(song)?.let { existing ->
            onProgress(1f)
            return@withContext SubsonicResult.Success(existing)
        }

        // Fetched into the cache when it is going to the music folder, and copied there whole.
        val partial = if (PublicDownloads.isAvailable) {
            File(context.cacheDir, target.name + ".part")
        } else {
            File(target.absolutePath + ".part")
        }
        var contentType: String? = null
        try {
            // A song the player has just streamed whole is in its cache, under this same
            // address: it is copied from there rather than fetched a second time.
            val fromPlayer = copyFromPlayerCache(context, song.audioUri, partial)
            // The row already carries the url playback would use, which is the file
            // untouched where this phone can decode it and a transcode where it cannot.
            // Fetching that exact url is what makes the kept copy play the same way.
            // The login goes on here, as it is fetched, and only for the server set up now.
            val address = (context.applicationContext as? CalmMusic)?.settingsManager
                ?.serverClient(context.resources)?.signed(song.audioUri) ?: song.audioUri
            if (!fromPlayer) http.newCall(Request.Builder().url(address).build()).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext SubsonicResult.Failure(context.getString(downloadAnswerMessage(response.code)))
                }
                val body = response.body
                    ?: return@withContext SubsonicResult.Failure(context.getString(R.string.service_subsonic_download_empty))
                contentType = body.contentType()?.toString()
                val total = body.contentLength()
                var written = 0L
                var lastPercent = -1
                partial.outputStream().use { out ->
                    body.byteStream().use { input ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            // Canceled from Downloads: stop now rather than at the end.
                            ensureActive()
                            out.write(buffer, 0, read)
                            written += read
                            if (total > 0) {
                                // A whole percent at a time; this panel cannot show more.
                                val percent = ((written * 100) / total).toInt()
                                if (percent != lastPercent) {
                                    lastPercent = percent
                                    onProgress(percent / 100f)
                                }
                            }
                        }
                    }
                }
            }
            if (PublicDownloads.isAvailable) {
                val saved = runCatching { savePublic(context, song, partial, contentType) }
                    .onFailure { android.util.Log.w("SubsonicDownloader", "could not put ${song.id} in the music folder", it) }
                    .getOrNull()
                if (saved != null) {
                    partial.delete()
                    onProgress(1f)
                    return@withContext SubsonicResult.Success(saved.file)
                }
                // A file whose kind cannot be told is not let into the music folder; it is
                // kept in the app's own, as every download was before.
            }
            // From the cache that is another filesystem, where a rename cannot reach.
            val placed = partial.renameTo(target) ||
                runCatching { partial.copyTo(target, overwrite = true).length() == partial.length() }.getOrDefault(false)
            partial.delete()
            if (!placed) {
                target.delete()
                partial.delete()
                return@withContext SubsonicResult.Failure(context.getString(R.string.service_subsonic_download_not_saved))
            }
            onProgress(1f)
            SubsonicResult.Success(target)
        } catch (e: kotlinx.coroutines.CancellationException) {
            partial.delete()
            throw e
        } catch (e: Exception) {
            partial.delete()
            android.util.Log.w("SubsonicDownloader", "download failed for ${song.id}", e)
            SubsonicResult.Failure(context.getString(R.string.service_subsonic_download_unfinished))
        }
    }

    /**
     * Copies a finished download into Music/<Artist>/<Album>/ as "Artist - Title", with the
     * extension of what it really is: its first bytes are read first, then the server's word
     * is taken. Null when neither says it is a kind of audio the phone knows.
     */
    @androidx.annotation.RequiresApi(30)
    internal fun savePublic(context: Context, song: SongEntity, file: File, contentType: String?): PublicDownloads.Saved? {
        val sniffed = PublicDownloads.sniffMimeType(file)
        val ext = PublicDownloads.extensionOf(sniffed) ?: PublicDownloads.extensionOf(contentType) ?: return null
        val mime = PublicDownloads.mimeTypeOf("x.$ext") ?: return null
        val base = PublicDownloads.safeName(
            listOf(song.artist, song.title).filter { it.isNotBlank() }.joinToString(" - "),
        ).ifBlank { "Song" }
        return PublicDownloads.save(context, file, "$base.$ext", mime, sharedRelativePath(song))
    }

    /** The shared offline layout: Music/<Artist>/<Album>/. */
    internal fun sharedRelativePath(song: SongEntity): String {
        val artist = PublicDownloads.safeName(song.artist).ifBlank { "Unknown Artist" }
        val album = PublicDownloads.safeName(song.album.orEmpty()).ifBlank { "Unknown Album" }
        return "Music/$artist/$album/"
    }

    /** An already-downloaded copy in the shared Music/<Artist>/<Album>/ folder, if any. */
    internal fun findSharedCopy(song: SongEntity): File? {
        val relative = sharedRelativePath(song)
        val dir = File(Environment.getExternalStorageDirectory(), relative)
        if (!dir.isDirectory) return null
        val base = PublicDownloads.safeName(
            listOf(song.artist, song.title).filter { it.isNotBlank() }.joinToString(" - "),
        ).ifBlank { "Song" }
        val extensions = listOf("mp3", "m4a", "aac", "flac", "ogg", "oga", "opus", "wav", "webm")
        return extensions.map { File(dir, "$base.$it") }.firstOrNull { it.isFile && it.length() > 0 }
    }

    /**
     * Takes a kept song off the phone: its copy goes, and the row it becomes -- streamed from
     * the server again, as it was before it was kept -- comes back. Null when the address it
     * streamed from was never written down (a song kept before that was done), in which case
     * the next sync adds it back.
     *
     * ⚠ This did not exist to be called. A kept song fell through to "streamed, nothing to
     * delete", so the server folder only ever grew.
     */
    fun unkeep(context: Context, row: SongEntity): SongEntity? {
        // The copy is wherever the row says: the music folder, or the app's own for one kept
        // before 2.18.0 or on Android 9 and 10.
        PublicDownloads.fileOf(row.audioUri)?.let { PublicDownloads.delete(context, it) }
        fileFor(context, row.id)?.takeIf { it.exists() }?.delete()
        val stream = streamFileFor(context, row.id)
        val url = stream?.takeIf { it.exists() }?.let { runCatching { it.readText() }.getOrNull() }
        stream?.delete()
        return url?.takeIf { it.isNotBlank() }?.let { row.copy(sourceType = SubsonicSync.SOURCE_TYPE, audioUri = it) }
    }

    /**
     * Copies a song out of the player's cache into [into], only when the cache holds every byte
     * of it: its length is known and nothing is missing. False otherwise, with nothing left
     * behind, and the song is fetched as usual.
     *
     * The player keys a song by the address it opened, without the login (PlaybackService),
     * so a song played at a lower streaming quality is under another address and is not taken
     * from here: the copy kept is always what a download would have fetched.
     */
    @androidx.annotation.OptIn(markerClass = [androidx.media3.common.util.UnstableApi::class])
    private fun copyFromPlayerCache(context: Context, address: String?, into: File): Boolean {
        if (address.isNullOrBlank()) return false
        val cache = (context.applicationContext as? CalmMusic)?.mediaCache ?: return false
        return try {
            val length = androidx.media3.datasource.cache.ContentMetadata.getContentLength(cache.getContentMetadata(address))
            if (length <= 0 || !cache.isCached(address, 0, length)) return false
            // No way to the network beneath it: a part gone from the cache meanwhile is an
            // error here, never a quiet fetch.
            val source = androidx.media3.datasource.cache.CacheDataSource(cache, null)
            var written = 0L
            try {
                source.open(
                    androidx.media3.datasource.DataSpec.Builder()
                        .setUri(android.net.Uri.parse(address))
                        .setKey(address)
                        .build(),
                )
                into.outputStream().use { out ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val read = source.read(buffer, 0, buffer.size)
                        if (read == androidx.media3.common.C.RESULT_END_OF_INPUT) break
                        out.write(buffer, 0, read)
                        written += read
                    }
                }
            } finally {
                source.close()
            }
            if (written == length) {
                true
            } else {
                into.delete()
                false
            }
        } catch (e: Exception) {
            android.util.Log.w("SubsonicDownloader", "could not copy from the player's cache", e)
            into.delete()
            false
        }
    }

    private const val STREAM_SUFFIX = ".stream"

}
