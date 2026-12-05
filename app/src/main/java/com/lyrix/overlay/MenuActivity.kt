package com.lyrix.overlay

import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import kotlinx.coroutines.delay

/**
 * Меню по тапу на виджет. Прозрачная Activity: панель сверху (в горизонтальном режиме — слева на всю высоту),
 * остальное видно — настройки применяются на глазах.
 */
class MenuActivity : ComponentActivity() {

    companion object {
        @Volatile
        var instance: MenuActivity? = null
    }

    private val closeFlag = mutableStateOf(false)
    private val lrcPicker =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let { importLrc(it) } }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        instance = this
        WindowCompat.setDecorFitsSystemWindows(window, false)
        setContent {
            SpaceTheme {
                MenuScreen(
                    closeFlag = closeFlag,
                    onClose = { close() },
                    onFinish = { finish() },
                    onPickLrc = {
                        if (NowPlaying.state.value.track == null) {
                            Toast.makeText(this, "Сначала включи трек", Toast.LENGTH_SHORT).show()
                        } else lrcPicker.launch(arrayOf("*/*"))
                    }
                )
            }
        }
    }

    fun close() {
        closeFlag.value = true
    }

    override fun onDestroy() {
        if (instance === this) instance = null
        super.onDestroy()
    }

    private fun importLrc(uri: Uri) {
        val t = NowPlaying.state.value.track ?: return
        try {
            val text = contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } ?: ""
            if (LocalStore.importText(t.key, text, t.durationMs)) {
                LyricsManager.reload()
                Toast.makeText(this, "Текст загружен для этого трека", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(this, "В файле нет текста", Toast.LENGTH_SHORT).show()
            }
        } catch (e: Exception) {
            Toast.makeText(this, "Не удалось прочитать файл", Toast.LENGTH_SHORT).show()
        }
    }
}

private val MenuTabs = listOf("Трек", "Стиль", "Текст")

@Composable
fun MenuScreen(closeFlag: State<Boolean>, onClose: () -> Unit, onFinish: () -> Unit, onPickLrc: () -> Unit) {
    val ctx = LocalContext.current
    val land = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val cfg by Prefs.config.collectAsState()
    val now by NowPlaying.state.collectAsState()
    val lyr by LyricsManager.state.collectAsState()
    val favs by Favorites.list.collectAsState()
    var show by remember { mutableStateOf(false) }
    var tab by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { show = true }
    LaunchedEffect(closeFlag.value) {
        if (closeFlag.value) {
            show = false
            delay(300)
            onFinish()
        }
    }
    BackHandler { onClose() }

    val track = now.track
    val art = track?.art
    val coverCol = remember(art) { art?.let { CoverColor.pick(it) } ?: android.graphics.Color.WHITE }
    val isFav = track != null && favs.any { it.key == track.key }
    val hasCustom = remember(track?.key, lyr) { track != null && LocalStore.hasCustom(track.key) }
    val status = lyricsStatus(track != null, true, lyr, cfg.offlineMode)

    Box(Modifier.fillMaxSize()) {
        AnimatedVisibility(show, enter = fadeIn(tween(260)), exit = fadeOut(tween(220))) {
            Box(
                Modifier.fillMaxSize().background(Color(0x55000000))
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onClose() }
            )
        }
        AnimatedVisibility(
            show,
            modifier = Modifier.align(if (land) Alignment.TopStart else Alignment.TopCenter),
            enter = slideInVertically(spring(dampingRatio = 0.85f, stiffness = 320f)) { -it } + fadeIn(tween(220)),
            exit = slideOutVertically(tween(240)) { -it } + fadeOut(tween(180))
        ) {
            val shape = RoundedCornerShape(20.dp)
            Box(
                Modifier
                    .statusBarsPadding()
                    .displayCutoutPadding()
                    .padding(10.dp)
                    .fillMaxWidth(if (land) 0.6f else 1f)
                    .fillMaxHeight(if (land) 0.94f else 0.66f)
                    .clip(shape)
                    .background(Sp.Bg1.copy(alpha = 0.98f))
                    .border(1.dp, Sp.Line, shape)
            ) {
                if (cfg.starsOn) StarField(Modifier.matchParentSize())
                Column(Modifier.fillMaxSize()) {
                    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 10.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f)) { GradientTitle("Lyrix", 18) }
                        Box(
                            Modifier.size(34.dp).bounceClick(onClose).clip(CircleShape).border(1.dp, Color(0xFF2B3548), CircleShape),
                            contentAlignment = Alignment.Center
                        ) { Text("✕", color = Color.White, fontSize = 13.sp) }
                    }
                    TabBar(MenuTabs, tab, { tab = it })
                    Box(Modifier.fillMaxWidth().height(1.dp).background(Sp.Line))
                    Box(Modifier.weight(1f)) {
                        AnimatedContent(
                            targetState = tab,
                            transitionSpec = {
                                val dir = if (targetState > initialState)
                                    AnimatedContentTransitionScope.SlideDirection.Left
                                else AnimatedContentTransitionScope.SlideDirection.Right
                                (slideIntoContainer(dir, tween(260)) { it / 6 } + fadeIn(tween(260))) togetherWith
                                    (slideOutOfContainer(dir, tween(180)) { it / 6 } + fadeOut(tween(140)))
                            },
                            label = "menuTabs"
                        ) { t ->
                            Column(
                                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                when (t) {
                                    0 -> {
                                        CoverHero(track, now.playing, coverCol, if (land) 96.dp else 140.dp)
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            Text(
                                                track?.title ?: "Ничего не играет",
                                                color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold,
                                                maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center
                                            )
                                            Text(track?.artist ?: "", color = Sp.Muted, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Crossfade(status, label = "menuStatus") { (txt, col) -> Text(txt, color = col, fontSize = 12.sp) }
                                        }
                                        SeekRow()
                                        TransportRow(now.playing)
                                        Row(
                                            Modifier.horizontalScroll(rememberScrollState()),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            SpaceChip(if (isFav) "♥ В избранном" else "♡ В избранное", isFav) {
                                                if (track != null) Favorites.toggle(track)
                                                else Toast.makeText(ctx, "Сначала включи трек", Toast.LENGTH_SHORT).show()
                                            }
                                            SpaceChip("Офлайн", cfg.offlineMode) { Prefs.update { it.copy(offlineMode = !it.offlineMode) } }
                                            SpaceChip("Свой текст (.lrc)", false, onPickLrc)
                                            if (hasCustom) SpaceChip("Сбросить свой текст", false) {
                                                track?.let { LocalStore.clear(it.key) }
                                                LyricsManager.reload()
                                            }
                                        }
                                        SpaceButton("Открыть приложение", filled = false) {
                                            ctx.startActivity(Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                                            onClose()
                                        }
                                    }
                                    1 -> Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                        SegTabs(StyleNames, cfg.subStyle) { s -> Prefs.update { it.copy(subStyle = s) } }
                                        StyleSettings(cfg)
                                        SectionTitle("По частям")
                                        PartsSettings(cfg)
                                    }
                                    else -> Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                        SectionTitle("Цвет")
                                        TextColorSection(cfg, coverCol)
                                        SectionTitle("Типографика")
                                        TypographySettings(cfg)
                                        SectionTitle("Эффекты")
                                        EffectsSettings(cfg)
                                        SectionTitle("Подложка")
                                        BackdropSettings(cfg)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
