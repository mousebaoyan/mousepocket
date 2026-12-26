package cn.mousebaoyan.mousepocket.forum

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import cn.mousebaoyan.mousepocket.core.Block
import cn.mousebaoyan.mousepocket.core.Rich
import cn.mousebaoyan.mousepocket.core.Style
import cn.mousebaoyan.mousepocket.ui.Folds
import cn.mousebaoyan.mousepocket.ui.LocalNavigator
import cn.mousebaoyan.mousepocket.ui.Mark
import cn.mousebaoyan.mousepocket.ui.Palette
import cn.mousebaoyan.mousepocket.ui.Photo
import cn.mousebaoyan.mousepocket.ui.Rule
import cn.mousebaoyan.mousepocket.ui.Screen
import cn.mousebaoyan.mousepocket.ui.TextAction
import cn.mousebaoyan.mousepocket.ui.Turning
import cn.mousebaoyan.mousepocket.ui.Type
import cn.mousebaoyan.mousepocket.ui.Unfold
import cn.mousebaoyan.mousepocket.ui.Words
import cn.mousebaoyan.mousepocket.ui.clickable
import cn.mousebaoyan.mousepocket.ui.colors
import cn.mousebaoyan.mousepocket.ui.combinedClickable
import cn.mousebaoyan.mousepocket.ui.middle
import cn.mousebaoyan.mousepocket.ui.openLink
import cn.mousebaoyan.mousepocket.ui.rememberCopy
import coil3.compose.AsyncImage
import kotlin.math.roundToInt

/** Behind code, tables and what else stands apart within a text, whatever that lies on. */
val LocalInset = compositionLocalOf<Color?> { null }

private val inset: Color @Composable get() = LocalInset.current ?: colors.bubble

/** What a long press does around here, for a picture, which takes all presses on it, to do the same. */
val LocalHold = compositionLocalOf<(() -> Unit)?> { null }

/** How large someone likes floors, on top of the phone's own size. */
val LocalTextScale = staticCompositionLocalOf { 1f }

@Composable
private fun reading(style: TextStyle = Type.body): TextStyle {
    val scale = LocalTextScale.current
    return if (scale == 1f) style else style.copy(fontSize = style.fontSize * scale)
}

/** What a floor says, drawn with the app's own parts. */
@Composable
fun BodyView(blocks: List<Block>, modifier: Modifier = Modifier, style: TextStyle = Type.body, spacing: Int = 10) {
    Column(modifier, Arrangement.spacedBy(spacing.dp)) {
        for (block in blocks) BlockView(block, style, blocks)
    }
}

/** The same a block at a time, for what goes on for long. */
fun LazyListScope.body(blocks: List<Block>) = items(blocks.size, { "block $it" }, { blocks[it]::class }) { at ->
    Box(Modifier.padding(top = if (blocks[at] is Block.Heading) 20.dp else 12.dp)) { BlockView(blocks[at], Type.body.copy(lineHeight = 1.65.em), blocks) }
}

@Composable
private fun BlockView(block: Block, style: TextStyle, all: List<Block>) {
    when (block) {
        is Block.Paragraph -> RichText(block.text, style)
        is Block.Heading -> RichText(block.text, style.copy(fontSize = if (block.level <= 2) 19.sp else 17.sp, lineHeight = 1.4.em, fontWeight = FontWeight.SemiBold), Modifier.padding(top = 4.dp))
        is Block.Items -> Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            block.items.forEachIndexed { i, item ->
                Row {
                    val mark = when {
                        item.checked != null -> if (item.checked == true) "☑" else "☐"
                        block.first != null -> "${block.first!! + i}."
                        else -> "•"
                    }
                    Words(mark, Modifier.widthIn(min = 20.dp).padding(end = 6.dp), reading(style), if (item.checked == true) colors.teal else colors.soft)
                    BodyView(item.blocks, Modifier.weight(1f), style, 5)
                }
            }
        }
        is Block.Quote -> {
            val line = colors.line
            // Drawn, not laid out beside it: asking how high a quote gets costs twice as much for each one inside another.
            BodyView(
                block.blocks, Modifier.drawBehind { drawRoundRect(line, size = Size(3.dp.toPx(), size.height), cornerRadius = CornerRadius(2.dp.toPx())) }.padding(start = 13.dp),
                style.copy(color = colors.soft),
            )
        }
        is Block.Callout -> Callout(block, style)
        is Block.Code -> CodeView(block)
        is Block.Table -> TableView(block, style)
        is Block.Image -> ImageView(block, all)
        is Block.Rule -> Rule(Modifier.padding(vertical = 4.dp))
        is Block.Formula -> Text(
            block.text, Modifier.fillMaxWidth().background(inset, RoundedCornerShape(10.dp)).horizontalScroll(rememberScrollState()).padding(12.dp),
            style = Type.small.copy(fontFamily = FontFamily.Monospace), softWrap = false,
        )
    }
}

@Composable
fun RichText(text: Rich, style: TextStyle, modifier: Modifier = Modifier, lines: Int = Int.MAX_VALUE) {
    val context = LocalContext.current
    val navigator = LocalNavigator.current
    var shown by remember(text) { mutableStateOf(false) }
    val palette = colors
    val ink = LocalContentColor.current
    val words = remember(text, shown, palette, ink) {
        text.annotated(palette, ink, shown, onReveal = { shown = !shown }, onLink = { navigator.openLink(context, it) }, onUser = { navigator.open(Screen.User(it)) })
    }
    Text(words, modifier.middle(style.fontSize), style = reading(style), maxLines = lines)
}

private fun Rich.annotated(
    palette: Palette, ink: Color, shown: Boolean, onReveal: () -> Unit, onLink: (String) -> Unit, onUser: (Int) -> Unit,
): AnnotatedString = buildAnnotatedString {
    append(text)
    val linked = TextLinkStyles(SpanStyle(palette.teal))
    for ((start, end, style) in spans) when (style) {
        Style.Bold -> addStyle(SpanStyle(fontWeight = FontWeight.Bold), start, end)
        Style.Italic -> addStyle(SpanStyle(fontStyle = FontStyle.Italic), start, end)
        Style.Strike -> addStyle(SpanStyle(textDecoration = TextDecoration.LineThrough), start, end)
        Style.Mark -> addStyle(SpanStyle(background = palette.apricot.copy(alpha = if (palette.dark) 0.5f else 0.55f)), start, end)
        Style.Code -> addStyle(SpanStyle(fontFamily = FontFamily.Monospace, fontSize = 0.92.em, background = ink.copy(alpha = 0.08f)), start, end)
        Style.Raised -> addStyle(SpanStyle(baselineShift = BaselineShift.Superscript, fontSize = 0.75.em), start, end)
        Style.Spoiler -> {
            if (!shown) addStyle(SpanStyle(color = Color.Transparent, background = ink.copy(alpha = 0.85f)), start, end)
            else addStyle(SpanStyle(background = ink.copy(alpha = 0.12f)), start, end)
            addLink(LinkAnnotation.Clickable("spoiler", TextLinkStyles()) { onReveal() }, start, end)
        }
        is Style.Link -> addLink(LinkAnnotation.Clickable(style.url, linked) { onLink(style.url) }, start, end)
        is Style.Mention -> addLink(LinkAnnotation.Clickable("@", linked) { onUser(style.userId) }, start, end)
        is Style.Token -> tokenColor(style.kind, palette)?.let { addStyle(SpanStyle(it), start, end) }
    }
}

private fun tokenColor(kind: String, palette: Palette): Color? = when (kind) {
    "comment", "quote", "meta" -> palette.soft
    "keyword", "selector-tag", "literal", "type", "built_in" -> palette.clay
    "string", "regexp", "addition" -> palette.teal
    "number", "symbol", "attr", "attribute", "variable" -> if (palette.dark) Color(0xFFB9A3E3) else Color(0xFF6D48A8)
    "title", "function", "section", "name" -> if (palette.dark) Color(0xFF93B4F7) else Color(0xFF2F5FA8)
    else -> null
}

private val CALLOUTS = mapOf("tip" to "💡", "important" to "📌", "warning" to "⚠️", "caution" to "⛔", "note" to "📝", "fold" to "")

@Composable
private fun Callout(block: Block.Callout, style: TextStyle) {
    var open by rememberSaveable(block.title.text) { mutableStateOf(!block.folds || block.open) }
    val loud = block.kind == "warning" || block.kind == "caution"
    Column(
        Modifier.fillMaxWidth().background(if (loud) colors.clayWash else if (LocalInset.current != null) inset else colors.tealWash, RoundedCornerShape(12.dp)).padding(horizontal = 13.dp, vertical = 10.dp),
    ) {
        Row(
            Modifier.fillMaxWidth().then(if (block.folds) Modifier.clickable(shows = false, onClickLabel = if (open) "收起" else "展开") { open = !open } else Modifier),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CALLOUTS[block.kind]?.takeIf { it.isNotEmpty() }?.let { Words("$it ", style = reading(style)) }
            RichText(block.title, style.copy(fontWeight = FontWeight.SemiBold), Modifier.weight(1f))
            if (block.folds) Turning(open)
        }
        Folds(open) { BodyView(block.blocks, Modifier.padding(top = 6.dp), style) }
    }
}

private const val LONG_CODE = 24

@Composable
private fun CodeView(block: Block.Code) {
    val copy = rememberCopy()
    val lines = remember(block) { block.text.text.count { it == '\n' } + 1 }
    var all by rememberSaveable(block.text.text) { mutableStateOf(lines <= LONG_CODE) }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(inset)) {
        Row(Modifier.fillMaxWidth().padding(start = 13.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Words(block.language ?: "代码", style = Type.tiny, color = colors.soft)
            TextAction("复制", { copy(block.text.text) }, Modifier.padding(horizontal = 13.dp))
        }
        Box(Modifier.horizontalScroll(rememberScrollState()).padding(start = 13.dp, end = 13.dp, bottom = 12.dp)) {
            val palette = colors
            val ink = colors.ink
            val words = remember(block, palette) { block.text.annotated(palette, ink, true, {}, {}, {}) }
            Text(
                words, Modifier.semantics { contentDescription = "代码，$lines 行" }, softWrap = false, maxLines = if (all) Int.MAX_VALUE else LONG_CODE - 4,
                style = reading(Type.small.copy(fontFamily = FontFamily.Monospace)),
            )
        }
        if (!all) Unfold("展开全部 $lines 行", false, { all = true })
    }
}

@Composable
private fun TableView(block: Block.Table, style: TextStyle) {
    val columns = block.rows.maxOfOrNull { it.size } ?: return
    // Two columns share the width, as a background does; more scroll sideways.
    val narrow = columns <= 2
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).border(1.dp, colors.line, RoundedCornerShape(12.dp))
            .then(if (narrow) Modifier else Modifier.horizontalScroll(rememberScrollState())),
    ) {
        block.rows.forEachIndexed { r, row ->
            Row(if (r == 0) Modifier.background(inset) else Modifier) {
                for (c in 0 until columns) {
                    val cell = row.getOrNull(c) ?: Rich("")
                    RichText(
                        cell, style.copy(fontSize = 14.sp, fontWeight = if (r == 0) FontWeight.SemiBold else null),
                        (if (narrow) Modifier.weight(if (c == 0) 0.38f else 0.62f) else Modifier.width(132.dp)).padding(horizontal = 11.dp, vertical = 8.dp),
                    )
                }
            }
            if (r < block.rows.size - 1) Rule()
        }
    }
}

private val HIGHEST = 460.dp

/** The place of a picture: all of it as wide as there is room for and no higher than most of a screen, or of one much longer than that its top. */
private fun Modifier.framed(ratio: Float, widest: Dp) = layout { measurable, constraints ->
    val room = minOf(constraints.maxWidth, widest.roundToPx())
    val height = minOf((room / ratio).roundToInt(), HIGHEST.roundToPx())
    val width = if (ratio < LONG) room else minOf((height * ratio).roundToInt(), room)
    val placed = measurable.measure(Constraints.fixed(width, height))
    layout(width, height) { placed.place(0, 0) }
}

/** Longer than any phone's screen, for its width. */
private const val LONG = 0.42f

@Composable
private fun ImageView(block: Block.Image, all: List<Block>) {
    val navigator = LocalNavigator.current
    val images = remember(all) { all.filterIsInstance<Block.Image>().map { Photo(it.src, it.large) } }
    // Where nothing says how large it is, its place is as large as it turns out to be.
    var found by remember(block.src) { mutableFloatStateOf(4f / 3) }
    val ratio = if (block.width > 0 && block.height > 0) block.width.toFloat() / block.height else found
    Box {
        AsyncImage(
            block.src, block.alt.ifEmpty { if (block.long) "长图" else "图片" },
            // A screenshot of a whole chat is shown by its top; tapping shows it all.
            Modifier.framed(ratio, if (block.width in 1..240) block.width.dp else 520.dp)
                .clip(RoundedCornerShape(12.dp)).background(inset)
                .combinedClickable(onClickLabel = "查看大图", onLongClick = LocalHold.current, onLongClickLabel = "更多") { navigator.open(Screen.Images(images, images.indexOfFirst { it.large == block.large }.coerceAtLeast(0))) },
            contentScale = ContentScale.Crop, alignment = Alignment.TopCenter,
            onSuccess = { it.painter.intrinsicSize.run { if (width > 0 && height > 0) found = width / height } },
        )
        if (block.long) Words(
            "长图", Modifier.align(Alignment.BottomEnd).padding(6.dp).clip(RoundedCornerShape(5.dp)).background(Color.Black.copy(alpha = 0.55f)).padding(horizontal = 6.dp, vertical = 1.dp),
            Type.tiny, Color.White,
        )
    }
}
