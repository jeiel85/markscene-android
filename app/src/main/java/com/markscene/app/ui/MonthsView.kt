package com.markscene.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.markscene.app.R
import com.markscene.app.domain.DayPage
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle as DayTextStyle

/** 첫 사진이 있는 달부터 이번 달까지. */
fun monthsOf(pages: List<DayPage>, today: LocalDate): List<YearMonth> {
    val last = YearMonth.from(maxOf(today, pages.lastOrNull()?.day ?: today))
    val first = YearMonth.from(minOf(today, pages.firstOrNull()?.day ?: today))
    return generateSequence(first) { it.plusMonths(1) }.takeWhile { it <= last }.toList()
}

/** 달력. 날마다 그날의 대표 사진이 칸을 채운다. */
@Composable
fun MonthsView(
    pages: List<DayPage>,
    today: LocalDate,
    listState: LazyListState,
    onDay: (LocalDate) -> Unit,
    onSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val months = remember(pages, today) { monthsOf(pages, today) }
    val byDay = remember(pages) { pages.associateBy { it.day } }
    val sheet = LocalSheet.current
    Box(modifier.fillMaxSize().background(sheet.paper), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            Modifier.widthIn(max = 640.dp).fillMaxSize(),
            listState,
            contentPadding = PaddingValues(
                start = 12.dp, end = 12.dp, bottom = 128.dp,
                top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 8.dp
            )
        ) { items(months, key = { it.toString() }) { Month(it, byDay, today, onDay) } }
        Box(Modifier.fillMaxWidth().statusBarsPadding().padding(4.dp), contentAlignment = Alignment.TopEnd) {
            PlainIcon(Icons.Rounded.Settings, stringResource(R.string.settings), onSettings)
        }
    }
}

@Composable
private fun Month(month: YearMonth, byDay: Map<LocalDate, DayPage>, today: LocalDate, onDay: (LocalDate) -> Unit) {
    val sheet = LocalSheet.current
    val locale = appLocale()
    Column(Modifier.fillMaxWidth().padding(bottom = 36.dp)) {
        Column(Modifier.padding(start = 8.dp, bottom = 12.dp).semantics(mergeDescendants = true) { heading() }) {
            Text(month.year.toString(), style = Type.label, color = sheet.quiet)
            Text(monthName(month.atDay(1)), style = Type.day, color = sheet.ink)
        }
        Row(Modifier.padding(bottom = 6.dp)) {
            // 한국 달력처럼 일요일부터 센다.
            for (i in 0..6) {
                Text(
                    DayOfWeek.SUNDAY.plus(i.toLong()).getDisplayName(DayTextStyle.NARROW, locale),
                    Modifier.weight(1f), style = Type.small, color = sheet.quiet, textAlign = TextAlign.Center
                )
            }
        }
        val blanks = month.atDay(1).dayOfWeek.value % 7
        val weeks = (blanks + month.lengthOfMonth() + 6) / 7
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            repeat(weeks) { week ->
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    for (column in 0..6) {
                        val number = week * 7 + column - blanks + 1
                        if (number in 1..month.lengthOfMonth()) {
                            val day = month.atDay(number)
                            DayCell(day, byDay[day], day == today, onDay, Modifier.weight(1f))
                        } else {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DayCell(day: LocalDate, page: DayPage?, isToday: Boolean, onDay: (LocalDate) -> Unit, modifier: Modifier) {
    val sheet = LocalSheet.current
    val cover = page?.cover
    val name = longDate(day)
    val count = page?.photos?.size ?: 0
    val spoken = if (count > 0) stringResource(R.string.day_with_photos, name, count) else name
    var cell = modifier.aspectRatio(0.76f)
    if (page != null) {
        cell = cell.clickable(role = Role.Button) { onDay(day) }.semantics { contentDescription = spoken }
    }
    if (isToday) cell = cell.border(2.dp, StampOrange)
    Box(cell) {
        if (cover != null) {
            PhotoImage(cover, Modifier.fillMaxSize(), described = false)
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.42f), 0.45f to Color.Transparent)
                )
            )
        } else if (page != null && !page.isBlank) {
            // 글만 있는 날.
            Box(Modifier.fillMaxSize().background(sheet.raised))
        }
        Text(
            day.dayOfMonth.toString(), Modifier.padding(start = 6.dp, top = 5.dp),
            style = Type.small,
            color = if (cover != null) Color.White else if (page != null) sheet.ink else sheet.quiet
        )
    }
}
