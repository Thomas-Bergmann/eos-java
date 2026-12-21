package de.hatoka.eos.service;

import de.hatoka.eos.simulation.capi.business.config.InstallationConfig;
import de.hatoka.eos.simulation.capi.business.device.DeviceFactory;
import de.hatoka.eos.simulation.capi.business.forecast.Forecasts;
import de.hatoka.eos.simulation.capi.business.metrics.SimulationMetricsExporter;
import de.hatoka.eos.simulation.capi.business.simulation.SimulationRequest;
import de.hatoka.eos.simulation.capi.business.simulation.SimulationResult;
import de.hatoka.eos.simulation.capi.business.simulation.Simulator;
import de.hatoka.eos.simulation.internal.business.config.ConfigurationLoader;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Duration;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Collections;

/**
 * Forecast from now until the end of tomorrow. Each day gets its own simulation id (forecast-YYYY-MM-DD), so former
 * forecasts are kept and can be compared with the measured values.
 */
@Singleton
public class SimulationNow
{
    private static final ZoneId ZONE_OF_BERLIN = ZoneId.of("Europe/Berlin");
    private static final Duration STEP_DURATION = Duration.ofMinutes(15);
    private static final Logger LOGGER = LoggerFactory.getLogger(SimulationNow.class);

    @Inject
    private DeviceFactory deviceFactory;
    @Inject
    private ConfigurationLoader configurationLoader;
    @Inject
    private Simulator simulator;
    @Inject
    private SimulationMetricsExporter metricsExporter;

    public void run() throws Exception
    {
        InstallationConfig config = configurationLoader.loadInstallation("installation-without-car.yaml");
        ZonedDateTime now = ZonedDateTime.now(ZONE_OF_BERLIN);
        ZonedDateTime startDate = now.truncatedTo(ChronoUnit.HOURS).plusMinutes(now.getMinute() / 15 * 15L);
        ZonedDateTime endDate = now.toLocalDate().plusDays(2).atStartOfDay(ZONE_OF_BERLIN);
        String simulationId = "forecast-" + now.toLocalDate();
        LOGGER.info("Starting forecast {} from {} until {}", simulationId, startDate, endDate);
        SimulationRequest request = new SimulationRequest(simulationId, startDate, endDate, STEP_DURATION,
                        deviceFactory.createDevices(config.getDevices()), Collections.emptyMap(), Forecasts.STANDARD);
        SimulationResult result = simulator.simulate(request);
        metricsExporter.flush();
        LOGGER.info("Forecast {} finished with revenue {}", simulationId, result.system().getEnergyRevenue());
    }
}
