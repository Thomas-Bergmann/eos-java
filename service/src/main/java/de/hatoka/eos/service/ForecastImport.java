package de.hatoka.eos.service;

import de.hatoka.eos.forecast.energycharts.EnergyChartsImporter;
import de.hatoka.eos.forecast.openmeteo.OpenMeteoModelImporter;
import de.hatoka.eos.forecast.openmeteo.OpenMeteoWeatherForecastImporter;
import de.hatoka.eos.persistence.capi.energystock.EnergyStockDao;
import de.hatoka.eos.persistence.capi.weather.WeatherStation;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;

@Singleton
public class ForecastImport
{
    private static final ZoneId ZONE_OF_BERLIN = ZoneId.of("Europe/Berlin");
    // first day with telemetry of the installation
    private static final LocalDate FIRST_PRICE_DAY = LocalDate.of(2025, 1, 1);
    // stations to compare the weather models with the measured production
    private static final List<WeatherStation> MODEL_STATIONS = List.of(WeatherStation.APOLDA, WeatherStation.JENA, WeatherStation.LEIPZIG_STADTWERKE);
    private final Logger logger = LoggerFactory.getLogger(ForecastImport.class);

    @Inject
    OpenMeteoWeatherForecastImporter openMeteoImporter;
    @Inject
    EnergyChartsImporter energyChartsImporter;
    @Inject
    EnergyStockDao energyStockDao;
    @Inject
    OpenMeteoModelImporter modelImporter;

    public void run() throws Exception
    {
        logger.info("Importing stock from Energy Charts...");
        ZonedDateTime startDate = ZonedDateTime.now().toLocalDate().atStartOfDay(ZoneId.of("UTC"));
        energyChartsImporter.importStockData(startDate);
        logger.info("Importing from Energy Charts finished.");
        importWeather();
    }

    public void importWeather() throws Exception
    {
        // Import from OpenMeteo (can import up to 3 days)
        ZonedDateTime startDate = ZonedDateTime.now().toLocalDate().atStartOfDay(ZoneId.of("UTC"));
        logger.debug("Importing from weather from OpenMeteo...");
        openMeteoImporter.importWeatherForecast(WeatherStation.JENA, startDate);
        openMeteoImporter.importWeatherForecast(WeatherStation.APOLDA, startDate);
        openMeteoImporter.importWeatherForecast(WeatherStation.LEIPZIG_STADTWERKE, startDate);
        logger.info("Import from OpenMeteo finished.");
        for (WeatherStation station : MODEL_STATIONS)
        {
            modelImporter.importForecast(station);
        }
        logger.info("Import of weather models finished.");
    }

    /**
     * Imports the former forecasts of all weather models (OpenMeteo historical forecast API).
     * @param from first day (inclusive)
     * @param to last day (exclusive)
     */
    public void importWeatherHistory(LocalDate from, LocalDate to) throws Exception
    {
        for (WeatherStation station : MODEL_STATIONS)
        {
            modelImporter.importHistory(station, from, to);
        }
    }

    public void importPriceHistory(LocalDate from, LocalDate to) throws Exception
    {
        logger.info("Importing day ahead prices from {} until {}", from, to);
        energyChartsImporter.importDayAheadPrices(from, to);
    }

    /**
     * Imports the day ahead prices from the day of the latest stored price until tomorrow (published around noon).
     */
    public void importPricesSinceLast() throws Exception
    {
        LocalDate from = energyStockDao.getLastTime()
                                       .map(time -> time.atZone(ZONE_OF_BERLIN).toLocalDate())
                                       .orElse(FIRST_PRICE_DAY);
        importPriceHistory(from, LocalDate.now(ZONE_OF_BERLIN).plusDays(2));
    }
}
