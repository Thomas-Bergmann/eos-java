package de.hatoka.eos.service;

import io.quarkus.runtime.Quarkus;
import io.quarkus.runtime.QuarkusApplication;
import io.quarkus.runtime.annotations.QuarkusMain;
import jakarta.inject.Inject;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.LocalDate;

@QuarkusMain
public class EosApplication implements QuarkusApplication
{
    private static final Logger LOGGER = LoggerFactory.getLogger(EosApplication.class);
    private static final String USAGE = """
                    usage:
                      daily                      imports prices, weather forecast and telemetry since the last stored values and stores the forecast until tomorrow
                      prices <from> <to>         imports day ahead prices, days from (inclusive) until to (exclusive), e.g. 2025-01-01 2026-01-01
                      telemetry <from> <to>      imports Enphase telemetry backwards, days from (inclusive) until to (exclusive)
                      weather-history <from> <to> imports former forecasts of all weather models, days from (inclusive) until to (exclusive)
                      calibrate <from> <to> [model] fits tilt, azimuth and efficiency of the panels on the measured production (default model icon_d2)
                      simulation                 stores the forecast from now until the end of tomorrow
                      simulation <from> <to>     simulates a period (hindcast-FROM_TO), past days with the former forecasts of the weather model
                    """;

    @Inject
    private SimulationNow simulation;
    @Inject
    private ForecastImport forecast;
    @Inject
    private TelemetryImport telemetryImport;
    @Inject
    private PanelCalibration calibration;

    public static void main(String[] args)
    {
        Quarkus.run(EosApplication.class, args);
    }

    @Override
    public int run(String... args) throws Exception
    {
        String command = args.length == 0 ? "daily" : args[0];
        switch(command)
        {
            case "daily" ->
            {
                // each import runs even if a previous one failed
                boolean success = runStep("prices", forecast::importPricesSinceLast);
                success &= runStep("weather", forecast::importWeather);
                success &= runStep("telemetry", telemetryImport::importSinceLast);
                success &= runStep("forecast", simulation::run);
                return success ? 0 : 1;
            }
            case "prices" ->
            {
                if (args.length != 3)
                {
                    return usage();
                }
                forecast.importPriceHistory(LocalDate.parse(args[1]), LocalDate.parse(args[2]));
                return 0;
            }
            case "telemetry" ->
            {
                if (args.length != 3)
                {
                    return usage();
                }
                telemetryImport.importPeriod(LocalDate.parse(args[1]), LocalDate.parse(args[2]));
                return 0;
            }
            case "weather-history" ->
            {
                if (args.length != 3)
                {
                    return usage();
                }
                forecast.importWeatherHistory(LocalDate.parse(args[1]), LocalDate.parse(args[2]));
                return 0;
            }
            case "calibrate" ->
            {
                if (args.length != 3 && args.length != 4)
                {
                    return usage();
                }
                calibration.calibrate(LocalDate.parse(args[1]), LocalDate.parse(args[2]), args.length == 4 ? args[3] : "icon_d2");
                return 0;
            }
            case "simulation" ->
            {
                if (args.length == 3)
                {
                    simulation.runPeriod(LocalDate.parse(args[1]), LocalDate.parse(args[2]));
                    return 0;
                }
                simulation.run();
                return 0;
            }
            default ->
            {
                return usage();
            }
        }
    }

    private int usage()
    {
        System.err.println(USAGE);
        return 2;
    }

    private boolean runStep(String name, Step step)
    {
        try
        {
            step.run();
            return true;
        }
        catch(Exception e)
        {
            LOGGER.error("Import of {} failed", name, e);
            return false;
        }
    }

    @FunctionalInterface
    private interface Step
    {
        void run() throws Exception;
    }
}
