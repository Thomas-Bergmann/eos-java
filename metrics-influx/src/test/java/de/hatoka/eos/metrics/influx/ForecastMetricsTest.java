package de.hatoka.eos.metrics.influx;

import com.influxdb.client.InfluxDBClient;
import com.influxdb.query.FluxRecord;
import de.hatoka.eos.persistence.influx.config.InfluxDBConfig;
import de.hatoka.eos.simulation.capi.business.config.InstallationConfig;
import de.hatoka.eos.simulation.capi.business.device.DeviceFactory;
import de.hatoka.eos.simulation.capi.business.forecast.Forecasts;
import de.hatoka.eos.simulation.capi.business.metrics.SimulationMetricsExporter;
import de.hatoka.eos.simulation.capi.business.simulation.SimulationRequest;
import de.hatoka.eos.simulation.capi.business.simulation.Simulator;
import de.hatoka.eos.simulation.internal.business.config.ConfigurationLoader;
import de.hatoka.eos.simulation.internal.business.forecast.FlatPriceService;
import de.hatoka.eos.simulation.internal.business.forecast.FlatWeatherService;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.time.Duration;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Forecasts of different days must not delete each other and carry the day they were made (issued) and the days ahead (lead).
 */
@QuarkusTest
public class ForecastMetricsTest
{
    private static final ZoneId BERLIN = ZoneId.of("Europe/Berlin");
    // far in the future, so the test does not touch real forecasts
    private static final ZonedDateTime FIRST_START = ZonedDateTime.of(2099, 1, 1, 23, 0, 0, 0, BERLIN);
    private static final String FIRST_ID = "test-forecast-2099-01-01";
    private static final String SECOND_ID = "test-forecast-2099-01-02";

    @Inject
    private DeviceFactory deviceFactory;
    @Inject
    private ConfigurationLoader configurationLoader;
    @Inject
    private Simulator simulator;
    @Inject
    private SimulationMetricsExporter metricsExporter;
    @Inject
    private InfluxDBConfig influxConfig;

    @AfterEach
    public void removeTestData()
    {
        try (InfluxDBClient client = influxConfig.getClient("metrics"))
        {
            client.getDeleteApi().delete(FIRST_START.minusDays(1).toOffsetDateTime(), FIRST_START.plusDays(2).toOffsetDateTime(),
                            "_measurement=\"energy_flow\"", "metrics", influxConfig.getOrg());
        }
    }

    @Test
    public void testForecastsAreKeptWithIssuedAndLead() throws IOException
    {
        // first forecast 23:00 - 01:00, second forecast 00:00 - 01:00 overlaps the second hour
        simulate(FIRST_ID, FIRST_START, FIRST_START.plusHours(2));
        simulate(SECOND_ID, FIRST_START.plusHours(1), FIRST_START.plusHours(2));
        metricsExporter.flush();

        Map<String, Integer> first = countFlowPointsByIssuedAndLead(FIRST_ID);
        assertEquals(Map.of("2099-01-01/0", 4, "2099-01-01/1", 4), first, "first forecast is still complete");
        Map<String, Integer> second = countFlowPointsByIssuedAndLead(SECOND_ID);
        assertEquals(Map.of("2099-01-02/0", 4), second);
    }

    private void simulate(String id, ZonedDateTime start, ZonedDateTime end) throws IOException
    {
        InstallationConfig config = configurationLoader.load("test-installation-for-metrics.yaml");
        simulator.simulate(new SimulationRequest(id, start, end, Duration.ofMinutes(15), deviceFactory.createDevices(config.getDevices()),
                        Collections.emptyMap(), new Forecasts(FlatWeatherService.FULL_FROM_7_to_18, FlatPriceService.GERMAN_RESIDENTIAL)));
    }

    private Map<String, Integer> countFlowPointsByIssuedAndLead(String simulationId)
    {
        String flux = """
                        from(bucket: "metrics")
                          |> range(start: 2099-01-01T00:00:00Z, stop: 2099-01-03T00:00:00Z)
                          |> filter(fn: (r) => r._measurement == "energy_flow" and r.kind == "flow" and r._field == "imported_kwh")
                          |> filter(fn: (r) => r.simulation == "%s")
                        """.formatted(simulationId);
        Map<String, Integer> result = new TreeMap<>();
        try (InfluxDBClient client = influxConfig.getClient("metrics"))
        {
            List<FluxRecord> records = client.getQueryApi().query(flux).stream().flatMap(t -> t.getRecords().stream()).toList();
            for (FluxRecord record : records)
            {
                result.merge(record.getValueByKey("issued") + "/" + record.getValueByKey("lead"), 1, Integer::sum);
            }
        }
        return result;
    }
}
