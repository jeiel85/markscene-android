package com.markscene.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.markscene.app.R
import com.markscene.app.domain.Block
import com.markscene.app.domain.DayPage
import com.markscene.app.domain.PageLayout
import com.markscene.app.domain.Photo
import com.markscene.app.domain.Shape
import java.time.LocalDate

/** 지면에서 할 수 있는 일. */
class DayActions(
    val openPhoto: (Photo) -> Unit,
    val addPhotos: () -> Unit,
    val setNote: (LocalDate, String) -> Unit,
    val share: (DayPage) -> Unit,
    val openDay: (LocalDate) -> Unit
)

private val GAP = 4.dp
private val EDGE = 20.dp

/** 하루의 지면. [photoModifier] 는 사진이 크게 열릴 때 이어지는 움직임을 붙인다. */
@Composable
fun DayView(
    page: DayPage,
    before: List<DayPage>,
    actions: DayActions,
    listState: LazyListState,
    modifier: Modifier = Modifier,
    photoModifier: @Composable (Photo) -> Modifier = { Modifier }
) {
    val cover = page.cover
    val blocks = remember(page.photos, page.coverId) {
        PageLayout.plan(
            page.photos.map { Shape(it.aspect, it.caption.isNotBlank()) },
            page.photos.indexOf(cover).coerceAtLeast(0)
        ).drop(1)
    }
    BoxWithConstraints(modifier.fillMaxSize().background(LocalSheet.current.paper)) {
        val wide = maxWidth >= 720.dp && maxWidth > maxHeight
        if (wide) {
            // 넓은 화면은 펼친 책처럼: 왼쪽에 대표 사진, 오른쪽에 글과 나머지 사진.
            Row(Modifier.fillMaxSize()) {
                Hero(page, cover, actions, Modifier.weight(1f).fillMaxHeight(), photoModifier, Alignment.BottomStart)
                LazyColumn(
                    Modifier.weight(1f).fillMaxHeight().imePadding(),
                    listState,
                    contentPadding = PaddingValues(
                        top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 12.dp,
                        bottom = 128.dp
                    )
                ) { body(page, cover, blocks, before, actions, photoModifier) }
            }
        } else {
            val ratio = (cover?.aspect ?: 0.95f).coerceIn(if (maxWidth > 600.dp) 1.1f else 0.8f, 1.5f)
            LazyColumn(Modifier.fillMaxSize().imePadding(), listState, contentPadding = PaddingValues(bottom = 128.dp)) {
                item("hero") { Hero(page, cover, actions, Modifier.fillMaxWidth().aspectRatio(ratio), photoModifier) }
                body(page, cover, blocks, before, actions, photoModifier)
            }
        }
    }
}

private fun LazyListScope.body(
    page: DayPage,
    cover: Photo?,
    blocks: List<Block>,
    before: List<DayPage>,
    actions: DayActions,
    photoModifier: @Composable (Photo) -> Modifier
) {
    item("head") { Head(page, cover, actions) }
    items(blocks, key = { block -> "b" + page.photos[first(block)].id }) { block ->
        BlockView(block, page.photos, actions, photoModifier)
    }
    if (before.isNotEmpty()) item("before") { SameDay(before, actions) }
}

private fun first(block: Block): Int = when (block) {
    is Block.Hero -> block.index
    is Block.Full -> block.index
    is Block.Side -> block.index
    is Block.Strip -> block.indices.first()
}

@Composable
private fun Hero(
    page: DayPage,
    cover: Photo?,
    actions: DayActions,
    modifier: Modifier,
    photoModifier: @Composable (Photo) -> Modifier,
    // 넓은 화면에서는 오른쪽 아래가 막대에 가린다.
    stampAt: Alignment = Alignment.BottomEnd
) {
    Box(modifier) {
        if (cover != null) {
            PhotoImage(
                cover,
                photoModifier(cover).fillMaxSize().clickable(role = Role.Image) { actions.openPhoto(cover) }
            )
            // 상태 표시줄의 시계가 밝은 사진 위에서도 보이게 한다.
            Box(
                Modifier.fillMaxWidth().height(96.dp)
                    .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.35f), Color.Transparent)))
            )
        } else {
            // 아직 빛을 받지 않은 필름.
            Box(
                Modifier.fillMaxSize().background(Color(0xFF14171A))
                    .clickable(role = Role.Button, onClick = actions.addPhotos).testTag("empty-day"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    stringResource(if (page.day == LocalDate.now()) R.string.empty_today else R.string.empty_day),
                    style = Type.label, color = Color(0xFFE9ECEE)
                )
            }
        }
        DateStamp(page.day, 24.dp, Modifier.align(stampAt).padding(20.dp))
    }
}

@Composable
private fun Head(page: DayPage, cover: Photo?, actions: DayActions) {
    val sheet = LocalSheet.current
    Column(Modifier.padding(start = EDGE, end = 8.dp, top = 12.dp, bottom = 28.dp)) {
        if (!cover?.caption.isNullOrBlank()) Caption(cover!!, Modifier.padding(end = 12.dp, bottom = 24.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).semantics(mergeDescendants = true) { heading() }) {
                Text(weekday(page.day), style = Type.label, color = sheet.quiet)
                Text(shortDate(page.day), style = Type.day, color = sheet.ink)
            }
            if (page.photos.isNotEmpty()) {
                PlainIcon(Icons.Rounded.IosShare, stringResource(R.string.share_page), { actions.share(page) })
            }
        }
        Spacer(Modifier.height(14.dp))
        Writing(
            key = "note-${page.day}",
            value = page.note,
            onChange = { actions.setNote(page.day, it) },
            hint = stringResource(R.string.note_hint),
            style = Type.note,
            modifier = Modifier.fillMaxWidth().padding(end = 12.dp).testTag("note")
        )
    }
}

@Composable
private fun Caption(photo: Photo, modifier: Modifier = Modifier) {
    if (photo.caption.isBlank()) return
    Text(
        photo.caption, modifier,
        style = Type.caption, color = LocalSheet.current.ink,
        maxLines = 8, overflow = TextOverflow.Ellipsis
    )
}

@Composable
private fun BlockView(
    block: Block,
    photos: List<Photo>,
    actions: DayActions,
    photoModifier: @Composable (Photo) -> Modifier
) {
    @Composable
    fun Picture(photo: Photo, modifier: Modifier) = PhotoImage(
        photo,
        modifier.then(photoModifier(photo)).aspectRatio(photo.aspect.coerceIn(0.4f, 3f))
            .clickable(role = Role.Image) { actions.openPhoto(photo) }
    )

    when (block) {
        is Block.Hero -> Unit
        is Block.Full -> Column(Modifier.padding(bottom = 24.dp)) {
            val photo = photos[block.index]
            Picture(photo, Modifier.fillMaxWidth())
            Caption(photo, Modifier.padding(start = EDGE, end = EDGE, top = 10.dp))
        }
        is Block.Side -> {
            val photo = photos[block.index]
            Row(Modifier.fillMaxWidth().padding(bottom = 24.dp), verticalAlignment = Alignment.Bottom) {
                if (block.atEnd) Caption(photo, Modifier.weight(0.4f).padding(start = EDGE, end = 14.dp))
                if (block.atEnd && photo.caption.isBlank()) Spacer(Modifier.weight(0.4f))
                Picture(photo, Modifier.weight(0.6f))
                if (!block.atEnd) Caption(photo, Modifier.weight(0.4f).padding(start = 14.dp, end = EDGE))
                if (!block.atEnd && photo.caption.isBlank()) Spacer(Modifier.weight(0.4f))
            }
        }
        is Block.Strip -> Row(
            Modifier.fillMaxWidth().padding(bottom = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(GAP)
        ) {
            block.indices.forEachIndexed { at, index ->
                val photo = photos[index]
                // 너비를 비율대로 나누면 높이가 저절로 같아진다.
                Column(Modifier.weight(photo.aspect.coerceIn(0.4f, 3f))) {
                    Picture(photo, Modifier.fillMaxWidth())
                    Caption(
                        photo,
                        Modifier.padding(
                            start = if (at == 0) EDGE else 8.dp,
                            end = if (at == block.indices.lastIndex) EDGE else 8.dp,
                            top = 10.dp
                        )
                    )
                }
            }
        }
    }
}

/** 지난 해들의 같은 날. */
@Composable
private fun SameDay(before: List<DayPage>, actions: DayActions) {
    Column(Modifier.padding(start = EDGE, end = EDGE, top = 20.dp)) {
        Text(
            stringResource(R.string.same_day),
            Modifier.padding(bottom = 14.dp).semantics { heading() },
            style = Type.title, color = LocalSheet.current.ink
        )
        for (page in before) {
            val cover = page.cover ?: continue
            Row(
                Modifier.fillMaxWidth().padding(bottom = 12.dp)
                    .clickable(role = Role.Button) { actions.openDay(page.day) },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.width(148.dp).aspectRatio(1.4f)) {
                    PhotoImage(cover, Modifier.fillMaxSize(), described = false)
                    DateStamp(page.day, 11.dp, Modifier.align(Alignment.BottomEnd).padding(9.dp))
                }
                Text(
                    page.note.ifBlank { cover.caption },
                    Modifier.weight(1f).padding(start = 14.dp),
                    style = Type.caption, color = LocalSheet.current.ink,
                    maxLines = 4, overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
