package com.markscene.app.ui

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.tappableElement
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.markscene.app.R
import com.markscene.app.domain.DayPage
import com.markscene.app.domain.Diary
import com.markscene.app.domain.PageColour
import com.markscene.app.domain.Photo
import java.io.File
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.absoluteValue
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

enum class Tab(val title: Int) { Diary(R.string.tab_diary), Months(R.string.tab_months), Search(R.string.tab_search) }

/** 창 밖의 일(선택기를 띄우는 동안 잠그지 않기, 상태 표시줄 글자색)을 Activity 에 부탁한다. */
interface Host {
    fun leavingForPicker()
    /** 시스템 막대의 아이콘을 밝게 할지. */
    fun lightIcons(status: Boolean, navigation: Boolean)
    fun checkLock(onReady: () -> Unit)
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun DiaryApp(model: DiaryViewModel, host: Host) {
    val context = LocalContext.current
    val loaded by model.pages.collectAsStateWithLifecycle()
    val busy by model.busy.collectAsStateWithLifecycle()
    val dark = isSystemInDarkTheme()
    val pages = loaded
    if (pages == null) {
        Box(Modifier.fillMaxSize().background(LocalSheet.current.paper))
        return
    }

    var tab by rememberSaveable { mutableStateOf(Tab.Diary) }
    var openPhoto by rememberSaveable { mutableStateOf<String?>(null) }
    var settingsOpen by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    val scope = rememberCoroutineScope()

    val pager = rememberPagerState(initialPage = pages.lastIndex) { pages.size }
    val listStates = remember { mutableMapOf<LocalDate, LazyListState>() }
    val today = LocalDate.now()
    val months = rememberLazyListState(initialFirstVisibleItemIndex = monthsOf(pages, today).lastIndex)
    val current = pages[pager.currentPage.coerceIn(pages.indices)]

    // 새로 넣은 날은 DB 를 거쳐 조금 늦게 목록에 나타난다. 나타날 때까지 기다렸다가 펼친다.
    val latest = rememberUpdatedState(pages)
    LaunchedEffect(Unit) {
        model.jumps.collect { day ->
            val inDiary = tab == Tab.Diary
            tab = Tab.Diary
            val index = snapshotFlow { latest.value.indexOfFirst { it.day == day }.takeIf { it >= 0 } }.filterNotNull().first()
            // 달력이나 찾기에 있는 동안 날이 늘거나 줄면, 넘기는 움직임이 보던 지면으로 되돌아가 다른 날이 펼쳐진다. 그때는 바로 펼친다.
            if (inDiary && (pager.currentPage - index).absoluteValue <= 2) pager.animateScrollToPage(index) else pager.scrollToPage(index)
        }
    }

    val snackbar = remember { SnackbarHostState() }
    val resources = context.resources
    LaunchedEffect(Unit) {
        model.notices.collect { notice ->
            val text = resources.getString(notice.text, *notice.args.toTypedArray())
            val retry = notice.retry?.let { resources.getString(R.string.retry) }
            if (snackbar.showSnackbar(text, retry) == SnackbarResult.ActionPerformed) notice.retry?.invoke()
        }
    }

    val add = rememberAddPhotos(model, host)
    val dayActions = DayActions(
        openPhoto = { openPhoto = it.id },
        addPhotos = add.pick,
        setNote = model::setNote,
        share = { page -> model.sharePage(page, dark) { sendImage(context, it, model) } },
        openDay = model::open
    )

    // 지면을 넘기는 만큼 색도 섞인다.
    val here = Sheet.of(current.cover?.colour ?: PageColour.NEUTRAL, dark)
    val fraction = pager.currentPageOffsetFraction
    val beside = pages.getOrNull(pager.currentPage + if (fraction > 0) 1 else -1)
    val sheet = if (beside == null || fraction == 0f) here
    else Sheet.between(here, Sheet.of(beside.cover?.colour ?: PageColour.NEUTRAL, dark), fraction.absoluteValue)

    CompositionLocalProvider(LocalSheet provides sheet, LocalPhotoFile provides model::photoFile) {
        SheetTheme {
            SharedTransitionLayout(Modifier.fillMaxSize().background(sheet.paper)) { Box(Modifier.fillMaxSize()) {
                AnimatedContent(tab, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "tab") { shown ->
                    when (shown) {
                        Tab.Diary -> HorizontalPager(pager, key = { pages[it].day.toEpochDay() }, beyondViewportPageCount = 1) { index ->
                            val page = pages[index]
                            val own = remember(page.cover?.colour, dark) { Sheet.of(page.cover?.colour ?: PageColour.NEUTRAL, dark) }
                            val state = rememberLazyListState()
                            listStates[page.day] = state
                            CompositionLocalProvider(LocalSheet provides own) {
                                DayView(
                                    page, remember(pages, page.day) { Diary.sameDayBefore(pages, page.day) },
                                    dayActions, state,
                                    photoModifier = { photo ->
                                        Modifier.sharedElementWithCallerManagedVisibility(
                                            rememberSharedContentState(photo.id), visible = openPhoto != photo.id
                                        )
                                    }
                                )
                            }
                        }
                        Tab.Months -> MonthsView(pages, today, months, model::open, { settingsOpen = true })
                        Tab.Search -> SearchView(pages, query, { query = it }, { openPhoto = it.id }, model::open)
                    }
                }

                // 사진을 지나 글을 읽는 동안 시계가 글과 겹치지 않게 한다.
                val photoOnTop = tab == Tab.Diary && current.photos.isNotEmpty() && rememberPhotoOnTop(listStates[current.day])
                if (tab == Tab.Diary && !photoOnTop && current.photos.isNotEmpty()) {
                    Box(
                        Modifier.fillMaxWidth().height(WindowInsets.statusBars.asPaddingValues().calculateTopPadding())
                            .background(sheet.paper.copy(alpha = 0.94f))
                    )
                }
                val blankFilm = tab == Tab.Diary && current.photos.isEmpty()
                SideEffect {
                    host.lightIcons(
                        status = dark || photoOnTop || blankFilm || openPhoto != null,
                        navigation = dark || openPhoto != null
                    )
                }

                // 뒤로·홈 단추가 있는 기기에서만 높이가 생긴다.
                Box(
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                        .windowInsetsBottomHeight(WindowInsets.tappableElement).background(sheet.paper)
                )

                Box(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 16.dp)) {
                    BottomBar(tab, busy, { chosen ->
                        // 일기에 있을 때 다시 누르면 마지막 지면으로 간다.
                        if (tab == Tab.Diary && chosen == Tab.Diary) scope.launch { pager.animateScrollToPage(pages.lastIndex) }
                        // 달력은 보고 있던 날의 달에서 열린다.
                        if (tab != Tab.Months && chosen == Tab.Months) {
                            months.requestScrollToItem(monthsOf(pages, today).indexOf(YearMonth.from(current.day)).coerceAtLeast(0))
                        }
                        tab = chosen
                    }, add)
                }

                Overlay(settingsOpen.takeIf { it }) {
                    SettingsView(model, host, { settingsOpen = false })
                }

                val openPage = openPhoto?.let { id -> pages.firstOrNull { page -> page.photos.any { it.id == id } } }
                // 지웠거나 다른 곳에서 없어진 사진이면 화면을 닫는다.
                if (openPhoto != null && openPage == null) SideEffect { openPhoto = null }
                AnimatedContent(
                    openPage?.day, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "viewer"
                ) { day ->
                    val page = day?.let { d -> pages.firstOrNull { it.day == d } }
                    // 닫히는 동안에도 마지막 사진을 그려야 하므로 기억해 둔다.
                    val last = remember { mutableStateOf<Photo?>(null) }
                    page?.photos?.firstOrNull { it.id == openPhoto }?.let { last.value = it }
                    val photo = last.value
                    if (page != null && photo != null && page.photos.isNotEmpty()) {
                        val visibility = this
                        PhotoViewer(
                            page, photo,
                            photoActions(model, context, { openPhoto = null }),
                            onShow = { if (openPhoto != null) openPhoto = it.id },
                            photoModifier = {
                                Modifier.sharedElement(rememberSharedContentState(it.id), visibility)
                            }
                        )
                    }
                }

                SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 84.dp)) {
                    Snackbar(it, containerColor = sheet.ink, contentColor = sheet.paper, actionColor = StampOrange, shape = RoundedCornerShape(6.dp))
                }
            } }
            BackHandler(tab != Tab.Diary && openPhoto == null && !settingsOpen) { tab = Tab.Diary }
            BackHandler(settingsOpen) { settingsOpen = false }
            BackHandler(openPhoto != null) { openPhoto = null }
        }
    }
}

@Composable
private fun rememberPhotoOnTop(state: LazyListState?): Boolean {
    if (state == null) return true
    val onTop by remember(state) {
        derivedStateOf {
            val first = state.layoutInfo.visibleItemsInfo.firstOrNull()
            // 넓은 화면에서는 사진이 목록 밖에 있어 "hero" 줄이 없다. 그때는 글자 쪽을 따른다.
            first == null || (first.key == "hero" && first.offset + first.size > 96)
        }
    }
    return onTop
}

@Composable
private fun <T : Any> Overlay(value: T?, content: @Composable (T) -> Unit) {
    AnimatedContent(
        value,
        transitionSpec = { (slideInVertically { it / 8 } + fadeIn()) togetherWith (slideOutVertically { it / 8 } + fadeOut()) },
        label = "overlay"
    ) { shown -> if (shown != null) content(shown) }
}

@Composable
fun BottomBar(tab: Tab, busy: Boolean, onTab: (Tab) -> Unit, add: AddPhotos) {
    val sheet = LocalSheet.current
    var menu by remember { mutableStateOf(false) }
    Row(
        Modifier.clip(RoundedCornerShape(30.dp)).background(sheet.ink).padding(5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(Modifier.selectableGroup().padding(start = 6.dp, end = 6.dp)) {
            for (entry in Tab.entries) {
                Box(
                    Modifier.height(50.dp).clip(RoundedCornerShape(25.dp))
                        .selectable(tab == entry, role = Role.Tab) { onTab(entry) }
                        .padding(horizontal = 16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        stringResource(entry.title), style = Type.label,
                        color = if (tab == entry) sheet.paper else sheet.paper.copy(alpha = 0.58f)
                    )
                }
            }
        }
        Box {
            val name = stringResource(R.string.add)
            Box(
                Modifier.size(50.dp).clip(CircleShape).background(StampOrange).testTag("add")
                    .clickable(enabled = !busy, role = Role.Button, onClickLabel = name) { menu = true },
                contentAlignment = Alignment.Center
            ) {
                if (busy) CircularProgressIndicator(Modifier.size(22.dp), color = Color(0xFF1B0A02), strokeWidth = 2.5.dp)
                else Icon(Icons.Rounded.Add, name, tint = Color(0xFF1B0A02))
            }
            DropdownMenu(menu, { menu = false }) {
                DropdownMenuItem({ Text(stringResource(R.string.pick), style = Type.label) }, { menu = false; add.pick() })
                DropdownMenuItem({ Text(stringResource(R.string.take), style = Type.label) }, { menu = false; add.take() })
            }
        }
    }
}

class AddPhotos(val pick: () -> Unit, val take: () -> Unit)

private const val MAX_PICK = 30

@Composable
private fun rememberAddPhotos(model: DiaryViewModel, host: Host): AddPhotos {
    val context = LocalContext.current
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(MAX_PICK)) { model.add(it) }
    var shot by rememberSaveable { mutableStateOf<String?>(null) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { taken ->
        val file = shot?.let(::File)
        shot = null
        if (file == null) return@rememberLauncherForActivityResult
        if (taken) model.add(listOf(Uri.fromFile(file)), file) else file.delete()
    }
    return AddPhotos(
        pick = {
            host.leavingForPicker()
            picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        },
        take = {
            val file = File(File(context.cacheDir, "camera").apply { mkdirs() }, "shot-${System.currentTimeMillis()}.jpg")
            shot = file.path
            host.leavingForPicker()
            try {
                camera.launch(FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file))
            } catch (e: ActivityNotFoundException) {
                shot = null
                model.tell(R.string.no_camera)
            }
        }
    )
}

private fun photoActions(model: DiaryViewModel, context: Context, close: () -> Unit) = PhotoActions(
    close = close,
    setCaption = model::setCaption,
    setPlace = model::setPlace,
    addTag = model::addTag,
    removeTag = model::removeTag,
    setCover = model::setCover,
    move = { photo, day -> close(); model.move(photo, day) },
    share = { photo ->
        model.photoFile(photo)?.let { sendImage(context, it, model) } ?: model.tell(R.string.share_failed)
    },
    delete = { photo -> close(); model.delete(photo) },
    voiceFile = model::voiceFile
)

private fun sendImage(context: Context, file: File, model: DiaryViewModel) {
    try {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "image/jpeg"
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = ClipData.newRawUri(null, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(send, null))
    } catch (e: ActivityNotFoundException) {
        model.tell(R.string.share_failed)
    }
}
