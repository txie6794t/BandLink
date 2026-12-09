package tw.bandlink.xiaomi;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.List;
import java.util.TimeZone;

import tw.bandlink.proto.xiaomi.XiaomiProto;
import tw.bandlink.weather.WeatherData;

public class WeatherCommandsTest {
    @Test
    public void isoTimestampHasColonOffset() {
        assertEquals("2025-12-04T08:00:00+08:00", WeatherCommands.iso(1764806400L, TimeZone.getTimeZone("Asia/Taipei")));
        assertEquals("2025-12-04T00:00:00Z", WeatherCommands.iso(1764806400L, TimeZone.getTimeZone("UTC")));
    }

    @Test
    public void locationKeyIsStable() {
        assertEquals(WeatherCommands.locationKey("Taipei"), WeatherCommands.locationKey("Taipei"));
        assertTrue(WeatherCommands.locationKey("Taipei").startsWith("accu:"));
    }

    @Test
    public void pushAllBuildsSixCommands() {
        final WeatherData d = new WeatherData();
        d.placeName = "Taipei";
        d.fetchedAt = 1764806400L;
        d.current.temperature = 23;
        for (int i = 0; i < 10; i++) {
            final WeatherData.Day day = new WeatherData.Day();
            day.max = 25;
            day.min = 18;
            d.days.add(day);
        }
        for (int i = 0; i < 30; i++) {
            d.hours.add(new WeatherData.Hour());
        }
        final List<XiaomiProto.Command> cmds = WeatherCommands.pushAll(d, TimeZone.getTimeZone("Asia/Taipei"));
        assertEquals(6, cmds.size());
        for (final XiaomiProto.Command c : cmds) {
            assertEquals(WeatherCommands.TYPE, c.getType());
        }
        final XiaomiProto.Command daily = cmds.get(4);
        assertEquals(WeatherCommands.CMD_DAILY_FORECAST, daily.getSubtype());
        assertEquals(7, daily.getWeather().getForecast().getEntries().getEntryCount());
        final XiaomiProto.Command hourly = cmds.get(5);
        assertEquals(WeatherCommands.CMD_HOURLY_FORECAST, hourly.getSubtype());
        assertEquals(23, hourly.getWeather().getForecast().getEntries().getEntryCount());
    }
}
