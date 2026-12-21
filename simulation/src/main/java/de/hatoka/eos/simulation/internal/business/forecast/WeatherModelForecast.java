package de.hatoka.eos.simulation.internal.business.forecast;

import de.hatoka.eos.persistence.capi.weather.WeatherModelValues;
import de.hatoka.eos.simulation.capi.business.forecast.Irradiance;
import de.hatoka.eos.simulation.capi.business.forecast.WeatherForecast;
import de.hatoka.eos.units.capi.Percentage;

import java.time.Duration;
import java.time.Instant;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Radiation of a weather model (hourly values, stored at the start of the hour) at a location.
 */
public class WeatherModelForecast implements WeatherForecast
{
    public static final String FIELD_RADIATION = "shortwave_radiation";
    public static final String FIELD_DIRECT = "direct_radiation";
    public static final String FIELD_DIFFUSE = "diffuse_radiation";
    public static final String FIELD_TEMPERATURE = "temperature_2m";
    // the sun position is taken in the middle of a 15min step
    private static final Duration HALF_STEP = Duration.ofSeconds(450);
    private static final double STANDARD_IRRADIANCE = 1000.0;

    private final Map<Instant, Map<String, Double>> valuesPerHour = new HashMap<>();
    private final double latitude;
    private final double longitude;

    /**
     * @param values values of one model and station; per hour the latest forecast wins, history is used if there is no forecast
     * @param latitude latitude of the location
     * @param longitude longitude of the location
     */
    public WeatherModelForecast(List<WeatherModelValues> values, double latitude, double longitude)
    {
        this.latitude = latitude;
        this.longitude = longitude;
        values.stream()
              .sorted(Comparator.comparing(WeatherModelForecast::priority))
              .forEach(v -> valuesPerHour.put(v.time(), v.values()));
    }

    // history first, then forecasts by day of issue, so the latest forecast overwrites the others
    private static String priority(WeatherModelValues values)
    {
        return WeatherModelValues.KIND_HISTORY.equals(values.kind()) ? "0" : "1" + values.issued();
    }

    public boolean isEmpty()
    {
        return valuesPerHour.isEmpty();
    }

    private Map<String, Double> getValues(ZonedDateTime time)
    {
        return valuesPerHour.getOrDefault(time.toInstant().truncatedTo(ChronoUnit.HOURS), Map.of());
    }

    /**
     * @return global radiation on a horizontal surface relative to 1000 W/m²
     */
    @Override
    public Percentage getSunProbability(ZonedDateTime time)
    {
        double radiation = getValues(time).getOrDefault(FIELD_RADIATION, 0.0);
        return new Percentage(Math.max(0.0, Math.min(1.0, radiation / STANDARD_IRRADIANCE)));
    }

    @Override
    public Optional<Irradiance> getIrradiance(ZonedDateTime time)
    {
        Map<String, Double> values = getValues(time);
        Double direct = values.get(FIELD_DIRECT);
        Double diffuse = values.get(FIELD_DIFFUSE);
        if (direct == null || diffuse == null)
        {
            return Optional.empty();
        }
        SunPosition sun = SunPosition.of(latitude, longitude, time.toInstant().plus(HALF_STEP));
        return Optional.of(new Irradiance(direct, diffuse, sun.zenith(), sun.azimuth(), values.getOrDefault(FIELD_TEMPERATURE, Double.NaN)));
    }
}
