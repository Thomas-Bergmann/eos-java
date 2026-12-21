package de.hatoka.eos.service;

import de.hatoka.eos.persistence.capi.weather.WeatherStation;
import de.hatoka.eos.simulation.capi.business.forecast.Irradiance;
import de.hatoka.eos.simulation.internal.business.forecast.SunPosition;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

public class PanelCalibrationTest
{
    @Test
    void testFitFindsTheOrientationOfTheMeasuredProduction()
    {
        // production of panels with tilt 40, azimuth -15 (south-east) and 4 kW at 1000 W/m², over a year with clear and cloudy hours
        List<PanelCalibration.Hour> hours = new ArrayList<>();
        Instant time = Instant.parse("2025-01-01T06:00:00Z");
        for (int i = 0; i < 365 * 24; i++, time = time.plus(Duration.ofHours(1)))
        {
            SunPosition sun = SunPosition.of(WeatherStation.APOLDA.getLatitude(), WeatherStation.APOLDA.getLongitude(), time.plusSeconds(1800));
            if (sun.zenith() >= 85)
            {
                continue;
            }
            boolean cloudy = i % 3 == 0;
            double elevation = Math.cos(Math.toRadians(sun.zenith()));
            Irradiance irradiance = new Irradiance(cloudy ? 0 : 800 * elevation, cloudy ? 150 * elevation : 100 * elevation, sun.zenith(), sun.azimuth());
            hours.add(new PanelCalibration.Hour(time, 4.0 * irradiance.onPlane(40, -15) / 1000.0, irradiance));
        }

        PanelCalibration.Fit best = PanelCalibration.fit(hours).getFirst();

        assertEquals(40, best.tilt());
        assertEquals(-15, best.azimuth());
        assertEquals(4.0, best.factor(), 0.001);
        assertEquals(0.0, best.rmse(), 0.001);
    }

    @Test
    void testFitNeedsHours()
    {
        assertThrows(IllegalArgumentException.class, () -> PanelCalibration.fit(List.of()));
    }
}
