package de.hatoka.eos.persistence.capi.weather;

import java.time.Instant;
import java.util.Collection;
import java.util.List;

/**
 * Storage of raw weather model values to compare models with the measured production.
 */
public interface WeatherModelDao
{
    /**
     * Creates or updates the values (same station, model, kind, issued and time are replaced).
     */
    void store(Collection<WeatherModelValues> values);

    /**
     * @return stored values of a station and model in the period [from, to)
     */
    List<WeatherModelValues> get(WeatherStation station, String model, Instant from, Instant to);
}
