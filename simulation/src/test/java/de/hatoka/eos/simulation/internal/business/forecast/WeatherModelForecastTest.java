package de.hatoka.eos.simulation.internal.business.forecast;

import de.hatoka.eos.persistence.capi.weather.WeatherModelValues;
import de.hatoka.eos.persistence.capi.weather.WeatherStation;
import de.hatoka.eos.simulation.capi.business.forecast.Irradiance;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class WeatherModelForecastTest
{
    private static final Instant HOUR = Instant.parse("2026-12-22T11:00:00Z");

    private static WeatherModelValues values(String kind, String issued, double direct, double diffuse)
    {
        return new WeatherModelValues(WeatherStation.APOLDA, "icon_d2", kind, issued, HOUR, Map.of(WeatherModelForecast.FIELD_DIRECT, direct,
                        WeatherModelForecast.FIELD_DIFFUSE, diffuse, WeatherModelForecast.FIELD_RADIATION, direct + diffuse));
    }

    @Test
    void testLatestForecastWinsForAllQuartersOfTheHour()
    {
        WeatherModelForecast forecast = new WeatherModelForecast(List.of(
                        values(WeatherModelValues.KIND_FORECAST, "2026-12-21", 200.0, 100.0),
                        values(WeatherModelValues.KIND_HISTORY, "", 10.0, 10.0),
                        values(WeatherModelValues.KIND_FORECAST, "2026-12-20", 400.0, 100.0)), 51.03, 11.52);
        ZonedDateTime quarter = ZonedDateTime.ofInstant(HOUR.plusSeconds(1800), ZoneId.of("UTC"));
        Irradiance irradiance = forecast.getIrradiance(quarter).orElseThrow();
        assertEquals(200.0, irradiance.direct());
        assertEquals(100.0, irradiance.diffuse());
        // 12:30 local time in December: low sun in the south
        assertTrue(irradiance.sunZenith() > 70 && irradiance.sunZenith() < 80, "zenith " + irradiance.sunZenith());
        assertEquals(0.3, forecast.getSunProbability(quarter).value(), 0.0001);
    }

    @Test
    void testNoValuesWithoutData()
    {
        WeatherModelForecast forecast = new WeatherModelForecast(List.of(), 51.03, 11.52);
        assertTrue(forecast.isEmpty());
        assertTrue(forecast.getIrradiance(ZonedDateTime.ofInstant(HOUR, ZoneId.of("UTC"))).isEmpty());
        assertEquals(0.0, forecast.getSunProbability(ZonedDateTime.ofInstant(HOUR, ZoneId.of("UTC"))).value());
    }
}
