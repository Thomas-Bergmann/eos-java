package de.hatoka.eos.forecast.openmeteo;

import de.hatoka.eos.persistence.capi.weather.WeatherModelValues;
import de.hatoka.eos.persistence.capi.weather.WeatherStation;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

public class OpenMeteoModelImporterTest
{
    private static final String RESPONSE = """
                    {"hourly": {
                      "time": ["2026-12-21T10:00", "2026-12-21T11:00", "2026-12-21T12:00"],
                      "sunshine_duration": [3600.0, 1800.0, null],
                      "shortwave_radiation": [136.0, 184.0, null],
                      "cloud_cover_low": [49, 45, null]
                    }}
                    """;

    private final OpenMeteoModelImporter importer = new OpenMeteoModelImporter();

    @Test
    void testValuesAreStoredAtTheStartOfTheHourTheyDescribe() throws IOException
    {
        List<WeatherModelValues> values = importer.parse(RESPONSE, WeatherStation.APOLDA, "icon_d2", WeatherModelValues.KIND_FORECAST, "2026-12-21");
        // the hour without any value is skipped
        assertEquals(2, values.size());
        WeatherModelValues first = values.getFirst();
        assertEquals(Instant.parse("2026-12-21T09:00:00Z"), first.time());
        assertEquals(3600.0, first.values().get("sunshine_duration"));
        assertEquals(136.0, first.values().get("shortwave_radiation"));
        assertEquals(49.0, first.values().get("cloud_cover_low"));
        assertFalse(first.values().containsKey("visibility"));
        assertEquals("icon_d2", first.model());
        assertEquals("2026-12-21", first.issued());
    }

    @Test
    void testErrorOfOpenMeteoIsReported()
    {
        assertThrows(IOException.class, () -> importer.parse("{\"error\": true, \"reason\": \"unknown model\"}", WeatherStation.APOLDA, "x",
                        WeatherModelValues.KIND_HISTORY, ""));
    }
}
