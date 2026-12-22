package de.hatoka.eos.simulation.internal.business.forecast;

import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;

public class SunPositionTest
{
    private static final double LATITUDE = 51.03;
    private static final double LONGITUDE = 11.52;

    @Test
    void testNoonInWinterAndSummer()
    {
        // solar noon at 11.5° east is about 11:14 UTC
        SunPosition winter = SunPosition.of(LATITUDE, LONGITUDE, Instant.parse("2026-12-21T11:14:00Z"));
        assertEquals(90 - 15.5, winter.zenith(), 1.0);
        assertEquals(0, winter.azimuth(), 3.0);
        SunPosition summer = SunPosition.of(LATITUDE, LONGITUDE, Instant.parse("2026-06-21T11:12:00Z"));
        assertEquals(90 - 62.4, summer.zenith(), 1.0);
    }

    @Test
    void testMorningSunIsInTheEast()
    {
        SunPosition morning = SunPosition.of(LATITUDE, LONGITUDE, Instant.parse("2026-06-21T05:00:00Z"));
        assertEquals(-90, morning.azimuth(), 25.0);
    }
}
