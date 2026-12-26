package cn.mousebaoyan.mousepocket.forum

import android.net.Uri
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.insert
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.text.TextRange
import cn.mousebaoyan.mousepocket.Pocket
import cn.mousebaoyan.mousepocket.core.ApiException
import cn.mousebaoyan.mousepocket.core.HERE
import cn.mousebaoyan.mousepocket.core.Items
import cn.mousebaoyan.mousepocket.core.Writer
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** A picture with what is being written: [address] is how the text has it, null until a copy is taken, or for good when that can't be. */
data class Attached(val source: Any, val address: String? = null, val going: Boolean = false, val error: String? = null)

/** Pictures added at one time. */
const val AT_ONCE = 9

private val MENTION = Regex("""\[@([^\]]+)]\(/u/(\d+)\)""")
/**
 * What someone is writing. Mentions show as @小满 and pictures as pictures, and only become Markdown
 * when it is sent or kept.
 */
@Stable
class Composer(private val pocket: Pocket) {
    val text = TextFieldState()
    val images = mutableStateListOf<Attached>()
    private val mentioned = mutableStateMapOf<String, Int>()

    /** Who might be meant by the @ being typed. */
    var suggested by mutableStateOf<List<Writer>>(emptyList())
        private set

    val isBlank get() = text.text.isBlank() && images.none { it.address != null || it.going }
    /** Something to send, and no picture still being copied. */
    val ready get() = !isBlank && images.none { it.address == null && it.going }

    /** As the forum takes it. */
    fun markdown(): String {
        var body = text.text.toString().trim()
        for ((name, id) in mentioned) body = body.replace(Regex("@${Regex.escape(name)}(?=\\s|$|[，。！？、：])")) { "[@$name](/u/$id)" }
        return withPictures(body, images.mapNotNull { it.address })
    }

    /** This, in place of what was here; but for a picture just picked, which has yet to have its copy. */
    fun show(markdown: String) {
        val (body, pictures) = splitPictures(markdown)
        val coming = images.filter { it.address == null && it.going }
        images.clear()
        images.addAll(pictures.map { Attached(pocket.pictures.source(it), it) } + coming)
        for (picture in pictures) if (picture.startsWith(HERE)) pocket.scope.launch(Dispatchers.Main) { upload(picture) }
        mentioned.clear()
        val words = MENTION.replace(body) { found ->
            mentioned[found.groupValues[1]] = found.groupValues[2].toIntOrNull() ?: return@replace found.value
            "@${found.groupValues[1]}"
        }
        text.setTextAndPlaceCursorAtEnd(words)
        suggested = emptyList()
    }

    /** While an @ is being typed, asks who might be meant. */
    suspend fun suggest() = snapshotFlow { text.text.toString().take(text.selection.start).substringAfterLast('@', "") }.collectLatest { word ->
        suggested = if (word.length !in 1..12 || word.any { it.isWhitespace() }) emptyList() else try {
            pocket.forum.get<Items<Writer>>("/users", "q" to word).items
        } catch (_: IOException) {
            emptyList()
        } catch (_: ApiException) {
            emptyList()
        }
    }

    fun mention(user: Writer) {
        mentioned[user.display_name] = user.id
        text.edit {
            val cursor = selection.start
            val at = asCharSequence().toString().lastIndexOf('@', cursor - 1).coerceAtLeast(0)
            replace(at, cursor, "@${user.display_name} ")
        }
        suggested = emptyList()
    }

    /** Puts [before] and [after] around what is selected, or at the cursor. */
    fun wrap(before: String, after: String = before) = text.edit {
        val (from, to) = selection.min to selection.max
        insert(to, after)
        insert(from, before)
        selection = TextRange(from + before.length, to + before.length)
    }

    /** Starts the line the cursor is on with [mark]. */
    fun startLine(mark: String) = text.edit {
        insert(asCharSequence().toString().lastIndexOf('\n', selection.start - 1) + 1, mark)
    }

    fun attach(uris: List<Uri>) {
        // Phones without the system's own picker let someone choose any number.
        if (uris.size > AT_ONCE) pocket.say("一次最多添加 $AT_ONCE 张图片")
        for (uri in uris.take(AT_ONCE)) {
            val image = Attached(uri, going = true)
            images += image
            // By the app, as the page may be left at once.
            pocket.scope.launch(Dispatchers.Main) {
                val address = try {
                    pocket.pictures.take(uri)
                } catch (_: SecurityException) {
                    return@launch change(image) { copy(going = false, error = "无法读取这张图片，请重新选择") }
                } catch (_: IOException) {
                    return@launch change(image) { copy(going = false, error = "无法打开这张图片") }
                } ?: return@launch change(image) { copy(going = false, error = "图片超过 20 MB，无法发送") }
                change(image) { copy(address = address) }
                upload(address)
            }
        }
    }

    /** Ahead of sending, which then takes no time; what goes wrong now is tried again then. */
    private suspend fun upload(address: String) {
        // Taken off again meanwhile.
        if (images.none { it.address == address }) return
        fun show(now: String, new: Attached.() -> Attached) = images.find { it.address == now }?.let { change(it, new) }
        show(address) { copy(going = true) }
        var there = address
        var error: String? = null
        try {
            there = pocket.pictures.upload(address)
        } catch (_: IOException) {
        } catch (e: ApiException) {
            error = e.message
        } finally {
            show(address) { copy(address = there, going = false, error = error) }
        }
    }

    private fun change(image: Attached, new: Attached.() -> Attached) {
        val i = images.indexOf(image)
        if (i >= 0) images[i] = image.new()
    }

    /** Until each picture just picked has its copy, or can't have one. */
    suspend fun copied() {
        snapshotFlow { images.none { it.address == null && it.going } }.first { it }
    }
}
