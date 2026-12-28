package com.markscene.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.markscene.app.R
import com.markscene.app.domain.PageColour
import com.markscene.app.domain.Stamp
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** 날짜 도장의 주황. 지면 색이 무엇이든 이 색만은 바뀌지 않는다. */
val StampOrange = Color(0xFFFF6A2B)

/** 지면 하나의 색. 그날 대표 사진에서 나온다. */
@Immutable
data class Sheet(val paper: Color, val ink: Color, val quiet: Color, val raised: Color) {
    companion object {
        fun of(seed: Int, dark: Boolean) = PageColour.sheet(seed, dark).let {
            Sheet(Color(it.paper), Color(it.ink), Color(it.quiet), Color(it.raised))
        }

        fun between(a: Sheet, b: Sheet, t: Float) = Sheet(
            lerp(a.paper, b.paper, t), lerp(a.ink, b.ink, t), lerp(a.quiet, b.quiet, t), lerp(a.raised, b.raised, t)
        )
    }
}

val LocalSheet = compositionLocalOf { Sheet.of(PageColour.NEUTRAL, dark = false) }

@OptIn(ExperimentalTextApi::class)
private fun face(weight: Int) = Font(
    R.font.pretendard,
    FontWeight(weight),
    variationSettings = FontVariation.Settings(FontVariation.weight(weight))
)

private val Pretendard = FontFamily(face(400), face(500), face(600), face(800))

/** 한국어를 낱말 가운데서 끊지 않는다(Android 14부터. 그 전에는 글자마다 끊긴다). */
private val ByWord = LineBreak(LineBreak.Strategy.Simple, LineBreak.Strictness.Normal, LineBreak.WordBreak.Phrase)

object Type {
    /** 지면 머리의 날짜. */
    val day = TextStyle(fontFamily = Pretendard, fontWeight = FontWeight(800), fontSize = 34.sp, lineHeight = 40.sp, letterSpacing = (-0.035).em)
    val title = TextStyle(fontFamily = Pretendard, fontWeight = FontWeight(800), fontSize = 24.sp, lineHeight = 30.sp, letterSpacing = (-0.03).em)
    /** 하루의 글. 오래 읽는 글이라 줄 사이를 넉넉히 둔다. */
    val note = TextStyle(fontFamily = Pretendard, fontWeight = FontWeight(400), fontSize = 17.sp, lineHeight = 29.sp, letterSpacing = (-0.01).em, lineBreak = ByWord)
    val caption = TextStyle(fontFamily = Pretendard, fontWeight = FontWeight(500), fontSize = 14.sp, lineHeight = 21.sp, letterSpacing = (-0.01).em, lineBreak = ByWord)
    val label = TextStyle(fontFamily = Pretendard, fontWeight = FontWeight(600), fontSize = 15.sp, lineHeight = 20.sp, letterSpacing = (-0.02).em)
    val small = TextStyle(fontFamily = Pretendard, fontWeight = FontWeight(500), fontSize = 12.sp, lineHeight = 17.sp, lineBreak = ByWord)
}

@Composable
fun DiaryTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    CompositionLocalProvider(LocalSheet provides Sheet.of(PageColour.NEUTRAL, dark)) { SheetTheme(content) }
}

/** 메뉴·대화 상자 같은 Material 부품도 지금 지면 색을 따르게 한다. */
@Composable
fun SheetTheme(content: @Composable () -> Unit) {
    val sheet = LocalSheet.current
    val base = if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()
    MaterialTheme(
        colorScheme = base.copy(
            primary = sheet.ink,
            onPrimary = sheet.paper,
            primaryContainer = sheet.ink,
            onPrimaryContainer = sheet.paper,
            secondaryContainer = sheet.raised,
            onSecondaryContainer = sheet.ink,
            background = sheet.paper,
            onBackground = sheet.ink,
            surface = sheet.paper,
            onSurface = sheet.ink,
            onSurfaceVariant = sheet.quiet,
            surfaceVariant = sheet.raised,
            surfaceContainerLowest = sheet.raised,
            surfaceContainerLow = sheet.raised,
            surfaceContainer = sheet.raised,
            surfaceContainerHigh = sheet.raised,
            surfaceContainerHighest = sheet.raised,
            outline = sheet.quiet,
            outlineVariant = sheet.quiet.copy(alpha = 0.4f)
        ),
        typography = Typography(
            headlineSmall = Type.title,
            titleLarge = Type.title,
            bodyLarge = Type.note,
            bodyMedium = Type.caption,
            bodySmall = Type.small,
            labelLarge = Type.label,
            labelMedium = Type.small,
            labelSmall = Type.small
        ),
        content = content
    )
}

/** 사진 구석의 날짜 도장. */
@Composable
fun DateStamp(date: LocalDate, height: Dp, modifier: Modifier = Modifier) {
    val text = Stamp.dateText(date)
    val glyphs = remember(text) { Stamp.glyphs(text) }
    val path = remember(glyphs) {
        Path().apply {
            for (stroke in glyphs.strokes) {
                moveTo(stroke[0], stroke[1])
                for (i in 2 until stroke.size step 2) lineTo(stroke[i], stroke[i + 1])
                close()
            }
        }
    }
    val spoken = longDate(date)
    Canvas(modifier.size(height * glyphs.width, height).semantics { contentDescription = spoken }) {
        scale(size.height, size.height, pivot = androidx.compose.ui.geometry.Offset.Zero) {
            // 필름에 번진 빛. 밝은 사진 위에서도 숫자가 떨어져 보이게 어두운 테두리를 먼저 깐다.
            // 작은 도장은 획이 가늘어 테두리를 더 짙게 둔다.
            val small = height < 16.dp
            drawPath(path, Color.Black.copy(alpha = if (small) 0.3f else 0.12f), style = Stroke(if (small) 0.5f else 0.34f))
            drawPath(path, Color.Black.copy(alpha = if (small) 0.5f else 0.3f), style = Stroke(if (small) 0.26f else 0.16f))
            drawPath(path, StampOrange.copy(alpha = 0.28f), style = Stroke(if (small) 0.1f else 0.18f))
            drawPath(path, StampOrange)
            drawPath(path, Color(0xFFFFD0A8).copy(alpha = 0.55f), style = Stroke(0.02f))
        }
    }
}

@Composable
fun appLocale(): Locale = Locale.forLanguageTag(stringResource(R.string.locale_tag))

@Composable
private fun format(date: LocalDate, pattern: String): String {
    val locale = appLocale()
    return remember(date, pattern, locale) { DateTimeFormatter.ofPattern(pattern, locale).format(date) }
}

@Composable fun shortDate(date: LocalDate) = format(date, stringResource(R.string.pattern_day))
@Composable fun weekday(date: LocalDate) = format(date, "EEEE")
@Composable fun longDate(date: LocalDate) = format(date, stringResource(R.string.pattern_long))
@Composable fun monthName(date: LocalDate) = format(date, stringResource(R.string.pattern_month))
