package de.hatoka.eos.service;

import de.hatoka.eos.persistence.capi.weather.WeatherStation;
import de.hatoka.eos.simulation.capi.business.config.DeviceConfig;
import de.hatoka.eos.simulation.capi.business.device.DeviceType;
import de.hatoka.eos.simulation.capi.business.forecast.Irradiance;
import de.hatoka.eos.simulation.internal.business.forecast.SunPosition;
import de.hatoka.eos.units.capi.Power;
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

    @Test
    void testEfficiencyOfConfiguredPanelGroups()
    {
        DeviceConfig steep = panels(11, 45.0, 22.5);
        DeviceConfig flat = panels(2, 35.0, 22.5);
        List<PanelCalibration.Hour> hours = new ArrayList<>();
        Instant time = Instant.parse("2025-06-01T04:00:00Z");
        for (int i = 0; i < 16; i++, time = time.plus(Duration.ofHours(1)))
        {
            SunPosition sun = SunPosition.of(WeatherStation.APOLDA.getLatitude(), WeatherStation.APOLDA.getLongitude(), time.plusSeconds(1800));
            Irradiance irradiance = new Irradiance(500, 100, sun.zenith(), sun.azimuth());
            double nominal = 11 * 0.45 * irradiance.onPlane(45, 22.5) / 1000 + 2 * 0.45 * irradiance.onPlane(35, 22.5) / 1000;
            hours.add(new PanelCalibration.Hour(time, 0.9 * nominal, irradiance));
        }

        PanelCalibration.Fit fit = PanelCalibration.fitEfficiency(hours, List.of(steep, flat));

        assertEquals(0.9, fit.factor(), 0.0001);
        assertEquals(0.0, fit.rmse(), 0.0001);
    }

    @Test
    void testEfficiencyWithMaximumOutput()
    {
        DeviceConfig panel = panels(1, 45.0, 0.0);
        panel.setMaxOutput(Power.ofKw(0.38));
        List<PanelCalibration.Hour> hours = new ArrayList<>();
        Instant time = Instant.parse("2025-06-01T08:00:00Z");
        for (int i = 0; i < 8; i++, time = time.plus(Duration.ofHours(1)))
        {
            SunPosition sun = SunPosition.of(WeatherStation.APOLDA.getLatitude(), WeatherStation.APOLDA.getLongitude(), time.plusSeconds(1800));
            Irradiance irradiance = new Irradiance(150.0 * (i + 1), 80, sun.zenith(), sun.azimuth());
            hours.add(new PanelCalibration.Hour(time, Math.min(0.38, 0.45 * 0.95 * irradiance.onPlane(45, 0) / 1000.0), irradiance));
        }

        PanelCalibration.Fit fit = PanelCalibration.fitEfficiency(hours, List.of(panel));

        assertEquals(0.95, fit.factor(), 0.0001);
        assertEquals(0.0, fit.rmse(), 0.0001);
    }

    private static DeviceConfig panels(int count, double tilt, double azimuth)
    {
        DeviceConfig config = new DeviceConfig();
        config.setType(DeviceType.SOLAR_PANEL);
        config.setProduction(Power.ofKw(0.45));
        config.setCount(count);
        config.setTilt(tilt);
        config.setAzimuth(azimuth);
        return config;
    }
}
