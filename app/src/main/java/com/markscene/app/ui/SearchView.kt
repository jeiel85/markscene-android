package com.markscene.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.itemsIndexed
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.markscene.app.R
import com.markscene.app.domain.DayPage
import com.markscene.app.domain.Hit
import com.markscene.app.domain.Photo
import com.markscene.app.domain.Search
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchView(
    pages: List<DayPage>,
    query: String,
    onQuery: (String) -> Unit,
    onPhoto: (Photo) -> Unit,
    onDay: (LocalDate) -> Unit,
    modifier: Modifier = Modifier
) {
    val sheet = LocalSheet.current
    val focus = LocalFocusManager.current
    // 지울 때마다 칸을 새것으로 바꾼다. 치는 동안에는 칸이 바깥 값을 따르지 않기 때문이다.
    var round by rememberSaveable { mutableIntStateOf(0) }
    val frequent = remember(pages) { Search.frequent(pages) }
    // 어떤 낱말로 찾은 결과인지 함께 둔다. 찾는 중에 "없습니다"가 비치지 않게 하려는 것이다.
    val found by produceState<Pair<String, List<Hit>>>("" to emptyList(), pages, query) {
        value = query to withContext(Dispatchers.Default) { Search.find(pages, query) }
    }
    Column(modifier.fillMaxSize().background(sheet.paper).statusBarsPadding().imePadding()) {
        Row(Modifier.padding(start = 20.dp, end = 8.dp, top = 16.dp, bottom = 12.dp).heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            Writing(
                "search-$round", query, onQuery, stringResource(R.string.search_hint), Type.day,
                Modifier.weight(1f).testTag("search"), singleLine = true,
                keyboard = KeyboardOptions(imeAction = ImeAction.Search)
            )
            if (query.isNotEmpty()) {
                PlainIcon(Icons.Rounded.Close, stringResource(R.string.search_clear), { round++; onQuery("") })
            }
        }
        when {
            query.isBlank() && frequent.isEmpty() -> Quiet(stringResource(R.string.search_empty_diary))
            query.isBlank() -> FlowRow(
                Modifier.padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                for (word in frequent) {
                    Text(
                        word,
                        Modifier.clickable(role = Role.Button) {
                            // 커서가 칸에 있으면 칸이 바깥 값을 따르지 않는다. 자판도 내려 결과를 보인다.
                            focus.clearFocus()
                            onQuery(word)
                        }.padding(vertical = 13.dp),
                        style = Type.title, color = sheet.ink
                    )
                }
            }
            found.second.isEmpty() -> if (found.first == query) Quiet(stringResource(R.string.search_none))
            else -> Results(found.second, onPhoto, onDay)
        }
    }
}

@Composable
private fun Quiet(text: String) =
    Text(text, Modifier.padding(horizontal = 20.dp, vertical = 8.dp), style = Type.note, color = LocalSheet.current.quiet)

@Composable
private fun Results(hits: List<Hit>, onPhoto: (Photo) -> Unit, onDay: (LocalDate) -> Unit) {
    val sheet = LocalSheet.current
    LazyVerticalStaggeredGrid(
        StaggeredGridCells.Adaptive(164.dp),
        contentPadding = PaddingValues(start = 4.dp, end = 4.dp, bottom = 128.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalItemSpacing = 18.dp
    ) {
        itemsIndexed(
            hits,
            key = { _, hit -> hit.photo?.id ?: "day-${hit.day}" },
            span = { _, hit -> if (hit.photo == null) StaggeredGridItemSpan.FullLine else StaggeredGridItemSpan.SingleLane }
        ) { _, hit ->
            val photo = hit.photo
            Column(
                Modifier.fillMaxWidth().clickable(role = Role.Button) {
                    if (photo != null) onPhoto(photo) else onDay(hit.day)
                }
            ) {
                if (photo != null) {
                    Box {
                        PhotoImage(photo, Modifier.fillMaxWidth().aspectRatio(photo.aspect.coerceIn(0.6f, 1.8f)))
                        DateStamp(photo.day, 11.dp, Modifier.align(Alignment.BottomEnd).padding(9.dp))
                    }
                } else {
                    Text(longDate(hit.day), Modifier.padding(horizontal = 16.dp), style = Type.label, color = sheet.quiet)
                }
                if (hit.snippet.isNotBlank()) {
                    Text(
                        hit.snippet,
                        Modifier.padding(horizontal = if (photo == null) 16.dp else 8.dp, vertical = 8.dp),
                        style = if (photo == null) Type.note else Type.caption,
                        color = sheet.ink, maxLines = 3, overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
