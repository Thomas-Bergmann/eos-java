package de.hatoka.eos.persistence.influx.dao;

import com.influxdb.client.InfluxDBClient;
import com.influxdb.client.QueryApi;
import com.influxdb.client.WriteApiBlocking;
import com.influxdb.client.domain.WritePrecision;
import com.influxdb.client.write.Point;
import com.influxdb.query.FluxRecord;
import de.hatoka.eos.persistence.capi.weather.WeatherModelDao;
import de.hatoka.eos.persistence.capi.weather.WeatherModelValues;
import de.hatoka.eos.persistence.capi.weather.WeatherStation;
import de.hatoka.eos.persistence.influx.config.InfluxDBConfig;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;

import java.time.Instant;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * InfluxDB implementation for raw weather model values (measurement weather_model in bucket forecast).
 */
@Singleton
public class InfluxWeatherModelDao implements WeatherModelDao
{
    private static final String BUCKET = "forecast";
    private static final String MEASUREMENT = "weather_model";
    private static final String TAG_STATION = "station";
    private static final String TAG_MODEL = "model";
    private static final String TAG_KIND = "kind";
    private static final String TAG_ISSUED = "issued";
    private static final String GET_QUERY = """
                    from(bucket: "%s")
                      |> range(start: %s, stop: %s)
                      |> filter(fn: (r) => r._measurement == "%s" and r.station == "%s" and r.model == "%s")
                    """;

    private final WriteApiBlocking writeApi;
    private final QueryApi queryApi;

    @Inject
    InfluxWeatherModelDao(InfluxDBConfig config)
    {
        InfluxDBClient client = config.getClient(BUCKET);
        writeApi = client.getWriteApiBlocking();
        queryApi = client.getQueryApi();
    }

    @Override
    public void store(Collection<WeatherModelValues> values)
    {
        List<Point> points = values.stream().map(this::toPoint).filter(Objects::nonNull).toList();
        if (!points.isEmpty())
        {
            writeApi.writePoints(points);
        }
    }

    private Point toPoint(WeatherModelValues values)
    {
        Map<String, Object> fields = new HashMap<>();
        values.values().forEach((name, value) -> {
            if (value != null)
            {
                fields.put(name, value);
            }
        });
        if (fields.isEmpty())
        {
            return null;
        }
        Point point = Point.measurement(MEASUREMENT)
                           .time(values.time(), WritePrecision.S)
                           .addTag(TAG_STATION, values.station().name())
                           .addTag(TAG_MODEL, values.model())
                           .addTag(TAG_KIND, values.kind())
                           .addFields(fields);
        if (values.issued() != null && !values.issued().isEmpty())
        {
            point.addTag(TAG_ISSUED, values.issued());
        }
        return point;
    }

    @Override
    public List<WeatherModelValues> get(WeatherStation station, String model, Instant from, Instant to)
    {
        String flux = GET_QUERY.formatted(BUCKET, from, to, MEASUREMENT, station.name(), model);
        Map<String, Map<String, Double>> valuesBySeriesAndTime = new LinkedHashMap<>();
        Map<String, WeatherModelValues> templates = new HashMap<>();
        for (FluxRecord record : queryApi.query(flux).stream().flatMap(t -> t.getRecords().stream()).toList())
        {
            String kind = (String)record.getValueByKey(TAG_KIND);
            String issued = (String)record.getValueByKey(TAG_ISSUED);
            String id = kind + "|" + issued + "|" + record.getTime();
            templates.putIfAbsent(id, new WeatherModelValues(station, model, kind, issued == null ? "" : issued, record.getTime(), Map.of()));
            if (record.getValue() instanceof Number number)
            {
                valuesBySeriesAndTime.computeIfAbsent(id, k -> new HashMap<>()).put(record.getField(), number.doubleValue());
            }
        }
        return templates.entrySet().stream()
                        .map(e -> new WeatherModelValues(station, model, e.getValue().kind(), e.getValue().issued(), e.getValue().time(),
                                        valuesBySeriesAndTime.getOrDefault(e.getKey(), Map.of())))
                        .sorted(Comparator.comparing(WeatherModelValues::time))
                        .toList();
    }
}
