package de.aletschnavi.app

import de.aletschnavi.app.data.OpeningHours
import de.aletschnavi.app.data.OpeningHours.State.Closed
import de.aletschnavi.app.data.OpeningHours.State.Open
import de.aletschnavi.app.data.OpeningHours.State.Unknown
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Opening hours as OpenStreetMap writes them for the restaurants of the Aletsch Arena. Days: 1 Monday … 7 Sunday. */
class OpeningHoursTest {
    private fun at(hours: String, dow: Int, time: String, month: Int = 12): OpeningHours.State {
        val (h, m) = time.split(":").map { it.toInt() }
        return OpeningHours.parse(hours)!!.at(dow, month, h * 60 + m)
    }

    @Test fun everyDay() {
        val h = "Mo-Su 10:30-17:30"
        assertEquals(Closed(630), at(h, 1, "10:00"))
        assertEquals(Open(1050), at(h, 3, "11:00"))
        assertEquals(Closed(null), at(h, 7, "18:00"))
    }

    @Test fun laterRulesReplaceEarlierOnes() {
        val h = "Mo-Sa 10:00-22:30; Su 10:00-17:00"
        assertEquals(Open(1350), at(h, 6, "18:00"))
        assertEquals(Closed(null), at(h, 7, "18:00"))
        assertEquals(Open(1020), at(h, 7, "12:00"))
    }

    @Test fun daysOff() {
        assertEquals(Closed(null), at("Mo,We-Th,Sa-Su 09:00-18:00", 2, "12:00"))
        assertEquals(Open(1080), at("Mo,We-Th,Sa-Su 09:00-18:00", 4, "12:00"))
        assertEquals(Closed(null), at("Mo off;Tu-Su 08:30-17:00", 1, "10:00"))
        assertEquals(Open(1020), at("Mo off;Tu-Su 08:30-17:00", 2, "10:00"))
    }

    @Test fun wrappingDays() {
        val h = "Tu-Sa 10:00-21:00; Su-Mo 10:00-16:00"
        assertEquals(Open(960), at(h, 1, "15:00"))
        assertEquals(Closed(null), at(h, 1, "17:00"))
        assertEquals(Open(1260), at(h, 3, "17:00"))
    }

    @Test fun season() {
        assertEquals(Open(975), at("Dec-Apr 10:00-16:15", 1, "12:00", month = 12))
        assertEquals(Open(975), at("Dec-Apr 10:00-16:15", 1, "12:00", month = 3))
        assertEquals(Closed(null), at("Dec-Apr 10:00-16:15", 1, "12:00", month = 7))
    }

    @Test fun twoSpansADay() {
        val h = "Mo-Fr 07:30-11:30,14:00-22:00"
        assertEquals(Closed(840), at(h, 1, "12:00"))
        assertEquals(Open(1320), at(h, 1, "15:00"))
        assertEquals(Closed(null), at(h, 6, "15:00"))
    }

    @Test fun pastMidnight() {
        assertEquals(Open(1440), at("14:00-24:00", 2, "23:00"))
        assertEquals(Closed(840), at("14:00-24:00", 2, "13:00"))
        val bar = "Fr,Sa 21:00-02:00"
        assertEquals(Open(1560), at(bar, 5, "22:00"))
        assertEquals(Open(120), at(bar, 6, "01:00"))    // Friday night
        assertEquals(Open(120), at(bar, 7, "01:00"))    // Saturday night
        assertEquals(Closed(null), at(bar, 1, "01:00"))
        assertEquals(Closed(1260), at(bar, 6, "03:00"))
        assertEquals(Open(60), at("Mo-Su 15:00-01:00", 2, "00:30"))
    }

    @Test fun holidaysAndDaysWithoutTimes() {
        val h = "Mo-Sa 07:30-18:30; PH,Su 09:00-18:30"
        assertEquals(Closed(540), at(h, 7, "08:00"))
        assertEquals(Open(1110), at(h, 7, "10:00"))
        assertEquals(Unknown, at("Th-Mo", 5, "12:00"))
        assertEquals(Closed(null), at("Th-Mo", 3, "12:00"))
        assertEquals(Open(1440), at("24/7", 3, "03:00"))
    }

    @Test fun whatItCannotReadIsNotGuessed() {
        assertNull(OpeningHours.parse("sunrise-sunset"))
        assertNull(OpeningHours.parse("Mo-Fr 10:00-12:00 \"nach Vereinbarung\""))
        assertNull(OpeningHours.parse("week 1-53 Mo 10:00-12:00"))
    }
}
