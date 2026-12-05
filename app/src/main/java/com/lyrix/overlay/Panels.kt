package com.lyrix.overlay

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
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.util.Locale

val AnimNames = listOf("Fade", "Подъём", "Спуск", "Слева", "Справа", "Зум +", "Зум −", "Pop", "Поворот", "Печать", "Свечение", "Раскрытие")
val StyleNames = listOf("Классика", "Караоке", "Поп-ап", "Колесо")
val ColorModeNames = listOf("Свой", "Обложка", "Контраст")
val SplitValues = listOf(0, 2, 3, 4, 5)
val SplitNames = listOf("Целиком", "2 слова", "3 слова", "4 слова", "5 слов")
val AlignNames = listOf("Слева", "По центру", "Справа")

private val TextSwatches = listOf(
    0xFFFFFFFF, 0xFFFFE066, 0xFFFF9F43, 0xFFFF6B9D, 0xFFFF4D4D,
    0xFFB388FF, 0xFF5CC8FF, 0xFF3DF5E0, 0xFF7CFF6B
).map { it.toInt() }

val BackdropSwatches = listOf(
    0xFF000000, 0xFF0D0B2A, 0xFF2B1B5A, 0xFF10303A, 0xFF3A1030, 0xFFFFFFFF, 0xFF9B7BFF
).map { it.toInt() }

private fun pct(v: Float) = "${(v * 100).toInt()}%"

/** Переключатель-сегмент. */
@Composable
fun SegTabs(items: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    BoxWithConstraints(
        Modifier.fillMaxWidth().height(40.dp).clip(shape).background(Sp.Bg0).border(1.dp, Sp.Line, shape)
    ) {
        val itemW = maxWidth / items.size
        val x by animateDpAsState(itemW * selected, spring(dampingRatio = 0.75f, stiffness = 450f), label = "segX")
        Box(
            Modifier.offset(x = x).width(itemW).fillMaxHeight().padding(3.dp)
                .clip(RoundedCornerShape(9.dp)).background(Sp.Accent)
        )
        Row(Modifier.fillMaxSize()) {
            items.forEachIndexed { i, s ->
                val col by animateColorAsState(if (i == selected) Sp.Bg0 else Color.White, tween(200), label = "segText")
                Box(
                    Modifier.weight(1f).fillMaxHeight()
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onSelect(i) },
                    contentAlignment = Alignment.Center
                ) { Text(s, color = col, fontSize = 13.sp, fontWeight = FontWeight.SemiBold) }
            }
        }
    }
}

@Composable
fun ColorPicker(color: Int, swatches: List<Int> = TextSwatches, onChange: (Int) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            swatches.forEach { c ->
                val sel = c == color
                val bw by animateDpAsState(if (sel) 2.dp else 1.dp, label = "bw")
                val sc by animateFloatAsState(if (sel) 1.12f else 1f, spring(dampingRatio = 0.5f), label = "sc")
                Box(
                    Modifier.size(32.dp).scale(sc).clip(CircleShape).background(Color(c))
                        .border(bw, if (sel) Color.White else Color(0xFF3A4458), CircleShape)
                        .clickable { onChange(c) }
                )
            }
        }
        val hsv = remember(color) { FloatArray(3).also { android.graphics.Color.colorToHSV(color, it) } }
        val rainbow = remember { androidx.compose.ui.graphics.Brush.horizontalGradient((0..6).map { Color.hsv(it * 60f, 0.8f, 1f) }) }
        Box(Modifier.fillMaxWidth().height(28.dp), contentAlignment = Alignment.Center) {
            Box(
                Modifier.fillMaxWidth().padding(horizontal = 10.dp).height(6.dp)
                    .clip(RoundedCornerShape(3.dp)).background(rainbow)
            )
            Slider(
                value = hsv[0],
                onValueChange = { h -> onChange(android.graphics.Color.HSVToColor(floatArrayOf(h, 0.8f, 1f))) },
                valueRange = 0f..360f,
                colors = SliderDefaults.colors(
                    thumbColor = Color.White,
                    activeTrackColor = Color.Transparent,
                    inactiveTrackColor = Color.Transparent
                )
            )
        }
    }
}

private fun resolvePreview(mode: Int, custom: Int, cover: Int): Int = when (mode) {
    1 -> cover
    2 -> CoverColor.contrastOf(cover)
    else -> custom
}

@Composable
fun TextColorSection(cfg: Config, coverColor: Int) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SegTabs(ColorModeNames, cfg.colorMode) { m -> Prefs.update { it.copy(colorMode = m) } }
        AnimatedVisibility(cfg.colorMode == 0, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
            ColorPicker(cfg.textColor) { c -> Prefs.update { it.copy(textColor = c) } }
        }
        val prev by animateColorAsState(Color(resolvePreview(cfg.colorMode, cfg.textColor, coverColor)), tween(350), label = "prev")
        Box(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Sp.Bg0)
                .border(1.dp, Sp.Line, RoundedCornerShape(10.dp)).padding(12.dp),
            contentAlignment = Alignment.Center
        ) { Text("Пример текста · Sample", color = prev, fontWeight = FontWeight.Bold, fontSize = 18.sp) }
    }
}

@Composable
private fun CommonSettings(cfg: Config, position: Boolean, animChips: Boolean) {
    LabeledSlider("Размер", "${cfg.textSizeSp.toInt()} sp", cfg.textSizeSp, 16f..52f) { v ->
        Prefs.update { it.copy(textSizeSp = v) }
    }
    if (position) {
        LabeledSlider("Положение по высоте", pct(cfg.verticalPos), cfg.verticalPos, 0.08f..0.95f) { v ->
            Prefs.update { it.copy(verticalPos = v) }
        }
    }
    if (animChips) {
        Text("Анимация появления", color = Color.White, fontSize = 14.sp)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AnimNames.forEachIndexed { i, n -> SpaceChip(n, cfg.anim == i) { Prefs.update { it.copy(anim = i) } } }
        }
    }
    LabeledSlider(
        if (animChips) "Длительность анимации" else "Скорость прокрутки",
        "${cfg.animMs} мс", cfg.animMs.toFloat(), 250f..1400f
    ) { v -> Prefs.update { it.copy(animMs = v.toInt()) } }
}

/** Настройки выбранного стиля — меняются под переключателем стилей. */
@Composable
fun StyleSettings(cfg: Config) {
    AnimatedContent(
        targetState = cfg.subStyle,
        transitionSpec = {
            (fadeIn(tween(280)) + slideInVertically(tween(280)) { it / 12 }) togetherWith fadeOut(tween(120))
        },
        label = "styleSettings"
    ) { st ->
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            when (st) {
                0 -> {
                    CommonSettings(cfg, position = true, animChips = true)
                    SwitchRow("Следующая строка", "Приглушённо под текущей", cfg.showNext) { v -> Prefs.update { it.copy(showNext = v) } }
                }
                1 -> {
                    CommonSettings(cfg, position = true, animChips = true)
                    SwitchRow("Следующая строка", "Приглушённо под текущей", cfg.showNext) { v -> Prefs.update { it.copy(showNext = v) } }
                    Text("Цвет подсвеченных слов", color = Color.White, fontSize = 14.sp)
                    SegTabs(ColorModeNames, cfg.hiMode) { m -> Prefs.update { it.copy(hiMode = m) } }
                    AnimatedVisibility(cfg.hiMode == 0, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
                        ColorPicker(cfg.hiColor) { c -> Prefs.update { it.copy(hiColor = c) } }
                    }
                    LabeledSlider("Яркость непропетых слов", pct(cfg.kDim), cfg.kDim, 0.2f..1f) { v -> Prefs.update { it.copy(kDim = v) } }
                    SwitchRow("По словам", "Слово загорается целиком, а не плавно", cfg.kWordSnap) { v -> Prefs.update { it.copy(kWordSnap = v) } }
                    HintText("Слова распределяются по времени строки — у lrclib нет побуквенных таймкодов.")
                }
                2 -> {
                    CommonSettings(cfg, position = false, animChips = true)
                    SwitchRow("Лёгкий наклон", "Каждая строка чуть под углом", cfg.popupTilt) { v -> Prefs.update { it.copy(popupTilt = v) } }
                    HintText("Место появления случайное; рамки и центральная полоса обходятся.")
                }
                else -> {
                    CommonSettings(cfg, position = true, animChips = false)
                    Text("Строк в колесе", color = Color.White, fontSize = 14.sp)
                    SegTabs(listOf("3", "5", "7"), listOf(3, 5, 7).indexOf(cfg.wheelRows).coerceAtLeast(0)) { i ->
                        Prefs.update { it.copy(wheelRows = listOf(3, 5, 7)[i]) }
                    }
                    LabeledSlider("Сжатие дальних строк", pct(cfg.wheelSpread), cfg.wheelSpread, 0f..0.3f) { v ->
                        Prefs.update { it.copy(wheelSpread = v) }
                    }
                }
            }
        }
    }
}

@Composable
fun PartsSettings(cfg: Config) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SplitValues.forEachIndexed { i, v ->
                SpaceChip(SplitNames[i], cfg.splitWords == v) { Prefs.update { it.copy(splitWords = v) } }
            }
        }
        HintText("Длинная строка делится на куски по N слов, каждый появляется в свой момент.")
    }
}

@Composable
fun TypographySettings(cfg: Config) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SpaceChip("Жирный", cfg.textBold) { Prefs.update { it.copy(textBold = !it.textBold) } }
            SpaceChip("Курсив", cfg.textItalic) { Prefs.update { it.copy(textItalic = !it.textItalic) } }
            SpaceChip("ЗАГЛАВНЫЕ", cfg.textCaps) { Prefs.update { it.copy(textCaps = !it.textCaps) } }
        }
        Text("Выравнивание", color = Color.White, fontSize = 14.sp)
        SegTabs(AlignNames, cfg.textAlign) { a -> Prefs.update { it.copy(textAlign = a) } }
        LabeledSlider("Межбуквенный интервал", String.format(Locale.US, "%.0f%%", cfg.letterSpacing * 100), cfg.letterSpacing, -0.05f..0.4f) { v ->
            Prefs.update { it.copy(letterSpacing = v) }
        }
        LabeledSlider("Межстрочный интервал", String.format(Locale.US, "×%.2f", cfg.lineSpacing), cfg.lineSpacing, 0.8f..1.8f) { v ->
            Prefs.update { it.copy(lineSpacing = v) }
        }
        LabeledSlider("Поля по бокам", pct(cfg.sideMargin), cfg.sideMargin, 0f..0.35f) { v -> Prefs.update { it.copy(sideMargin = v) } }
        LabeledSlider("Размер следующей строки", pct(cfg.nextScale), cfg.nextScale, 0.3f..1f) { v -> Prefs.update { it.copy(nextScale = v) } }
        LabeledSlider("Яркость следующей строки", pct(cfg.nextAlpha), cfg.nextAlpha, 0.1f..1f) { v -> Prefs.update { it.copy(nextAlpha = v) } }
    }
}

@Composable
fun EffectsSettings(cfg: Config) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        LabeledSlider("Прозрачность текста", pct(cfg.textAlpha), cfg.textAlpha, 0.1f..1f) { v -> Prefs.update { it.copy(textAlpha = v) } }
        LabeledSlider("Тень", pct(cfg.shadow), cfg.shadow, 0f..1f) { v -> Prefs.update { it.copy(shadow = v) } }
        LabeledSlider("Контур", String.format(Locale.US, "%.1f dp", cfg.outlineW), cfg.outlineW, 0f..6f) { v ->
            Prefs.update { it.copy(outlineW = v) }
        }
        AnimatedVisibility(cfg.outlineW > 0.1f, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Цвет контура", color = Color.White, fontSize = 14.sp)
                ColorPicker(cfg.outlineColor, BackdropSwatches) { c -> Prefs.update { it.copy(outlineColor = c) } }
            }
        }
        SwitchRow(
            "Плавное появление", "Выключи — текст не просвечивает при смене строк, а только двигается",
            cfg.animFade
        ) { v -> Prefs.update { it.copy(animFade = v) } }
    }
}

@Composable
fun BackdropSettings(cfg: Config) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SwitchRow("Подложка", "Плашка под текстом", cfg.bdShow) { v -> Prefs.update { it.copy(bdShow = v) } }
        AnimatedVisibility(cfg.bdShow, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SegTabs(listOf("Цвет", "Цвет обложки", "Размытая"), cfg.bdMode) { m -> Prefs.update { it.copy(bdMode = m) } }
                AnimatedVisibility(cfg.bdMode == 0, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
                    ColorPicker(cfg.bdColor, BackdropSwatches) { c -> Prefs.update { it.copy(bdColor = c) } }
                }
                LabeledSlider("Прозрачность подложки", pct(cfg.bdAlpha), cfg.bdAlpha, 0f..1f) { v -> Prefs.update { it.copy(bdAlpha = v) } }
                LabeledSlider("Скругление", "${cfg.bdRadius} dp", cfg.bdRadius.toFloat(), 0f..40f) { v -> Prefs.update { it.copy(bdRadius = v.toInt()) } }
            }
        }
    }
}

/** Обложка-пластинка. */
@Composable
fun CoverHero(track: Track?, playing: Boolean, accent: Int, size: Dp = 150.dp) {
    var angle by remember { mutableStateOf(0f) }
    LaunchedEffect(playing) {
        if (playing) {
            var last = withFrameNanos { it }
            while (true) {
                val now = withFrameNanos { it }
                angle = (angle + (now - last) / 1_000_000_000f * 20f) % 360f
                last = now
            }
        }
    }
    Box(Modifier.size(size + 12.dp), contentAlignment = Alignment.Center) {
        Crossfade(track?.art, animationSpec = tween(450), label = "heroArt") { bmp ->
            Box(
                Modifier.size(size).graphicsLayer { rotationZ = angle }.clip(CircleShape)
                    .background(Color(0xFF151B27)).border(2.dp, Color(accent).copy(alpha = 0.85f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                if (bmp != null) {
                    val img = remember(bmp) { bmp.asImageBitmap() }
                    Image(bitmap = img, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                } else Text("♪", fontSize = 40.sp, color = Sp.Muted)
                Box(Modifier.size(size / 8).clip(CircleShape).background(Sp.Bg0))
            }
        }
    }
}

@Composable
private fun RoundIcon(res: Int, size: Dp, filled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(size).bounceClick(onClick).clip(CircleShape)
            .then(
                if (filled) Modifier.background(Sp.Accent)
                else Modifier.border(1.dp, Color(0xFF2B3548), CircleShape)
            ),
        contentAlignment = Alignment.Center
    ) {
        Image(
            painterResource(res), null,
            colorFilter = ColorFilter.tint(if (filled) Sp.Bg0 else Color.White),
            modifier = Modifier.size(size * 0.5f)
        )
    }
}

@Composable
fun TransportRow(playing: Boolean) {
    Row(horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.CenterVertically) {
        RoundIcon(R.drawable.ic_prev, 46.dp, false) { NowPlaying.prev() }
        Crossfade(playing, animationSpec = tween(200), label = "playIcon") { p ->
            RoundIcon(if (p) R.drawable.ic_pause else R.drawable.ic_play, 58.dp, true) { NowPlaying.playPause() }
        }
        RoundIcon(R.drawable.ic_next, 46.dp, false) { NowPlaying.next() }
    }
}

/** Полоса перемотки для меню. */
@Composable
fun SeekRow() {
    val now by NowPlaying.state.collectAsState()
    var tick by remember { mutableStateOf(0L) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(300)
            tick = System.nanoTime()
        }
    }
    var drag by remember { mutableStateOf<Float?>(null) }
    val dur = now.track?.durationMs ?: 0L
    val pos = if (tick >= 0) now.position() else 0L
    val frac = drag ?: if (dur > 0) (pos.toFloat() / dur).coerceIn(0f, 1f) else 0f
    fun fmt(ms: Long): String {
        val s = (ms / 1000).coerceAtLeast(0)
        return String.format(Locale.US, "%d:%02d", s / 60, s % 60)
    }
    Column(Modifier.fillMaxWidth()) {
        Slider(
            value = frac,
            onValueChange = { drag = it },
            onValueChangeFinished = {
                val f = drag
                if (f != null && dur > 0) NowPlaying.controller?.transportControls?.seekTo((f * dur).toLong())
                drag = null
            },
            enabled = dur > 0,
            colors = SliderDefaults.colors(
                thumbColor = Sp.Accent,
                activeTrackColor = Sp.Accent,
                inactiveTrackColor = Color(0xFF232C3C),
                disabledThumbColor = Sp.Muted,
                disabledActiveTrackColor = Color(0xFF232C3C),
                disabledInactiveTrackColor = Color(0xFF232C3C)
            )
        )
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(fmt(if (drag != null) (frac * dur).toLong() else pos), color = Sp.Muted, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
            Text(fmt(dur), color = Sp.Muted, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
        }
    }
}
