package de.aletschnavi.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

/*
 * The parts of the Swiss signpost and timetable that every screen shares: the yellow plates that point to a goal,
 * the white plate that names where you stand, hairlines, tabs with a bar under the chosen one, and the codes of lifts
 * and runs in their boxes.
 */

/** The plate of a signpost: square on the left, a point on the right, as the yellow arrows on Swiss hiking signs. */
class ArrowPlateShape(private val corner: Dp = 3.dp, private val tipRatio: Float = 0.42f) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val r = with(density) { corner.toPx() }.coerceAtMost(size.height / 4)
        val tip = size.height * tipRatio
        val body = size.width - tip
        return Outline.Generic(Path().apply {
            moveTo(r, 0f)
            lineTo(body, 0f)
            lineTo(size.width, size.height / 2)
            lineTo(body, size.height)
            lineTo(r, size.height)
            quadraticTo(0f, size.height, 0f, size.height - r)
            lineTo(0f, r)
            quadraticTo(0f, 0f, r, 0f)
            close()
        })
    }
}

/** How far the point of a plate of [height] reaches in, so that text stays off it. */
private fun tipOf(height: Dp) = height * 0.42f

/**
 * A yellow arrow plate: a goal and how long it takes there, as a signpost gives a place and its walking time on one
 * line. [title] the goal, [time] at the end of its line, [note] a smaller line under it; [wide] fills the width, so that
 * the times of plates one under the other stand in a column.
 */
@Composable
fun SignPlate(
    title: String, time: String?, onClick: (() -> Unit)?, modifier: Modifier = Modifier,
    note: String? = null, icon: ImageVector? = null, height: Dp = 60.dp, big: Boolean = true, wide: Boolean = false,
    trailing: (@Composable RowScope.() -> Unit)? = null,
) {
    val shape = ArrowPlateShape()
    val titleStyle = if (big) MaterialTheme.typography.titleLarge else MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
    val content: @Composable () -> Unit = {
        Row(
            (if (wide) Modifier.fillMaxWidth() else Modifier).heightIn(min = height)
                .padding(start = if (big) 16.dp else 12.dp, end = tipOf(height) + if (trailing != null) 0.dp else 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            icon?.let { Icon(it, null, Modifier.size(if (big) 22.dp else 18.dp)); Spacer(Modifier.width(10.dp)) }
            Column((if (wide) Modifier.weight(1f) else Modifier).padding(vertical = 8.dp)) {
                Row {
                    Text(
                        title, (if (wide) Modifier.weight(1f) else Modifier.weight(1f, fill = false)).alignByBaseline(),
                        style = titleStyle, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                    if (time != null) {
                        Spacer(Modifier.width(14.dp))
                        Text(
                            time, Modifier.alignByBaseline(),
                            style = (if (big) MaterialTheme.typography.titleMedium else MaterialTheme.typography.labelLarge)
                                .merge(Tabular).copy(fontWeight = FontWeight.Normal),
                            maxLines = 1, softWrap = false,
                        )
                    }
                }
                note?.let { Text(it, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis) }
            }
            trailing?.invoke(this)
        }
    }
    if (onClick != null) Surface(onClick = onClick, shape = shape, color = SignYellow, contentColor = Color.Black, modifier = modifier) { content() }
    else Surface(shape = shape, color = SignYellow, contentColor = Color.Black, modifier = modifier) { content() }
}

/**
 * The white plate of a signpost that names where it stands, with its height: the start of the route.
 * [leading] a sign before the name (the GPS), [detail] on the right (the height), [note] a line under the name.
 */
@Composable
fun PlacePlate(
    name: String, detail: String?, onClick: () -> Unit, modifier: Modifier = Modifier,
    note: String? = null, leading: ImageVector? = null, muted: Boolean = false,
) {
    val ink = MaterialTheme.colorScheme.onSurface
    Surface(
        onClick = onClick, shape = RoundedCornerShape(3.dp), color = MaterialTheme.colorScheme.surface, contentColor = ink,
        border = BorderStroke(2.dp, ink), modifier = modifier,
    ) {
        Row(Modifier.heightIn(min = 52.dp).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            leading?.let { Icon(it, null, Modifier.size(20.dp)); Spacer(Modifier.width(10.dp)) }
            Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
                Text(
                    name, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = if (muted) MaterialTheme.colorScheme.onSurfaceVariant else ink, maxLines = 3, overflow = TextOverflow.Ellipsis,
                )
                note?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            detail?.let {
                Spacer(Modifier.width(12.dp))
                Text(it, style = MaterialTheme.typography.bodyMedium.merge(Tabular), maxLines = 1, softWrap = false)
            }
        }
    }
}

/** A thin rule across, in the grey of the lines between rows. */
@Composable
fun Hair(modifier: Modifier = Modifier) = HorizontalDivider(modifier, thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)

/** Tabs of equal width over a hairline; the chosen one in black with a bar under it. */
@Composable
fun Tabs(labels: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val ink = MaterialTheme.colorScheme.onSurface
    Column(modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth()) {
            labels.forEachIndexed { i, label ->
                val on = i == selected
                Column(
                    Modifier.weight(1f).selectable(selected = on, role = Role.Tab, onClick = { onSelect(i) }),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        label, Modifier.padding(top = 12.dp, bottom = 10.dp),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = if (on) FontWeight.Bold else FontWeight.Medium),
                        color = if (on) ink else MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    Box(Modifier.fillMaxWidth().height(3.dp).background(if (on) ink else Color.Transparent))
                }
            }
        }
        Hair()
    }
}

/** A choice or an option to open: a small square-cornered box with a hairline, black when chosen. */
@Composable
fun OptionChip(
    label: String, onClick: () -> Unit, modifier: Modifier = Modifier,
    leading: ImageVector? = null, trailing: ImageVector? = null, selected: Boolean = false,
) {
    val ink = MaterialTheme.colorScheme.onSurface
    Surface(
        onClick = onClick, shape = RoundedCornerShape(4.dp),
        color = if (selected) ink else MaterialTheme.colorScheme.surface,
        contentColor = if (selected) MaterialTheme.colorScheme.surface else ink,
        border = if (selected) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = modifier,
    ) {
        Row(Modifier.heightIn(min = 40.dp).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            leading?.let { Icon(it, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)) }
            Text(label, style = MaterialTheme.typography.labelLarge.merge(Tabular), maxLines = 1)
            trailing?.let { Spacer(Modifier.width(4.dp)); Icon(it, null, Modifier.size(18.dp)) }
        }
    }
}

/** How sure a note is: plain, good, a warning, or what fails. */
enum class Mark { PLAIN, GOOD, WARN, BAD }

@Composable
fun markColor(mark: Mark): Color = when (mark) {
    Mark.PLAIN -> MaterialTheme.colorScheme.onSurface
    Mark.GOOD -> LocalTrail.current.open
    Mark.WARN -> LocalTrail.current.soon
    Mark.BAD -> MaterialTheme.colorScheme.error
}

/** A note with a bar of its colour down the left: a title, the text, maybe a button. No boxes of colour. */
@Composable
fun Note(
    text: String?, modifier: Modifier = Modifier, title: String? = null, mark: Mark = Mark.WARN,
    action: (@Composable () -> Unit)? = null,
) {
    Row(modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
        Box(Modifier.width(4.dp).fillMaxHeight().background(markColor(mark)))
        Column(Modifier.padding(start = 14.dp, top = 2.dp, bottom = 2.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            title?.let { Text(it, style = MaterialTheme.typography.titleLarge, color = if (mark == Mark.PLAIN) MaterialTheme.colorScheme.onSurface else markColor(mark)) }
            text?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface) }
            action?.let { Box(Modifier.padding(top = 6.dp)) { it() } }
        }
    }
}

/** The code of a lift in a black box, as the lines on a timetable; pale and outlined when it is closed. */
@Composable
fun CodeBadge(code: String, open: Boolean, modifier: Modifier = Modifier) {
    val ink = MaterialTheme.colorScheme.onSurface
    Box(
        modifier.widthIn(min = 34.dp).height(26.dp)
            .then(if (open) Modifier.background(ink, RoundedCornerShape(2.dp)) else Modifier.border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(2.dp)))
            .padding(horizontal = 6.dp).clearAndSetSemantics {},
        contentAlignment = Alignment.Center,
    ) {
        Text(
            code, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold).merge(Tabular),
            color = if (open) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, maxLines = 1,
        )
    }
}

/** The number of a run in a box of its level's colour, white figures, as on the piste markers. */
@Composable
fun RunBadge(number: String, level: String?, open: Boolean, modifier: Modifier = Modifier) {
    val c = LevelColors.color(level)
    val known = level != null
    Box(
        modifier.widthIn(min = 34.dp).height(26.dp)
            .then(if (known) Modifier.background(if (open) c else c.copy(alpha = 0.35f), RoundedCornerShape(2.dp)) else Modifier.border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(2.dp)))
            .padding(horizontal = 6.dp).clearAndSetSemantics {},
        contentAlignment = Alignment.Center,
    ) {
        Text(
            number, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold).merge(Tabular),
            color = if (!known) MaterialTheme.colorScheme.onSurfaceVariant else if (c.luminance() > 0.2f) Color.Black else Color.White,
            textAlign = TextAlign.Center, maxLines = 1,
        )
    }
}

/** The one main action: black, square-cornered. */
@Composable
fun MainButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null, colors: androidx.compose.material3.ButtonColors = ButtonDefaults.buttonColors()) {
    Button(onClick = onClick, modifier = modifier.heightIn(min = 48.dp), shape = RoundedCornerShape(4.dp), colors = colors, contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp)) {
        icon?.let { Icon(it, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)) }
        Text(text, style = MaterialTheme.typography.labelLarge)
    }
}

/** A second action beside it: a hairline frame. */
@Composable
fun SideButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null) {
    OutlinedButton(
        onClick = onClick, modifier = modifier.heightIn(min = 48.dp), shape = RoundedCornerShape(4.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
    ) {
        icon?.let { Icon(it, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)) }
        Text(text, style = MaterialTheme.typography.labelLarge)
    }
}
