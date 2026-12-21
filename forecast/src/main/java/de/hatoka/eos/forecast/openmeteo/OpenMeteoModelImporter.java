package de.hatoka.eos.forecast.openmeteo;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import de.hatoka.eos.persistence.capi.weather.WeatherModelDao;
import de.hatoka.eos.persistence.capi.weather.WeatherModelValues;
import de.hatoka.eos.persistence.capi.weather.WeatherStation;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Imports the raw hourly values of several weather models from OpenMeteo, to compare them with the measured production.
 * <ul>
 * <li>forecast: the next days, stored with the day of the import (issued)</li>
 * <li>history: former forecasts (historical forecast API), the latest run of each hour as continuous series</li>
 * </ul>
 * Sunshine duration and radiation of OpenMeteo describe the preceding hour, so all values are stored at the start of the
 * hour they describe; cloud cover and visibility are taken at the end of that hour.
 */
@Singleton
public class OpenMeteoModelImporter
{
    private static final Logger LOGGER = LoggerFactory.getLogger(OpenMeteoModelImporter.class);
    private static final String FORECAST_URL = "https://api.open-meteo.com/v1/forecast?latitude=%s&longitude=%s&hourly=%s&models=%s&forecast_days=3&timezone=UTC";
    private static final String HISTORY_URL = "https://historical-forecast-api.open-meteo.com/v1/forecast?latitude=%s&longitude=%s&hourly=%s&models=%s&start_date=%s&end_date=%s&timezone=UTC";
    static final List<String> FIELDS = List.of("sunshine_duration", "shortwave_radiation", "direct_radiation", "diffuse_radiation", "cloud_cover",
                    "cloud_cover_low", "cloud_cover_mid", "cloud_cover_high", "visibility", "temperature_2m");
    private static final ZoneId ZONE_OF_ISSUED = ZoneId.of("Europe/Berlin");
    // the free API allows 600 requests per minute
    private static final Duration PAUSE_BETWEEN_REQUESTS = Duration.ofMillis(200);

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Inject
    WeatherModelDao modelDao;

    @ConfigProperty(name = "eos.weather.models",
                    defaultValue = "best_match,icon_d2,icon_eu,icon_global,ecmwf_ifs025,gfs_seamless,meteofrance_seamless,ukmo_seamless,knmi_seamless,dmi_seamless,metno_seamless")
    List<String> models;

    /**
     * Imports the forecast of the next days of all models.
     */
    public void importForecast(WeatherStation station) throws IOException, InterruptedException
    {
        String issued = LocalDate.now(ZONE_OF_ISSUED).toString();
        for (String model : models)
        {
            URI uri = URI.create(FORECAST_URL.formatted(coordinate(station.getLatitude()), coordinate(station.getLongitude()), String.join(",", FIELDS), model));
            store(station, model, WeatherModelValues.KIND_FORECAST, issued, uri);
        }
    }

    /**
     * Imports the former forecasts of all models month by month.
     * @param from first day (inclusive)
     * @param to last day (exclusive)
     */
    public void importHistory(WeatherStation station, LocalDate from, LocalDate to) throws IOException, InterruptedException
    {
        for (String model : models)
        {
            for (LocalDate start = from; start.isBefore(to); start = start.plusMonths(1).withDayOfMonth(1))
            {
                LocalDate end = start.plusMonths(1).withDayOfMonth(1).isBefore(to) ? start.plusMonths(1).withDayOfMonth(1) : to;
                URI uri = URI.create(HISTORY_URL.formatted(coordinate(station.getLatitude()), coordinate(station.getLongitude()), String.join(",", FIELDS), model,
                                start, end.minusDays(1)));
                store(station, model, WeatherModelValues.KIND_HISTORY, "", uri);
            }
        }
    }

    private void store(WeatherStation station, String model, String kind, String issued, URI uri) throws IOException, InterruptedException
    {
        List<WeatherModelValues> values = parse(download(uri), station, model, kind, issued);
        modelDao.store(values);
        LOGGER.info("Imported {} hours of {} {} for {}", values.size(), kind, model, station);
        Thread.sleep(PAUSE_BETWEEN_REQUESTS);
    }

    private static String coordinate(double value)
    {
        return String.format(Locale.ROOT, "%.4f", value);
    }

    /**
     * @return values per hour, stored at the start of the hour they describe; hours without any value are skipped
     */
    List<WeatherModelValues> parse(String json, WeatherStation station, String model, String kind, String issued) throws IOException
    {
        JsonNode root = objectMapper.readTree(json);
        if (root.path("error").asBoolean(false))
        {
            throw new IOException("OpenMeteo rejected the request: " + root.path("reason").asText());
        }
        JsonNode hourly = root.path("hourly");
        JsonNode times = hourly.path("time");
        List<WeatherModelValues> result = new ArrayList<>();
        for (int i = 0; i < times.size(); i++)
        {
            Map<String, Double> values = new HashMap<>();
            for (String field : FIELDS)
            {
                JsonNode value = hourly.path(field).path(i);
                if (value.isNumber())
                {
                    values.put(field, value.asDouble());
                }
            }
            if (!values.isEmpty())
            {
                Instant endOfHour = LocalDateTime.parse(times.get(i).asText()).toInstant(ZoneOffset.UTC);
                result.add(new WeatherModelValues(station, model, kind, issued, endOfHour.minus(Duration.ofHours(1)), values));
            }
        }
        return result;
    }

    private String download(URI uri) throws IOException, InterruptedException
    {
        try (HttpClient httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(30)).build())
        {
            HttpRequest request = HttpRequest.newBuilder()
                                             .uri(uri)
                                             .timeout(Duration.ofSeconds(60))
                                             .header("User-Agent", "EOS-Weather-Model-Importer/1.0")
                                             .header("Accept", "application/json")
                                             .GET()
                                             .build();
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200)
            {
                throw new IOException("OpenMeteo request failed with status code " + response.statusCode());
            }
            return response.body();
        }
    }
}
