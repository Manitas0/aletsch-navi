package de.aletschnavi.app.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalSize
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import de.aletschnavi.app.MainActivity
import de.aletschnavi.app.data.Snapshot
import de.aletschnavi.app.data.StatusRepository
import de.aletschnavi.app.data.standOf
import de.aletschnavi.app.nav.Network
import de.aletschnavi.app.ui.AppViewModel

/**
 * The home screen widget: the sledging run Fiescheralp – Lax, and how many lifts and slopes are open now.
 * Three layouts by size, from 2 x 1 cells up. A tap opens the app.
 */
class StatusWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Responsive(setOf(SMALL, MEDIUM, LARGE))

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val snap = StatusRepository(context).cached()
        val now = AppViewModel.minutesNow()
        provideContent { Content(snap, now) }
    }

    @Composable
    private fun Content(snap: Snapshot?, now: Int) {
        val size = LocalSize.current
        val s = snap?.status
        val open = s?.run == "open"
        val ski = now >= Network.RUN_HOURS.first && now < Network.RUN_HOURS.last
        val lifts = s?.lifts?.count { it.openAt(now, java.time.LocalDate.now(AppViewModel.ZURICH).dayOfWeek.value) } ?: 0
        val slopes = s?.slopes?.count { it.open } ?: 0
        val muted = MUTED
        val ink = INK
        val state = when (s?.run) { null -> "Noch kein Stand"; "open" -> "Offen"; "soon" -> "Bald offen"; else -> "Zu" }
        val stateColor = if (open) OPEN else ink
        val stateStyle = { fs: Int -> TextStyle(color = stateColor, fontSize = fs.sp, fontWeight = FontWeight.Bold) }
        val small = size.height < MEDIUM.height || size.width < MEDIUM.width
        Column(
            modifier = GlanceModifier.fillMaxSize().background(PAPER)
                .padding(horizontal = if (small) 10.dp else 14.dp, vertical = if (small) 8.dp else 12.dp)
                .clickable(actionStartActivity<MainActivity>()),
        ) {
            when {
                small -> {
                    Text("Schlittelpiste", style = TextStyle(color = muted, fontSize = 12.sp), maxLines = 1)
                    Text(state, style = stateStyle(22), maxLines = 1)
                    if (s != null) Text("$lifts ${if (lifts == 1) "Lift" else "Lifte"} offen", style = TextStyle(color = ink, fontSize = 12.sp), maxLines = 1)
                }
                size.height < LARGE.height -> {
                    Text(if (size.width >= 230.dp) "Schlittelpiste Fiescheralp–Lax" else "Schlittelpiste", style = TextStyle(color = muted, fontSize = 13.sp), maxLines = 1)
                    Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                        Text(state, GlanceModifier.defaultWeight(), style = stateStyle(28), maxLines = 1)
                        if (snap != null) Text(standOf(snap.fetchedAt).removePrefix("Stand "), style = TextStyle(color = muted, fontSize = 12.sp), maxLines = 1)
                    }
                    if (s != null) {
                        Text(
                            (if (size.width >= 230.dp) "Jetzt offen: " else "") + "$lifts Lifte · " + if (ski) "$slopes Pisten" else "Pisten zu",
                            style = TextStyle(color = ink, fontSize = 14.sp), maxLines = 1,
                        )
                    }
                }
                else -> {
                    Text(if (size.width >= 230.dp) "Schlittelpiste Fiescheralp–Lax" else "Schlittelpiste", style = TextStyle(color = muted, fontSize = 13.sp), maxLines = 1)
                    Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                        Text(state, GlanceModifier.defaultWeight(), style = stateStyle(32), maxLines = 1)
                        if (s != null) Text("${String.format(java.util.Locale.GERMANY, "%.0f", s.km)} km", style = TextStyle(color = muted, fontSize = 13.sp), maxLines = 1)
                    }
                    Spacer(GlanceModifier.height(6.dp))
                    if (s != null) {
                        Text("$lifts von ${s.lifts.size} Liften offen", style = TextStyle(color = ink, fontSize = 14.sp), maxLines = 1)
                        Text(if (ski) "$slopes von ${s.slopes.size} Pisten offen" else "Pisten 9–17 Uhr", style = TextStyle(color = ink, fontSize = 14.sp), maxLines = 1)
                        Text(standOf(snap.fetchedAt), style = TextStyle(color = muted, fontSize = 12.sp), maxLines = 1)
                    }
                }
            }
        }
    }

    companion object {
        /** The colours of the app, not of the wallpaper: white paper and black type, in the dark the other way round. */
        private val PAPER = ColorProvider(day = Color.White, night = Color.Black)
        private val INK = ColorProvider(day = Color.Black, night = Color.White)
        private val MUTED = ColorProvider(day = Color(0xFF5A646E), night = Color(0xFFA3ACB4))
        private val OPEN = ColorProvider(day = Color(0xFF00804A), night = Color(0xFF4CC38A))

        val SMALL = DpSize(110.dp, 80.dp)
        val MEDIUM = DpSize(180.dp, 100.dp)
        val LARGE = DpSize(180.dp, 150.dp)
    }
}

class StatusWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = StatusWidget()
}
