package com.stickerbook.app.ui

import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.border
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import com.stickerbook.app.data.Library
import com.stickerbook.app.data.Sticker
import com.stickerbook.app.notes.NoteArt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date

private val Paper = Color(0xFFF3EFE6)
private val PaperHi = Color(0xFFFBF8F2)
private val PaperLo = Color(0xFFE9E3D6)
private val PaperInk = Color(0xFF2D2A25)
private val CardInk: Color get() = Color(0xFFF2F2F2).ui
private val CardDanger = Color(0xFFFF7A5C)
private val CardAccent = Color(0xFFFF5A36)

private fun paperBrush(size: Size) = Brush.radialGradient(listOf(PaperHi, PaperLo), center = Offset(size.width * 0.3f, size.height * 0.2f), radius = size.maxDimension * 1.1f)

/** A torn sticky-note outline, the same one the board sticker uses. */
private fun tornShape(id: String) = GenericShape { size, _ ->
    val t = NoteArt.tear(id)
    t.pts.forEachIndexed { i, (u, v) -> if (i == 0) moveTo(u * size.width, v * size.height) else lineTo(u * size.width, v * size.height) }
    close()
}

/**
 * Tap a sticker: it grows out of the board into a card.
 * Photos sit on a paper card that flips over to a lined back (a note, the date, its tags).
 * Notes open as their torn paper: read them, tick to-dos, tap to edit, or go full screen.
 */
@Composable
fun StickerCard(vm: BoardViewModel, p: Animatable<Float, AnimationVector1D>, onPlusOrigin: () -> Offset) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val keyboard = LocalSoftwareKeyboardController.current
    var shown by remember { mutableStateOf<String?>(null) }
    var full by remember { mutableStateOf<ImageBitmap?>(null) }
    var isNote by remember { mutableStateOf(false) }
    var isGroup by remember { mutableStateOf(false) }
    var noteVal by remember { mutableStateOf(TextFieldValue("")) }
    var backText by remember { mutableStateOf("") }
    var editing by remember { mutableStateOf(false) }
    var focus by remember { mutableStateOf(false) }
    var skipFinish by remember { mutableStateOf(false) }
    val flip = remember { Animatable(0f) }
    // a scrapbook page and its pieces are one card: moving between them zooms the content in place
    // (into the piece you tapped, or back out to the page) instead of closing and reopening the card
    val swap = remember { Animatable(1f) }
    var swapIn by remember { mutableStateOf(true) }   // true: into a piece; false: back out to the page
    var swapB by remember { mutableStateOf(false) }   // second half: the new content arriving
    var swapAt by remember { mutableStateOf(Offset.Unspecified) } // the piece's spot on screen
    var contentBox by remember { mutableStateOf(androidx.compose.ui.geometry.Rect.Zero) }
    val pieceAt = remember { HashMap<String, Offset>() }
    // shared element: the sticker's own picture flies from the board into the card (and back)
    var fly by remember { mutableStateOf(false) }
    var slot by remember { mutableStateOf(androidx.compose.ui.geometry.Rect.Zero) }   // the card's picture area, in root px
    var overlayAt by remember { mutableStateOf(Offset.Zero) }
    fun canFly(id: String): Boolean {
        val st = vm.noteFor(id) ?: return false
        return !st.isNote && !vm.timeline && vm.draft?.id != id && vm.positions[id] != null && vm.images[id] != null
    }

    LaunchedEffect(vm.cardId) {
        val id = vm.cardId
        if (id != null) {
            val s = vm.noteFor(id)
            val prev = shown
            val goingIn = prev != null && prev != id && vm.openedFromPage == prev
            val goingOut = prev != null && prev != id && s?.isGroup == true && prev in s.parts
            val inPlace = (goingIn || goingOut) && p.value > 0.5f
            if (inPlace) {
                swapIn = goingIn; swapB = false
                swapAt = if (goingIn) vm.cardOrigin else pieceAt[prev] ?: Offset.Unspecified
                keyboard?.hide()
                // the picture loads while the current content zooms away, so nothing waits
                val pre = kotlinx.coroutines.coroutineScope {
                    val out = launch { swap.animateTo(0f, tween(150, easing = FastOutLinearInEasing)) }
                    val img = if (s?.isNote == true) null else withContext(Dispatchers.IO) { BitmapFactory.decodeFile(Library.fullFile(ctx, id).path)?.asImageBitmap() }
                    out.join(); img
                }
                // save the one we're leaving
                if (!skipFinish) { if (isNote) vm.finishNote(prev!!, noteVal.text) else if (!isGroup) vm.setBackNote(prev!!, backText) }
                isGroup = s?.isGroup == true
                shown = id; isNote = s?.isNote == true; focus = false; skipFinish = false; flip.snapTo(0f)
                if (isNote) {
                    vm.noteOpened(id)
                    val md = s?.md ?: ""
                    noteVal = TextFieldValue(md, TextRange(md.length)); editing = md.isBlank(); full = null
                } else { backText = s?.note ?: ""; editing = false; full = pre }
                swapB = true
                swap.animateTo(1f, spring(dampingRatio = 0.86f, stiffness = 420f))
                return@LaunchedEffect
            }
            swap.snapTo(1f); swapB = false
            fly = canFly(id)
            // going straight to another card: save the one we're leaving
            if (prev != null && prev != id && !skipFinish) { if (isNote) vm.finishNote(prev, noteVal.text) else if (!isGroup) vm.setBackNote(prev, backText) }
            isGroup = s?.isGroup == true
            shown = id; isNote = s?.isNote == true; focus = false; skipFinish = false; flip.snapTo(0f)
            if (isNote) {
                vm.noteOpened(id)
                val md = s?.md ?: ""
                noteVal = TextFieldValue(md, TextRange(md.length)); editing = md.isBlank(); full = null
            } else {
                backText = s?.note ?: ""; editing = false
                full = withContext(Dispatchers.IO) { BitmapFactory.decodeFile(Library.fullFile(ctx, id).path)?.asImageBitmap() }
            }
            vm.flying = if (fly) id else null
            p.snapTo(0f)
            p.animateTo(1f, if (fly) spring(dampingRatio = 0.84f, stiffness = 300f) else spring(dampingRatio = 0.72f, stiffness = 380f))
        } else if (shown != null) {
            val old = shown!!
            keyboard?.hide()
            if (!skipFinish) { if (isNote) vm.finishNote(old, noteVal.text) else if (!isGroup) vm.setBackNote(old, backText) }
            focus = false
            // back to the board: fly home if it's on the board (and not being deleted), else shrink away as before
            fly = !skipFinish && canFly(old) && flip.value < 90f
            vm.flying = if (fly) old else null
            p.animateTo(0f, if (fly) spring(dampingRatio = 0.9f, stiffness = 420f) else tween(320, easing = FastOutLinearInEasing))
            vm.flying = null; fly = false
            shown = null; full = null; editing = false
        }
    }
    // a page that was redrawn (a piece edited or removed) shows its new picture
    LaunchedEffect(vm.pageVersion) { val id = shown; if (isGroup && id != null) full = withContext(Dispatchers.IO) { BitmapFactory.decodeFile(Library.fullFile(ctx, id).path)?.asImageBitmap() } }
    // a pack that got its photo, name or price while its card is open
    LaunchedEffect(vm.linkVersion) { val id = shown; if (id != null && vm.noteFor(id)?.isLink == true) withContext(Dispatchers.IO) { BitmapFactory.decodeFile(Library.fullFile(ctx, id).path)?.asImageBitmap() }?.let { full = it } }
    // saves while you type
    LaunchedEffect(noteVal.text) { val id = shown; if (isNote && id != null) { delay(700); vm.typeNote(id, noteVal.text) } }
    LaunchedEffect(backText) { val id = shown; if (!isNote && id != null) { delay(700); vm.setBackNote(id, backText) } }

    BackHandler(enabled = shown != null && vm.cardId != null) {
        when {
            focus -> focus = false
            isNote && editing && noteVal.text.isNotBlank() -> { editing = false; keyboard?.hide() }
            flip.targetValue > 90f -> scope.launch { flip.animateTo(0f, spring(dampingRatio = 0.6f, stiffness = 300f)) }
            else -> vm.closeCard()
        }
    }

    val id = shown ?: return
    val s = vm.noteFor(id)
    val isDraft = vm.draft?.id == id
    val origin = run {
        val pos = vm.positions[id]; val v = vm.view
        if (pos != null) Offset(v.x + pos.x * vm.density * v.z, v.y + pos.y * vm.density * v.z) else if (isDraft || vm.cardOrigin == Offset.Zero) onPlusOrigin() else vm.cardOrigin
    }
    val f = p.value

    if (focus && isNote && s != null) {
        FullNote(s, noteVal, { noteVal = it }, editing, { editing = it }, { line -> vm.toggleTask(id, line); noteVal = TextFieldValue(com.stickerbook.app.notes.Md.toggle(noteVal.text, line)) }, onClose = { focus = false })
        return
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color(0xFF08080A).ui.copy(alpha = 0.5f * f.coerceIn(0f, 1f)))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { vm.closeCard() },
        contentAlignment = Alignment.Center,
    ) {
        BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing), contentAlignment = Alignment.Center) {
            val cx = constraints.maxWidth / 2f; val cy = constraints.maxHeight / 2f
            val boxMaxH = maxHeight
            val film = s != null && s.isLink && s.ltype == "Movie"
            val paperH = min(340.dp, boxMaxH - 150.dp).coerceAtLeast(170.dp)
            Column(
                Modifier
                    .padding(24.dp)
                    .widthIn(max = if (isGroup) 560.dp else 420.dp)
                    .fillMaxWidth()
                    .graphicsLayer {
                        if (fly) {
                            alpha = ((f - 0.2f) / 0.8f).coerceIn(0f, 1f)
                        } else {
                            translationX = (origin.x - cx) * (1 - f)
                            translationY = (origin.y - cy) * (1 - f)
                            val sc = 0.3f + 0.7f * f
                            scaleX = sc; scaleY = sc
                            alpha = f.coerceIn(0f, 1f)
                        }
                    }
                    .animateContentSize(spring(dampingRatio = 0.86f, stiffness = 420f))
                    .glass(RoundedCornerShape(36.dp), 20.dp, 1.0f)
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { }
                    .padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 18.dp),
            ) {
              Column(
                Modifier
                    .onGloballyPositioned { contentBox = it.boundsInRoot() }
                    .graphicsLayer {
                        val t = swap.value
                        if (t >= 1f) return@graphicsLayer
                        // into a piece: the page zooms toward it, then the piece grows out of that spot.
                        // back out: the piece shrinks back into its spot, then the page settles from slightly zoomed in.
                        val sc = if (!swapB) { if (swapIn) 1f + 0.1f * (1 - t) else 1f - 0.3f * (1 - t) }
                                 else { if (swapIn) 0.7f + 0.3f * t else 1.1f - 0.1f * t }
                        scaleX = sc; scaleY = sc
                        alpha = t.coerceIn(0f, 1f)
                        val b = contentBox
                        if (swapAt != Offset.Unspecified && b.width > 0f && b.height > 0f) {
                            transformOrigin = androidx.compose.ui.graphics.TransformOrigin(
                                ((swapAt.x - b.left) / b.width).coerceIn(0f, 1f), ((swapAt.y - b.top) / b.height).coerceIn(0f, 1f),
                            )
                        }
                    },
              ) {
                // while it flies, the card's own copy waits hidden underneath
                val hideImg = fly && p.isRunning
                Box(
                    (if (s != null && s.isGroup) Modifier.fillMaxWidth().heightIn(max = (boxMaxH - 190.dp).coerceAtLeast(200.dp)).aspectRatio(1f / s.ar)
                    else Modifier.fillMaxWidth().height(paperH)).onGloballyPositioned { slot = it.boundsInRoot() }
                ) {
                    if (s != null && s.isGroup) {
                        PageView(vm, s, if (hideImg) null else full ?: vm.images[id]) { piece, at -> pieceAt[piece] = at }
                    } else if (s != null && isNote) {
                        NotePaper(s, noteVal, { noteVal = it }, editing, { editing = it }, { line ->
                            vm.toggleTask(id, line)
                            noteVal = TextFieldValue(com.stickerbook.app.notes.Md.toggle(noteVal.text, line))
                        }, onFocus = { focus = true })
                    } else if (s != null) {
                        PhotoFlip(vm, s, full ?: vm.images[id], flip, backText, { if (it.length <= 600) backText = it }, film, hideImg) { vm.setLinkTitle(id, it) }
                    }
                }
                if (s?.isGroup == true) Text(
                    "Tap a piece to open it", color = Color(0xFFA9A9B0).ui, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
                // the handwritten caption that sits under it on the board
                if (s != null && !isDraft) {
                    var cap by remember(id) { mutableStateOf(s.caption) }
                    Row(Modifier.fillMaxWidth().padding(top = 12.dp).height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BasicTextField(
                        cap, { if (it.length <= 80) { cap = it.replace("\n", " "); vm.setCaption(id, cap) } },
                        Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(Color.White.ui.copy(alpha = 0.06f))
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        singleLine = true,
                        textStyle = TextStyle(fontFamily = Hand, fontWeight = FontWeight.Bold, fontSize = 24.sp, color = Color(0xFFF7F1E4).ui, textAlign = androidx.compose.ui.text.style.TextAlign.Center),
                        cursorBrush = SolidColor(Color(0xFFF7F1E4).ui),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { keyboard?.hide() }),
                        decorationBox = { inner ->
                            Box(contentAlignment = Alignment.Center) {
                                if (cap.isEmpty()) Text("Add a caption…", style = TextStyle(fontFamily = Hand, fontSize = 24.sp, color = Color(0x80F7F1E4).ui), maxLines = 1)
                                inner()
                            }
                        },
                    )
                    if (s.isLink && s.ltype == "Product") PriceField(id, s.price, Modifier.width(128.dp).fillMaxHeight()) { vm.setPrice(id, it) }
                    }
                }
                if (s != null && s.day.isNotEmpty()) DateRow(s, vm.today)
                Spacer(Modifier.height(16.dp))
                // in All it's deleted everywhere; in your own collection (or on a page) it only comes off there
                val fromPage = vm.openedFromPage
                val deleteLabel = if (isDraft) "Discard" else if (fromPage != null || vm.removesOnly) "Remove" else "Delete"
                val onDelete: () -> Unit = {
                    if (isDraft) { noteVal = TextFieldValue(""); vm.closeCard() }
                    else {
                        skipFinish = true
                        vm.closeCard()
                        scope.launch { delay(340); vm.delete(id, fromPage = fromPage) } // the card shrinks back first, then it peels
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (s?.isGroup == true) {
                        CardButton(Modifier.weight(1f), "Unmerge", Icons.Split, Color.White.ui.copy(alpha = 0.1f), CardInk) {
                            skipFinish = true; vm.closeCard(); scope.launch { delay(340); vm.unmerge(id) }
                        }
                    } else if (s?.isLink == true) {
                        CardButton(Modifier.weight(1f), "Open", Icons.Open, Color(0xFFF2F2F2).ui, Color(0xFF111111).ui) {
                            val i = vm.openIntent(id)
                            if (i == null || runCatching { ctx.startActivity(i) }.isFailure) vm.showToast("No app can open this link", null)
                        }
                        CardButton(Modifier.weight(1f), "Share", Icons.Share, Color.White.ui.copy(alpha = 0.1f), CardInk) {
                            runCatching { ctx.startActivity(vm.shareIntent(id)) }
                        }
                    } else if (!isDraft) {
                        CardButton(Modifier.weight(1f), "Save", Icons.Download, Color(0xFFF2F2F2).ui, Color(0xFF111111).ui) { vm.download(id) }
                        CardButton(Modifier.weight(1f), "Share", Icons.Share, Color.White.ui.copy(alpha = 0.1f), CardInk) {
                            runCatching { ctx.startActivity(vm.shareIntent(id)) }
                        }
                    }
                    CardButton(Modifier.weight(1f), deleteLabel, Icons.Trash, Color.White.ui.copy(alpha = 0.1f), CardDanger, onDelete)
                }
              }
            }
        }
        // the flight: from its spot on the board (its size, its tilt) to the picture on the card
        val flyImg = vm.images[id]
        if (fly && p.isRunning && s != null && flyImg != null && slot.width > 0f) {
            val pos = vm.positions[id]
            if (pos != null) {
                val dens = vm.density
                val inset = if (s.isGroup) floatArrayOf(0f, 0f, 0f, 0f) else floatArrayOf(26f * dens, 26f * dens, 26f * dens, 30f * dens)
                androidx.compose.foundation.Canvas(Modifier.fillMaxSize().onGloballyPositioned { overlayAt = it.boundsInRoot().topLeft }) {
                    val t = p.value
                    val v = vm.view
                    // from: the sticker on the board
                    val bw = Packer.widthOf(s.ar) * vm.sizeK(s) * dens * v.z; val bh = bw * s.ar
                    val fc = Offset(v.x + pos.x * dens * v.z, v.y + pos.y * dens * v.z) - overlayAt
                    // to: the picture fitted inside the card's slot
                    val aw = slot.width - inset[0] - inset[2]; val ah = slot.height - inset[1] - inset[3]
                    val ar = flyImg.height.toFloat() / flyImg.width
                    val tw = if (ah / aw > ar) aw else ah / ar; val th = tw * ar
                    val tc = Offset(slot.left + inset[0] + aw / 2, slot.top + inset[1] + ah / 2) - overlayAt
                    fun lerp(a: Float, b: Float) = a + (b - a) * t
                    val w = lerp(bw, tw); val h = lerp(bh, th)
                    val c = Offset(lerp(fc.x, tc.x), lerp(fc.y, tc.y))
                    val lift = kotlin.math.sin(t.coerceIn(0f, 1f) * Math.PI.toFloat()) // highest mid-flight
                    rotate(lerp(s.r, 0f), c) {
                        // its shadow, falling further away as it lifts
                        drawImage(
                            flyImg, dstOffset = androidx.compose.ui.unit.IntOffset((c.x - w / 2).toInt(), (c.y - h / 2 + (6f + 18f * lift) * dens).toInt()),
                            dstSize = androidx.compose.ui.unit.IntSize(w.toInt().coerceAtLeast(1), h.toInt().coerceAtLeast(1)),
                            alpha = 0.28f, colorFilter = ColorFilter.tint(Color.Black),
                        )
                        drawImage(
                            flyImg, dstOffset = androidx.compose.ui.unit.IntOffset((c.x - w / 2).toInt(), (c.y - h / 2).toInt()),
                            dstSize = androidx.compose.ui.unit.IntSize(w.toInt().coerceAtLeast(1), h.toInt().coerceAtLeast(1)),
                            filterQuality = androidx.compose.ui.graphics.FilterQuality.Medium,
                        )
                    }
                }
            }
        }
    }
}

// ---------- photo: front and back ----------
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PhotoFlip(vm: BoardViewModel, s: Sticker, img: ImageBitmap?, flip: Animatable<Float, AnimationVector1D>, backText: String, onBackText: (String) -> Unit, film: Boolean = false, hideImg: Boolean = false, onTitle: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    val buzz = rememberBuzz()
    val r = flip.value
    val back = r > 90f
    Box(Modifier.fillMaxSize()) {
        // front: the sticker stuck on a paper card
        if (!back) Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { rotationY = r; cameraDistance = 14f * density }
                .shadow(14.dp, RoundedCornerShape(22.dp))
                .clip(RoundedCornerShape(22.dp))
                .drawBehind { drawRect(Paper); drawRect(paperBrush(size)) }
                .padding(start = 26.dp, end = 26.dp, top = 26.dp, bottom = 30.dp),
            contentAlignment = Alignment.Center,
        ) {
            if (img != null && !hideImg) {
                Image(img, null, Modifier.fillMaxSize().offset(y = 2.dp), contentScale = ContentScale.Fit, colorFilter = ColorFilter.tint(Color(0x30302010)))
                val isHero = vm.isHero(s.id)
                val holo = rememberInfiniteTransition(label = "holo").animateFloat(0f, 1f, infiniteRepeatable(tween(3200, delayMillis = 450, easing = LinearEasing)), label = "h")
                Image(
                    img, "Sticker",
                    Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
                        drawContent()
                        if (!isHero || Tone.dial) return@drawWithContent
                        // the hero's rainbow sheen sweeping across, inside the sticker's own shape
                        val q = (holo.value / 0.7f).coerceAtMost(1f)
                        val c = size.width * (1.6f - 2.2f * q)
                        val L = 0.45f * size.maxDimension; val mid = Offset(c, size.height / 2)
                        drawRect(
                            Brush.linearGradient(
                                0f to Color.Transparent, 0.18f to Color(0x6BFF3C96), 0.32f to Color(0x73FFC828), 0.45f to Color(0xB3FFFFFF),
                                0.58f to Color(0x7328E6AA), 0.72f to Color(0x733CA0FF), 0.86f to Color(0x6BAA5AFF), 1f to Color.Transparent,
                                start = mid - Offset(0.91f * L, 0.41f * L), end = mid + Offset(0.91f * L, 0.41f * L),
                            ),
                            blendMode = BlendMode.SrcAtop,
                        )
                    },
                    contentScale = ContentScale.Fit,
                )
            }
        }
        // ★ makes it a favourite, in every collection it's in
        if (!back) {
            val fav = vm.isFavourite(s.id)
            val src = remember { MutableInteractionSource() }
            Box(
                Modifier.align(Alignment.TopStart).padding(10.dp).then(rememberPressScale(src, 0.86f)).size(36.dp).clip(CircleShape)
                    .background(if (fav && Tone.dial) SolidColor(Color(0xFFE8442A)) else if (fav) Brush.linearGradient(listOf(Color(0xFFFF5FA2), Color(0xFFFFB340), Color(0xFF3AD6A8), Color(0xFF5AA8FF), Color(0xFFA66BFF))) else SolidColor(Color(0x172D2A25)))
                    .clickable(interactionSource = src, indication = null, onClickLabel = if (fav) "Remove from favourites" else "Add to favourites") { vm.toggleHero(s.id) },
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Star, null, Modifier.size(18.dp), tint = if (fav) Color.White else PaperInk) }
            // films: seen, a punched hole (the poster gets one too)
            if (film) {
                val seen = s.watched > 0
                val src2 = remember { MutableInteractionSource() }
                val bg by androidx.compose.animation.animateColorAsState(if (seen) Color(0xFFD8402F) else Color(0x172D2A25), tween(200), label = "seenBg")
                Box(
                    Modifier.align(Alignment.TopStart).padding(start = 10.dp, top = 54.dp).then(rememberPressScale(src2, 0.86f)).size(36.dp).clip(CircleShape).background(bg)
                        .clickable(interactionSource = src2, indication = null, onClickLabel = if (seen) "Mark as not seen" else "Mark as seen") { vm.toggleWatched(s.id) },
                    contentAlignment = Alignment.Center,
                ) { Punch(seen, if (seen) Color.White else PaperInk) }
            }
        }
        // back: lined paper with a note, the date and the tags
        if (back) Column(
            Modifier
                .fillMaxSize()
                .graphicsLayer { rotationY = r - 180f; cameraDistance = 14f * density }
                .shadow(14.dp, RoundedCornerShape(22.dp))
                .clip(RoundedCornerShape(22.dp))
                .drawBehind { drawRect(Paper); drawRect(paperBrush(size)) },
        ) {
            val lineH = 34.sp
            val noteTop = if (s.isLink) 10.dp else 56.dp
            if (s.isLink) LinkTitle(s, onTitle)
            // films: what it is (from its page), and your stars, handwritten
            if (film) {
                LaunchedEffect(s.id) { vm.filmDetails(s.id) }
                if (s.info.isNotBlank()) Text(
                    s.info, color = Color(0xFF6C6455), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, lineHeight = 17.sp, maxLines = 2,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 8.dp),
                )
                Row(Modifier.padding(start = 18.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    for (i in 1..5) {
                        val on = i <= s.rating
                        val k by animateFloatAsState(if (on) 1f else 0.82f, Motion.pop(), label = "star$i")
                        Text(
                            "★", color = if (on) Color(0xFFD8402F) else PaperInk.copy(alpha = 0.16f), fontSize = 28.sp,
                            modifier = Modifier
                                .graphicsLayer { scaleX = k; scaleY = k; rotationZ = (i * 37 % 11 - 5).toFloat() } // a little uneven, like drawn by hand
                                .clip(CircleShape)
                                .clickable(onClickLabel = "$i star" + if (i > 1) "s" else "") { vm.rate(s.id, i) }
                                .padding(horizontal = 4.dp),
                        )
                    }
                    if (s.rating == 0) Text("Your rating", style = TextStyle(fontFamily = Hand, fontSize = 20.sp, color = Color(0xFFA59D8D)), modifier = Modifier.padding(start = 8.dp))
                }
            }
            BasicTextField(
                backText, onBackText,
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .drawBehind {
                        val lh = lineH.toPx(); var y = noteTop.toPx() + lh - 2.dp.toPx()
                        while (y < size.height) { drawLine(Color(0x245A503C), Offset(0f, y), Offset(size.width, y), 1.dp.toPx()); y += lh }
                    }
                    .padding(start = 24.dp, end = 24.dp, top = noteTop, bottom = 8.dp),
                textStyle = TextStyle(fontFamily = Hand, fontWeight = FontWeight.Medium, fontSize = 26.sp, lineHeight = lineH, color = PaperInk),
                cursorBrush = SolidColor(PaperInk),
                decorationBox = { inner -> Box { if (backText.isEmpty()) Text("Write something on the back…", style = TextStyle(fontFamily = Hand, fontSize = 26.sp, lineHeight = lineH, color = Color(0xFFA59D8D))); inner() } },
            )
            Tags(vm, s)
            if (s.isLink) Text(
                s.url.removePrefix("https://").removePrefix("http://").removePrefix("www."),
                color = Color(0xFF6C6455), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 6.dp),
            )
            Text(
                "Added " + DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(s.t)),
                color = Color(0xFF8F8676), fontSize = 12.sp, modifier = Modifier.padding(start = 24.dp, bottom = 12.dp, top = 4.dp),
            )
        }
        // turn it over (a film turns over from its tool row, and back from here)
        Row(
            Modifier
                .align(Alignment.TopEnd)
                .padding(10.dp)
                .height(36.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(Color(0x172D2A25))
                .clickable { buzz(Buzz.Tick); scope.launch { flip.animateTo(if (flip.targetValue > 90f) 0f else 180f, spring(dampingRatio = 0.62f, stiffness = 260f)) } }
                .padding(start = 10.dp, end = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(Icons.Flip, null, Modifier.size(17.dp), tint = PaperInk)
            Text(if (back) "Sticker" else "Note", color = PaperInk, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            if (!back && s.note.isNotBlank()) Box(Modifier.size(7.dp).clip(CircleShape).background(CardAccent))
        }
    }
}


/** A scrapbook page, large: tap a piece and it lifts off the tape and opens its own card. */
@Composable
private fun PageView(vm: BoardViewModel, page: Sticker, img: ImageBitmap?, onPieceAt: (String, Offset) -> Unit = { _, _ -> }) {
    val buzz = rememberBuzz()
    val scope = rememberCoroutineScope()
    val parts = vm.partsOf(page)
    val lay = remember(page.id, parts.map { it.id to it.caption.isNotBlank() }) { com.stickerbook.app.notes.ScrapArt.layout(page.id, parts.map { it.id to it.ar }, com.stickerbook.app.notes.ScrapArt.captionedOf(parts)) }
    var lifting by remember { mutableStateOf<String?>(null) }
    val lift = remember { Animatable(0f) }
    val ctx = LocalContext.current
    // the pieces' own pictures (they aren't on the board, so they're read here)
    val pieceImgs by androidx.compose.runtime.produceState(emptyMap<String, ImageBitmap>(), page.id, parts.map { it.id }) {
        value = withContext(Dispatchers.IO) {
            parts.mapNotNull { pt -> BitmapFactory.decodeFile(Library.smallFile(ctx, pt.id).path)?.let { pt.id to it.asImageBitmap() } }.toMap()
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val k = minOf(constraints.maxWidth / lay.w, constraints.maxHeight / lay.h)
        val pw = lay.w * k; val ph = lay.h * k
        val dens = androidx.compose.ui.platform.LocalDensity.current
        Box(Modifier.size(with(dens) { pw.toDp() }, with(dens) { ph.toDp() })) {
            if (img != null) {
                Image(img, null, Modifier.fillMaxSize().offset(y = 6.dp).blur(14.dp, androidx.compose.ui.draw.BlurredEdgeTreatment.Unbounded), colorFilter = ColorFilter.tint(Color(0x66000000)))
                Image(img, "Scrapbook page", Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
            }
            for (pc in lay.pieces) {
                val part = parts.find { it.id == pc.id } ?: continue
                var centre by remember(pc.id) { mutableStateOf(Offset.Zero) }
                val on = lifting == pc.id
                Box(
                    Modifier
                        .offset { androidx.compose.ui.unit.IntOffset(((pc.cx - pc.w / 2) * k).toInt(), ((pc.cy - pc.h / 2) * k).toInt()) }
                        .size(with(dens) { (pc.w * k).toDp() }, with(dens) { (pc.h * k).toDp() })
                        .onGloballyPositioned { centre = it.boundsInRoot().center; onPieceAt(pc.id, centre) }
                        .graphicsLayer {
                            val l = if (on) lift.value else 0f
                            rotationZ = Math.toDegrees(pc.a.toDouble()).toFloat() * (1 - 0.7f * l)
                            scaleX = 1 + 0.12f * l; scaleY = 1 + 0.12f * l
                            translationY = -14f * density * l
                        }
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() }, indication = null,
                            onClickLabel = if (part.isNote) "Open note" else if (part.isLink) "Open link" else "Open photo",
                        ) {
                            if (lifting != null) return@clickable
                            lifting = pc.id
                            Sfx.peel(); buzz(Buzz.Lift)
                            scope.launch {
                                // it starts lifting off the tape and the card zooms in on it at once: one motion
                                launch { lift.snapTo(0f); lift.animateTo(1f, tween(180, easing = FastOutSlowInEasing)) }
                                delay(60)
                                vm.openPiece(page.id, pc.id, centre)
                                delay(400); lifting = null; lift.snapTo(0f)
                            }
                        }
                ) {
                    // while it lifts, the piece itself rises off the page
                    if (on) (pieceImgs[pc.id] ?: vm.images[pc.id])?.let { Image(it, null, Modifier.fillMaxSize()) }
                }
            }
        }
    }
}

/** A link's title on the back of its card: found automatically, yours to change. */
@Composable
private fun LinkTitle(s: Sticker, onTitle: (String) -> Unit) {
    var t by remember(s.id, s.title) { mutableStateOf(s.title) }
    BasicTextField(
        t, { t = it.take(140) },
        Modifier
            .fillMaxWidth()
            .padding(start = 24.dp, end = 110.dp, top = 54.dp)
            .onFocusChanged { if (!it.isFocused && t.isNotBlank() && t != s.title) onTitle(t) },
        singleLine = true,
        textStyle = TextStyle(color = PaperInk, fontSize = 18.sp, fontWeight = FontWeight.Bold),
        cursorBrush = SolidColor(PaperInk),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { if (t.isNotBlank()) onTitle(t) }),
    )
    Box(Modifier.padding(horizontal = 24.dp).fillMaxWidth().height(1.5.dp).background(PaperInk.copy(alpha = 0.18f)))
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Tags(vm: BoardViewModel, s: Sticker) {
    var adding by remember(s.id) { mutableStateOf(false) }
    var text by remember(s.id) { mutableStateOf("") }
    val tags = s.tags
    FlowRow(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (tags == null) Text("Finding tags…", color = Color(0xFF8F8676), fontSize = 12.sp, modifier = Modifier.padding(vertical = 6.dp, horizontal = 4.dp))
        for (t in tags ?: emptyList()) Row(
            Modifier.height(28.dp).clip(RoundedCornerShape(14.dp)).background(Color(0x142D2A25)).padding(start = 10.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("#" + t, color = PaperInk, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Box(Modifier.size(22.dp).clip(CircleShape).clickable(onClickLabel = "Remove tag $t") { vm.removeTag(s.id, t) }, contentAlignment = Alignment.Center) {
                Icon(Icons.Close, null, Modifier.size(12.dp), tint = PaperInk.copy(alpha = 0.6f))
            }
        }
        if (adding) {
            val fr = remember { FocusRequester() }
            LaunchedEffect(Unit) { fr.requestFocus() }
            BasicTextField(
                text, { text = it.take(30) },
                Modifier.height(28.dp).widthIn(min = 80.dp, max = 160.dp).clip(RoundedCornerShape(14.dp)).background(Color.White.copy(alpha = 0.7f)).padding(horizontal = 10.dp, vertical = 5.dp).focusRequester(fr),
                singleLine = true,
                textStyle = TextStyle(color = PaperInk, fontSize = 13.sp, fontWeight = FontWeight.SemiBold),
                cursorBrush = SolidColor(PaperInk),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { vm.addTag(s.id, text); text = ""; adding = false }),
            )
        } else Box(
            Modifier.height(28.dp).clip(RoundedCornerShape(14.dp)).background(Color(0x0D2D2A25)).clickable { adding = true }.padding(horizontal = 10.dp),
            contentAlignment = Alignment.Center,
        ) { Text("+ Tag", color = PaperInk.copy(alpha = 0.7f), fontSize = 12.sp, fontWeight = FontWeight.SemiBold) }
    }
}

// ---------- notes ----------
@Composable
private fun NotePaper(
    s: Sticker, value: TextFieldValue, onValue: (TextFieldValue) -> Unit, editing: Boolean, setEditing: (Boolean) -> Unit,
    onToggle: (Int) -> Unit, onFocus: () -> Unit,
) {
    val (pc, gc) = NoteArt.colors(s.col)
    val paper = Color(pc); val glue = Color(gc)
    val shape = remember(s.id) { tornShape(s.id) }
    Box(
        Modifier
            .fillMaxSize()
            .shadow(16.dp, shape)
            .clip(shape)
            .drawBehind {
                drawRect(paper)
                drawRect(Brush.verticalGradient(listOf(glue, paper), 0f, 58.dp.toPx()), size = Size(size.width, 58.dp.toPx()))
                drawRect(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.3f), Color.Transparent), Offset(size.width * 0.3f, size.height * 0.2f), size.maxDimension * 0.8f))
            },
    ) {
        NoteBody(paper, value, onValue, editing, setEditing, onToggle, big = false)
        RoundTool(Modifier.align(Alignment.TopEnd).padding(10.dp), "Focus mode", Icons.Expand, onFocus)
    }
}

/** Focus mode: the note fills the screen, in bigger writing. */
@Composable
private fun FullNote(
    s: Sticker, value: TextFieldValue, onValue: (TextFieldValue) -> Unit, editing: Boolean, setEditing: (Boolean) -> Unit,
    onToggle: (Int) -> Unit, onClose: () -> Unit,
) {
    val (pc, gc) = NoteArt.colors(s.col)
    val paper = Color(pc)
    val grow = remember { Animatable(0.94f) }
    LaunchedEffect(Unit) { grow.animateTo(1f, spring(dampingRatio = 0.7f, stiffness = 420f)) }
    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer { scaleX = grow.value; scaleY = grow.value; alpha = ((grow.value - 0.94f) / 0.06f).coerceIn(0.5f, 1f) }
            .drawBehind { drawRect(paper); drawRect(Brush.verticalGradient(listOf(Color(gc), paper), 0f, 120.dp.toPx())) }
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { }
            .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        Box(Modifier.fillMaxSize().widthIn(max = 720.dp).align(Alignment.TopCenter)) {
            NoteBody(paper, value, onValue, editing, setEditing, onToggle, big = true)
            Text(
                "%,d characters".format(value.text.length),
                color = NoteInk.copy(alpha = 0.5f), fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.align(Alignment.TopStart).padding(start = 26.dp, top = 22.dp),
            )
            RoundTool(Modifier.align(Alignment.TopEnd).padding(12.dp), "Leave focus mode", Icons.Shrink, onClose)
        }
    }
}

@Composable
private fun NoteBody(
    paper: Color, value: TextFieldValue, onValue: (TextFieldValue) -> Unit, editing: Boolean, setEditing: (Boolean) -> Unit,
    onToggle: (Int) -> Unit, big: Boolean,
) {
    val top = if (big) 64.dp else 56.dp
    val side = if (big) 26.dp else 24.dp
    Box(Modifier.fillMaxSize()) {
        if (editing) {
            val fr = remember { FocusRequester() }
            LaunchedEffect(Unit) { delay(80); runCatching { fr.requestFocus() } }
            BasicTextField(
                value, { onValue(continueList(value, it)) },
                Modifier.fillMaxSize().padding(start = side, end = side, top = top, bottom = 64.dp).focusRequester(fr),
                textStyle = TextStyle(fontFamily = Hand, fontWeight = FontWeight.Medium, fontSize = if (big) 25.sp else 23.sp, lineHeight = if (big) 33.sp else 30.sp, color = NoteInk),
                cursorBrush = SolidColor(NoteInk),
                decorationBox = { inner ->
                    Box {
                        if (value.text.isEmpty()) Text(
                            "Write anything…  **bold**, *italic*, - [ ] to-do",
                            style = TextStyle(fontFamily = Hand, fontSize = if (big) 25.sp else 23.sp, color = NoteInk.copy(alpha = 0.42f)),
                        )
                        inner()
                    }
                },
            )
            Toolbar(Modifier.align(Alignment.BottomCenter).padding(10.dp).fillMaxWidth(), paper, value, onValue) { setEditing(false) }
        } else {
            Column(
                Modifier
                    .fillMaxSize()
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { setEditing(true) }
                    .verticalScroll(rememberScrollState())
                    .padding(start = side, end = side, top = top, bottom = 30.dp),
            ) {
                if (value.text.isBlank()) Text("Tap to write…", style = TextStyle(fontFamily = Hand, fontSize = 25.sp, color = NoteInk.copy(alpha = 0.42f)))
                else MdView(value.text, if (big) 28.sp else 25.sp, onToggle)
            }
        }
    }
}

@Composable
private fun Toolbar(modifier: Modifier, paper: Color, v: TextFieldValue, onValue: (TextFieldValue) -> Unit, onDone: () -> Unit) {
    Row(
        modifier.clip(RoundedCornerShape(14.dp)).background(paper),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Tool("Heading", { Text("H", color = NoteInk, fontSize = 16.sp, fontWeight = FontWeight.Bold) }) { onValue(linePrefix(v, "h")) }
        Tool("Bold", { Text("B", color = NoteInk, fontSize = 16.sp, fontWeight = FontWeight.Bold) }) { onValue(wrap(v, "**")) }
        Tool("Italic", { Text("I", color = NoteInk, fontSize = 17.sp, fontStyle = FontStyle.Italic, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold) }) { onValue(wrap(v, "*")) }
        Tool("Strikethrough", { Text("S", color = NoteInk, fontSize = 16.sp, fontWeight = FontWeight.Bold, textDecoration = TextDecoration.LineThrough) }) { onValue(wrap(v, "~~")) }
        Tool("Bulleted list", { Icon(Icons.Bullets, null, Modifier.size(19.dp), tint = NoteInk) }) { onValue(linePrefix(v, "li")) }
        Tool("Checklist", { Icon(Icons.Checklist, null, Modifier.size(19.dp), tint = NoteInk) }) { onValue(linePrefix(v, "task")) }
        Spacer(Modifier.weight(1f))
        Box(
            Modifier.height(38.dp).clip(RoundedCornerShape(12.dp)).background(NoteInk).clickable(onClick = onDone).padding(horizontal = 14.dp),
            contentAlignment = Alignment.Center,
        ) { Text("Done", color = paper, fontSize = 14.sp, fontWeight = FontWeight.SemiBold) }
    }
}

@Composable
private fun Tool(label: String, content: @Composable () -> Unit, onClick: () -> Unit) {
    Box(
        Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(NoteInk.copy(alpha = 0.09f)).clickable(onClickLabel = label, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { content() }
}

@Composable
private fun RoundTool(modifier: Modifier, label: String, icon: ImageVector, onClick: () -> Unit) {
    Box(
        modifier.size(38.dp).clip(CircleShape).background(NoteInk.copy(alpha = 0.09f)).clickable(onClickLabel = label, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, label, Modifier.size(18.dp), tint = NoteInk) }
}

/** Seen: a punched hole, filled once it's punched. */
@Composable
private fun Punch(seen: Boolean, c: Color) {
    val k by animateFloatAsState(if (seen) 1f else 0f, Motion.pop(), label = "punch")
    Box(Modifier.size(20.dp).border(1.6.dp, c, CircleShape).padding(3.dp), contentAlignment = Alignment.Center) {
        Box(Modifier.fillMaxSize().graphicsLayer { scaleX = k; scaleY = k; alpha = k.coerceIn(0f, 1f) }.clip(CircleShape).background(c))
    }
}

@Composable
private fun CardButton(modifier: Modifier, text: String, icon: ImageVector, bg: Color, fg: Color, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    val buzz = rememberBuzz()
    Row(
        modifier.then(rememberPressScale(src, 0.95f)).height(52.dp).clip(RoundedCornerShape(26.dp)).background(bg)
            .clickable(interactionSource = src, indication = androidx.compose.material3.ripple()) { buzz(Buzz.Tap); onClick() },
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, Modifier.size(20.dp), tint = fg)
        Spacer(Modifier.width(6.dp))
        Text(text, color = fg, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

/** When and where, and the ways there: its task and the map. */
@Composable
private fun DateRow(s: Sticker, today: java.time.LocalDate) {
    val ctx = LocalContext.current; val buzz = rememberBuzz()
    val day = com.stickerbook.app.dates.DateWords.day(s.day) ?: return; val time = com.stickerbook.app.dates.DateWords.hour(s.time)
    var task by remember(s.id) { mutableStateOf<String?>(null) }
    LaunchedEffect(s.id) { task = withContext(Dispatchers.IO) { com.stickerbook.app.todo.TodoStore.load(ctx).find { it.sticker == s.id }?.id } }
    Row(Modifier.fillMaxWidth().padding(top = 12.dp, start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(com.stickerbook.app.dates.DateWords.spoken(day, time, today), color = CardInk, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            if (s.place.isNotEmpty()) Text(s.place, color = Color(0xFFA9A9B0).ui, fontSize = 13.sp, maxLines = 2)
        }
        @Composable fun way(t: String, on: () -> Unit) = Text(t, style = TextStyle(fontFamily = DialMono, fontSize = 11.sp, color = CardInk), modifier = Modifier.clip(RoundedCornerShape(16.dp)).clickable { buzz(Buzz.Tick); runCatching(on) }.padding(horizontal = 10.dp, vertical = 14.dp))
        if (s.place.isNotEmpty()) way("MAP") { ctx.startActivity(com.stickerbook.app.todo.Reminder.map(s.place)) }
        task?.let { t -> way("TASK") { ctx.startActivity(com.stickerbook.app.OpenScreen.intent(ctx, com.stickerbook.app.OpenScreen.TASKS).putExtra(com.stickerbook.app.OpenScreen.TASK, t)) } }
    }
}
