package de.hatoka.eos.service;

import de.hatoka.eos.persistence.capi.weather.WeatherModelDao;
import de.hatoka.eos.simulation.capi.business.config.InstallationConfig;
import de.hatoka.eos.simulation.capi.business.device.DeviceFactory;
import de.hatoka.eos.persistence.capi.weather.WeatherStation;
import de.hatoka.eos.simulation.capi.business.forecast.Forecasts;
import de.hatoka.eos.simulation.capi.business.forecast.WeatherForecast;
import de.hatoka.eos.simulation.capi.business.metrics.SimulationMetricsExporter;
import de.hatoka.eos.simulation.capi.business.simulation.SimulationRequest;
import de.hatoka.eos.simulation.capi.business.simulation.SimulationResult;
import de.hatoka.eos.simulation.capi.business.simulation.Simulator;
import de.hatoka.eos.simulation.internal.business.config.ConfigurationLoader;
import de.hatoka.eos.simulation.internal.business.forecast.FlatPriceService;
import de.hatoka.eos.simulation.internal.business.forecast.FlatWeatherService;
import de.hatoka.eos.simulation.internal.business.forecast.WeatherModelForecast;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Duration;
import java.time.LocalDate;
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
    @Inject
    private WeatherModelDao weatherModelDao;

    @ConfigProperty(name = "eos.simulation.weather.model", defaultValue = "icon_d2")
    String weatherModel;

    public void run() throws Exception
    {
        ZonedDateTime now = ZonedDateTime.now(ZONE_OF_BERLIN);
        ZonedDateTime startDate = now.truncatedTo(ChronoUnit.HOURS).plusMinutes(now.getMinute() / 15 * 15L);
        ZonedDateTime endDate = now.toLocalDate().plusDays(2).atStartOfDay(ZONE_OF_BERLIN);
        simulate("forecast-" + now.toLocalDate(), startDate, endDate);
    }

    /**
     * Simulates a period with the weather of the model, for past days the former forecasts (hindcast). The id is
     * hindcast-FROM_TO, so it can be compared with the measured values.
     * @param from first day (inclusive)
     * @param to last day (exclusive)
     */
    public void runPeriod(LocalDate from, LocalDate to) throws Exception
    {
        simulate("hindcast-" + from + "_" + to, from.atStartOfDay(ZONE_OF_BERLIN), to.atStartOfDay(ZONE_OF_BERLIN));
    }

    private void simulate(String simulationId, ZonedDateTime startDate, ZonedDateTime endDate) throws Exception
    {
        InstallationConfig config = configurationLoader.loadInstallation("installation-without-car.yaml");
        LOGGER.info("Starting simulation {} from {} until {}", simulationId, startDate, endDate);
        SimulationRequest request = new SimulationRequest(simulationId, startDate, endDate, STEP_DURATION,
                        deviceFactory.createDevices(config.getDevices()), Collections.emptyMap(),
                        new Forecasts(createWeatherForecast(config, startDate, endDate), FlatPriceService.GERMAN_RESIDENTIAL));
        SimulationResult result = simulator.simulate(request);
        metricsExporter.flush();
        LOGGER.info("Simulation {} finished with revenue {}", simulationId, result.system().getEnergyRevenue());
    }

    private WeatherForecast createWeatherForecast(InstallationConfig config, ZonedDateTime startDate, ZonedDateTime endDate)
    {
        WeatherStation station = config.getWeatherStation();
        WeatherModelForecast forecast = new WeatherModelForecast(
                        weatherModelDao.get(station, weatherModel, startDate.toInstant().minusSeconds(3600), endDate.toInstant()),
                        station.getLatitude(), station.getLongitude());
        if (forecast.isEmpty())
        {
            LOGGER.warn("No values of weather model {} for {}, using full sun from 7 to 18", weatherModel, station);
            return FlatWeatherService.FULL_FROM_7_to_18;
        }
        LOGGER.info("Weather of model {} at {}", weatherModel, station);
        return forecast;
    }
}
