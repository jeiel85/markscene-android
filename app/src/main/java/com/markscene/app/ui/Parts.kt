package com.markscene.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.markscene.app.R
import com.markscene.app.domain.Photo
import java.io.File

/** 사진 파일이 있는 곳. 미리보기와 화면 시험에서 바꿔 끼운다. */
val LocalPhotoFile = compositionLocalOf<(Photo) -> File?> { { null } }

/** 낭독기가 읽을 사진 이름: 사진 글이 있으면 그 글, 없으면 날짜와 태그. */
@Composable
fun photoName(photo: Photo): String =
    photo.caption.ifBlank {
        (listOf(stringResource(R.string.photo_on, longDate(photo.day))) + photo.tags).joinToString(", ")
    }

@Composable
fun PhotoImage(photo: Photo, modifier: Modifier = Modifier, scale: ContentScale = ContentScale.Crop, described: Boolean = true) {
    val file = LocalPhotoFile.current(photo)
    val name = if (described) photoName(photo) else null
    if (file == null) {
        // 옛 버전의 결함으로 사진 파일을 잃은 기록. 글은 남아 있으므로 자리를 보여 준다.
        Box(
            modifier.background(LocalSheet.current.raised).semantics { name?.let { contentDescription = it } },
            contentAlignment = Alignment.Center
        ) {
            Text(
                stringResource(R.string.photo_missing),
                Modifier.padding(8.dp),
                style = Type.small, color = LocalSheet.current.quiet, textAlign = TextAlign.Center
            )
        }
        return
    }
    val context = LocalContext.current
    val request = remember(file) { ImageRequest.Builder(context).data(file).crossfade(160).build() }
    AsyncImage(
        model = request,
        contentDescription = name,
        modifier = modifier,
        contentScale = scale,
        placeholder = ColorPainter(Color(photo.colour))
    )
}

/**
 * 지면 위에 바로 쓰는 글. 상자도 저장 단추도 없다.
 *
 * 치는 동안에는 화면의 글이 기준이고, 손을 뗀 뒤에만 저장된 글([value])을 따른다.
 * [key] 가 바뀌면 다른 글로 본다.
 */
@Composable
fun Writing(
    key: String,
    value: String,
    onChange: (String) -> Unit,
    hint: String,
    style: TextStyle,
    modifier: Modifier = Modifier,
    ink: Color = LocalSheet.current.ink,
    quiet: Color = LocalSheet.current.quiet,
    singleLine: Boolean = false,
    keyboard: KeyboardOptions = KeyboardOptions.Default,
    onDone: KeyboardActions = KeyboardActions.Default
) {
    var text by rememberSaveable(key) { mutableStateOf(value) }
    var focused by remember(key) { mutableStateOf(false) }
    if (!focused && text != value) text = value
    BasicTextField(
        value = text,
        onValueChange = {
            text = it
            onChange(it)
        },
        modifier = modifier
            .onFocusChanged { focused = it.isFocused }
            .semantics { contentDescription = hint },
        textStyle = style.copy(color = ink),
        cursorBrush = SolidColor(StampOrange),
        singleLine = singleLine,
        keyboardOptions = keyboard,
        keyboardActions = onDone,
        decorationBox = { field ->
            Box {
                if (text.isEmpty()) Text(hint, style = style, color = quiet)
                field()
            }
        }
    )
}

@Composable
fun PlainIcon(icon: ImageVector, name: String, onClick: () -> Unit, modifier: Modifier = Modifier, tint: Color = LocalSheet.current.ink) {
    IconButton(onClick, modifier) { Icon(icon, contentDescription = name, tint = tint) }
}
