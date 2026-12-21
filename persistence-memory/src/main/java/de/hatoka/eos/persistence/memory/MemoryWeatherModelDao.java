package de.hatoka.eos.persistence.memory;

import de.hatoka.eos.persistence.capi.weather.WeatherModelDao;
import de.hatoka.eos.persistence.capi.weather.WeatherModelValues;
import de.hatoka.eos.persistence.capi.weather.WeatherStation;
import jakarta.inject.Singleton;

import java.time.Instant;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * In-memory implementation for WeatherModelDao
 */
@Singleton
public class MemoryWeatherModelDao implements WeatherModelDao
{
    private record Key(WeatherStation station, String model, String kind, String issued, Instant time)
    {
    }

    private static final Map<Key, WeatherModelValues> STORAGE = new ConcurrentHashMap<>();

    @Override
    public void store(Collection<WeatherModelValues> values)
    {
        values.forEach(v -> STORAGE.put(new Key(v.station(), v.model(), v.kind(), v.issued(), v.time()), v));
    }

    @Override
    public List<WeatherModelValues> get(WeatherStation station, String model, Instant from, Instant to)
    {
        return STORAGE.values().stream()
                      .filter(v -> v.station() == station && v.model().equals(model))
                      .filter(v -> !v.time().isBefore(from) && v.time().isBefore(to))
                      .sorted(Comparator.comparing(WeatherModelValues::time))
                      .toList();
    }

    /**
     * Clear all data (useful for testing)
     */
    public void clear()
    {
        STORAGE.clear();
    }
}
