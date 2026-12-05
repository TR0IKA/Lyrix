package com.lyrix.overlay

import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Image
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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.util.Locale

data class PermState(val overlay: Boolean = false, val listener: Boolean = false)

class MainActions(
    val pickFont: () -> Unit,
    val resetFont: () -> Unit,
    val pickBubbleIcon: () -> Unit,
    val pickShortcutIcon: () -> Unit,
    val exportCfg: () -> Unit,
    val importCfg: () -> Unit,
    val addAudio: () -> Unit,
    val attachAudio: (Fav) -> Unit
)

fun lyricsStatus(hasTrack: Boolean, running: Boolean, lyr: LyricsState, offline: Boolean): Pair<String, Color> = when {
    !hasTrack -> "Включи музыку в любом плеере" to Sp.Muted
    !running -> "Запусти оверлей, чтобы искать текст" to Sp.Muted
    else -> when (lyr) {
        LyricsState.Loading -> (if (offline) "Ищу в избранном и кэше…" else "Ищу текст…") to Sp.Accent
        is LyricsState.Found -> "Текст найден" to Sp.Good
        LyricsState.Instrumental -> "Инструментал — текста нет" to Sp.Muted
        LyricsState.NotFound -> (if (offline) "Офлайн: этого трека нет в избранном и кэше" else "Текст не найден") to Sp.Bad
        LyricsState.Idle -> "" to Sp.Muted
    }
}

private val TabNames = listOf("Главная", "Стиль", "Текст", "Музыка", "Ещё")

@Composable
fun MainScreen(perms: PermState, actions: MainActions) {
    var showDev by remember { mutableStateOf(false) }
    var tab by remember { mutableIntStateOf(0) }
    val cfg by Prefs.config.collectAsState()
    BackHandler(showDev) { showDev = false }
    SpaceBackground {
        Crossfade(showDev && cfg.devUnlocked, animationSpec = tween(300), label = "screen") { dev ->
            if (dev) {
                DevScreen(perms) { showDev = false }
            } else {
                Column(Modifier.fillMaxSize()) {
                    Box(Modifier.weight(1f)) {
                        AnimatedContent(
                            targetState = tab,
                            transitionSpec = {
                                val dir = if (targetState > initialState)
                                    AnimatedContentTransitionScope.SlideDirection.Left
                                else AnimatedContentTransitionScope.SlideDirection.Right
                                (slideIntoContainer(dir, tween(300)) { it / 6 } + fadeIn(tween(300))) togetherWith
                                    (slideOutOfContainer(dir, tween(200)) { it / 6 } + fadeOut(tween(160)))
                            },
                            label = "tabs"
                        ) { t ->
                            when (t) {
                                0 -> HomeTab(perms)
                                1 -> StyleTab(cfg)
                                2 -> TextTab(cfg, actions)
                                3 -> MusicTab(cfg, actions)
                                else -> MoreTab(cfg, actions) { showDev = true }
                            }
                        }
                    }
                    Box(Modifier.fillMaxWidth().height(1.dp).background(Sp.Line))
                    Box(Modifier.background(Sp.Bg1)) {
                        TabBar(TabNames, tab, { tab = it }, indicatorTop = true, modifier = Modifier.navigationBarsPadding())
                    }
                }
            }
        }
    }
}

@Composable
private fun TabPage(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        content = content
    )
}

// ============================================================ ГЛАВНАЯ

@Composable
private fun PowerButton(running: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val inf = rememberInfiniteTransition(label = "pulse")
    val pulse by inf.animateFloat(
        1f, 1.25f,
        infiniteRepeatable(tween(1800, easing = FastOutSlowInEasing), RepeatMode.Restart),
        label = "pulseValue"
    )
    val bg by animateColorAsState(if (running) Sp.Accent else Sp.Bg0, tween(350), label = "pbg")
    val fg by animateColorAsState(if (running) Sp.Bg0 else Color.White, tween(350), label = "pfg")
    val br by animateColorAsState(if (running) Sp.Accent else Color(0xFF2B3548), tween(350), label = "pbr")
    Box(Modifier.size(150.dp), contentAlignment = Alignment.Center) {
        if (running) {
            Box(
                Modifier.size(108.dp).scale(pulse)
                    .border(1.5.dp, Sp.Accent.copy(alpha = ((1.25f - pulse) / 0.25f * 0.5f).coerceIn(0f, 0.5f)), CircleShape)
            )
        }
        Box(
            Modifier.size(108.dp)
                .then(if (enabled) Modifier.bounceClick(onClick) else Modifier)
                .clip(CircleShape).background(bg).border(2.dp, br, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Text(
                if (running) "СТОП" else "СТАРТ",
                color = fg.copy(alpha = if (enabled) 1f else 0.45f),
                fontWeight = FontWeight.SemiBold, fontSize = 16.sp, letterSpacing = 2.sp
            )
        }
    }
}

@Composable
private fun PermRow(text: String, granted: Boolean, onGrant: () -> Unit) {
    val dot by animateColorAsState(if (granted) Sp.Good else Sp.Bad, label = "dot")
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(dot))
        Spacer(Modifier.width(10.dp))
        Text(text, color = Color.White, fontSize = 14.sp, modifier = Modifier.weight(1f))
        if (granted) Text("✓", color = Sp.Good, fontSize = 18.sp) else SpaceButton("Выдать", onClick = onGrant)
    }
}

@Composable
private fun HomeTab(perms: PermState) {
    val ctx = LocalContext.current
    val cfg by Prefs.config.collectAsState()
    val now by NowPlaying.state.collectAsState()
    val running by OverlayService.running.collectAsState()
    val lyr by LyricsManager.state.collectAsState()
    val favs by Favorites.list.collectAsState()
    val connected by MediaListener.connected.collectAsState()
    val allOk = perms.overlay && perms.listener
    val track = now.track
    val art = track?.art
    val isFav = track != null && favs.any { it.key == track.key }

    TabPage {
        EnterItem(0) {
            Column(Modifier.padding(top = 6.dp, start = 2.dp)) {
                GradientTitle("Lyrix", 30)
                Text("текст песни поверх экрана", color = Sp.Muted, fontSize = 13.sp, fontFamily = FontFamily.Monospace)
            }
        }
        EnterItem(1) {
            GlassCard {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    PowerButton(running, allOk) { if (running) OverlayService.stop(ctx) else OverlayService.start(ctx) }
                    Crossfade(
                        when {
                            !allOk -> "Сначала выдай разрешения"
                            running -> "Оверлей включён"
                            else -> "Нажми, чтобы включить"
                        },
                        label = "powerText"
                    ) { t -> Text(t, color = if (running) Sp.Good else Sp.Muted, fontSize = 13.sp) }
                }
            }
        }
        EnterItem(2) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                AnimatedVisibility(!allOk, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
                    GlassCard {
                        SectionTitle("Разрешения")
                        PermRow("Показ поверх других приложений", perms.overlay) {
                            ctx.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${ctx.packageName}")))
                        }
                        PermRow("Доступ к уведомлениям (видеть, что играет)", perms.listener) {
                            ctx.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                        }
                        HintText("Если переключатель серый: Настройки → Приложения → Lyrix → ⋮ → «Разрешить ограниченные настройки».")
                    }
                }
                AnimatedVisibility(perms.listener && !connected, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
                    GlassCard {
                        SectionTitle("Треки не определяются")
                        HintText("Система отключила слушатель медиа. Нажми «Переподключить». Если не помогло — выключи и снова включи доступ к уведомлениям для Lyrix и убери ограничения батареи.")
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            SpaceButton("Переподключить") {
                                MediaListener.rebind(ctx)
                                MediaListener.instance?.refreshNow()
                            }
                            SpaceButton("Батарея", filled = false) {
                                ctx.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                            }
                            SpaceButton("Доступ", filled = false) {
                                ctx.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                            }
                        }
                    }
                }
            }
        }
        EnterItem(3) {
            GlassCard {
                SectionTitle("Сейчас играет")
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Crossfade(art, animationSpec = tween(450), label = "cover") { bmp ->
                        Box(Modifier.size(68.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xFF1B2230))) {
                            if (bmp != null) {
                                val img = remember(bmp) { bmp.asImageBitmap() }
                                Image(img, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                            }
                        }
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            track?.title ?: "Ничего не играет", color = Color.White, fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            track?.artist ?: "Запусти музыку в любом плеере", color = Sp.Muted, fontSize = 13.sp,
                            maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                        val status = lyricsStatus(track != null, running, lyr, cfg.offlineMode)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (running && lyr == LyricsState.Loading && !cfg.offlineMode) {
                                CircularProgressIndicator(Modifier.size(11.dp), strokeWidth = 1.5.dp, color = Sp.Accent)
                                Spacer(Modifier.width(6.dp))
                            }
                            Crossfade(status, label = "status") { (txt, col) -> Text(txt, color = col, fontSize = 12.sp) }
                        }
                    }
                    if (track != null) {
                        val heartScale by animateFloatAsState(if (isFav) 1.15f else 1f, spring(dampingRatio = 0.35f), label = "heart")
                        Box(Modifier.size(44.dp).bounceClick { Favorites.toggle(track) }.scale(heartScale), contentAlignment = Alignment.Center) {
                            Text(if (isFav) "♥" else "♡", color = if (isFav) Sp.Pink else Sp.Muted, fontSize = 26.sp)
                        }
                    }
                }
            }
        }
    }
}

// ============================================================ СТИЛЬ

@Composable
private fun StyleTab(cfg: Config) {
    val ctx = LocalContext.current
    val running by OverlayService.running.collectAsState()
    TabPage {
        EnterItem(0) {
            GlassCard {
                SectionTitle("Стиль субтитров")
                SegTabs(StyleNames, cfg.subStyle) { s -> Prefs.update { it.copy(subStyle = s) } }
                StyleSettings(cfg)
            }
        }
        EnterItem(1) {
            GlassCard {
                SectionTitle("Показывать по частям")
                PartsSettings(cfg)
            }
        }
        EnterItem(2) {
            GlassCard {
                SectionTitle("Зоны без текста")
                SwitchRow("Свободная полоса по центру", "Текст сдвигается выше или ниже полосы, а не пропадает", cfg.hideCenter) { v ->
                    Prefs.update { it.copy(hideCenter = v) }
                }
                AnimatedVisibility(cfg.hideCenter, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
                    LabeledSlider("Высота полосы", "${(cfg.centerSize * 100).toInt()}%", cfg.centerSize, 0.1f..0.7f) { v ->
                        Prefs.update { it.copy(centerSize = v) }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Рамок: ${cfg.frames.size}", color = Color.White, fontSize = 15.sp, modifier = Modifier.weight(1f))
                    if (cfg.frames.isNotEmpty()) SpaceButton("Очистить", filled = false) { Prefs.update { it.copy(frames = emptyList()) } }
                    SpaceButton("Править") {
                        if (running) OverlayService.start(ctx, edit = true)
                        else Toast.makeText(ctx, "Сначала запусти оверлей", Toast.LENGTH_SHORT).show()
                    }
                }
                HintText("Текст не прячется в рамках, а сдвигается к ближайшему свободному месту (если места нет — обрезается). Совет: открой нужное приложение, потяни шторку и нажми «Рамки» в уведомлении Lyrix.")
            }
        }
        EnterItem(3) {
            GlassCard {
                SectionTitle("Тайминг")
                LabeledSlider(
                    "Сдвиг текста по времени",
                    String.format(Locale.US, "%+.1f с", cfg.offsetMs / 1000f),
                    cfg.offsetMs.toFloat(), -3000f..3000f, steps = 59
                ) { v -> Prefs.update { it.copy(offsetMs = v.toInt()) } }
                HintText("Для ремиксов: если текст идёт раньше или позже музыки — подвинь.")
            }
        }
    }
}

// ============================================================ ТЕКСТ

@Composable
private fun TextTab(cfg: Config, actions: MainActions) {
    val now by NowPlaying.state.collectAsState()
    val art = now.track?.art
    val coverCol = remember(art) { art?.let { CoverColor.pick(it) } ?: android.graphics.Color.WHITE }
    TabPage {
        EnterItem(0) {
            GlassCard {
                SectionTitle("Шрифт")
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text(cfg.fontName ?: "По умолчанию", color = Color.White, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(".ttf / .otf", color = Sp.Muted, fontSize = 12.sp)
                    }
                    if (cfg.fontPath != null) SpaceButton("Сброс", filled = false, onClick = actions.resetFont)
                    SpaceButton("Выбрать", onClick = actions.pickFont)
                }
                TypographySettings(cfg)
            }
        }
        EnterItem(1) {
            GlassCard {
                SectionTitle("Цвет текста")
                TextColorSection(cfg, coverCol)
            }
        }
        EnterItem(2) {
            GlassCard {
                SectionTitle("Эффекты")
                EffectsSettings(cfg)
            }
        }
        EnterItem(3) {
            GlassCard {
                SectionTitle("Подложка")
                BackdropSettings(cfg)
            }
        }
    }
}

// ============================================================ МУЗЫКА

@Composable
private fun FavRow(f: Fav, actions: MainActions) {
    val ctx = LocalContext.current
    val lib by Library.list.collectAsState()
    val local = lib.firstOrNull { it.key == f.key }
    val cover = remember(f.id, Favorites.coverFile(f.id).lastModified()) {
        val file = Favorites.coverFile(f.id)
        if (file.exists()) BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = 4 }) else null
    }
    val hasLyrics = Favorites.lyricsFile(f.id).exists()
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.size(46.dp).clip(RoundedCornerShape(10.dp)).background(Color(0xFF1B2230)), contentAlignment = Alignment.Center) {
            if (cover != null) Image(cover.asImageBitmap(), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            else Text("♪", color = Sp.Muted)
        }
        Column(Modifier.weight(1f)) {
            Text(f.title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(f.artist, color = Sp.Muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                "обложка ${if (cover != null) "✓" else "—"} · текст ${if (hasLyrics) "✓" else "—"} · файл ${if (local != null) "✓" else "—"}",
                color = if (cover != null && hasLyrics) Sp.Good else Sp.Muted, fontSize = 11.sp
            )
        }
        if (local == null) {
            Box(
                Modifier.size(34.dp).bounceClick { actions.attachAudio(f) }.clip(CircleShape).border(1.dp, Color(0xFF2B3548), CircleShape),
                contentAlignment = Alignment.Center
            ) { Text("♪+", color = Sp.Accent, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
        }
        Box(
            Modifier.size(38.dp).bounceClick { FavLauncher.play(ctx, f) }.clip(CircleShape).background(Sp.Accent),
            contentAlignment = Alignment.Center
        ) { Text("▶", color = Sp.Bg0, fontSize = 13.sp) }
        Box(
            Modifier.size(32.dp).bounceClick { Favorites.removeById(f.id) }.clip(CircleShape).border(1.dp, Color(0xFF2B3548), CircleShape),
            contentAlignment = Alignment.Center
        ) { Text("✕", color = Color.White, fontSize = 12.sp) }
    }
}

@Composable
private fun LibRow(t: LibTrack, playing: Boolean, isFav: Boolean) {
    val ctx = LocalContext.current
    val cover = remember(t.id) {
        val file = Library.coverFile(t)
        if (file.exists()) BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = 4 }) else null
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.size(46.dp).clip(RoundedCornerShape(10.dp)).background(Color(0xFF1B2230)), contentAlignment = Alignment.Center) {
            if (cover != null) Image(cover.asImageBitmap(), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            else Text("♪", color = Sp.Muted)
        }
        Column(Modifier.weight(1f)) {
            Text(
                t.title, color = if (playing) Sp.Accent else Color.White, fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            Text(t.artist.ifBlank { "—" }, color = Sp.Muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Box(Modifier.size(34.dp).bounceClick { if (isFav) Favorites.remove(t.key) else Favorites.addFromLib(t) }, contentAlignment = Alignment.Center) {
            Text(if (isFav) "♥" else "♡", color = if (isFav) Sp.Pink else Sp.Muted, fontSize = 21.sp)
        }
        Box(
            Modifier.size(38.dp).bounceClick { PlayerService.play(ctx, t.id) }.clip(CircleShape).background(Sp.Accent),
            contentAlignment = Alignment.Center
        ) { Text(if (playing) "♪" else "▶", color = Sp.Bg0, fontSize = 13.sp) }
        Box(
            Modifier.size(32.dp).bounceClick { Library.remove(t.id) }.clip(CircleShape).border(1.dp, Color(0xFF2B3548), CircleShape),
            contentAlignment = Alignment.Center
        ) { Text("✕", color = Color.White, fontSize = 12.sp) }
    }
}

@Composable
private fun MusicTab(cfg: Config, actions: MainActions) {
    val favs by Favorites.list.collectAsState()
    val lib by Library.list.collectAsState()
    val playingLib by PlayerService.current.collectAsState()
    TabPage {
        EnterItem(0) {
            GlassCard {
                SectionTitle("Офлайн")
                SwitchRow(
                    "Офлайн-режим",
                    "Ничего не ищет в интернете — только избранное, кэш и свои тексты",
                    cfg.offlineMode
                ) { v -> Prefs.update { it.copy(offlineMode = v) } }
                var cacheInfo by remember { mutableStateOf(LyricsManager.cacheInfo()) }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Кэш текстов", color = Color.White, fontSize = 15.sp)
                        Text(cacheInfo, color = Sp.Muted, fontSize = 12.sp)
                    }
                    SpaceButton("Очистить", filled = false) {
                        LyricsManager.clearCache()
                        cacheInfo = LyricsManager.cacheInfo()
                    }
                }
                HintText("Для трека без текста (оффлайн-файл, ремикс) открой меню оверлея → «Свой текст (.lrc)».")
            }
        }
        EnterItem(1) {
            GlassCard {
                SectionTitle("Избранное")
                if (favs.isEmpty()) {
                    HintText("Нажми ♡ у играющего трека — обложка и текст сохранятся в приложении и будут открываться мгновенно и без интернета.")
                } else {
                    favs.forEach { FavRow(it, actions) }
                    HintText("▶ запускает трек в том плеере, откуда он добавлен. «♪+» — прикрепить свой файл, тогда трек играет прямо здесь.")
                }
            }
        }
        EnterItem(2) {
            GlassCard {
                SectionTitle("Моя музыка")
                HintText("Свои файлы (mp3, flac, m4a…) копируются в приложение и играют в нём полностью офлайн, с текстом поверх экрана. Музыку из стриминговых сервисов приложение скачать не может.")
                SpaceButton("Добавить файлы", onClick = actions.addAudio)
                lib.forEach { LibRow(it, playingLib?.id == it.id, favs.any { f -> f.key == it.key }) }
            }
        }
    }
}

// ============================================================ ЕЩЁ

@Composable
private fun IconTile(selected: Boolean, bg: Color, onClick: () -> Unit, content: @Composable BoxScope.() -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    val bw by animateDpAsState(if (selected) 2.dp else 1.dp, label = "tileBw")
    val sc by animateFloatAsState(if (selected) 1.06f else 1f, spring(dampingRatio = 0.5f), label = "tileSc")
    Box(
        Modifier.size(52.dp).scale(sc).bounceClick(onClick).clip(shape).background(bg)
            .border(bw, if (selected) Sp.Accent else Color(0xFF2B3548), shape),
        contentAlignment = Alignment.Center,
        content = content
    )
}

@Composable
private fun VersionFooter(devUnlocked: Boolean) {
    val ctx = LocalContext.current
    var taps by remember { mutableStateOf(0) }
    var toast by remember { mutableStateOf<Toast?>(null) }
    LaunchedEffect(taps) {
        if (taps > 0) {
            delay(2500)
            taps = 0
        }
    }
    Text(
        "Lyrix v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
        color = Sp.Muted.copy(alpha = 0.7f),
        fontSize = 12.sp,
        fontFamily = FontFamily.Monospace,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth()
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                taps++
                toast?.cancel()
                if (devUnlocked) {
                    toast = Toast.makeText(ctx, "Меню разработчика уже включено", Toast.LENGTH_SHORT).also { it.show() }
                    taps = 0
                } else if (taps >= 10) {
                    Prefs.update { it.copy(devUnlocked = true) }
                    toast = Toast.makeText(ctx, "Меню разработчика включено", Toast.LENGTH_LONG).also { it.show() }
                    taps = 0
                } else if (taps >= 4) {
                    toast = Toast.makeText(ctx, "До меню разработчика: ${10 - taps}", Toast.LENGTH_SHORT).also { it.show() }
                }
            }
            .padding(vertical = 14.dp)
    )
}

@Composable
private fun MoreTab(cfg: Config, actions: MainActions, openDev: () -> Unit) {
    val ctx = LocalContext.current
    TabPage {
        EnterItem(0) {
            GlassCard {
                SectionTitle("Виджет поверх экрана")
                SwitchRow("Показывать виджет", "Двигается пальцем", cfg.bubbleShow) { v -> Prefs.update { it.copy(bubbleShow = v) } }
                AnimatedVisibility(cfg.bubbleShow, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        SegTabs(listOf("Иконка", "Обложка", "Плеер"), cfg.bubbleMode) { m -> Prefs.update { it.copy(bubbleMode = m) } }
                        AnimatedContent(
                            targetState = cfg.bubbleMode == 2,
                            transitionSpec = { fadeIn(tween(250)) togetherWith fadeOut(tween(120)) },
                            label = "widgetMode"
                        ) { player ->
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                if (player) {
                                    HintText("Мини-плеер: обложка, пауза, назад/вперёд и перемотка. Это не кнопка меню; «⋯» в углу открывает меню.")
                                    LabeledSlider("Размер", "${(cfg.playerScale * 100).toInt()}%", cfg.playerScale, 0.7f..1.6f) { v ->
                                        Prefs.update { it.copy(playerScale = v) }
                                    }
                                    LabeledSlider("Прозрачность", "${(cfg.playerAlpha * 100).toInt()}%", cfg.playerAlpha, 0.3f..1f) { v ->
                                        Prefs.update { it.copy(playerAlpha = v) }
                                    }
                                    SwitchRow("Полоса перемотки", null, cfg.playerSeek) { v -> Prefs.update { it.copy(playerSeek = v) } }
                                } else {
                                    Text("Иконка", color = Color.White, fontSize = 14.sp)
                                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        BubbleIcons.all.forEach { n ->
                                            IconTile(cfg.bubbleIcon == n, Color(0xFF151B27), { Prefs.update { it.copy(bubbleIcon = n) } }) {
                                                Image(painterResource(BubbleIcons.res(n)), null, colorFilter = ColorFilter.tint(Sp.Accent), modifier = Modifier.size(26.dp))
                                            }
                                        }
                                        val custom = remember(cfg.bubbleIconPath) { cfg.bubbleIconPath?.let { BitmapFactory.decodeFile(it) } }
                                        IconTile(cfg.bubbleIcon == "custom", Color(0xFF151B27), actions.pickBubbleIcon) {
                                            if (custom != null) Image(custom.asImageBitmap(), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                                            else Text("+", color = Sp.Accent, fontSize = 22.sp)
                                        }
                                    }
                                    HintText("«+» — своя картинка. В режиме «Обложка» вместо иконки показывается обложка трека.")
                                    LabeledSlider("Размер", "${cfg.bubbleSize} dp", cfg.bubbleSize.toFloat(), 40f..100f) { v ->
                                        Prefs.update { it.copy(bubbleSize = v.toInt()) }
                                    }
                                    SwitchRow("Меню по тапу", "Выключи, если виджет нужен только как украшение", cfg.bubbleOpensMenu) { v ->
                                        Prefs.update { it.copy(bubbleOpensMenu = v) }
                                    }
                                    SwitchRow("Вращать обложку", "Пока играет музыка", cfg.bubbleSpin) { v -> Prefs.update { it.copy(bubbleSpin = v) } }
                                }
                            }
                        }
                    }
                }
            }
        }
        EnterItem(1) {
            GlassCard {
                SectionTitle("Вид приложения")
                Text("Акцентный цвет", color = Color.White, fontSize = 14.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Sp.AccentList.forEachIndexed { i, (_, col) ->
                        val sel = cfg.appAccent == i
                        val bw by animateDpAsState(if (sel) 3.dp else 0.dp, label = "accBw")
                        Box(
                            Modifier.size(36.dp).bounceClick { Prefs.update { it.copy(appAccent = i) } }
                                .clip(CircleShape).background(col).border(bw, Color.White, CircleShape)
                        )
                    }
                }
                HintText(Sp.AccentList[cfg.appAccent].first)
                SwitchRow("Звёзды на фоне", "Редкие, еле заметные", cfg.starsOn) { v -> Prefs.update { it.copy(starsOn = v) } }
            }
        }
        EnterItem(2) {
            GlassCard {
                SectionTitle("Значок приложения")
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    AppIcons.names.forEach { n ->
                        IconTile(cfg.appIcon == n, Color(AppIcons.bg(n)), {
                            AppIcons.apply(ctx, n)
                            Prefs.update { it.copy(appIcon = n) }
                            Toast.makeText(ctx, "Значок сменится через пару секунд", Toast.LENGTH_SHORT).show()
                        }) {
                            Image(painterResource(AppIcons.preview(n)), null, colorFilter = ColorFilter.tint(Color.White), modifier = Modifier.size(28.dp))
                        }
                    }
                }
                SpaceButton("Свой значок (ярлык на рабочем столе)", filled = false, onClick = actions.pickShortcutIcon)
                HintText("Android не позволяет подменить иконку приложения произвольной картинкой, поэтому свой значок создаётся как ярлык на рабочем столе.")
            }
        }
        EnterItem(3) {
            GlassCard {
                SectionTitle("Резервная копия")
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SpaceButton("Сохранить в файл", Modifier.weight(1f), onClick = actions.exportCfg)
                    SpaceButton("Загрузить", Modifier.weight(1f), filled = false, onClick = actions.importCfg)
                }
                HintText("В файл попадают стили, цвета, подложка, рамки и т.д. Шрифт и свои картинки не сохраняются.")
            }
        }
        if (cfg.devUnlocked) {
            EnterItem(4) {
                GlassCard(Modifier.bounceClick(openDev)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Меню разработчика", color = Color.White, fontSize = 15.sp, modifier = Modifier.weight(1f))
                        Text("›", color = Sp.Accent, fontSize = 22.sp)
                    }
                }
            }
        }
        VersionFooter(cfg.devUnlocked)
    }
}
