package com.janis.komornikgpt.android

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import kotlinx.coroutines.launch
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.*
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.unit.*
import java.math.BigDecimal
import org.json.JSONObject

private val emerald = Color(0xff00604d)
private val mint = Color(0xff82f5bf)
private val ink = Color(0xff101b1b)
private val snow = Color(0xfff9fbfc)
private val night = Color(0xff091314)
private val pale = Color(0xffd9eee9)
private val slate = Color(0xff1a2c2d)
private val light =
    lightColorScheme(
        primary = emerald,
        onPrimary = Color.White,
        secondary = emerald,
        secondaryContainer = pale,
        onSecondaryContainer = ink,
        primaryContainer = pale,
        onPrimaryContainer = emerald,
        background = snow,
        surface = snow,
        onSurface = ink,
        onBackground = ink,
        surfaceContainerLow = Color.White,
        surfaceContainer = snow,
        surfaceVariant = Color(0xffeef3f4),
        onSurfaceVariant = Color(0xff506063),
        outlineVariant = Color(0xffdce5e5),
        outline = Color(0xff738484),
        error = Color(0xffbd333d),
    )
private val dark =
    darkColorScheme(
        primary = mint,
        onPrimary = night,
        secondary = mint,
        primaryContainer = slate,
        onPrimaryContainer = mint,
        secondaryContainer = slate,
        onSecondaryContainer = mint,
        background = night,
        surface = night,
        onSurface = snow,
        onBackground = snow,
        surfaceContainerLow = Color(0xff111f20),
        surfaceContainer = Color(0xff102021),
        surfaceVariant = slate,
        onSurfaceVariant = Color(0xffb5c6c7),
        outlineVariant = Color(0xff2b3d3f),
        outline = Color(0xff829797),
        error = Color(0xffff857e),
    )

@OptIn(ExperimentalTextApi::class)
private val manrope =
    FontFamily(
        listOf(400, 500, 600, 700, 800).map {
            Font(
                R.font.manrope,
                FontWeight(it),
                variationSettings = FontVariation.Settings(FontVariation.weight(it)),
            )
        }
    )

private fun type(size: Int, weight: Int) =
    TextStyle(
        fontFamily = manrope,
        fontWeight = FontWeight(weight),
        fontSize = size.sp,
        lineHeight = (size * 1.3).sp,
        letterSpacing = if (size > 18) (-0.55).sp else 0.sp,
        fontFeatureSettings = "tnum",
    )

private val fonts =
    Typography(
        headlineSmall = type(27, 800),
        headlineMedium = type(32, 800),
        headlineLarge = type(38, 800),
        titleLarge = type(20, 800),
        titleMedium = type(16, 800),
        titleSmall = type(14, 700),
        bodyLarge = type(16, 500),
        bodyMedium = type(14, 500),
        bodySmall = type(12, 500),
        labelLarge = type(15, 700),
        labelMedium = type(12, 700),
        labelSmall = type(11, 700),
    )

@Composable
internal fun HybridTheme(isDark: Boolean, content: @Composable () -> Unit) =
    MaterialTheme(
        colorScheme = if (isDark) dark else light,
        typography = fonts,
        shapes =
            Shapes(
                extraSmall = RoundedCornerShape(10.dp),
                small = RoundedCornerShape(12.dp),
                medium = RoundedCornerShape(16.dp),
            ),
        content = content,
    )

internal fun cash(amount: BigDecimal, currency: String, sign: Boolean = false) =
    (if (sign && amount.signum() > 0) "+" else "") +
            String.format(java.util.Locale.forLanguageTag("pl-PL"), "%,.2f", amount) +
            " " +
            if (currency == "PLN") "zł" else currency

@Composable
internal fun Hero(content: @Composable ColumnScope.() -> Unit) {
    Box(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(19.dp))
            .background(
                Brush.linearGradient(
                    listOf(Color(0xff006451), Color(0xff002e29), Color(0xff005043))
                )
            )
    ) {
        Canvas(Modifier.matchParentSize()) {
            val w = size.width
            val h = size.height
            repeat(42) {
                val t = it / 42f
                val path =
                    Path().apply {
                        moveTo(w * (.3f + t * .4f), h * 1.1f)
                        cubicTo(
                            w * .95f,
                            h * (.45f + t),
                            w * (.49f + .65f * t),
                            h * (.2f - t * .45f),
                            w * 1.1f,
                            h * (.04f + t * .65f),
                        )
                    }
                drawPath(path, mint.copy(alpha = .26f), style = Stroke(.46.dp.toPx()))
            }
        }
        CompositionLocalProvider(LocalContentColor provides Color.White) {
            Column(
                Modifier.fillMaxWidth().padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                content = content,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MemberTooltip(member: Member, compact: Boolean = false) {
    val label = member.name.ifBlank { member.username.ifBlank { "Uczestnik" } }
    val tooltip = rememberTooltipState()
    val scope = rememberCoroutineScope()
    TooltipBox(
        positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Above),
        tooltip = { PlainTooltip { Text(label) } },
        state = tooltip,
    ) {
        Box(
            Modifier.size(if (compact) 32.dp else 48.dp)
                .clip(CircleShape)
                .clickable { scope.launch { tooltip.show() } },
            contentAlignment = Alignment.Center,
        ) {
            Box(Modifier.clearAndSetSemantics { contentDescription = label }) {
                MemberAvatar(member, if (compact) 30.dp else 36.dp)
            }
        }
    }
}

@Composable
private fun GroupParticipants(members: List<Member>) {
    val visible = members.take(4)
    val remaining = members.size - visible.size
    FlowRow(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        visible.forEach { member ->
            key(member.id) { MemberTooltip(member, compact = true) }
        }
        if (remaining > 0) {
            Box(
                Modifier.size(32.dp).padding(1.dp)
                    .background(MaterialTheme.colorScheme.secondaryContainer, CircleShape)
                    .clearAndSetSemantics { contentDescription = "Pozostali uczestnicy: $remaining" },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    "+$remaining", style = fonts.labelMedium, maxLines = 1,
                    color = MaterialTheme.colorScheme.onSecondaryContainer
                )
            }
        }
    }
}

@Composable
internal fun MemberAvatar(member: Member, diameter: Dp) {
    val words = member.name.split(' ').filter { it.isNotBlank() }
    val initials = when (words.size) {
        0 -> member.username.take(1).ifBlank { "?" }
        1 -> words.first().take(1)
        else -> words.first().take(1) + words.last().take(1)
    }.uppercase()
    Box(
        Modifier.size(diameter)
            .background(
                listOf(pale, Color(0xffffdeb6), Color(0xffd8dbff), Color(0xffffd6dc))[
                    (member.id % 4).toInt()],
                CircleShape,
            )
            .border(1.dp, MaterialTheme.colorScheme.surface, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(initials, style = fonts.labelMedium, color = ink)
    }
}

@Composable
internal fun People(members: List<Member>) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy((-5).dp),
    ) {
        members.take(4).forEach { member ->
            MemberAvatar(member, 28.dp)
        }
        Text(
            "  ·  " + members.size + " os.",
            Modifier.padding(start = 5.dp),
            style = fonts.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
internal fun GroupLine(
    group: Group,
    style: JSONObject?,
    balances: List<JSONObject>?,
    onOpen: () -> Unit,
    more: @Composable () -> Unit = {},
) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onOpen).padding(vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val tint = colors[style?.str("color")]
        if (tint != null) {
            Spacer(Modifier.size(4.dp, 40.dp).background(tint, CircleShape))
        }
        Column(
            Modifier.weight(1f).padding(horizontal = 10.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Text(
                group.name,
                style = fonts.titleMedium,
                maxLines = 2,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (style != null && style.str("icon") != "groups")
                    Text(icons[style.str("icon")].orEmpty() + " ", style = fonts.bodySmall)
                GroupParticipants(group.members)
            }
        }
        Column(Modifier.widthIn(max = 116.dp), horizontalAlignment = Alignment.End) {
            val active = balances?.filter { it.money("amount").signum() != 0 }
            if (active?.isEmpty() == true)
                Text(
                    "Rozliczono",
                    style = fonts.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            active?.forEach {
                val amount = it.money("amount")
                Text(
                    cash(amount, it.str("currency"), true),
                    style = fonts.titleSmall,
                    color =
                        if (amount.signum() < 0) MaterialTheme.colorScheme.error
                        else MaterialTheme.colorScheme.primary,
                )
            }
        }
        more()
    }
    HorizontalDivider()
}

@Composable
internal fun SwitchRow(labels: List<String>, index: Int, change: (Int) -> Unit) {
    Row(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(13.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
    ) {
        labels.forEachIndexed { i, label ->
            val active = index == i
            Box(
                Modifier.weight(1f)
                    .clip(RoundedCornerShape(13.dp))
                    .background(
                        if (active) MaterialTheme.colorScheme.primary else Color.Transparent
                    )
                    .clickable { change(i) }
                    .heightIn(min = 46.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label,
                    style = fonts.titleSmall,
                    color =
                        if (active) MaterialTheme.colorScheme.onPrimary
                        else MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

@Composable
internal fun CategoryRing(rows: List<Pair<String, BigDecimal>>, currency: String) {
    val colors =
        listOf(
            MaterialTheme.colorScheme.primary,
            Color(0xffffbf42),
            Color(0xffab94ed),
            Color(0xffec816b),
            Color(0xff539cdc),
        )
    val entries =
        if (rows.size <= 5) rows
        else rows.take(4) + ("Pozostałe" to rows.drop(4).sumOf { it.second })
    val sum = entries.sumOf { it.second }.toFloat()
    Text(
        "Moje wydatki",
        Modifier.padding(vertical = 12.dp),
        style = MaterialTheme.typography.titleLarge,
    )
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Canvas(Modifier.weight(.9f).aspectRatio(1f).padding(16.dp)) {
            var start = -90f
            entries.forEachIndexed { index, (_, amount) ->
                val angle = amount.toFloat() / sum * 360f
                drawArc(colors[index], start, angle, false, style = Stroke(size.width * .24f))
                start += angle
            }
        }
        Column(Modifier.weight(1.2f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            entries.forEachIndexed { index, (label, amount) ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(10.dp).background(colors[index], CircleShape))
                    Text(
                        label.substringAfter(" · "),
                        Modifier.weight(1f).padding(horizontal = 6.dp),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Text(cash(amount, currency), style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

@Composable
internal fun MonthBars(rows: List<Pair<String, BigDecimal>>, currency: String) {
    val max = rows.maxOf { it.second }.toFloat().coerceAtLeast(1f)
    Text(
        "Koszty miesięczne · $currency",
        Modifier.padding(vertical = 10.dp),
        style = MaterialTheme.typography.titleLarge,
    )
    if (rows.size == 1) {
        Text(
            rows.first().first + "    " + cash(rows.first().second, currency),
            style = fonts.titleMedium,
        )
        return
    }
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        rows.forEachIndexed { index, (month, value) ->
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(formatAmount(value), style = MaterialTheme.typography.labelSmall)
                Box(
                    Modifier.fillMaxWidth()
                        .height((value.toFloat() / max * 94).coerceAtLeast(1f).dp)
                        .background(
                            MaterialTheme.colorScheme.primary.copy(
                                alpha = if (index == rows.lastIndex) 1f else .38f
                            ),
                            RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp),
                        )
                )
                Text(
                    month.takeLast(2) + "/" + month.drop(2).take(2),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

@Composable
internal fun ExpenseSymbol(title: String, category: String? = null) {
    val kind =
        category?.takeUnless { it == "NO_CATEGORY_GENERAL" } ?: guessCategory(normalized(title))
    val icon =
        when {
            kind == "FOOD_GROCERIES" || title.contains("grocery", true) -> R.drawable.ic_basket
            kind?.startsWith("FOOD") == true -> R.drawable.ic_dining
            kind?.startsWith("HOME") == true -> R.drawable.ic_home
            kind?.startsWith("ENTERTAINMENT") == true || title.contains("cinema", true) ->
                R.drawable.ic_star

            else -> R.drawable.ic_receipt_monochrome
        }
    Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = RoundedCornerShape(12.dp)) {
        Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
            Icon(
                painterResource(icon),
                null,
                Modifier.size(if (icon == R.drawable.ic_receipt_monochrome) 40.dp else 22.dp),
            )
        }
    }
}
