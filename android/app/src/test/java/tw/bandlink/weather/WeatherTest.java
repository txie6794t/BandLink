package tw.bandlink.weather;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.json.JSONObject;
import org.junit.Test;

import java.util.List;

public class WeatherTest {
    @Test
    public void wmoCodesMapToXiaomiConditions() {
        assertEquals(WeatherCodes.CLEAR_SKY, WeatherCodes.toXiaomi(0));
        assertEquals(WeatherCodes.OVERCAST, WeatherCodes.toXiaomi(3));
        assertEquals(WeatherCodes.THUNDERSTORM, WeatherCodes.toXiaomi(95));
        assertEquals(WeatherCodes.HEAVY_SNOW, WeatherCodes.toXiaomi(75));
        assertTrue(WeatherCodes.label(61).length() > 0);
    }

    @Test
    public void beaufortScale() {
        assertEquals(0, WeatherCodes.beaufort(0.5));
        assertEquals(3, WeatherCodes.beaufort(15));
        assertEquals(12, WeatherCodes.beaufort(130));
    }

    @Test
    public void parsesGeocodingResults() throws Exception {
        final JSONObject json = new JSONObject("{\"results\":[{\"name\":\"Taipei\",\"latitude\":25.05,"
                + "\"longitude\":121.53,\"country\":\"Taiwan\",\"admin1\":\"Taipei City\"}]}");
        final List<OpenMeteo.Place> places = OpenMeteo.parsePlaces(json);
        assertEquals(1, places.size());
        assertEquals("Taipei", places.get(0).name);
        assertEquals("Taipei City・Taiwan", places.get(0).detail);
        assertEquals(121.53, places.get(0).lon, 1e-9);
        assertEquals(0, OpenMeteo.parsePlaces(new JSONObject("{}")).size());
    }

    @Test
    public void parsesForecast() throws Exception {
        final JSONObject json = new JSONObject("{"
                + "\"current\":{\"temperature_2m\":23.6,\"relative_humidity_2m\":70,\"weather_code\":2,"
                + "\"wind_speed_10m\":12.0,\"wind_direction_10m\":90,\"surface_pressure\":1012.5,\"uv_index\":3.1},"
                + "\"daily\":{\"weather_code\":[2,61],\"temperature_2m_max\":[26.4,22],\"temperature_2m_min\":[18.5,17],"
                + "\"sunrise\":[1764800000,1764886400],\"sunset\":[1764840000,1764926400]},"
                + "\"hourly\":{\"time\":[1764810000,1764813600],\"temperature_2m\":[22,21.4],\"weather_code\":[1,3],"
                + "\"wind_speed_10m\":[10,11],\"wind_direction_10m\":[80,85]}}");
        final WeatherData d = OpenMeteo.parseForecast(json);
        assertEquals(24, d.current.temperature);
        assertEquals(2, d.current.wmoCode);
        assertEquals(2, d.days.size());
        assertEquals(26, d.days.get(0).max);
        assertEquals(19, d.days.get(0).min);
        assertEquals(1764800000L, d.days.get(0).sunrise);
        assertEquals(2, d.hours.size());
        assertEquals(21, d.hours.get(1).temperature);
    }
}
