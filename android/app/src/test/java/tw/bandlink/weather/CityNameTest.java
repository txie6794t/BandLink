package tw.bandlink.weather;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

public class CityNameTest {
    @Test
    public void taiwanUsesCityOrCounty() {
        assertEquals("台北", CityName.pick("TW", "臺北市", null, "中正區"));
        assertEquals("雲林", CityName.pick("TW", "雲林縣", null, "斗六市"));
        assertEquals("新北", CityName.pick("TW", "新北市", null, "板橋區"));
        // old style address: province first
        assertEquals("雲林", CityName.pick("TW", "臺灣省", "雲林縣", "斗六市"));
    }

    @Test
    public void japanAndKoreaUsePrefectureOrMetropolis() {
        assertEquals("大阪", CityName.pick("JP", "大阪府", null, "大阪市"));
        assertEquals("東京", CityName.pick("JP", "東京都", null, "新宿區"));
        assertEquals("北海道", CityName.pick("JP", "北海道", null, "札幌市"));
        assertEquals("釜山", CityName.pick("KR", "釜山廣域市", null, "海雲台區"));
        assertEquals("首爾", CityName.pick("KR", "首爾特別市", null, null));
    }

    @Test
    public void elsewhereUsesLocality() {
        assertEquals("深圳", CityName.pick("CN", "廣東省", null, "深圳市"));
        assertEquals("San Francisco", CityName.pick("US", "California", null, "San Francisco"));
        assertEquals("", CityName.pick(null, null, null, null));
    }

    @Test
    public void savedPlacesRoundTrip() {
        final List<SavedPlace> list = new ArrayList<>();
        list.add(new SavedPlace("台北", 25.05, 121.53));
        list.add(new SavedPlace("大阪", 34.69, 135.50));
        final List<SavedPlace> back = SavedPlace.fromJson(SavedPlace.toJson(list));
        assertEquals(2, back.size());
        assertEquals("大阪", back.get(1).name);
        assertEquals(list.get(0).key(), back.get(0).key());
    }
}
