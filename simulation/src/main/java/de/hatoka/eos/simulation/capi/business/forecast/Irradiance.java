package de.hatoka.eos.simulation.capi.business.forecast;

/**
 * Solar radiation on a horizontal surface together with the position of the sun.
 *
 * @param direct direct radiation on a horizontal surface in W/m²
 * @param diffuse diffuse radiation on a horizontal surface in W/m²
 * @param sunZenith angle between sun and vertical in degrees (90 = horizon)
 * @param sunAzimuth direction of the sun in degrees (0 = south, negative = east, positive = west)
 * @param temperature air temperature in °C, NaN if unknown
 */
public record Irradiance(double direct, double diffuse, double sunZenith, double sunAzimuth, double temperature)
{
    public static final Irradiance NONE = new Irradiance(0, 0, 90, 0);
    private static final double GROUND_REFLECTION = 0.2;
    // near the horizon the conversion of horizontal direct radiation is unstable, only diffuse light is counted
    private static final double MAX_ZENITH_FOR_DIRECT = 87;

    /**
     * Radiation without known air temperature ({@link #temperature()} is NaN).
     */
    public Irradiance(double direct, double diffuse, double sunZenith, double sunAzimuth)
    {
        this(direct, diffuse, sunZenith, sunAzimuth, Double.NaN);
    }

    public boolean hasTemperature()
    {
        return !Double.isNaN(temperature);
    }

    /**
     * Calculates the radiation on a tilted surface (isotropic sky).
     * @param tilt tilt of the surface in degrees (0 = horizontal)
     * @param azimuth direction of the surface in degrees (0 = south, negative = east, positive = west)
     * @return radiation on the surface in W/m²
     */
    public double onPlane(double tilt, double azimuth)
    {
        double tiltRad = Math.toRadians(tilt);
        double sky = diffuse * (1 + Math.cos(tiltRad)) / 2;
        double ground = (direct + diffuse) * GROUND_REFLECTION * (1 - Math.cos(tiltRad)) / 2;
        if (sunZenith > MAX_ZENITH_FOR_DIRECT || direct <= 0)
        {
            return sky + ground;
        }
        double zenithRad = Math.toRadians(sunZenith);
        double cosIncidence = Math.cos(zenithRad) * Math.cos(tiltRad)
                        + Math.sin(zenithRad) * Math.sin(tiltRad) * Math.cos(Math.toRadians(sunAzimuth - azimuth));
        double beam = direct * Math.max(cosIncidence, 0) / Math.cos(zenithRad);
        return beam + sky + ground;
    }
}
