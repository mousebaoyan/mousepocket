package cn.mousebaoyan.mousepocket.forum

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import cn.mousebaoyan.mousepocket.BuildConfig
import cn.mousebaoyan.mousepocket.core.ApiException
import cn.mousebaoyan.mousepocket.core.ApiJson
import cn.mousebaoyan.mousepocket.core.HERE
import cn.mousebaoyan.mousepocket.core.Site
import cn.mousebaoyan.mousepocket.core.Upload
import cn.mousebaoyan.mousepocket.core.keptScale
import cn.mousebaoyan.mousepocket.core.status
import cn.mousebaoyan.mousepocket.data.Store
import cn.mousebaoyan.mousepocket.data.Write
import cn.mousebaoyan.mousepocket.ui.siteUrl
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.withContext
import okhttp3.MultipartBody
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okio.buffer
import okio.source

private val ADDRESS = Regex("$HERE([0-9a-f-]+)")

/**
 * Pictures on their way to the forum. The app keeps a copy of each until it is there, as the right to
 * read what was picked ends with the app, and there may be no network (docs/experience.md §8.1).
 */
class Pictures(private val context: Context, private val store: Store, private val forum: Site, private val scope: CoroutineScope) {
    private val folder get() = File(context.filesDir, "pictures").apply { mkdirs() }
    private val uploads = ConcurrentHashMap<String, Deferred<String>>()

    /** Two at a time, as each is drawn in memory. */
    private val taking = Dispatchers.IO.limitedParallelism(2)

    /** Takes a copy, and gives how a text has it until it is there; null for one larger than the forum takes. */
    suspend fun take(uri: Uri): String? = withContext(taking) {
        val picture = context.contentResolver.picture(uri) ?: return@withContext null
        val name = UUID.randomUUID().toString()
        File(folder, name).writeBytes(picture)
        HERE + name
    }

    /** Where to see one, by how a text has it. */
    fun source(address: String): Any = if (address.startsWith(HERE)) File(folder, address.removePrefix(HERE)) else siteUrl(BuildConfig.FORUM, address)

    /** Its address on the forum, which takes it now if it hasn't yet; that goes on when whoever asked has left the page. */
    suspend fun upload(address: String): String = uploads.compute(address) { _, last ->
        // One the forum won't have stays refused; whatever else went wrong is tried again.
        if (last != null && (!last.isCompleted || last.getCompletionExceptionOrNull().let { it == null || it is ApiException && !it.passes })) last
        else scope.async(Dispatchers.IO) {
            forum.read(Upload.serializer(), forum.write("POST", "/uploads", form(File(folder, address.removePrefix(HERE)).asRequestBody()))).url
        }
    }!!.await()

    private val ApiException.passes get() = status == 401 || status == 429 || status >= 500

    /** As one's avatar, which the forum cuts to a square; false for one that can't be. */
    suspend fun wear(uri: Uri): Boolean = withContext(taking) {
        val picture = try {
            context.contentResolver.picture(uri)
        } catch (_: IOException) {
            null
        }
        if (picture != null) forum.write("PUT", "/me/avatar", form(picture.toRequestBody()))
        picture != null
    }

    private fun form(picture: RequestBody) = MultipartBody.Builder().setType(MultipartBody.FORM).addFormDataPart("file", "picture", picture).build()

    /** A text as the forum takes it, with all of its pictures there. */
    suspend fun settle(markdown: String): String =
        ADDRESS.findAll(markdown).map { it.value }.distinct().toList().fold(markdown) { text, address -> text.replace(address, upload(address)) }

    /** The same for a reply or a draft that is to be sent. */
    suspend fun settle(write: Write): Write {
        var body = write.body?.toString()?.takeIf { HERE in it } ?: return write
        for (address in ADDRESS.findAll(body).map { it.value }.distinct().toList()) try {
            body = body.replace(address, upload(address))
        } catch (e: ApiException) {
            // A reply is turned down for a picture the forum won't have; a draft goes without it.
            if (write.slot == null || e.passes) throw e
            body = body.replace(Regex("(?:\\\\n)*!\\[]\\($address\\)"), "")
        }
        return write.copy(body = ApiJson.parseToJsonElement(body))
    }

    /** Leaves only those that something written and not sent yet still has. */
    suspend fun tidy() = withContext(Dispatchers.IO) {
        val named = store.written().flatMapTo(HashSet()) { text -> ADDRESS.findAll(text).map { it.groupValues[1] } }
        // One just taken may not be in its draft yet.
        val old = System.currentTimeMillis() - 3600_000
        for (file in folder.listFiles().orEmpty()) if (file.name !in named && file.lastModified() < old) file.delete()
    }

    /** Whoever wrote with them has signed out. */
    fun forget() {
        folder.deleteRecursively()
    }
}

/** What the forum reads and how large. */
private val READ_THERE = setOf("image/jpeg", "image/png", "image/webp", "image/gif", "image/avif")
private const val MOST_THERE = 20 * 1024 * 1024L

/** As the phone has it, or drawn anew where its camera made it in a format of its own or many times larger than the forum keeps; null for one larger than it takes. */
private fun ContentResolver.picture(uri: Uri): ByteArray? {
    /** Null past [most], and no more of it is read then: there are files larger than the app has memory for. */
    fun read(most: Long) = (openInputStream(uri) ?: throw IOException("Can't read $uri")).source().buffer().use { if (it.request(most + 1)) null else it.readByteArray() }
    val type = getType(uri)
    // One that moves would be left standing still.
    if (type == "image/gif") return read(MOST_THERE)
    if (type in READ_THERE) read(3_000_000)?.let { return it }
    val bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(this, uri)) { decoder, info, _ ->
        val scale = keptScale(info.size.width, info.size.height)
        if (scale < 1) decoder.setTargetSize((info.size.width * scale).roundToInt().coerceAtLeast(1), (info.size.height * scale).roundToInt().coerceAtLeast(1))
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
    }
    return ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }.toByteArray()
}
