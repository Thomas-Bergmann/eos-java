package de.hatoka.eos.persistence.capi.weather;

import java.time.Instant;
import java.util.Map;

/**
 * Raw values of a weather model for one interval, e.g. sunshine duration, radiation and cloud cover.
 *
 * @param station location of the forecast
 * @param model weather model, e.g. icon_d2 or ecmwf_ifs025
 * @param kind {@link #KIND_FORECAST} or {@link #KIND_HISTORY}
 * @param issued day the forecast was made (yyyy-MM-dd), empty for history
 * @param time start of the interval the values describe
 * @param values value per field name (Open-Meteo naming, e.g. sunshine_duration in s, shortwave_radiation in W/m², cloud_cover_low in %)
 */
public record WeatherModelValues(WeatherStation station, String model, String kind, String issued, Instant time, Map<String, Double> values)
{
    /**
     * forecast of the day issued
     */
    public static final String KIND_FORECAST = "forecast";
    /**
     * former forecasts as continuous series (the latest run of each time)
     */
    public static final String KIND_HISTORY = "history";
}
