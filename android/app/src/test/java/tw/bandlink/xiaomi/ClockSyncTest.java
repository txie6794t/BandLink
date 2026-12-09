package tw.bandlink.xiaomi;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Calendar;
import java.util.GregorianCalendar;
import java.util.TimeZone;

import tw.bandlink.proto.xiaomi.XiaomiProto;
import tw.bandlink.proto.xiaomi.XiaomiSystem;

public class ClockSyncTest {
    private static Calendar at(final String zone, final int y, final int mo, final int d,
                               final int h, final int mi, final int s) {
        final Calendar c = new GregorianCalendar(TimeZone.getTimeZone(zone));
        c.clear();
        c.set(y, mo - 1, d, h, mi, s);
        c.set(Calendar.MILLISECOND, 250);
        return c;
    }

    @Test
    public void taipeiTimeIsEncodedAsLocalTimeWithPlus8Hours() throws Exception {
        final XiaomiProto.Command cmd = ClockSync.buildSetTime(at("Asia/Taipei", 2026, 12, 4, 23, 59, 58), true);
        assertEquals(2, cmd.getType());
        assertEquals(3, cmd.getSubtype());

        // Round-trip through bytes like the band would see it.
        final XiaomiSystem.Clock clock = XiaomiProto.Command.parseFrom(cmd.toByteArray()).getSystem().getClock();
        assertEquals(2026, clock.getDate().getYear());
        assertEquals(12, clock.getDate().getMonth());
        assertEquals(4, clock.getDate().getDay());
        assertEquals(23, clock.getTime().getHour());
        assertEquals(59, clock.getTime().getMinute());
        assertEquals(58, clock.getTime().getSecond());
        assertEquals(250, clock.getTime().getMillisecond());
        assertEquals(32, clock.getTimezone().getZoneOffset()); // +8h = 32 x 15 min
        assertEquals(0, clock.getTimezone().getDstOffset());
        assertEquals("Asia/Taipei", clock.getTimezone().getName());
        assertFalse(clock.getIsNot24Hour());
    }

    @Test
    public void negativeOffsetAndDstAndTwelveHour() {
        // New York in July: UTC-5 standard, +1h DST.
        final XiaomiSystem.Clock clock = ClockSync.buildSetTime(
                at("America/New_York", 2026, 7, 1, 8, 0, 0), false).getSystem().getClock();
        assertEquals(-20, clock.getTimezone().getZoneOffset());
        assertEquals(4, clock.getTimezone().getDstOffset());
        assertTrue(clock.getIsNot24Hour());
    }

    @Test
    public void quarterHourZone() {
        // Nepal is UTC+5:45.
        final XiaomiSystem.Clock clock = ClockSync.buildSetTime(
                at("Asia/Kathmandu", 2026, 1, 1, 0, 0, 0), true).getSystem().getClock();
        assertEquals(23, clock.getTimezone().getZoneOffset());
    }
}
