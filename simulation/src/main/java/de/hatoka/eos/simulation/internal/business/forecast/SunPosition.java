package de.hatoka.eos.simulation.internal.business.forecast;

import java.time.Instant;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;

/**
 * Position of the sun (NOAA approximation, accurate to about one degree).
 *
 * @param zenith angle between sun and vertical in degrees
 * @param azimuth direction of the sun in degrees (0 = south, negative = east, positive = west)
 */
public record SunPosition(double zenith, double azimuth)
{
    public static SunPosition of(double latitude, double longitude, Instant instant)
    {
        ZonedDateTime time = instant.atZone(ZoneOffset.UTC);
        double hours = time.getHour() + time.getMinute() / 60.0 + time.getSecond() / 3600.0;
        double gamma = 2 * Math.PI / 365 * (time.getDayOfYear() - 1 + (hours - 12) / 24);
        double declination = 0.006918 - 0.399912 * Math.cos(gamma) + 0.070257 * Math.sin(gamma) - 0.006758 * Math.cos(2 * gamma)
                        + 0.000907 * Math.sin(2 * gamma) - 0.002697 * Math.cos(3 * gamma) + 0.00148 * Math.sin(3 * gamma);
        double equationOfTime = 229.18 * (0.000075 + 0.001868 * Math.cos(gamma) - 0.032077 * Math.sin(gamma)
                        - 0.014615 * Math.cos(2 * gamma) - 0.040849 * Math.sin(2 * gamma));
        double solarMinutes = hours * 60 + equationOfTime + 4 * longitude;
        double hourAngle = Math.toRadians(solarMinutes / 4 - 180);
        double lat = Math.toRadians(latitude);
        double cosZenith = Math.sin(lat) * Math.sin(declination) + Math.cos(lat) * Math.cos(declination) * Math.cos(hourAngle);
        double zenith = Math.acos(Math.max(-1, Math.min(1, cosZenith)));
        double azimuth = Math.atan2(Math.sin(hourAngle), Math.cos(hourAngle) * Math.sin(lat) - Math.tan(declination) * Math.cos(lat));
        return new SunPosition(Math.toDegrees(zenith), Math.toDegrees(azimuth));
    }
}
