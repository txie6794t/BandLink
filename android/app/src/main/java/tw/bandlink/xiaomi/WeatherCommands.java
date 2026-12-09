// Ported from Gadgetbridge (AGPL-3.0):
//   app/src/main/java/nodomain/freeyourgadget/gadgetbridge/service/devices/xiaomi/services/XiaomiWeatherService.java
// Upstream commit e5507037086e5dd7388a47f731f8ed80f03a1823 (2026-11-29).
// Changes: builds commands from our WeatherData (Open-Meteo, °C) instead of GB's WeatherSpec
// (Kelvin); one location only.
// Upstream copyright:
//   Copyright (C) 2023-2024 Andreas Shimokawa, José Rebelo, opcode
//   Part of Gadgetbridge, licensed under the GNU AGPL v3 or later (see LICENSE).
package tw.bandlink.xiaomi;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

import tw.bandlink.proto.xiaomi.ForecastEntries;
import tw.bandlink.proto.xiaomi.ForecastEntry;
import tw.bandlink.proto.xiaomi.Weather;
import tw.bandlink.proto.xiaomi.WeatherCurrent;
import tw.bandlink.proto.xiaomi.WeatherForecast;
import tw.bandlink.proto.xiaomi.WeatherLocation;
import tw.bandlink.proto.xiaomi.WeatherLocations;
import tw.bandlink.proto.xiaomi.WeatherMetadata;
import tw.bandlink.proto.xiaomi.WeatherPrefs;
import tw.bandlink.proto.xiaomi.WeatherRange;
import tw.bandlink.proto.xiaomi.WeatherSunriseSunset;
import tw.bandlink.proto.xiaomi.WeatherUnitValue;
import tw.bandlink.proto.xiaomi.WeatherWarnings;
import tw.bandlink.proto.xiaomi.XiaomiProto;
import tw.bandlink.weather.WeatherCodes;
import tw.bandlink.weather.WeatherData;

/** Weather service (type 10) commands. */
public final class WeatherCommands {
    public static final int TYPE = 10;
    public static final int CMD_SET_CURRENT = 0;
    public static final int CMD_DAILY_FORECAST = 1;
    public static final int CMD_HOURLY_FORECAST = 2;
    /** Sent by the band when it wants fresh weather (seen right after connecting). */
    public static final int CMD_BAND_REQUESTS_WEATHER = 3;
    public static final int CMD_GET_LOCATIONS = 5;
    public static final int CMD_SET_LOCATIONS = 6;
    public static final int CMD_ADD_LOCATION = 7;
    public static final int CMD_SET_PREFS = 10;

    private static final String CELSIUS = "℃";
    private static final int MAX_DAYS = 7;   // today + 6, as in GB
    private static final int MAX_HOURS = 23;

    private WeatherCommands() {
    }

    /** All commands to push one location's weather, in send order. */
    public static List<XiaomiProto.Command> pushAll(final WeatherData data, final TimeZone tz) {
        final List<XiaomiProto.Command> out = new ArrayList<>();
        out.add(setCelsius());
        out.add(addLocation(data.placeName));
        out.add(setLocations(data.placeName));
        out.add(current(data, tz));
        out.add(daily(data, tz));
        out.add(hourly(data, tz));
        return out;
    }

    public static XiaomiProto.Command setCelsius() {
        return cmd(CMD_SET_PREFS, Weather.newBuilder().setPrefs(WeatherPrefs.newBuilder().setTemperatureScale(1)));
    }

    public static XiaomiProto.Command addLocation(final String name) {
        return cmd(CMD_ADD_LOCATION, Weather.newBuilder().setLocation(location(name)));
    }

    public static XiaomiProto.Command setLocations(final String name) {
        return cmd(CMD_SET_LOCATIONS, Weather.newBuilder()
                .setLocations(WeatherLocations.newBuilder().addLocation(location(name))));
    }

    public static XiaomiProto.Command current(final WeatherData d, final TimeZone tz) {
        final WeatherData.Current c = d.current;
        return cmd(CMD_SET_CURRENT, Weather.newBuilder().setCurrent(WeatherCurrent.newBuilder()
                .setMetadata(metadata(d, tz))
                .setWeatherCondition(WeatherCodes.toXiaomi(c.wmoCode))
                .setTemperature(unit(c.temperature, CELSIUS))
                .setHumidity(unit(c.humidity, "%"))
                .setWind(unit(WeatherCodes.beaufort(c.windKmh), Integer.toString(c.windDirection)))
                .setUv(unit((int) Math.round(c.uvIndex), ""))
                .setAqi(unit(Math.max(0, c.aqi), aqiLevel(c.aqi)))
                .setWarning(WeatherWarnings.newBuilder())
                .setPressure((float) (c.pressureHpa * 100f))));
    }

    public static XiaomiProto.Command daily(final WeatherData d, final TimeZone tz) {
        final ForecastEntries.Builder entries = ForecastEntries.newBuilder();
        final int n = Math.min(MAX_DAYS, d.days.size());
        for (int i = 0; i < n; i++) {
            final WeatherData.Day day = d.days.get(i);
            final int cond = WeatherCodes.toXiaomi(day.wmoCode);
            entries.addEntry(ForecastEntry.newBuilder()
                    .setAqi(unit(i == 0 ? Math.max(0, d.current.aqi) : 0, i == 0 ? aqiLevel(d.current.aqi) : "Unknown"))
                    .setConditionRange(WeatherRange.newBuilder().setFrom(cond).setTo(cond))
                    // GB sends from = max, to = min
                    .setTemperatureRange(WeatherRange.newBuilder().setFrom(day.max).setTo(day.min))
                    .setTemperatureSymbol(CELSIUS)
                    .setSunriseSunset(WeatherSunriseSunset.newBuilder()
                            .setSunrise(day.sunrise != 0 ? iso(day.sunrise, tz) : "")
                            .setSunset(day.sunset != 0 ? iso(day.sunset, tz) : "")));
        }
        return cmd(CMD_DAILY_FORECAST, Weather.newBuilder().setForecast(WeatherForecast.newBuilder()
                .setMetadata(metadata(d, tz))
                .setEntries(entries)));
    }

    public static XiaomiProto.Command hourly(final WeatherData d, final TimeZone tz) {
        final ForecastEntries.Builder entries = ForecastEntries.newBuilder();
        final int n = Math.min(MAX_HOURS, d.hours.size());
        for (int i = 0; i < n; i++) {
            final WeatherData.Hour h = d.hours.get(i);
            entries.addEntry(ForecastEntry.newBuilder()
                    .setAqi(unit(0, "Unknown"))
                    .setTemperatureRange(WeatherRange.newBuilder().setFrom(0).setTo(h.temperature))
                    .setConditionRange(WeatherRange.newBuilder().setFrom(0).setTo(WeatherCodes.toXiaomi(h.wmoCode)))
                    .setTemperatureSymbol(CELSIUS)
                    .setWind(unit(WeatherCodes.beaufort(h.windKmh), Integer.toString(h.windDirection))));
        }
        return cmd(CMD_HOURLY_FORECAST, Weather.newBuilder().setForecast(WeatherForecast.newBuilder()
                .setMetadata(metadata(d, tz))
                .setEntries(entries)));
    }

    // ---- helpers ----

    /** Same key scheme as GB, so the band sees a stable id for the same name. */
    static String locationKey(final String name) {
        return String.format(Locale.ROOT, "accu:%d", Math.abs(name.hashCode()) % 1000000);
    }

    private static WeatherLocation location(final String name) {
        return WeatherLocation.newBuilder().setCode(locationKey(name)).setName(name).build();
    }

    private static WeatherMetadata metadata(final WeatherData d, final TimeZone tz) {
        return WeatherMetadata.newBuilder()
                .setPublicationTimestamp(iso(d.fetchedAt, tz))
                .setCityName("")
                .setLocationName(d.placeName)
                .setLocationKey(locationKey(d.placeName))
                .setIsCurrentLocation(true)
                .build();
    }

    private static WeatherUnitValue unit(final int value, final String unit) {
        return WeatherUnitValue.newBuilder().setValue(value).setUnit(unit).build();
    }

    /** ISO-8601 with a colon in the offset, e.g. 2026-12-04T11:00:00+08:00. */
    static String iso(final long unixSeconds, final TimeZone tz) {
        final SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX", Locale.US);
        f.setTimeZone(tz);
        return f.format(new Date(unixSeconds * 1000L));
    }

    private static String aqiLevel(final int usAqi) {
        if (usAqi < 0) {
            return "Unknown";
        } else if (usAqi <= 50) {
            return "Good";
        } else if (usAqi <= 100) {
            return "Moderate";
        } else if (usAqi <= 150) {
            return "Unhealthy for Sensitive Groups";
        } else if (usAqi <= 200) {
            return "Unhealthy";
        }
        return "Very Unhealthy";
    }

    private static XiaomiProto.Command cmd(final int subtype, final Weather.Builder weather) {
        return XiaomiProto.Command.newBuilder()
                .setType(TYPE)
                .setSubtype(subtype)
                .setWeather(weather)
                .build();
    }
}
