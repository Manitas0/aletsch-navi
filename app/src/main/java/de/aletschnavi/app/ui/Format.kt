package de.aletschnavi.app.ui

import de.aletschnavi.app.data.standOf
import de.aletschnavi.app.nav.Network
import java.time.Instant
import java.time.LocalDate

internal fun stampText(ui: Ui): String {
    val snap = ui.snapshot ?: return if (ui.loading) "Lade den Statusbericht" else "Noch kein Stand"
    return standOf(snap.fetchedAt)
}

/** The day of the report when it is not from today, like "17.12.". */
internal fun oldReport(ui: Ui): String? {
    val at = Instant.ofEpochMilli(ui.snapshot?.fetchedAt ?: return null).atZone(AppViewModel.ZURICH).toLocalDate()
    return if (at == LocalDate.now(AppViewModel.ZURICH)) null else "${at.dayOfMonth}.${at.monthValue}."
}

/** What to say above everything: a failed load, a report from another day. */
internal fun noticeOf(ui: Ui): String? {
    val old = oldReport(ui)?.let { day -> "Der Stand ist vom $day, heute kann anderes offen sein." }
    return listOfNotNull(ui.error, old).takeIf { it.isNotEmpty() }?.joinToString("\n")
}

internal fun skiNow(now: Int) = now >= Network.RUN_HOURS.first && now < Network.RUN_HOURS.last

internal fun span(d: Int) = if (d >= 60) "${d / 60} h" + (if (d % 60 > 0) " ${d % 60} Min" else "") else "$d Min"

internal fun km(v: Double) = String.format(java.util.Locale.GERMANY, if (v >= 10) "%.0f km" else "%.1f km", v)

/** Lift names come from the English page: its "(View Point)" in German. */
internal fun liftName(name: String) = name.replace("(View Point)", "(Aussichtspunkt)")
