package com.stickerbook.app.ui

import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.imePadding
import androidx.compose.ui.graphics.Path
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculateCentroidSize
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.runtime.State
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.positionChanged
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateOffsetAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.runtime.key
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.zIndex
import androidx.compose.foundation.gestures.drag
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.togetherWith
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.ui.layout.layout
import androidx.compose.animation.core.VectorConverter
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.stickerbook.app.data.Library
import com.stickerbook.app.data.Sticker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private val Board = Color(0xFF1F1F21)
private val Glass: Color get() = Color(0xB848484C).ui
private val Ink: Color get() = Color(0xFFF2F2F2).ui
private val Soft: Color get() = Color(0xFF8E8E93).ui
private val Accent = Color(0xFFFF5A36)
/** Full pages (Settings, the tour): solid, never see-through */
private val PageBg: Color get() = if (Tone.dial) Color(dialPal.bg) else if (Tone.light) Color(0xFFF3F1EC) else Color(0xFF0F0F11)
private val CardBg: Color get() = if (Tone.dial) Color(dialPal.paper) else if (Tone.light) Color.White else Color(0xFF1C1C20)
private val Hairline: Color get() = if (Tone.light) Color.Black.copy(alpha = 0.07f) else Color.White.copy(alpha = 0.06f)
private val Danger = Color(0xFFFF7A5C)
private val Fab = 62.dp

@Composable
fun BoardScreen(vm: BoardViewModel, onGallery: () -> Unit, onCamera: () -> Unit, onUnlockChosen: () -> Unit, onBackup: () -> Unit, onRestore: () -> Unit, onRemind: () -> Unit = {}) {
    val ctx = LocalContext.current
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    var sheetOpen by remember { mutableStateOf(false) }
    var touring by remember { mutableStateOf(!vm.tourSeen()) }
    // where the corner buttons sit on screen, for the tour's spotlight
    val marks = remember { androidx.compose.runtime.mutableStateMapOf<String, androidx.compose.ui.geometry.Rect>() }
    var menuOpen by remember { mutableStateOf(false) }
    var picking by remember { mutableStateOf(false) } // choosing stickers from All
    var plusCenter by remember { mutableStateOf(Offset.Zero) }
    var ripple by remember { mutableStateOf<Offset?>(null) }
    val card = remember { Animatable(0f) }
    val searchK by animateFloatAsState(if (vm.searching) 0.6f else 0f, tween(240), label = "searchBlur")
    // buttons go quiet after a few seconds without a touch, but stay readable and work on the first tap
    var touches by remember { mutableStateOf(0) }
    var idle by remember { mutableStateOf(false) }
    LaunchedEffect(touches, vm.cardId, sheetOpen, menuOpen, vm.searching, vm.timeline, vm.linkSheet, touring) {
        idle = false; delay(4500)
        idle = !touring && vm.cardId == null && !sheetOpen && !menuOpen && !vm.searching && vm.query.isEmpty() && vm.typeFilter == null && !vm.linkSheet
    }
    val btnA by animateFloatAsState(if (idle) 0.55f else 1f, tween(if (idle) 700 else 200), label = "buttons")
    // one slow clock for every sticker's glint (read only while drawing)
    val glint = rememberInfiniteTransition(label = "glint").animateFloat(0f, 1f, infiniteRepeatable(tween(11000, easing = LinearEasing)), label = "t")
    // the light follows the time of day
    var hour by remember { mutableStateOf(nowHour()) }
    LaunchedEffect(Unit) { while (true) { delay(60_000); hour = nowHour() } }
    val boardA by animateFloatAsState(if (vm.timeline) 0f else 1f, tween(320), label = "board")
    // switching collections: the new board is ready at once, and just settles in with a quick fade
    val switchA = remember { androidx.compose.animation.core.Animatable(1f) }
    var seenCol by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(vm.data.current?.id) {
        val c = vm.data.current?.id
        if (seenCol != null && c != seenCol) { switchA.snapTo(0.35f); switchA.animateTo(1f, tween(180)) }
        seenCol = c
    }

    BackHandler(enabled = touring) { vm.tourDone(); touring = false }
    BackHandler(enabled = picking || vm.cardId != null || sheetOpen || menuOpen || vm.searching || vm.linkSheet || vm.timeline) {
        when {
            picking -> picking = false
            vm.linkSheet -> vm.linkSheet = false
            vm.cardId != null -> vm.closeCard()
            menuOpen -> menuOpen = false
            sheetOpen -> sheetOpen = false
            vm.searching -> vm.closeSearch()
            else -> vm.closeTimeline()
        }
    }

    val buzz = rememberBuzz()
    LaunchedEffect(Unit) { vm.buzzes.collect { buzz(it) } }
    LaunchedEffect(vm.tlCue) { if (vm.tlCue) buzz(Buzz.Tick) }

    // a one-time hint once there is something to search
    // hiding or showing the movies happens before your eyes, or at once when you leave
    LaunchedEffect(sheetOpen) { if (!sheetOpen) vm.settleFilms(true) }
    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_PAUSE) { vm.settleFilms(false) }
    LaunchedEffect(vm.currentStickers.size) {
        val prefs = ctx.getSharedPreferences("hints", android.content.Context.MODE_PRIVATE)
        if (vm.currentStickers.size >= 3 && !prefs.getBoolean("search", false)) {
            prefs.edit().putBoolean("search", true).apply()
            delay(1800); vm.showToast("Tip: long-press an empty spot to search", null)
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .drawBehind { drawDaylight(hour) }
            .onSizeChanged { vm.onScreen(Size(it.width.toFloat(), it.height.toFloat()), density.density) }
            .pointerInput(Unit) { awaitPointerEventScope { while (true) { val e = awaitPointerEvent(PointerEventPass.Initial); if (e.type == PointerEventType.Press) touches++ } } }
    ) {
        // ---------- the infinite canvas ----------
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = boardA * switchA.value }
                .blur((22 * max(card.value, searchK)).dp)
                .drawBehind { drawDots(vm.view, density.density, if (idle) 0.45f else 1f) }
                .pointerInput(Unit) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        if (vm.timeline) return@awaitEachGesture
                        vm.gestureStart()
                        var zoom = 1f; var pan = Offset.Zero; var past = false
                        val slop = viewConfiguration.touchSlop
                        do {
                            val ev = awaitPointerEvent()
                            // a sticker under one finger can claim a drag; two fingers are always the board's pinch
                            if (ev.changes.count { it.pressed } < 2 && ev.changes.any { it.isConsumed }) break
                            val zc = ev.calculateZoom(); val pc = ev.calculatePan()
                            if (!past) {
                                zoom *= zc; pan += pc
                                val span = ev.calculateCentroidSize(useCurrent = false)
                                if (abs(1 - zoom) * span > slop || pan.getDistance() > slop) past = true
                            }
                            if (past) {
                                if (zc != 1f || pc != Offset.Zero) { sheetOpen = false; menuOpen = false; vm.gesture(ev.calculateCentroid(useCurrent = false), pc, zc) }
                                ev.changes.forEach { if (it.positionChanged()) it.consume() }
                            }
                        } while (ev.changes.any { it.pressed })
                        if (past) vm.gestureEnd()
                    }
                }
                .pointerInput(Unit) {
                    detectTapGestures(
                        onTap = { menuOpen = false; sheetOpen = false },
                        onLongPress = { at ->
                            menuOpen = false; sheetOpen = false
                            buzz(Buzz.Thud)
                            ripple = at
                            vm.searching = true
                        },
                    )
                }
        ) {
            for (s in vm.currentStickers) {
                val pos = vm.positions[s.id]
                val img = vm.images[s.id]
                if (pos != null && img != null) key(s.id) { StickerOnBoard(vm, s, pos, img, density.density, dim = false, glint = glint) }
            }
            ripple?.let { at -> key(at) { Ripple(at) { ripple = null } } }
        }

        // first open: the dots ripple out from the centre until the board is ready
        AnimatedVisibility(vm.booting, Modifier.fillMaxSize(), enter = fadeIn(tween(1)), exit = fadeOut(tween(420))) { BootShine(vm) }

        // "Release for timeline" while pinching out past the whole board
        AnimatedVisibility(vm.tlCue, Modifier.align(Alignment.Center), enter = fadeIn() + scaleIn(initialScale = 0.9f), exit = fadeOut()) {
            Row(
                Modifier.height(44.dp).glass(RoundedCornerShape(22.dp), 10.dp, 0.6f).padding(horizontal = 18.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) { Icon(Icons.Bullets, null, Modifier.size(18.dp), tint = Ink); Text("Release for timeline", color = Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold) }
        }
        AnimatedVisibility(vm.timeline, Modifier.fillMaxSize(), enter = fadeIn(tween(320)) + scaleIn(initialScale = 0.94f), exit = fadeOut(tween(220)) + scaleOut(targetScale = 0.96f)) {
            TimelineView(vm)
        }

        // stickers peeling off
        for (pl in vm.peels.toList()) key(pl.key) { CurlFx(pl.img, pl.center, pl.w, pl.h, pl.rot, paste = false) { vm.peelDone(pl) } }

        if (vm.currentStickers.isEmpty() && vm.current == null && vm.reading == null && vm.queue.isEmpty() && vm.peels.isEmpty()) {
            Column(
                Modifier.align(Alignment.Center).padding(40.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                val hidden = vm.data.hideFilms && vm.data.stickers.isNotEmpty()
                Text(if (hidden) "Only movies and shows here" else "Your collection is empty", color = Ink, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(6.dp))
                Text(
                    if (hidden) "They are hidden and live in Tickets. You can show them again in the settings." else "Add a photo from your gallery or camera, or write a note. Each one comes back as a sticker.",
                    color = Soft, fontSize = 15.sp, style = TextStyle(textAlign = androidx.compose.ui.text.style.TextAlign.Center),
                )
            }
        }

        // tap anywhere to close the + menu
        if (menuOpen) Box(Modifier.fillMaxSize().clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { menuOpen = false })

        // ---------- corner buttons, + menu, search ----------
        Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(16.dp)) {
            val bottomA = if (vm.carrying != null) 0.35f * btnA else btnA
            // the name makes way for the progress pill while photos are being cut out
            val busy = vm.current != null || vm.queue.isNotEmpty() || vm.reading != null
            // tap the count to step to the next collection: All, then yours, then back to All
            CountBubble(
                Modifier.align(Alignment.TopStart).graphicsLayer { alpha = btnA }.onGloballyPositioned { marks["counter"] = it.boundsInRoot() }, vm.currentStickers.size, if (busy) "" else vm.data.current?.name ?: "",
                enabled = !vm.timeline && vm.data.collections.size > 1,
            ) { menuOpen = false; sheetOpen = false; vm.nextCollection() }
            RoundButton(Modifier.align(Alignment.TopEnd).graphicsLayer { alpha = btnA }.onGloballyPositioned { marks["gear"] = it.boundsInRoot() }, if (sheetOpen) "Close settings" else "Settings", onClick = { menuOpen = false; sheetOpen = !sheetOpen }) {
                val turn by animateFloatAsState(if (sheetOpen) 90f else 0f, Motion.settle(), label = "gear")
                Icon(Icons.Gear, null, Modifier.size(28.dp).graphicsLayer { rotationZ = turn }, tint = Ink)
            }
            RoundButton(
                Modifier.align(Alignment.BottomStart).graphicsLayer { alpha = bottomA }.onGloballyPositioned { val b = it.boundsInRoot(); plusCenter = b.center; marks["plus"] = b },
                if (menuOpen) "Close menu" else "Add", onClick = { sheetOpen = false; menuOpen = !menuOpen },
            ) {
                val turn by animateFloatAsState(if (menuOpen) 45f else 0f, Motion.pop(), label = "plus")
                Icon(Icons.Plus, null, Modifier.size(28.dp).graphicsLayer { rotationZ = turn }, tint = Ink)
            }
            RoundButton(Modifier.align(Alignment.BottomEnd).graphicsLayer { alpha = bottomA }.onGloballyPositioned { marks["camera"] = it.boundsInRoot() }, "Take a photo", onClick = { sheetOpen = false; menuOpen = false; onCamera() }) { LineIcon(Icons.Camera) }
            ProgressPill(vm, Modifier.align(Alignment.TopCenter).padding(top = (Fab - 46.dp) / 2))

            AnimatedVisibility(
                visible = menuOpen,
                modifier = Modifier.align(Alignment.BottomStart).padding(bottom = Fab + 12.dp),
                enter = scaleIn(initialScale = 0.8f, transformOrigin = TransformOrigin(0.1f, 1f)) + fadeIn(),
                exit = scaleOut(targetScale = 0.85f, transformOrigin = TransformOrigin(0.1f, 1f)) + fadeOut(),
            ) {
                Column(
                    Modifier.widthIn(min = 170.dp).glass(RoundedCornerShape(24.dp), 10.dp, 1.0f).padding(6.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    MenuItem(Icons.Gallery, "Photo") { menuOpen = false; onGallery() }
                    MenuItem(Icons.Pen, "Note") { menuOpen = false; vm.newNote(plusCenter) }
                    MenuItem(Icons.LinkIcon, "Link") { menuOpen = false; vm.linkSheet = true }
                    if (vm.data.current?.isAll == false) MenuItem(Icons.Checklist, "From All") { menuOpen = false; picking = true }
                }
            }

        }

        // ---------- search: a spotlight card over the blurred board (long-press the board) ----------
        AnimatedVisibility(vm.searching, Modifier.fillMaxSize(), enter = fadeIn(tween(200)), exit = fadeOut(tween(180))) {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = if (Tone.light) 0.18f else 0.42f))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { vm.closeSearch() })
        }
        AnimatedVisibility(
            vm.searching, Modifier.align(Alignment.TopCenter),
            enter = fadeIn(tween(200)) + slideInVertically(Motion.settle()) { -it / 6 } + scaleIn(initialScale = 0.96f),
            exit = fadeOut(tween(160)) + scaleOut(targetScale = 0.97f),
        ) { Spotlight(vm) }

        // ---------- photos popping in and flying into the pill ----------
        for (t in vm.flights.toList()) key(t.id) { Flight(vm, t) }

        // ---------- collections + widget settings ----------
        AnimatedVisibility(
            visible = sheetOpen,
            modifier = Modifier.fillMaxSize(),
            enter = slideInHorizontally(Motion.settle()) { it / 3 } + fadeIn(tween(180)),
            exit = slideOutHorizontally(tween(220)) { it / 3 } + fadeOut(tween(180)),
        ) { Sheet(vm, onClose = { sheetOpen = false }, onUnlockChosen = onUnlockChosen, onBackup = onBackup, onRestore = onRestore, onTour = { sheetOpen = false; touring = true }) }

        // ---------- first run: a walkthrough (also from Settings › Help) ----------
        AnimatedVisibility(touring && !sheetOpen && !vm.booting, Modifier.fillMaxSize(), enter = fadeIn(tween(320)), exit = fadeOut(tween(260))) {
            Tour(vm, marks, onDone = { vm.tourDone(); touring = false })
        }

        // ---------- pick stickers from All into this collection ----------
        AnimatedVisibility(picking, Modifier.fillMaxSize(), enter = fadeIn() + slideInVertically { it / 4 }, exit = fadeOut() + slideOutVertically { it / 4 }) {
            AllPicker(vm) { picking = false }
        }

        // ---------- sticker / note card ----------
        StickerCard(vm, card) { plusCenter }

        // ---------- add a link ----------
        if (vm.linkSheet) LinkSheet(vm)
        LinkSnapper(vm)

        // ---------- something shared with a date on it ----------
        val lastShared = remember { mutableStateOf(vm.shared) }
        vm.shared?.let { lastShared.value = it }
        AnimatedVisibility(vm.shared != null, enter = fadeIn(tween(220)) + scaleIn(initialScale = .97f), exit = fadeOut(tween(220))) {
            lastShared.value?.let { s -> com.stickerbook.app.dates.FoundSheet(s, remember(s) { java.time.LocalDateTime.now() }, onKeep = { if (it.remind.isNotEmpty()) onRemind(); vm.keep(it) }, onPlain = { vm.justKeep() }) }
        }

        // ---------- toast ----------
        val toast = vm.toast
        AnimatedVisibility(
            visible = toast != null,
            modifier = Modifier.align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.safeDrawing).padding(bottom = 96.dp),
            enter = fadeIn() + scaleIn(initialScale = 0.9f), exit = fadeOut(),
        ) {
            val shown = remember { mutableStateOf(toast) }
            if (toast != null) shown.value = toast
            val tt = shown.value
            if (tt != null) Row(
                Modifier.glass(RoundedCornerShape(18.dp), 10.dp, 1.0f).padding(horizontal = 18.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Text(tt.text, color = Ink, fontSize = 14.sp)
                if (tt.undo != null) Text(
                    "Undo", color = Accent, fontSize = 14.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.clickable { tt.undo?.invoke(); vm.dismissToast() },
                )
            }
        }
    }
}

/** Paste a link (the clipboard's is filled in for you); the card fills itself in. */
@Composable
private fun LinkSheet(vm: BoardViewModel) {
    val clip = LocalClipboardManager.current
    var text by remember { mutableStateOf(com.stickerbook.app.links.LinkMeta.parseUrl(runCatching { clip.getText()?.text }.getOrNull()) ?: "") }
    val fr = remember { FocusRequester() }
    LaunchedEffect(Unit) { delay(120); runCatching { fr.requestFocus() } }
    val ok = com.stickerbook.app.links.LinkMeta.parseUrl(text) != null
    Box(
        Modifier.fillMaxSize().background(Color(0x99000000).ui).clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { vm.linkSheet = false },
        contentAlignment = Alignment.BottomCenter,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(12.dp)
                .glass(RoundedCornerShape(28.dp), 16.dp, 1.0f)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { }
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Add a link", color = Ink, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            BasicTextField(
                text, { text = it },
                Modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(16.dp)).background(Color.White.ui.copy(alpha = 0.08f))
                    .padding(horizontal = 16.dp, vertical = 15.dp).focusRequester(fr),
                singleLine = true,
                textStyle = TextStyle(color = Ink, fontSize = 16.sp),
                cursorBrush = SolidColor(Ink),
                keyboardOptions = KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Uri, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { if (ok) vm.addLink(text) }),
                decorationBox = { inner -> Box { if (text.isEmpty()) Text("Paste a link", color = Soft, fontSize = 16.sp); inner() } },
            )
            Text("Its title, picture and description are filled in for you.", color = Soft, fontSize = 13.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    Modifier.weight(1f).height(52.dp).clip(RoundedCornerShape(26.dp)).background(Color.White.ui.copy(alpha = 0.1f)).clickable { vm.linkSheet = false },
                    contentAlignment = Alignment.Center,
                ) { Text("Cancel", color = Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold) }
                Box(
                    Modifier.weight(1f).height(52.dp).clip(RoundedCornerShape(26.dp)).background(if (ok) Color(0xFFF2F2F2).ui else Color(0x40F2F2F2).ui)
                        .clickable(enabled = ok) { vm.addLink(text) },
                    contentAlignment = Alignment.Center,
                ) { Text("Add link", color = Color(0xFF111111).ui, fontSize = 15.sp, fontWeight = FontWeight.SemiBold) }
            }
        }
    }
}

@Composable
private fun MenuItem(icon: ImageVector, label: String, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    val buzz = rememberBuzz()
    Row(
        Modifier.then(rememberPressScale(src, 0.96f)).fillMaxWidth().height(50.dp).clip(RoundedCornerShape(18.dp))
            .clickable(interactionSource = src, indication = androidx.compose.material3.ripple()) { buzz(Buzz.Tap); onClick() }.padding(start = 14.dp, end = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(icon, null, Modifier.size(22.dp), tint = Ink)
        Text(label, color = Ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
    }
}

/** The frosted search field: searches tags, notes, the backs of stickers and collection names. */
/**
 * Search, spotlight style: one card at the top with the field, the kinds as tags, and the results as a list
 * (thumbnail, what it is, where it lives). Tap a result to open it; other collections that match come last.
 */
@Composable
private fun Spotlight(vm: BoardViewModel) {
    val fr = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val buzz = rememberBuzz()
    LaunchedEffect(Unit) { delay(80); runCatching { fr.requestFocus(); keyboard?.show() } }
    val results = vm.results()
    val others = vm.otherHits()
    val kinds = vm.typeChips()
    val searchingNow = vm.query.isNotBlank() || vm.typeFilter != null
    Column(
        Modifier
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
            .imePadding()
            .padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 12.dp)
            .widthIn(max = 560.dp)
            .fillMaxWidth()
            .glass(RoundedCornerShape(28.dp), 18.dp, 1.0f)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { },
    ) {
        // the field
        Row(Modifier.fillMaxWidth().height(60.dp).padding(start = 18.dp, end = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(Icons.Search, null, Modifier.size(21.dp), tint = if (searchingNow) Accent else Soft)
            BasicTextField(
                vm.query, { vm.search(it) },
                Modifier.weight(1f).focusRequester(fr),
                singleLine = true,
                textStyle = TextStyle(color = Ink, fontSize = 18.sp, fontWeight = FontWeight.Medium),
                cursorBrush = SolidColor(Accent),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
                decorationBox = { inner -> Box { if (vm.query.isEmpty()) Text("Search stickers, notes, links", color = Soft, fontSize = 18.sp); inner() } },
            )
            if (vm.query.isNotEmpty()) Box(
                Modifier.size(32.dp).clip(CircleShape).background(Ink.copy(alpha = 0.1f)).clickable(onClickLabel = "Clear") { buzz(Buzz.Tick); vm.search("") },
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Close, null, Modifier.size(14.dp), tint = Ink) }
            SmallText("Close", Accent) { keyboard?.hide(); vm.closeSearch() }
        }
        // the kinds, inside the card so they never cover anything
        if (kinds.isNotEmpty()) Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(start = 14.dp, end = 14.dp, bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            for ((k, n) in kinds) {
                val on = vm.typeFilter == k
                Row(
                    Modifier.height(34.dp)
                        .then(if (on) Modifier.clip(RoundedCornerShape(17.dp)).background(Accent) else Modifier.clip(RoundedCornerShape(17.dp)).background(Ink.copy(alpha = 0.07f)))
                        .clickable(onClickLabel = if (on) "Show everything" else "Show only $k") { buzz(Buzz.Tick); vm.pickType(k) }
                        .padding(horizontal = 13.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(k, color = if (on) Color.White else Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    Text("  $n", color = if (on) Color.White.copy(alpha = 0.7f) else Soft, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        if (searchingNow) {
            Box(Modifier.fillMaxWidth().height(1.dp).background(Ink.copy(alpha = 0.08f)))
            androidx.compose.foundation.lazy.LazyColumn(
                Modifier.fillMaxWidth().heightIn(max = 460.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 6.dp),
            ) {
                if (results.isEmpty() && others.isEmpty()) item {
                    Text(if (vm.query.isNotBlank()) "Nothing for \u201c${vm.query.trim()}\u201d" else "Nothing here yet", color = Soft, fontSize = 15.sp, modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp))
                }
                if (results.isNotEmpty()) item {
                    Text("${results.size} in ${vm.data.current?.name ?: "this collection"}", color = Soft, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 20.dp, top = 6.dp, bottom = 4.dp))
                }
                items(results.size, key = { results[it].id }) { k ->
                    val st = results[k]
                    val img = vm.images[st.id]
                    val at = remember(st.id) { arrayOf(Offset.Zero) }
                    val src = remember { MutableInteractionSource() }
                    Row(
                        Modifier.fillMaxWidth().then(rememberPressScale(src, 0.98f)).padding(horizontal = 8.dp).clip(RoundedCornerShape(16.dp))
                            .clickable(interactionSource = src, indication = androidx.compose.material3.ripple()) {
                                buzz(Buzz.Tap); keyboard?.hide(); vm.closeSearch(); vm.openCard(st.id, at[0])
                            }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Box(
                            Modifier.size(52.dp).clip(RoundedCornerShape(12.dp)).background(Ink.copy(alpha = 0.06f))
                                .onGloballyPositioned { at[0] = it.boundsInRoot().center },
                            contentAlignment = Alignment.Center,
                        ) { if (img != null) Image(img, null, Modifier.fillMaxSize().padding(4.dp), contentScale = androidx.compose.ui.layout.ContentScale.Fit) }
                        Column(Modifier.weight(1f)) {
                            Text(vm.labelOf(st), color = Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            val where = vm.whereIs(st)
                            Text(vm.typeKey(st).removeSuffix("s").let { if (it == "Photo" || it == "Note" || it == "Page" || it == "Movie") it else "Link" } + if (where.isNotEmpty()) " · $where" else "",
                                color = Soft, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                if (others.isNotEmpty()) {
                    item { Text("In other collections", color = Soft, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 20.dp, top = 12.dp, bottom = 4.dp)) }
                    items(others.size, key = { "c" + others[it].first.id }) { k ->
                        val (c, n) = others[k]
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 8.dp).clip(RoundedCornerShape(16.dp))
                                .clickable { buzz(Buzz.Tap); keyboard?.hide(); vm.openCollectionFromSearch(c.id) }
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            Box(Modifier.size(52.dp).clip(RoundedCornerShape(12.dp)).background(Ink.copy(alpha = 0.06f)), contentAlignment = Alignment.Center) {
                                Text(c.name.trim().take(1).uppercase(), color = Ink, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                            }
                            Column(Modifier.weight(1f)) {
                                Text(c.name, color = Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(if (n > 0) "$n match${if (n == 1) "" else "es"}" else "Collection", color = Soft, fontSize = 12.sp)
                            }
                            Icon(Icons.Open, null, Modifier.size(16.dp), tint = Soft)
                        }
                    }
                }
            }
        } else {
            Text("Try a caption, a tag like \u201cbeach\u201d, a film, or \u201cto watch\u201d", color = Soft, fontSize = 13.sp, modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 16.dp, top = if (kinds.isEmpty()) 0.dp else 2.dp))
        }
    }
}

/** The ring that answers a long-press. */
@Composable
private fun Ripple(at: Offset, onDone: () -> Unit) {
    val k = remember { Animatable(0f) }
    LaunchedEffect(Unit) { k.animateTo(1f, tween(550, easing = FastOutSlowInEasing)); onDone() }
    Canvas(Modifier.fillMaxSize()) {
        val r = 60.dp.toPx() * (0.15f + 0.85f * k.value)
        val a = 1f - k.value
        drawCircle(Color.White.ui.copy(alpha = 0.18f * a), r, at)
        drawCircle(Color.White.ui.copy(alpha = 0.55f * a), r, at, style = Stroke(2.dp.toPx()))
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawDots(v: View, d: Float, fade: Float = 1f) {
    val g = max(18 * d, 150 * d * v.z)
    if (!g.isFinite() || !v.x.isFinite() || !v.y.isFinite()) return
    val ox = ((v.x % g) + g) % g
    val oy = ((v.y % g) + g) % g
    val c = Color.White.ui.copy(alpha = 0.2f * fade)
    // the whole grid in one draw call, so zooming far out (thousands of dots) stays smooth
    val pts = ArrayList<Offset>(((size.width / g + 1) * (size.height / g + 1)).toInt().coerceAtLeast(1))
    var y = oy
    while (y < size.height) {
        var x = ox
        while (x < size.width) { pts.add(Offset(x, y)); x += g }
        y += g
    }
    drawPoints(pts, androidx.compose.ui.graphics.PointMode.Points, c, strokeWidth = 3.2f * d, cap = androidx.compose.ui.graphics.StrokeCap.Round)
}

private val grey = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })

@Composable
private fun StickerOnBoard(vm: BoardViewModel, s: Sticker, pos: Offset, img: ImageBitmap, d: Float, dim: Boolean, glint: State<Float>) {
    val buzz = rememberBuzz(); val ctx = LocalContext.current
    val dragged = vm.dragging == s.id
    // where it is on the board; read only while placing and drawing (never in composition), so panning,
    // zooming and gliding move it without rebuilding it
    val pa = remember(s.id) { Animatable(pos, Offset.VectorConverter) }
    LaunchedEffect(pos, dragged) { if (dragged) pa.snapTo(pos) else pa.animateTo(pos, tween(500, easing = FastOutSlowInEasing)) }
    val fade by animateFloatAsState(if (dim) 0.16f else 1f, tween(300), label = "dim")
    // pressing pushes the sticker in a touch; marking lifts it up off the board
    var pressed by remember { mutableStateOf(false) }
    val carried = vm.carrying == s.id
    val catching = vm.carryOver == s.id
    // carried, it lifts a little more (and shrinks a touch over a sticker that will catch it); that sticker swells to meet it
    val push by animateFloatAsState(
        when { carried && vm.carryOver != null -> 0.92f; carried -> 1.1f; catching -> 1.12f; dragged -> 1.04f; pressed -> 0.94f; else -> 1f },
        spring(dampingRatio = if (catching) 0.5f else 0.7f, stiffness = if (pressed) 300f else 700f), label = "push",
    )
    var held by remember { mutableStateOf(false) }
    // held: it lifts off the board, ready to be carried
    val lift by animateFloatAsState(if (held) 1.07f else 1f, Motion.settle(), label = "held")
    val w = Packer.widthOf(s.ar) * vm.sizeK(s); val h = w * s.ar
    /** its centre on screen, px */
    fun center(): Offset { val v = vm.view; val k = d * v.z; val p = pa.value; return Offset(v.x + p.x * k, v.y + p.y * k) }
    if (s.id in vm.fresh) {
        // a new sticker gets pasted down; it shows normally once that's done (only during the paste does this follow the view)
        val k = d * vm.view.z
        CurlFx(img, center(), w * k, h * k, s.r, paste = true) { vm.pasteDone(s.id) }
        return
    }
    // opening shuffle: it drops onto the board, the hero last and from higher
    val isHero = vm.isHero(s.id)
    val introDelay = vm.intro[s.id]
    val drop = remember(s.id) { Animatable(if (introDelay != null) 0f else 1f) }
    val dropFrom = remember(s.id) { floatArrayOf(28f + (Math.random() * 26).toFloat(), (Math.random() * 16 - 8).toFloat()) }
    LaunchedEffect(introDelay) {
        if (introDelay != null) {
            drop.snapTo(0f); delay(introDelay.toLong())
            drop.animateTo(1f, tween(if (isHero) 480 else 340, easing = LinearEasing)); vm.introFinished(s.id)
        }
    }
    // a movie on its way to where only Tickets shows it
    val gone = remember(s.id) { Animatable(0f) }; val leave = vm.leaving[s.id]
    LaunchedEffect(leave) { if (leave != null) { delay(leave.toLong()); gone.animateTo(1f, tween(230, easing = androidx.compose.animation.core.FastOutLinearInEasing)) } }
    val seed = remember(s.id) { (s.id.hashCode() and 0xffff) / 65535f }
    // the glint only redraws the sticker while it's actually sweeping across (about a quarter of the time)
    val glintQ = remember(s.id, isHero) {
        derivedStateOf {
            val ph = ((if (isHero) glint.value * (11f / 6.5f) else glint.value) + seed) % 1f
            if (ph < 0.66f || ph > 0.9f) -1f else (ph - 0.66f) / 0.24f
        }
    }
    Box(
        Modifier
            .offset { val c = center(); val k = d * vm.view.z; IntOffset((c.x - w * k / 2).roundToInt(), (c.y - h * k / 2).roundToInt()) }
            .zIndex(if (dragged) 1e6f else if (pressed || held) 1e5f else vm.zOf(s.id))
            .layout { m, _ ->
                val k = d * vm.view.z
                val pw = (w * k).roundToInt().coerceAtLeast(1); val ph = (h * k).roundToInt().coerceAtLeast(1)
                val pl = m.measure(androidx.compose.ui.unit.Constraints.fixed(pw, ph))
                layout(pw, ph) { pl.place(0, 0) }
            }
            // one gesture for everything a finger does to a sticker:
            //  tap: open it
            //  hold, then drag: carry it; let go on another sticker to stick them together (the only way to merge)
            //  arranged by hand, just drag: put it anywhere (dragging empty board still moves the view)
            .pointerInput(s.id) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    // this touch is the sticker's: the board mustn't also see a hold (that opens search) or a tap
                    down.consume()
                    val pid = down.id
                    pressed = true
                    val slop = viewConfiguration.touchSlop
                    val handDrag = vm.manual && !vm.timeline
                    var moved = Offset.Zero
                    // 0: lifted (a tap); 1: moved before the hold (by hand: a drag); 2: held; -1: not ours (a pan or pinch)
                    val first = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                        var r = 9
                        while (r == 9) {
                            val ev = awaitPointerEvent()
                            val ch = ev.changes.firstOrNull { it.id == pid }
                            r = when {
                                ch == null || ev.changes.count { it.pressed } > 1 -> -1
                                !ch.pressed -> if (ch.isConsumed) -1 else 0
                                ch.isConsumed -> -1
                                else -> { moved += ch.positionChange(); if (moved.getDistance() > slop) (if (handDrag) 1 else -1) else 9 }
                            }
                        }
                        r
                    } ?: 2
                    pressed = false
                    when (first) {
                        0 -> { buzz(Buzz.Tick); vm.openCard(s.id, center()) }
                        1 -> {
                            buzz(Buzz.Lift); vm.dragStart(s.id); vm.dragBy(s.id, moved)
                            val ok = drag(pid) { ch -> vm.dragBy(s.id, ch.positionChange()); ch.consume() }
                            if (ok) buzz(Buzz.Drop)
                            vm.dragEnd(s.id)
                        }
                        2 -> {
                            if (vm.timeline) return@awaitEachGesture
                            buzz(Buzz.Thud); held = true
                            // still holding: it's lifted; move to carry it, or let go and it settles back down
                            var mv = Offset.Zero; var carry = false
                            while (true) {
                                val ev = awaitPointerEvent()
                                val ch = ev.changes.firstOrNull { it.id == pid } ?: break
                                // a second finger: it's a pinch, so let the board have it
                                if (ev.changes.count { it.pressed } > 1) break
                                if (!ch.pressed) { ch.consume(); break }
                                // read how far it moved before marking it handled (a handled move reads as zero)
                                mv += ch.positionChange()
                                ch.consume()
                                if (mv.getDistance() > slop) { carry = true; break }
                            }
                            held = false
                            if (!carry) { vm.holdHint(); return@awaitEachGesture }
                            buzz(Buzz.Lift); vm.carryStart(s.id); vm.carryBy(s.id, mv)
                            var over: String? = null
                            val ok = drag(pid) { ch ->
                                vm.carryBy(s.id, ch.positionChange()); ch.consume()
                                if (vm.carryOver != over) { over = vm.carryOver; if (over != null) buzz(Buzz.Tick) }
                            }
                            if (!ok) vm.carryCancel(s.id)
                            else { if (vm.carryOver == null) buzz(Buzz.Drop); vm.carryEnd(s.id) }
                        }
                    }
                }
            }
            .graphicsLayer {
                val t = drop.value; val e = 1 - (1 - t) * (1 - t) * (1 - t)
                val press = if (t > 0.7f && t < 1f) 0.025f * sin((t - 0.7f) / 0.3f * PI.toFloat()) else 0f
                val hk = if (isHero) 1.6f else 1f
                rotationZ = s.r + dropFrom[1] * (1 - e)
                translationY = -dropFrom[0] * hk * density * (1 - e)
                val go = gone.value; if (go > 0) { translationY -= 26f * density * go; rotationZ += dropFrom[1] * go }
                val sc = (1 + (if (isHero) 0.3f else 0.16f) * (1 - e) - press) * lift * push * (1 - .45f * go)
                scaleX = sc; scaleY = sc
                // while its card is open, its picture is up there, not here
                alpha = if (vm.flying == s.id) 0f else (t / 0.55f).coerceIn(0f, 1f) * (1 - go)
            }
    ) {
        // soft shadow
        Image(
            img, null,
            Modifier.fillMaxSize().graphicsLayer {
                val z = vm.view.z
                translationY = (if (isHero) 8 else 5) * z * density
                val r = (if (isHero) 16 else 10) * z * density
                renderEffect = if (r > 0.5f) androidx.compose.ui.graphics.BlurEffect(r, r, androidx.compose.ui.graphics.TileMode.Decal) else null
                clip = false
            },
            alpha = fade,
            colorFilter = ColorFilter.tint(Color.Black.copy(alpha = if (isHero) 0.5f else 0.45f)),
        )
        Image(
            img, when { s.isNote -> "Note"; s.isLink -> "Link"; s.isGroup -> "Scrapbook page"; else -> "Sticker" },
            Modifier
                .fillMaxSize()
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithContent {
                    drawContent()
                    if (dim || drop.value < 1f) return@drawWithContent
                    // a slow glint sweeping across, only where the sticker is; the hero's is a rainbow
                    val q = glintQ.value
                    if (q < 0f) return@drawWithContent
                    val c = size.width * (1.5f - 2f * q)
                    val L = 0.4f * max(size.width, size.height)
                    val dx = 0.91f * L; val dy = 0.41f * L
                    val mid = Offset(c, size.height / 2)
                    val brush = if (isHero && !Tone.dial) Brush.linearGradient(
                        0f to Color.Transparent, 0.2f to Color(0x4DFF3C96), 0.35f to Color(0x52FFC828), 0.5f to Color(0x8CFFFFFF),
                        0.62f to Color(0x5228E6AA), 0.75f to Color(0x523CA0FF), 0.88f to Color(0x4DAA5AFF), 1f to Color.Transparent,
                        start = mid - Offset(dx, dy), end = mid + Offset(dx, dy),
                    ) else Brush.linearGradient(
                        0f to Color.Transparent, 0.38f to Color(0x14FFFFFF), 0.5f to Color(0x80FFFFFF), 0.6f to Color(0x24FFFFFF), 1f to Color.Transparent,
                        start = mid - Offset(dx * 0.6f, dy * 0.6f), end = mid + Offset(dx * 0.6f, dy * 0.6f),
                    )
                    drawRect(brush, blendMode = BlendMode.SrcAtop)
                },
            alpha = fade,
            colorFilter = if (dim) grey else null,
        )
        // its date hangs on it, sharp enough to read when it fills the screen
        val tag = remember(s.day, s.time, vm.today) { com.stickerbook.app.dates.DateTag.of(ctx, s.day, s.time, vm.today, 150)?.asImageBitmap() }
        if (tag != null) Image(tag, com.stickerbook.app.dates.DateWords.day(s.day)?.let(com.stickerbook.app.dates.DateWords::label), Modifier
            .layout { m, c ->
                val tw = (c.maxWidth * com.stickerbook.app.dates.DateTag.WIDE).roundToInt().coerceAtLeast(1); val th = (tw * tag.height / tag.width).coerceAtLeast(1)
                val pl = m.measure(androidx.compose.ui.unit.Constraints.fixed(tw, th))
                layout(c.maxWidth, c.maxHeight) { pl.place((c.maxWidth * 1.05f).roundToInt() - tw, c.maxHeight - (th * .72f).roundToInt()) }
            }
            .graphicsLayer { rotationZ = com.stickerbook.app.dates.DateTag.TILT }, contentScale = androidx.compose.ui.layout.ContentScale.FillBounds, alpha = fade)
        // a handwritten caption just under the sticker
        if (s.caption.isNotBlank()) {
            val tilt = remember(s.id) { (seed - 0.5f) * 5f }
            Text(
                s.caption,
                Modifier
                    // laid out at full size and scaled with the zoom while drawing, so zooming doesn't re-measure text
                    .layout { m, c ->
                        val z = vm.view.z.coerceAtLeast(0.01f)
                        val pl = m.measure(androidx.compose.ui.unit.Constraints(maxWidth = (max(c.maxWidth * 1.5f, 60.dp.toPx() * z) / z).roundToInt()))
                        layout(c.maxWidth, c.maxHeight) { pl.place((c.maxWidth - pl.width) / 2, c.maxHeight + (2 * z * density).roundToInt()) }
                    }
                    .graphicsLayer {
                        val z = vm.view.z
                        transformOrigin = TransformOrigin(0.5f, 0f); scaleX = z; scaleY = z
                        rotationZ = tilt; alpha = fade
                    },
                style = TextStyle(
                    fontFamily = Hand, fontWeight = FontWeight.Bold, fontSize = 30.sp, lineHeight = 32.sp,
                    color = Color(0xFFF7F1E4).ui, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    shadow = androidx.compose.ui.graphics.Shadow(Color.Black.copy(alpha = if (Tone.light) 0.12f else 0.55f), Offset(0f, 2f * d), 8f * d),
                ),
                maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

internal fun nowHour(): Float { val c = java.util.Calendar.getInstance(); return c.get(java.util.Calendar.HOUR_OF_DAY) + c.get(java.util.Calendar.MINUTE) / 60f }

/** The board's light through the day: night blue, dawn peach, warm morning, neutral day, golden evening, violet dusk. */
private val TOD_H = floatArrayOf(0f, 5.5f, 8f, 12f, 16.5f, 19.2f, 21.5f, 24f)
private val TOD_BASE = arrayOf(intArrayOf(18, 21, 32), intArrayOf(26, 24, 32), intArrayOf(35, 32, 25), intArrayOf(34, 34, 36), intArrayOf(36, 30, 27), intArrayOf(28, 25, 38), intArrayOf(19, 21, 31), intArrayOf(18, 21, 32))
private val TOD_GLOW = arrayOf(
    floatArrayOf(70f, 90f, 160f, .20f), floatArrayOf(255f, 150f, 110f, .16f), floatArrayOf(255f, 206f, 150f, .22f), floatArrayOf(255f, 252f, 240f, .08f),
    floatArrayOf(255f, 160f, 95f, .20f), floatArrayOf(190f, 120f, 210f, .16f), floatArrayOf(80f, 100f, 170f, .18f), floatArrayOf(70f, 90f, 160f, .20f),
)

internal fun androidx.compose.ui.graphics.drawscope.DrawScope.drawDaylight(hour: Float) {
    var i = 0
    while (i < TOD_H.size - 2 && hour >= TOD_H[i + 1]) i++
    val t = ((hour - TOD_H[i]) / (TOD_H[i + 1] - TOD_H[i])).coerceIn(0f, 1f)
    fun m(a: Float, b: Float) = a + (b - a) * t
    val b0 = TOD_BASE[i]; val b1 = TOD_BASE[i + 1]; val g0 = TOD_GLOW[i]; val g1 = TOD_GLOW[i + 1]
    val base = Color(m(b0[0].toFloat(), b1[0].toFloat()) / 255f, m(b0[1].toFloat(), b1[1].toFloat()) / 255f, m(b0[2].toFloat(), b1[2].toFloat()) / 255f)
    val glow = Color(m(g0[0], g1[0]) / 255f, m(g0[1], g1[1]) / 255f, m(g0[2], g1[2]) / 255f, m(g0[3], g1[3]))
    val sx = (0.15f + (hour - 6f) / 12f * 0.7f).coerceIn(0.08f, 0.92f) // the light moves across the day
    // light mode: a pale, warm sheet that the day's glow still tints
    if (Tone.dial) {
        // Dial: a flat warm grey washed with the time of day
        drawRect(Color(dialPal.bg))
        return
    }
    val light = Tone.light
    drawRect(if (light) Color(0xFFEDEAE4) else base)
    drawRect(Brush.radialGradient(listOf(if (light) glow.copy(alpha = (glow.alpha * 1.4f).coerceAtMost(1f)) else glow, Color.Transparent), Offset(size.width * sx, -size.height * 0.12f), size.maxDimension * 0.95f))
    drawRect(Brush.radialGradient(listOf(Color.Black.copy(alpha = if (light) 0.07f else 0.38f), Color.Transparent), Offset(size.width / 2, size.height * 1.18f), size.maxDimension * 0.75f))
}

/** Pinch out past the whole board: scrapbook pages per month, newest first. Pinch in (or tap the pill) to go back. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun TimelineView(vm: BoardViewModel) {
    val months = vm.currentStickers.sortedByDescending { it.t }.groupBy { val c = java.util.Calendar.getInstance().apply { timeInMillis = it.t }; c.get(java.util.Calendar.YEAR) * 12 + c.get(java.util.Calendar.MONTH) }
    val screenW = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp.toFloat()
    val S = ((minOf(screenW, 760f) - 64f) / 3.15f).coerceIn(86f, 150f)
    Box(
        Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                // two fingers moving apart closes the timeline
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    var z = 1f
                    do {
                        val e = awaitPointerEvent(PointerEventPass.Initial)
                        if (e.changes.count { it.pressed } >= 2) { z *= e.calculateZoom(); if (z > 1.28f) { vm.closeTimeline(); break } }
                    } while (e.changes.any { it.pressed })
                }
            }
    ) {
        androidx.compose.foundation.lazy.LazyColumn(
            Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 20.dp, end = 20.dp, top = Fab + 28.dp, bottom = 120.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            item {
                Row(
                    Modifier.height(30.dp).clip(RoundedCornerShape(15.dp)).background(Color.White.ui.copy(alpha = 0.06f)).clickable { vm.closeTimeline() }.padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(Icons.Expand, null, Modifier.size(13.dp), tint = Color.White.ui.copy(alpha = 0.5f))
                    Text("Pinch in or tap for the board", color = Color.White.ui.copy(alpha = 0.5f), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
            for ((key, list) in months) item(key) {
                val c = java.util.Calendar.getInstance().apply { timeInMillis = list.first().t }
                Column(Modifier.fillMaxWidth().padding(top = 18.dp)) {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(c.getDisplayName(java.util.Calendar.MONTH, java.util.Calendar.LONG, java.util.Locale.getDefault()) ?: "", color = Color(0xFFF5F3EF).ui, fontSize = 34.sp, fontFamily = Hand, fontWeight = FontWeight.Bold)
                        Text("  " + c.get(java.util.Calendar.YEAR), color = Color.White.ui.copy(alpha = 0.4f), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(bottom = 6.dp))
                    }
                    val counts = listOf(
                        list.count { it.kind == "photo" } to "sticker", list.count { it.isNote } to "note",
                        list.count { it.isLink } to "link", list.count { it.isGroup } to "page",
                    ).filter { it.first > 0 }.joinToString(" · ") { (n, w) -> "$n $w" + if (n == 1) "" else "s" }
                    Text(counts, color = Color.White.ui.copy(alpha = 0.45f), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 4.dp, bottom = 16.dp))
                    androidx.compose.foundation.layout.FlowRow(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(18.dp, Alignment.CenterHorizontally),
                        verticalArrangement = Arrangement.spacedBy(22.dp),
                    ) {
                        for (s in list) {
                            val img = vm.images[s.id] ?: continue
                            var w = (S / kotlin.math.sqrt(s.ar)).coerceIn(S * 0.62f, S * 1.3f); var h = w * s.ar
                            if (h > S * 1.5f) { w *= S * 1.5f / h; h = S * 1.5f }
                            // where it sits, kept without state so scrolling never recomposes the month
                            val at = remember(s.id) { arrayOf(Offset.Zero) }
                            Box(
                                Modifier
                                    .size(w.dp, h.dp)
                                    .onGloballyPositioned { at[0] = it.boundsInRoot().center }
                                    .graphicsLayer { rotationZ = s.r }
                                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClickLabel = "Open") { vm.openCard(s.id, at[0]) }
                                    .drawBehind {
                                        // a soft shadow without a blur layer per sticker (those stalled big months)
                                        val sh = ColorFilter.tint(Color.Black.copy(alpha = if (Tone.light) 0.10f else 0.16f))
                                        for ((dx, dy) in listOf(0f to 3f, -1.5f to 5f, 1.5f to 5f, 0f to 7f)) {
                                            translate(dx * density, dy * density) { drawImage(img, dstSize = androidx.compose.ui.unit.IntSize(size.width.toInt(), size.height.toInt()), colorFilter = sh) }
                                        }
                                    }
                            ) {
                                Image(img, null, Modifier.fillMaxSize())
                            }
                        }
                    }
                    Box(Modifier.padding(top = 14.dp).fillMaxWidth().height(1.dp).background(Color.White.ui.copy(alpha = 0.08f)))
                }
            }
        }
    }
}

/** One stop on the tour: what to light up, and a handwritten note about it. */
private class Stop(val at: String, val title: String, val body: String)

private val stops = listOf(
    Stop("counter", "Your collections", "Tap here to step through them. All keeps everything you add."),
    Stop("plus", "Add anything", "A photo, a handwritten note or a link. Film links turn into posters."),
    Stop("camera", "Quick snap", "Take a photo and it becomes a sticker straight away."),
    Stop("sticker", "Tap to open", "Flip it to write on the back and star your favourites. Hold and drag it onto another to stick them together."),
    Stop("board", "Look around", "Pinch to zoom. Pinch all the way out for your months. Hold empty space to search."),
    Stop("gear", "Make it yours", "Light or dark, the home screen widget, and backup. The tour lives here too."),
)

/**
 * The tour, over the real app: the screen dims, the real button gets a spotlight, and a handwritten note with a
 * drawn arrow points at it. Tap anywhere for the next one.
 */
@Composable
private fun Tour(vm: BoardViewModel, marks: Map<String, androidx.compose.ui.geometry.Rect>, onDone: () -> Unit) {
    val buzz = rememberBuzz()
    val d = LocalDensity.current.density
    val scr = vm.screen
    // the stops that have something to point at (no sticker yet: skip that one)
    val sticker = remember { vm.tourSticker() }
    val list = remember(sticker) { stops.filter { it.at != "sticker" || sticker != null } }
    var i by remember { mutableStateOf(0) }
    val stop = list[i]
    fun target(): androidx.compose.ui.geometry.Rect {
        val pad = 8 * d
        return when (stop.at) {
            "sticker" -> sticker!!.inflate(pad)
            "board" -> { val c = Offset(scr.width / 2, scr.height * 0.45f); val r = minOf(scr.width, scr.height) * 0.32f; androidx.compose.ui.geometry.Rect(c.x - r, c.y - r, c.x + r, c.y + r) }
            else -> (marks[stop.at] ?: androidx.compose.ui.geometry.Rect(scr.width / 2 - 40, scr.height / 2 - 40, scr.width / 2 + 40, scr.height / 2 + 40)).inflate(pad)
        }
    }
    val tg = target()
    val round = stop.at == "board" || stop.at == "gear" || stop.at == "plus" || stop.at == "camera"
    // the spotlight glides from one stop to the next
    val l by animateFloatAsState(tg.left, Motion.settle(), label = "l"); val t by animateFloatAsState(tg.top, Motion.settle(), label = "t")
    val r by animateFloatAsState(tg.right, Motion.settle(), label = "r"); val b by animateFloatAsState(tg.bottom, Motion.settle(), label = "b")
    val corner by animateFloatAsState(if (round) tg.width / 2 else 22 * d, Motion.settle(), label = "c")
    // the arrow draws itself in after each move
    val draw = remember { Animatable(0f) }
    LaunchedEffect(i) { draw.snapTo(0f); delay(180); draw.animateTo(1f, tween(520, easing = FastOutSlowInEasing)) }
    val pulse = rememberInfiniteTransition(label = "spot").animateFloat(0f, 1f, infiniteRepeatable(tween(1600, easing = LinearEasing)), label = "p")
    var note by remember { mutableStateOf(androidx.compose.ui.geometry.Rect.Zero) }
    val below = tg.center.y < scr.height * 0.5f
    val last = i == list.size - 1

    Box(
        Modifier.fillMaxSize().pointerInput(Unit) {
            detectTapGestures { if (i < list.size - 1) { buzz(Buzz.Tick); i++ } else { buzz(Buzz.Confirm); onDone() } }
        },
    ) {
        Canvas(Modifier.fillMaxSize().graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }) {
            drawRect(Color.Black.copy(alpha = 0.74f))
            val sz = Size(r - l, b - t)
            drawRoundRect(Color.Black, Offset(l, t), sz, CornerRadius(corner), blendMode = androidx.compose.ui.graphics.BlendMode.Clear)
            // a soft ring breathing out of the spotlight
            val p = pulse.value; val g = p * 14 * d
            drawRoundRect(Color.White.copy(alpha = 0.55f * (1 - p)), Offset(l - g, t - g), Size(sz.width + g * 2, sz.height + g * 2), CornerRadius(corner + g), style = Stroke(2 * d))
            drawRoundRect(Color.White.copy(alpha = 0.9f), Offset(l, t), sz, CornerRadius(corner), style = Stroke(2 * d))
            // the hand-drawn arrow: from the note's edge, curving to the spotlight
            if (note != androidx.compose.ui.geometry.Rect.Zero) {
                val tc = Offset((l + r) / 2, (t + b) / 2)
                val from = Offset(note.center.x + (tc.x - note.center.x).coerceIn(-note.width * 0.3f, note.width * 0.3f), if (below) note.top - 8 * d else note.bottom + 8 * d)
                val to = Offset(tc.x.coerceIn(l + 10 * d, r - 10 * d), if (below) b + 10 * d else t - 10 * d)
                val bend = (if (from.x < to.x) -1 else 1) * 46 * d
                val ctrl = Offset((from.x + to.x) / 2 + bend, (from.y + to.y) / 2)
                val path = Path().apply { moveTo(from.x, from.y); quadraticBezierTo(ctrl.x, ctrl.y, to.x, to.y) }
                val pm = androidx.compose.ui.graphics.PathMeasure().apply { setPath(path, false) }
                val drawn = Path(); pm.getSegment(0f, pm.length * draw.value, drawn, true)
                val stroke = Stroke(2.6f * d, cap = androidx.compose.ui.graphics.StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round)
                drawPath(drawn, Color.White, style = stroke)
                if (draw.value > 0.95f) {
                    // the head, along the curve's last direction
                    val tan = pm.getTangent(pm.length)
                    val ang = kotlin.math.atan2(tan.y, tan.x); val hl = 13 * d
                    for (sgn in listOf(-1f, 1f)) {
                        val a2 = ang + Math.PI.toFloat() + sgn * 0.5f
                        drawLine(Color.White, to, Offset(to.x + kotlin.math.cos(a2) * hl, to.y + kotlin.math.sin(a2) * hl), 2.6f * d, androidx.compose.ui.graphics.StrokeCap.Round)
                    }
                }
            }
        }
        // the note: handwritten title, a line or two, and where we are
        val gap = 92.dp
        val yDp = with(LocalDensity.current) { (if (below) b.toDp() + gap else t.toDp() - gap) }
        Column(
            Modifier
                .align(if (below) Alignment.TopCenter else Alignment.BottomCenter)
                .then(if (below) Modifier.padding(top = yDp) else Modifier.padding(bottom = with(LocalDensity.current) { (scr.height - t).toDp() } + gap))
                .widthIn(max = 320.dp).padding(horizontal = 28.dp)
                .onGloballyPositioned { note = it.boundsInRoot() },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            AnimatedContent(i, transitionSpec = { fadeIn(tween(220, 120)) togetherWith fadeOut(tween(120)) }, label = "note") { k ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(list[k].title, color = Color.White, fontSize = 34.sp, fontFamily = Hand, fontWeight = FontWeight.Bold, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    Text(list[k].body, color = Color.White.copy(alpha = 0.82f), fontSize = 16.sp, lineHeight = 22.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.padding(top = 4.dp))
                }
            }
        }
        // progress, and a way out (on the side away from the note)
        Row(
            Modifier.align(if (below) Alignment.BottomCenter else Alignment.TopCenter).windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(vertical = if (below) 34.dp else Fab + 40.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                for (k in list.indices) {
                    val on = k == i
                    val w by animateDpAsState(if (on) 18.dp else 6.dp, Motion.settle(), label = "dot")
                    Box(Modifier.height(6.dp).width(w).clip(CircleShape).background(if (on) Color.White else Color.White.copy(alpha = 0.35f)))
                }
            }
            Text(if (last) "Tap to start" else "Tap to continue", color = Color.White.copy(alpha = 0.6f), fontSize = 13.sp, fontWeight = FontWeight.Medium)
            if (!last) Box(
                Modifier.height(32.dp).clip(RoundedCornerShape(16.dp)).background(Color.White.copy(alpha = 0.14f))
                    .clickable { buzz(Buzz.Tap); onDone() }.padding(horizontal = 14.dp),
                contentAlignment = Alignment.Center,
            ) { Text("Skip", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold) }
        }
    }
}

@Composable
private fun BootShine(vm: BoardViewModel) {
    // the board's own dots brighten in soft rings rippling out from the centre while the first board gets ready
    val t = rememberInfiniteTransition(label = "boot")
    val wave = t.animateFloat(0f, 1f, infiniteRepeatable(tween(1600, easing = LinearEasing)), label = "wave")
    val d = LocalDensity.current.density
    Canvas(Modifier.fillMaxSize()) {
        val v = vm.view
        val g = max(18 * d, 150 * d * v.z)
        if (!g.isFinite() || !v.x.isFinite() || !v.y.isFinite()) return@Canvas
        val c = center
        val far = c.getDistance() + g
        val band = 70 * d
        // two rings, half a beat apart, eased so each slows as it spreads
        val rings = floatArrayOf(wave.value, (wave.value + 0.5f) % 1f).map { p -> val e = 1 - (1 - p) * (1 - p); e * far to (1 - p) }
        val ox = ((v.x % g) + g) % g; val oy = ((v.y % g) + g) % g
        var y = oy
        while (y < size.height) {
            var x = ox
            while (x < size.width) {
                val dist = (Offset(x, y) - c).getDistance()
                var k = 0f
                for ((r, life) in rings) { val q = (dist - r) / band; k = max(k, kotlin.math.exp(-q * q) * life) }
                if (k > 0.02f) drawCircle(Color.White.ui.copy(alpha = 0.55f * k), radius = (1.6f + 1.4f * k) * d, center = Offset(x, y))
                x += g
            }
            y += g
        }
        // a faint glow at the centre, where the board will gather
        drawCircle(Brush.radialGradient(listOf(Color.White.ui.copy(alpha = 0.07f), Color.Transparent), c, 160 * d), 160 * d, c)
    }
}

@Composable
private fun RoundButton(modifier: Modifier, label: String, enabled: Boolean = true, onClick: () -> Unit, content: @Composable () -> Unit) {
    val src = remember { MutableInteractionSource() }
    val buzz = rememberBuzz()
    Box(
        modifier.then(rememberPressScale(src, 0.9f)).size(Fab).glass(CircleShape, 6.dp, 0.3f)
            .clickable(interactionSource = src, indication = androidx.compose.material3.ripple(), enabled = enabled, onClickLabel = label) { buzz(Buzz.Tap); onClick() },
        contentAlignment = Alignment.Center,
    ) { content() }
}

/** How many stickers are on this board, with the collection's name. Tap it to go to the next collection. */
@Composable
private fun CountBubble(modifier: Modifier, n: Int, name: String, enabled: Boolean, onNext: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    val buzz = rememberBuzz()
    Row(
        modifier.then(rememberPressScale(src, 0.93f)).height(Fab).widthIn(min = Fab).glass(RoundedCornerShape(50), 6.dp, 0.3f)
            .semantics(mergeDescendants = true) { contentDescription = "$n in $name" }
            .clickable(interactionSource = src, indication = androidx.compose.material3.ripple(), enabled = enabled, onClickLabel = "Next collection") { buzz(Buzz.Tick); onNext() }
            .animateContentSize(Motion.settle())
            .padding(start = 20.dp, end = 20.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        androidx.compose.animation.AnimatedContent(
            n, label = "count",
            transitionSpec = { (slideInVertically(Motion.settle()) { if (targetState > initialState) it else -it } + fadeIn()) togetherWith (slideOutVertically { if (targetState > initialState) -it else it } + fadeOut()) },
        ) { c -> Text(c.toString(), color = Ink, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, fontFamily = if (Tone.dial) DialMono else null) }
        // the name slides across as the collection changes
        if (name.isNotEmpty()) androidx.compose.animation.AnimatedContent(
            name, label = "name",
            transitionSpec = { (slideInHorizontally(Motion.settle()) { it / 2 } + fadeIn()) togetherWith (slideOutHorizontally { -it / 2 } + fadeOut()) },
        ) { nm -> Text(if (Tone.dial) nm.uppercase() else nm, color = Color(0xFFB9B9BF).ui, fontSize = if (Tone.dial) 11.sp else 14.sp, fontFamily = if (Tone.dial) DialMono else null, letterSpacing = if (Tone.dial) 0.08.em else androidx.compose.ui.unit.TextUnit.Unspecified, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 96.dp)) }
    }
}

@Composable
private fun LineIcon(icon: ImageVector, size: Int = 28, tint: Color = Ink) = Icon(icon, null, Modifier.size(size.dp), tint = tint)

@Composable
private fun ProgressPill(vm: BoardViewModel, modifier: Modifier) {
    val t = vm.current ?: vm.queue.firstOrNull() ?: vm.reading
    AnimatedVisibility(
        visible = t != null,
        modifier = modifier,
        enter = scaleIn(initialScale = 0.6f) + fadeIn(),
        exit = scaleOut(targetScale = 0.6f) + fadeOut(),
    ) {
        val task = remember { mutableStateOf(t) }
        if (t != null) task.value = t
        val tk = task.value ?: return@AnimatedVisibility
        val more = vm.queue.size
        Row(
            Modifier.height(46.dp).glass(RoundedCornerShape(23.dp), 6.dp, 0.6f).padding(start = 6.dp, end = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(Modifier.size(34.dp), contentAlignment = Alignment.Center) {
                tk.thumb?.let { Image(it, null, Modifier.size(26.dp).clip(CircleShape), contentScale = ContentScale.Crop) }
                Canvas(Modifier.size(34.dp)) {
                    val sw = 3.dp.toPx()
                    drawArc(Color.White.ui.copy(alpha = 0.18f), 0f, 360f, false, style = Stroke(sw), topLeft = Offset(sw / 2, sw / 2), size = Size(size.width - sw, size.height - sw))
                    drawArc(Color.White.ui, -90f, 360f * (if (vm.current == tk || vm.reading == tk) tk.progress else 0f), false, style = Stroke(sw, cap = StrokeCap.Round), topLeft = Offset(sw / 2, sw / 2), size = Size(size.width - sw, size.height - sw))
                }
            }
            val label = if (vm.current == tk || vm.reading == tk) tk.label else "Waiting"
            Text(
                label + (if (more > 0) " · $more more" else "") + (if (vm.reading == tk) "" else " · " + (if (vm.current == tk) (tk.progress * 100).roundToInt() else 0) + "%"),
                color = Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun Flight(vm: BoardViewModel, t: Task) {
    val density = LocalDensity.current
    val pop = remember { Animatable(0f) }
    val fly = remember { Animatable(0f) }
    val order = remember { vm.flights.indexOf(t).coerceAtLeast(0) }
    val insetTop = WindowInsets.safeDrawing.getTop(density)
    LaunchedEffect(t.id) {
        delay(order * 260L)
        var waited = 0
        while (t.preview == null && waited < 2500) { delay(40); waited += 40 }
        if (t.preview == null) { vm.flightDone(t); return@LaunchedEffect }
        pop.animateTo(1f, spring(dampingRatio = 0.62f, stiffness = 420f))
        delay(650)
        fly.animateTo(1f, tween(620, easing = FastOutSlowInEasing))
        vm.flightDone(t)
    }
    val img = t.preview ?: return
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val sw = constraints.maxWidth.toFloat(); val sh = constraints.maxHeight.toFloat()
        val ar = img.height.toFloat() / img.width
        val hPx = min(sh * 0.42f, sw * 0.6f * ar); val wPx = hPx / ar
        val ox = ((order % 3) - 1) * 28 * density.density; val oy = (order % 2) * 22 * density.density
        val targetX = sw / 2; val targetY = insetTop + with(density) { (16.dp + Fab / 2).toPx() }
        val f = fly.value; val pp = pop.value
        val endScale = with(density) { 30.dp.toPx() } / max(wPx, hPx)
        Image(
            img, null,
            Modifier
                .size(with(density) { wPx.toDp() }, with(density) { hPx.toDp() })
                .graphicsLayer {
                    translationX = ox + (targetX - sw / 2 - ox) * f
                    translationY = oy + (targetY - sh / 2 - oy) * f
                    val sc = (0.6f + 0.4f * pp) * (1f + (endScale - 1f) * f)
                    scaleX = sc; scaleY = sc
                    rotationZ = -5f * (1 - pp)
                    alpha = min(1f, pp * 1.5f) * (1f - 0.8f * f)
                    shape = RoundedCornerShape(percent = (12 + 38 * f).roundToInt())
                    clip = true
                },
            contentScale = ContentScale.Crop,
        )
    }
}

@Composable
private fun Sheet(vm: BoardViewModel, onClose: () -> Unit, onUnlockChosen: () -> Unit, onBackup: () -> Unit, onRestore: () -> Unit, onTour: () -> Unit) {
    var editing by remember { mutableStateOf<String?>(null) }
    var sure by remember { mutableStateOf(false) }
    var naming by remember { mutableStateOf(false) }
    val buzz = rememberBuzz()
    val cur = vm.data.current
    val cols = vm.data.collections.sortedBy { if (it.isAll) Long.MIN_VALUE else it.t }
    // a page of its own: solid, full screen, a back arrow and a big title (the title shrinks into the bar as you scroll)
    val scroll = rememberScrollState()
    Box(
        Modifier.fillMaxSize().background(PageBg)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { },
    ) {
     Column(Modifier.align(Alignment.TopCenter).widthIn(max = 600.dp).fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
        val scrolled = scroll.value > 40
        Row(Modifier.fillMaxWidth().height(60.dp).padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            val src = remember { MutableInteractionSource() }
            Box(
                Modifier.then(rememberPressScale(src, 0.88f)).size(44.dp).clip(CircleShape).background(CardBg)
                    .clickable(interactionSource = src, indication = null, onClickLabel = "Back to the board") { buzz(Buzz.Tap); onClose() },
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Back, null, Modifier.size(20.dp), tint = Ink) }
            val barA by animateFloatAsState(if (scrolled) 1f else 0f, tween(160), label = "bar")
            Text("Settings", color = Ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 12.dp).graphicsLayer { alpha = barA })
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Hairline.copy(alpha = if (scrolled) Hairline.alpha else 0f)))
        Column(
            Modifier.verticalScroll(scroll).padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(26.dp),
        ) {
            Column(Modifier.padding(start = 4.dp, bottom = 2.dp)) {
                Text("Settings", color = Ink, fontSize = 34.sp, fontWeight = FontWeight.Bold)
                val n = vm.data.stickers.size; val m = vm.data.collections.size
                Text("$n sticker${if (n == 1) "" else "s"} in $m collection${if (m == 1) "" else "s"}", color = Soft, fontSize = 15.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(top = 2.dp))
            }

            // ---------- appearance ----------
            Section("Appearance", if (vm.themeMode == "auto") "Follows your phone's light or dark setting." else null) {
                Segmented(listOf("auto" to "Auto", "light" to "Light", "dark" to "Dark"), vm.themeMode) { vm.setTheme(it) }
            }

            // ---------- movies and shows ----------
            Section("Movies and TV shows", if (vm.filmsHidden) "They are only in Tickets now. Nothing is deleted." else "Hide them to see them only in Tickets.") {
                Segmented(listOf("show" to "Show here", "hide" to "Hide"), if (vm.filmsHidden) "hide" else "show") { vm.hideFilms(it == "hide") }
            }

            // ---------- collections ----------
            Section("Collections", if (cur != null && !cur.isAll && editing == null) "Tap the open collection to rename or delete it." else null) {
                for (c in cols) {
                    val on = c.id == cur?.id
                    if (on && editing == c.id && !c.isAll) {
                        var name by remember(c.id) { mutableStateOf(c.name) }
                        Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            BasicTextField(
                                name, { name = it },
                                Modifier.weight(1f).height(44.dp).glassPick(RoundedCornerShape(14.dp)).padding(horizontal = 14.dp, vertical = 11.dp),
                                textStyle = TextStyle(color = Ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold),
                                singleLine = true, cursorBrush = SolidColor(Accent),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                keyboardActions = KeyboardActions(onDone = { vm.rename(c.id, name); editing = null }),
                            )
                            SmallText("Done", Ink) { buzz(Buzz.Tap); vm.rename(c.id, name); editing = null }
                            // what's also in All stays there; only what's just in this collection is gone for good
                            val lost = vm.onlyIn(c.id)
                            SmallText(if (!sure) "Delete" else if (lost > 0) "Delete + $lost?" else "Sure?", Danger) {
                                if (sure) { buzz(Buzz.Confirm); vm.deleteCollection(c.id); editing = null; sure = false } else { buzz(Buzz.Reject); sure = true }
                            }
                        }
                    } else {
                        val src = remember { MutableInteractionSource() }
                        val rowBg by androidx.compose.animation.animateColorAsState(if (on) (if (Tone.light) Color.White else Color.White.copy(alpha = 0.08f)) else Color.Transparent, tween(180), label = "row")
                        Row(
                            Modifier.then(rememberPressScale(src, 0.97f)).fillMaxWidth().height(56.dp).clip(RoundedCornerShape(16.dp)).background(rowBg)
                                .clickable(interactionSource = src, indication = null) {
                                    if (on) { if (!c.isAll) { buzz(Buzz.Tick); editing = c.id; sure = false } } else { buzz(Buzz.Tick); vm.switchTo(c.id); onClose() }
                                }
                                .padding(horizontal = 10.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            // a little tile: All has its own mark, others their first letter
                            Box(
                                Modifier.size(34.dp).then(if (c.isAll) Modifier.clip(RoundedCornerShape(11.dp)).background(Brush.verticalGradient(listOf(Color(0xFFFF7452), Accent))) else Modifier.glassInset(RoundedCornerShape(11.dp))),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (c.isAll) Icon(Icons.Gallery, null, Modifier.size(18.dp), tint = Color.White)
                                else Text(c.name.trim().take(1).uppercase(), color = Ink, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                            }
                            Column(Modifier.weight(1f)) {
                                Text(c.name, color = if (on) Ink else Ink.copy(alpha = 0.85f), fontSize = 15.sp, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (c.isAll) Text("Everything you add", color = Soft, fontSize = 12.sp)
                                else if (c.manual) Text("Arranged by hand", color = Soft, fontSize = 12.sp)
                            }
                            Text(vm.data.count(c.id).toString(), color = Soft, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                            if (on) Box(Modifier.size(22.dp).clip(CircleShape).background(Accent), contentAlignment = Alignment.Center) {
                                Icon(Icons.Check, null, Modifier.size(13.dp), tint = Color.White)
                            }
                        }
                    }
                }
                if (naming) {
                    var name by remember { mutableStateOf("") }
                    Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        BasicTextField(
                            name, { name = it },
                            Modifier.weight(1f).height(44.dp).glassPick(RoundedCornerShape(14.dp)).padding(horizontal = 14.dp, vertical = 11.dp),
                            textStyle = TextStyle(color = Ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold),
                            singleLine = true, cursorBrush = SolidColor(Accent),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = { buzz(Buzz.Confirm); vm.newCollection(name); naming = false; onClose() }),
                            decorationBox = { inner -> Box { if (name.isEmpty()) Text("Name, e.g. Movie posters", color = Soft, fontSize = 16.sp); inner() } },
                        )
                        SmallText("Add", Ink) { buzz(Buzz.Confirm); vm.newCollection(name); naming = false; onClose() }
                    }
                } else {
                    val src = remember { MutableInteractionSource() }
                    Row(
                        Modifier.then(rememberPressScale(src, 0.97f)).fillMaxWidth().height(52.dp).clip(RoundedCornerShape(16.dp))
                            .clickable(interactionSource = src, indication = null) { buzz(Buzz.Tick); naming = true }.padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(Modifier.size(34.dp).clip(RoundedCornerShape(11.dp)).background(Accent.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
                            Icon(Icons.Plus, null, Modifier.size(18.dp), tint = Accent)
                        }
                        Text("New collection", color = Accent, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            // ---------- arranging (All is always auto) ----------
            if (cur != null && !cur.isAll) Section(
                "Arrange ${cur.name}",
                if (cur.manual) "Drag any sticker to put it wherever you like. Drag empty space to look around." else "Stickers pack themselves close together.",
            ) {
                Segmented(listOf("auto" to "Auto", "manual" to "By hand"), if (cur.manual) "manual" else "auto") { vm.setManual(it == "manual") }
            }

            // ---------- widget ----------
            Section("Home screen widget", "To add it: long-press your home screen › Widgets › Stickerbook. Tap the widget to open the app.") {
                Column(Modifier.padding(6.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("New sticker", color = Soft, fontSize = 13.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(start = 4.dp))
                    Chips(listOf("1m" to "Every minute", "10m" to "Every 10 min", "1h" to "Hourly", "unlock" to "On unlock"), vm.interval) { v -> vm.setShuffle(v); if (v == "unlock") onUnlockChosen() }
                    Spacer(Modifier.height(2.dp))
                    Text("Shows stickers from", color = Soft, fontSize = 13.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(start = 4.dp))
                    Chips(listOf("current" to "Open collection") + cols.map { it.id to it.name }, vm.widgetSource) { vm.setSource(it) }
                    Spacer(Modifier.height(2.dp))
                    Text("Look", color = Soft, fontSize = 13.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(start = 4.dp))
                    Segmented(listOf("glass" to "Tile", "none" to "No background"), vm.widgetStyle) { vm.chooseWidgetStyle(it) }
                }
            }

            // ---------- backup: one .zip with everything; restoring adds what's missing and never removes anything ----------
            Section("Backup", "Saves every collection, sticker, note and link into one file you can keep in Drive or Downloads. Restoring adds back what's missing and never removes anything.") {
                Row(Modifier.padding(6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val a = remember { MutableInteractionSource() }
                    val b = remember { MutableInteractionSource() }
                    Box(
                        Modifier.weight(1f).then(rememberPressScale(a, 0.95f)).height(46.dp).clip(RoundedCornerShape(23.dp)).background(Brush.verticalGradient(listOf(Color(0xFFFF7452), Accent)))
                            .border(0.8.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.35f), Color.Transparent)), RoundedCornerShape(23.dp))
                            .clickable(interactionSource = a, indication = null) { buzz(Buzz.Tap); onBackup() },
                        contentAlignment = Alignment.Center,
                    ) { Text("Back up", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold) }
                    Box(
                        Modifier.weight(1f).then(rememberPressScale(b, 0.95f)).height(46.dp).glassPick(RoundedCornerShape(23.dp))
                            .clickable(interactionSource = b, indication = null) { buzz(Buzz.Tap); onRestore() },
                        contentAlignment = Alignment.Center,
                    ) { Text("Restore", color = Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold) }
                }
            }

            // ---------- help ----------
            Section("Help") {
                val src = remember { MutableInteractionSource() }
                Row(
                    Modifier.then(rememberPressScale(src, 0.97f)).fillMaxWidth().height(56.dp).clip(RoundedCornerShape(16.dp))
                        .clickable(interactionSource = src, indication = null) { buzz(Buzz.Tap); onTour() }.padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(Modifier.size(34.dp).clip(RoundedCornerShape(11.dp)).background(Accent.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
                        Icon(Icons.Open, null, Modifier.size(17.dp), tint = Accent)
                    }
                    Column(Modifier.weight(1f)) {
                        Text("Take the tour again", color = Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        Text("A quick look at everything Stickerbook does", color = Soft, fontSize = 12.sp)
                    }
                }
            }
            Text("Stickerbook", color = Soft.copy(alpha = 0.6f), fontSize = 12.sp, modifier = Modifier.fillMaxWidth(), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        }
     }
    }
}

/** A titled group in settings: small heading, a soft card, and an optional note under it. */
@Composable
private fun Section(title: String, footer: String? = null, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Column {
        Text(if (Tone.dial) title.uppercase() else title, color = Ink.copy(alpha = 0.72f), fontSize = if (Tone.dial) 11.sp else 14.sp, fontFamily = if (Tone.dial) DialMono else null, letterSpacing = if (Tone.dial) 0.12.em else androidx.compose.ui.unit.TextUnit.Unspecified, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 8.dp))
        Column(
            Modifier.fillMaxWidth()
                .then(if (Tone.light) Modifier.shadow(2.dp, RoundedCornerShape(22.dp), ambientColor = Color.Black.copy(alpha = 0.06f), spotColor = Color.Black.copy(alpha = 0.08f)) else Modifier)
                .clip(RoundedCornerShape(22.dp)).background(CardBg).border(0.8.dp, Hairline, RoundedCornerShape(22.dp)).padding(6.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp), content = content,
        )
        if (footer != null) Text(footer, color = Soft, fontSize = 12.sp, lineHeight = 17.sp, modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 8.dp))
    }
}

/** Two or more choices with a pill that slides to the chosen one. */
@Composable
private fun Segmented(options: List<Pair<String, String>>, selected: String, onPick: (String) -> Unit) {
    val buzz = rememberBuzz()
    val idx = options.indexOfFirst { it.first == selected }.coerceAtLeast(0)
    val at by animateFloatAsState(idx.toFloat(), Motion.settle(), label = "segment")
    BoxWithConstraints(Modifier.fillMaxWidth().height(46.dp).clip(RoundedCornerShape(23.dp)).background(Color.Black.copy(alpha = if (Tone.light) 0.04f else 0.18f)).padding(4.dp)) {
        val segW = maxWidth / options.size
        Box(
            Modifier.offset { IntOffset((segW.toPx() * at).roundToInt(), 0) }.width(segW).height(38.dp)
                .glassPick(RoundedCornerShape(19.dp)),
        )
        Row(Modifier.fillMaxSize()) {
            options.forEachIndexed { i, (v, label) ->
                val on = i == idx
                val fg by androidx.compose.animation.animateColorAsState(if (on) Ink else Soft, tween(180), label = "segText")
                Box(
                    Modifier.weight(1f).height(38.dp).clip(RoundedCornerShape(19.dp))
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { if (!on) { buzz(Buzz.Tick); onPick(v) } },
                    contentAlignment = Alignment.Center,
                ) { Text(if (Tone.dial) label.uppercase() else label, color = fg, fontSize = if (Tone.dial) 11.sp else 14.sp, fontFamily = if (Tone.dial) DialMono else null, letterSpacing = if (Tone.dial) 0.06.em else androidx.compose.ui.unit.TextUnit.Unspecified, fontWeight = FontWeight.SemiBold) }
            }
        }
    }
}

/** Everything in All that isn't in this collection yet: tap to choose, then Add. */
@Composable
private fun AllPicker(vm: BoardViewModel, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val items = remember(vm.data) { vm.addable() }
    val chosen = remember { mutableStateListOf<String>() }
    val buzz = rememberBuzz()
    Box(
        Modifier.fillMaxSize().background(if (Tone.light) Color(0xF2161618).ui else Color(0xF2000000)).clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { }
            .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp, top = 14.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Add from All", color = Ink, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Text("to ${vm.data.current?.name ?: ""}", color = Soft, fontSize = 14.sp)
                }
                Box(Modifier.size(44.dp).clip(CircleShape).background(Color.White.ui.copy(alpha = 0.1f)).clickable(onClickLabel = "Close") { onClose() }, contentAlignment = Alignment.Center) {
                    Icon(Icons.Close, null, Modifier.size(18.dp), tint = Ink)
                }
            }
            if (items.isEmpty()) Box(Modifier.weight(1f).fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) {
                Text("Everything in All is already here.", color = Soft, fontSize = 15.sp)
            } else androidx.compose.foundation.lazy.grid.LazyVerticalGrid(
                androidx.compose.foundation.lazy.grid.GridCells.Adaptive(104.dp),
                Modifier.weight(1f).fillMaxWidth(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 12.dp, end = 12.dp, bottom = 110.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(items.size, key = { items[it].id }) { i ->
                    val st = items[i]
                    val on = st.id in chosen
                    val thumb by androidx.compose.runtime.produceState<ImageBitmap?>(vm.images[st.id], st.id) {
                        if (value == null) value = withContext(kotlinx.coroutines.Dispatchers.IO) {
                            BitmapFactory.decodeFile(com.stickerbook.app.data.Library.smallFile(ctx, st.id).path, BitmapFactory.Options().apply { inSampleSize = 2 })?.asImageBitmap()
                        }
                    }
                    val k by animateFloatAsState(if (on) 0.88f else 1f, Motion.pop(), label = "pick")
                    Box(
                        Modifier.aspectRatio(1f).clip(RoundedCornerShape(18.dp))
                            .background(if (on) Color.White.ui.copy(alpha = 0.16f) else Color.White.ui.copy(alpha = 0.05f))
                            .clickable { buzz(Buzz.Tick); if (on) chosen.remove(st.id) else chosen += st.id },
                        contentAlignment = Alignment.Center,
                    ) {
                        thumb?.let { Image(it, null, Modifier.fillMaxSize().padding(10.dp).graphicsLayer { scaleX = k; scaleY = k; rotationZ = st.r }, contentScale = ContentScale.Fit) }
                        Box(
                            Modifier.align(Alignment.TopEnd).padding(7.dp).size(24.dp).clip(CircleShape)
                                .background(if (on) Accent else Color(0x661E1E22).ui).border(2.dp, Color.White.ui, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) { if (on) Icon(Icons.Check, null, Modifier.size(14.dp), tint = Color.White) }
                    }
                }
            }
        }
        val ok = chosen.isNotEmpty()
        Box(
            Modifier.align(Alignment.BottomCenter).padding(20.dp).height(Fab).widthIn(min = 200.dp).clip(RoundedCornerShape(50))
                .background(if (ok) Ink else Ink.copy(alpha = 0.3f)).clickable(enabled = ok) { buzz(Buzz.Tap); vm.addFromAll(chosen.toSet()); onClose() }.padding(horizontal = 28.dp),
            contentAlignment = Alignment.Center,
        ) { Text(if (ok) "Add ${chosen.size}" else "Choose stickers", color = Color(0xFF111111).ui, fontSize = 16.sp, fontWeight = FontWeight.SemiBold) }
    }
}

@Composable
private fun Chips(options: List<Pair<String, String>>, selected: String, onPick: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        for (row in options.chunked(2)) Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for ((v, label) in row) {
                val on = v == selected
                val src = remember { MutableInteractionSource() }
                val buzz = rememberBuzz()
                val fg by androidx.compose.animation.animateColorAsState(if (on) Ink else Soft, tween(180), label = "chipText")
                Box(
                    Modifier.weight(1f).then(rememberPressScale(src, 0.95f)).height(40.dp)
                        .then(if (on) Modifier.glassPick(RoundedCornerShape(20.dp)) else Modifier.clip(RoundedCornerShape(20.dp)).background(Color.Black.copy(alpha = if (Tone.light) 0.04f else 0.16f)))
                        .clickable(interactionSource = src, indication = null) { if (!on) buzz(Buzz.Tick); onPick(v) },
                    contentAlignment = Alignment.Center,
                ) { Text(label, color = fg, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 10.dp)) }
            }
            if (row.size == 1) Spacer(Modifier.weight(1f))
        }
    }
}

@Composable
private fun SmallText(text: String, color: Color, onClick: () -> Unit) {
    Box(Modifier.height(44.dp).clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick).padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
        Text(text, color = color, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    }
}
