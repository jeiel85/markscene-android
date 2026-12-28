package com.markscene.app.ui

import android.media.MediaPlayer
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.InputChipDefaults
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.markscene.app.R
import com.markscene.app.domain.DayPage
import com.markscene.app.domain.PageColour
import com.markscene.app.domain.Photo
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

class PhotoActions(
    val close: () -> Unit,
    val setCaption: (Photo, String) -> Unit,
    val setPlace: (Photo, String) -> Unit,
    val addTag: (Photo, String) -> Unit,
    val removeTag: (Photo, String) -> Unit,
    val setCover: (Photo) -> Unit,
    val move: (Photo, LocalDate) -> Unit,
    val share: (Photo) -> Unit,
    val delete: (Photo) -> Unit,
    val voiceFile: (Photo) -> File?
)

/** 사진 한 장을 크게 보고 글을 붙이는 화면. 어두운 방에서 사진만 밝게 본다. */
@Composable
fun PhotoViewer(
    page: DayPage,
    photo: Photo,
    actions: PhotoActions,
    onShow: (Photo) -> Unit,
    photoModifier: @Composable (Photo) -> Modifier = { Modifier }
) {
    val photos = page.photos
    val pager = rememberPagerState(initialPage = photos.indexOf(photo).coerceAtLeast(0)) { photos.size }
    LaunchedEffect(pager.settledPage) { photos.getOrNull(pager.settledPage)?.let(onShow) }
    val shown = photos.getOrNull(pager.currentPage) ?: photo

    CompositionLocalProvider(LocalSheet provides Sheet.of(page.cover?.colour ?: PageColour.NEUTRAL, dark = true)) {
        SheetTheme {
            BoxWithConstraints(Modifier.fillMaxSize().background(LocalSheet.current.paper).testTag("viewer")) {
                val wide = maxWidth > maxHeight && maxWidth >= 600.dp
                val detailsHeight = maxHeight * 0.42f
                val pictures: @Composable (Modifier) -> Unit = { modifier ->
                    HorizontalPager(pager, modifier, key = { photos[it].id }) { index ->
                        Zoomable {
                            PhotoImage(photos[index], photoModifier(photos[index]).fillMaxSize(), ContentScale.Fit)
                        }
                    }
                }
                if (wide) {
                    Row(Modifier.fillMaxSize()) {
                        pictures(Modifier.weight(1f).fillMaxHeight())
                        Details(shown, actions, Modifier.width(340.dp).fillMaxHeight().statusBarsPadding().padding(top = 56.dp))
                    }
                } else {
                    Column(Modifier.fillMaxSize().imePadding()) {
                        pictures(Modifier.weight(1f).fillMaxWidth().statusBarsPadding().padding(top = 56.dp))
                        Details(shown, actions, Modifier.fillMaxWidth().heightIn(max = detailsHeight))
                    }
                }
                TopRow(shown, page, actions)
            }
        }
    }
}

@Composable
private fun TopRow(photo: Photo, page: DayPage, actions: PhotoActions) {
    var menu by remember { mutableStateOf(false) }
    var moving by rememberSaveable { mutableStateOf(false) }
    var deleting by rememberSaveable { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        PlainIcon(Icons.Rounded.Close, stringResource(R.string.close), actions.close)
        DateStamp(photo.day, 15.dp)
        Box {
            PlainIcon(Icons.Rounded.MoreVert, stringResource(R.string.more), { menu = true })
            DropdownMenu(menu, { menu = false }) {
                @Composable
                fun Entry(text: Int, action: () -> Unit) =
                    DropdownMenuItem({ Text(stringResource(text), style = Type.label) }, { menu = false; action() })
                if (page.cover?.id != photo.id) Entry(R.string.make_cover) { actions.setCover(photo) }
                Entry(R.string.move_day) { moving = true }
                Entry(R.string.share_photo) { actions.share(photo) }
                Entry(R.string.delete_photo) { deleting = true }
            }
        }
    }
    if (moving) MoveDialog(photo.day, { moving = false }) { moving = false; actions.move(photo, it) }
    if (deleting) {
        AlertDialog(
            onDismissRequest = { deleting = false },
            title = { Text(stringResource(R.string.delete_title)) },
            text = { Text(stringResource(R.string.delete_text)) },
            confirmButton = {
                TextButton({ deleting = false; actions.delete(photo) }) { Text(stringResource(R.string.delete_photo)) }
            },
            dismissButton = { TextButton({ deleting = false }) { Text(stringResource(R.string.cancel)) } }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MoveDialog(day: LocalDate, onDismiss: () -> Unit, onPick: (LocalDate) -> Unit) {
    fun millis(date: LocalDate) = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    val today = remember { millis(LocalDate.now()) }
    val state = rememberDatePickerState(
        initialSelectedDateMillis = millis(day),
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis <= today
        }
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton({
                state.selectedDateMillis?.let {
                    onPick(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate())
                }
            }) { Text(stringResource(R.string.move_day)) }
        },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel)) } }
    ) { DatePicker(state) }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun Details(photo: Photo, actions: PhotoActions, modifier: Modifier) {
    val sheet = LocalSheet.current
    Column(
        modifier.verticalScroll(rememberScrollState()).navigationBarsPadding()
            .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Writing(
            "caption-${photo.id}", photo.caption, { actions.setCaption(photo, it) },
            stringResource(R.string.caption_hint), Type.note, Modifier.fillMaxWidth().testTag("caption")
        )
        Writing(
            "place-${photo.id}", photo.place, { actions.setPlace(photo, it) },
            stringResource(R.string.place_hint), Type.caption, Modifier.fillMaxWidth(), singleLine = true,
            keyboard = KeyboardOptions(imeAction = ImeAction.Done)
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.Center) {
            for (tag in photo.tags) {
                InputChip(
                    selected = false,
                    onClick = { actions.removeTag(photo, tag) },
                    label = { Text(tag, style = Type.caption) },
                    trailingIcon = {
                        Icon(Icons.Rounded.Close, stringResource(R.string.remove_tag, tag), Modifier.width(16.dp))
                    },
                    shape = RoundedCornerShape(4.dp),
                    colors = InputChipDefaults.inputChipColors(
                        containerColor = sheet.raised, labelColor = sheet.ink, trailingIconColor = sheet.quiet
                    ),
                    border = null
                )
            }
            NewTag { actions.addTag(photo, it) }
        }
        actions.voiceFile(photo)?.let { VoiceButton(it) }
        if (photo.words.isNotBlank()) {
            Column {
                Text(stringResource(R.string.words_in_photo), style = Type.small, color = sheet.quiet)
                SelectionContainer { Text(photo.words, style = Type.caption, color = sheet.ink) }
            }
        }
    }
}

@Composable
private fun NewTag(onAdd: (String) -> Unit) {
    var round by remember { mutableIntStateOf(0) }
    var text by remember(round) { mutableStateOf("") }
    // 태그를 하나 넣으면 칸을 비우고 이어서 받는다.
    Writing(
        "tag-$round", text, { text = it }, stringResource(R.string.tag_hint), Type.caption,
        Modifier.widthIn(min = 96.dp).padding(vertical = 14.dp), singleLine = true,
        keyboard = KeyboardOptions(imeAction = ImeAction.Done),
        onDone = KeyboardActions(onDone = { onAdd(text); round++ })
    )
}

/** 옛 버전에서 붙인 오디오 메모. */
@Composable
private fun VoiceButton(file: File) {
    var player by remember(file) { mutableStateOf<MediaPlayer?>(null) }
    fun stop() {
        player?.release()
        player = null
    }
    DisposableEffect(file) { onDispose { stop() } }
    val playing = player != null
    TextButton({
        if (playing) {
            stop()
        } else {
            val next = MediaPlayer()
            try {
                next.setDataSource(file.path)
                next.setOnCompletionListener { stop() }
                next.prepare()
                next.start()
                player = next
            } catch (e: java.io.IOException) {
                next.release()
            }
        }
    }) {
        Icon(if (playing) Icons.Rounded.Stop else Icons.Rounded.PlayArrow, null)
        Text(stringResource(if (playing) R.string.voice_stop else R.string.voice_play), style = Type.label)
    }
}

/** 두 손가락으로 키우고, 두 번 두드려 키웠다 되돌린다. 키우지 않았을 때는 옆으로 넘기기를 막지 않는다. */
@Composable
private fun Zoomable(content: @Composable () -> Unit) {
    var zoom by remember { mutableFloatStateOf(1f) }
    var shift by remember { mutableStateOf(Offset.Zero) }
    Box(
        Modifier.fillMaxSize()
            .pointerInput(Unit) {
                detectTapGestures(onDoubleTap = { at ->
                    if (zoom > 1f) {
                        zoom = 1f
                        shift = Offset.Zero
                    } else {
                        zoom = 2.5f
                        shift = (Offset(size.width / 2f, size.height / 2f) - at) * 1.5f
                    }
                })
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent()
                        val fingers = event.changes.count { it.pressed }
                        if (fingers > 1 || zoom > 1f) {
                            zoom = (zoom * event.calculateZoom()).coerceIn(1f, 5f)
                            val limit = Offset(size.width * (zoom - 1) / 2, size.height * (zoom - 1) / 2)
                            val next = shift + event.calculatePan()
                            shift = Offset(next.x.coerceIn(-limit.x, limit.x), next.y.coerceIn(-limit.y, limit.y))
                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                        }
                    } while (event.changes.any { it.pressed })
                }
            }
            .graphicsLayer {
                scaleX = zoom
                scaleY = zoom
                translationX = shift.x
                translationY = shift.y
            }
    ) { content() }
}
