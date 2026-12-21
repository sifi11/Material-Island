package dev.sifi11.materialisland.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import design.dither.components.*
import design.dither.shapes.Shapes
import design.dither.shapes.toShape
import design.dither.theme.Dither
import design.dither.theme.Radius

/**
 * A titled group of settings: rows on a raised card with a hairline border and hairline dividers.
 * Flat on purpose; Dither shows depth with one surface step, never shadows.
 */
@Composable
internal fun Group(title: String, content: @Composable ColumnScope.() -> Unit) = Column {
    SectionHeader(title)
    val shape = RoundedCornerShape(Radius.l)
    val colors = Dither.colors
    Column(
        Modifier.fillMaxWidth().clip(shape).background(colors.raised).border(Dp.Hairline, colors.hairline, shape),
        content = content,
    )
}

/** One row of a [Group]; draws its own divider on top, so rows that are collapsed away leave no stray line. */
@Composable
internal fun Cell(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val line = Dither.colors.hairline
    Column(
        modifier.fillMaxWidth().drawBehind { if (size.height > 0f) drawRect(line, size = Size(size.width, 1f)) },
        content = content,
    )
}

/** A row's icon in a small expressive shape; washed with the accent when [on]. */
@Composable
internal fun IconBadge(icon: ImageVector, on: Boolean = false) {
    val colors = Dither.colors
    val fill by animateColorAsState(if (on) colors.accentWash else colors.high, label = "badge")
    val tint by animateColorAsState(if (on) colors.accent else colors.textSecondary, label = "badgeTint")
    val shape = remember { Shapes.Cookie9.toShape() }
    Box(Modifier.size(40.dp).clip(shape).background(fill), contentAlignment = Alignment.Center) {
        Icon(icon, null, Modifier.size(20.dp), tint)
    }
}

@Composable
internal fun SetupRow(icon: ImageVector, title: String, body: String, done: Boolean, action: String, onClick: () -> Unit) = Cell {
    val colors = Dither.colors
    Row(Modifier.padding(horizontal = 20.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        IconBadge(if (done) Icons.Rounded.Check else icon, on = done)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, style = Dither.type.bodyStrong, color = colors.text)
            Text(body, style = Dither.type.small, color = colors.textSecondary)
        }
        Spacer(Modifier.width(12.dp))
        if (done) Text("ON", style = Dither.type.overline, color = colors.accent)
        else PillButton(action, onClick, style = PillStyle.Secondary, compact = true)
    }
}

/** One choice of a few, as Dither's connected segments. */
@Composable
internal fun <T> Choice(
    title: String, subtitle: String?, options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit,
) = Cell {
    Column(Modifier.padding(horizontal = 20.dp).padding(top = 14.dp, bottom = 10.dp)) {
        Text(title, style = Dither.type.bodyStrong, color = Dither.colors.text)
        if (subtitle != null) {
            Spacer(Modifier.height(3.dp))
            Text(subtitle, style = Dither.type.small, color = Dither.colors.textSecondary)
        }
        Spacer(Modifier.height(6.dp))
        SegmentedTabs(options.map(label), options.indexOf(selected), { onSelect(options[it]) }, inset = 0.dp)
    }
}

@Composable
internal fun PrefSwitch(icon: ImageVector, title: String, initial: Boolean, subtitle: String? = null, onChange: (Boolean) -> Unit) {
    var checked by remember { mutableStateOf(initial) }
    SwitchRow(icon, title, checked, subtitle) { checked = it; onChange(it) }
}

/** A row that only tells: an icon, a title and a line below it. */
@Composable
internal fun InfoRow(icon: ImageVector, title: String, body: String) = Cell {
    val colors = Dither.colors
    Row(Modifier.padding(horizontal = 20.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        IconBadge(icon)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, style = Dither.type.bodyStrong, color = colors.text)
            Text(body, style = Dither.type.small, color = colors.textSecondary)
        }
    }
}

/** A switch whose state is kept by the caller, for settings that can also change elsewhere. */
@Composable
internal fun SwitchRow(icon: ImageVector, title: String, checked: Boolean, subtitle: String? = null, onChange: (Boolean) -> Unit) = Cell {
    val colors = Dither.colors
    Row(
        Modifier.fillMaxWidth()
            .toggleable(checked, role = Role.Switch, onValueChange = onChange)
            .padding(start = 20.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconBadge(icon, on = checked)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, style = Dither.type.bodyStrong, color = colors.text)
            subtitle?.let { Text(it, style = Dither.type.small, color = colors.textSecondary) }
        }
        Spacer(Modifier.width(8.dp))
        DitherSwitch(checked, null)
    }
}
