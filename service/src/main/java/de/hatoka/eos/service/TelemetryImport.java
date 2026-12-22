package de.hatoka.eos.service;

import de.hatoka.eos.hardware.enphase.usage.EnphaseTelemetry;
import de.hatoka.eos.persistence.capi.usage.UsageDao;
import de.hatoka.eos.persistence.capi.usage.UsageKey;
import de.hatoka.eos.persistence.capi.usage.UsagePO;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Map;

@Singleton
public class TelemetryImport
{
    private static final Logger LOGGER = LoggerFactory.getLogger(TelemetryImport.class);
    public static final ZoneId ZONE_OF_BERLIN = ZoneId.of("Europe/Berlin");
    // one week needs five requests, the API allows ten requests per minute
    private static final Duration PAUSE_BETWEEN_WEEKS = Duration.ofMinutes(1);

    @Inject
    private EnphaseTelemetry telemetry;
    @Inject
    private UsageDao usageDao;

    @ConfigProperty(name = "eos.enphase.import.max-weeks", defaultValue = "4")
    int maxWeeksPerRun;

    /**
     * Imports the telemetry from the day of the latest stored value until today. Imports at most
     * {@link #maxWeeksPerRun} weeks to respect the monthly request limit of the Enphase API; the next run continues.
     */
    public void importSinceLast()
    {
        LocalDate today = LocalDate.now(ZONE_OF_BERLIN);
        LocalDate from = usageDao.getLastTime()
                                 .map(time -> time.atZone(ZONE_OF_BERLIN).toLocalDate())
                                 .orElse(today.minusWeeks(1));
        LocalDate to = from.plusWeeks(maxWeeksPerRun).isBefore(today) ? from.plusWeeks(maxWeeksPerRun) : today.plusDays(1);
        LOGGER.info("Importing telemetry from {} until {}", from, to);
        LocalDate day = from;
        while (day.isBefore(to))
        {
            importWeek(day);
            day = day.plusWeeks(1);
            if (day.isBefore(to))
            {
                pause();
            }
        }
    }

    /**
     * Imports the telemetry week by week backwards, starting with the latest week. So recent data is available first.
     * @param from first day (inclusive)
     * @param to last day (exclusive)
     */
    public void importPeriod(LocalDate from, LocalDate to)
    {
        LOGGER.info("Importing telemetry backwards from {} until {}", to, from);
        LocalDate end = to;
        while (end.isAfter(from))
        {
            importWeek(end.minusWeeks(1));
            end = end.minusWeeks(1);
            if (end.isAfter(from))
            {
                pause();
            }
        }
    }

    private void importWeek(LocalDate firstDay)
    {
        Map<UsageKey, UsagePO> data = telemetry.getWeeklyUsage(firstDay.atStartOfDay(ZONE_OF_BERLIN));
        data.forEach(usageDao::update);
        LOGGER.info("Imported {} telemetry values of the week starting {}", data.size(), firstDay);
    }

    private void pause()
    {
        try
        {
            Thread.sleep(PAUSE_BETWEEN_WEEKS);
        }
        catch(InterruptedException e)
        {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Telemetry import interrupted", e);
        }
    }
}
