package com.lyrix.overlay

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

/** Палитра. Один акцентный цвет (выбирается в настройках), остальное — нейтральное. */
object Sp {
    private val accentIdx = mutableIntStateOf(0)
    val AccentList = listOf(
        "Янтарь" to Color(0xFFFFB454),
        "Лёд" to Color(0xFF7FD6FF),
        "Мята" to Color(0xFF6EE7B7),
        "Коралл" to Color(0xFFFF7A70),
        "Сирень" to Color(0xFFB9A2FF)
    )

    fun setAccent(i: Int) {
        accentIdx.intValue = i.coerceIn(0, AccentList.lastIndex)
    }

    val Accent: Color get() = AccentList[accentIdx.intValue].second
    val Violet: Color get() = Accent
    val Cyan: Color get() = Accent
    val Pink = Color(0xFFFF6B81)

    val Bg0 = Color(0xFF07090E)
    val Bg1 = Color(0xFF0C1018)
    val Card = Color(0xFF10151F)
    val Line = Color(0xFF1F2735)
    val Muted = Color(0xFF8A93A6)
    val Good = Color(0xFF6FD98F)
    val Bad = Color(0xFFFF7B7B)
}

@Composable
fun SpaceTheme(content: @Composable () -> Unit) {
    val cfg by Prefs.config.collectAsState()
    SideEffect { Sp.setAccent(cfg.appAccent) }
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Sp.Accent,
            secondary = Sp.Accent,
            background = Sp.Bg0,
            surface = Sp.Card,
            onSurface = Color.White,
            onBackground = Color.White
        ),
        content = content
    )
}

private class Star(val x: Float, val y: Float, val r: Float, val ph: Float)

/** Редкие тихие звёзды. */
@Composable
fun StarField(modifier: Modifier = Modifier) {
    val stars = remember {
        val rnd = Random(7)
        List(48) { Star(rnd.nextFloat(), rnd.nextFloat(), 0.5f + rnd.nextFloat() * 1.1f, rnd.nextFloat()) }
    }
    val inf = rememberInfiniteTransition(label = "stars")
    val t by inf.animateFloat(0f, 1f, infiniteRepeatable(tween(20000, easing = LinearEasing)), label = "t")
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        stars.forEach { s ->
            val tw = 0.12f + 0.38f * (0.5f + 0.5f * sin(((t + s.ph) * 2f * PI).toFloat()))
            val yy = (s.y + t * 0.02f * s.r) % 1f
            drawCircle(Color.White.copy(alpha = tw), radius = s.r * density, center = Offset(s.x * w, yy * h))
        }
    }
}

@Composable
fun SpaceBackground(modifier: Modifier = Modifier.fillMaxSize(), content: @Composable BoxScope.() -> Unit) {
    val cfg by Prefs.config.collectAsState()
    Box(modifier.background(Brush.verticalGradient(listOf(Sp.Bg1, Sp.Bg0)))) {
        if (cfg.starsOn) StarField(Modifier.matchParentSize())
        content()
    }
}

/** Лёгкое пружинное нажатие. */
fun Modifier.bounceClick(onClick: () -> Unit): Modifier = composed {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val s by animateFloatAsState(
        if (pressed) 0.94f else 1f,
        spring(dampingRatio = 0.5f, stiffness = 600f),
        label = "bounce"
    )
    this
        .graphicsLayer {
            scaleX = s
            scaleY = s
        }
        .clickable(interactionSource = src, indication = null, onClick = onClick)
}

/** Плоская панель с тонкой рамкой. */
@Composable
fun GlassCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Sp.Card)
            .border(1.dp, Sp.Line, shape)
            .animateContentSize(spring(stiffness = Spring.StiffnessMediumLow))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        content = content
    )
}

@Composable
fun SpaceButton(
    text: String,
    modifier: Modifier = Modifier,
    filled: Boolean = true,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier
            .then(if (enabled) Modifier.bounceClick(onClick) else Modifier)
            .alpha(if (enabled) 1f else 0.4f)
            .clip(shape)
            .then(
                if (filled) Modifier.background(Sp.Accent)
                else Modifier.border(1.dp, Color(0xFF2B3548), shape)
            )
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = if (filled) Sp.Bg0 else Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
    }
}

@Composable
fun SpaceChip(text: String, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(10.dp)
    val bg by animateColorAsState(if (selected) Sp.Accent else Color.Transparent, tween(220), label = "chipBg")
    val fg by animateColorAsState(if (selected) Sp.Bg0 else Color(0xFFC3CAD8), tween(220), label = "chipFg")
    val br by animateColorAsState(if (selected) Sp.Accent else Color(0xFF2B3548), tween(220), label = "chipBr")
    Box(
        Modifier
            .bounceClick(onClick)
            .clip(shape)
            .background(bg)
            .border(1.dp, br, shape)
            .padding(horizontal = 13.dp, vertical = 7.dp)
    ) { Text(text, color = fg, fontSize = 13.sp, fontWeight = FontWeight.Medium) }
}

@Composable
fun EnterItem(index: Int, content: @Composable () -> Unit) {
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(index * 55L)
        shown = true
    }
    AnimatedVisibility(
        visible = shown,
        enter = fadeIn(tween(380)) + slideInVertically(tween(380)) { it / 8 }
    ) { content() }
}

/** Подпись раздела: мелкие заглавные буквы с разрядкой. */
@Composable
fun SectionTitle(text: String) {
    Text(text.uppercase(), color = Sp.Accent, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.6.sp)
}

@Composable
fun HintText(text: String) {
    Text(text, color = Sp.Muted, fontSize = 12.sp, lineHeight = 16.sp)
}

@Composable
fun SwitchRow(title: String, sub: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, color = Color.White, fontSize = 15.sp)
            if (sub != null) Text(sub, color = Sp.Muted, fontSize = 12.sp, lineHeight = 16.sp)
        }
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Sp.Bg0,
                checkedTrackColor = Sp.Accent,
                checkedBorderColor = Sp.Accent,
                uncheckedThumbColor = Sp.Muted,
                uncheckedTrackColor = Color.Transparent,
                uncheckedBorderColor = Color(0xFF2B3548)
            )
        )
    }
}

@Composable
fun LabeledSlider(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    steps: Int = 0,
    onChange: (Float) -> Unit
) {
    Column {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, color = Color.White, fontSize = 14.sp)
            Text(valueText, color = Sp.Accent, fontSize = 13.sp, fontFamily = FontFamily.Monospace)
        }
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = range,
            steps = steps,
            colors = SliderDefaults.colors(
                thumbColor = Sp.Accent,
                activeTrackColor = Sp.Accent,
                inactiveTrackColor = Color(0xFF232C3C)
            )
        )
    }
}

@Composable
fun GradientTitle(text: String, size: Int = 38) {
    Text(
        text.uppercase(),
        color = Color.White,
        fontSize = size.sp,
        fontWeight = FontWeight.Light,
        letterSpacing = (size / 5f).sp
    )
}

/** Вкладки с тонким индикатором (сверху или снизу). */
@Composable
fun TabBar(
    items: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    indicatorTop: Boolean = false
) {
    BoxWithConstraints(modifier.fillMaxWidth().height(48.dp)) {
        val itemW = maxWidth / items.size
        val x by animateDpAsState(itemW * selected, spring(dampingRatio = 0.8f, stiffness = 500f), label = "tabX")
        Box(
            Modifier
                .offset(x = x)
                .width(itemW)
                .height(2.dp)
                .align(if (indicatorTop) Alignment.TopStart else Alignment.BottomStart)
                .padding(horizontal = 16.dp)
                .background(Sp.Accent)
        )
        Row(Modifier.fillMaxSize()) {
            items.forEachIndexed { i, s ->
                val c by animateColorAsState(if (i == selected) Color.White else Sp.Muted, tween(200), label = "tabText")
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onSelect(i) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(s, color = c, fontSize = 13.sp, fontWeight = if (i == selected) FontWeight.SemiBold else FontWeight.Normal)
                }
            }
        }
    }
}
