package de.hatoka.eos.forecast.energycharts;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import de.hatoka.eos.persistence.capi.energystock.EnergyStockDao;
import de.hatoka.eos.persistence.capi.energystock.EnergyStockKey;
import de.hatoka.eos.persistence.capi.energystock.EnergyStockPO;
import de.hatoka.eos.units.capi.Money;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.temporal.WeekFields;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Singleton
public class EnergyChartsImporter
{
    private static final String URI_FORMAT = "https://energy-charts.info/charts/price_spot_market/data/de/week_15min_%s_%02d.json"; // format parameters: year, week
    private static final String PRICE_API_FORMAT = "https://api.energy-charts.info/price?bzn=DE-LU&start=%s&end=%s"; // format parameters: start, end (epoch seconds)
    private static final String DAY_AHEAD_AUCTION_NAME_EN = "Day Ahead Auction (DE-LU)";
    private static final String CURRENCY = "EUR";
    private static final ZoneId ZONE_OF_CHARTS = ZoneId.of("Europe/Berlin");
    private static final Duration INTERVAL = Duration.ofMinutes(15);
    private static final Logger logger = LoggerFactory.getLogger(EnergyChartsImporter.class);
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Inject
    private EnergyStockDao stockDao;

    public void importStockData(ZonedDateTime startDate)
                    throws IOException, InterruptedException
    {
        // the weekly charts start on Monday 00:00 local time
        ZonedDateTime localDate = startDate.withZoneSameInstant(ZONE_OF_CHARTS);
        List<EnergyChartsResponse> responses = downloadData(URI.create(URI_FORMAT.formatted(getYearOfWeek(localDate), getWeekOfYear(localDate))),
                        new TypeReference<>() {});
        EnergyChartsResponse dayAheadAuction = findDayAheadAuction(responses);
        Map<ZonedDateTime, Double> dayAheadPrices = mapDataToTime(localDate, dayAheadAuction.getData());
        String currency = dayAheadAuction.getCurrency();
        Map<ZonedDateTime, Money> dayAheadPricesAsMoney = dayAheadPrices.entrySet().stream()
                .filter(e -> e.getValue() != null) // may some prices in the future are still not defined (null)
                .collect(java.util.stream.Collectors.toMap(
                        Map.Entry::getKey,
                        entry -> new Money(java.math.BigDecimal.valueOf(entry.getValue()), currency)
                ));
        storePrices(dayAheadPricesAsMoney);
    }

    /**
     * Imports the day ahead prices (DE-LU) of a period month by month. Hourly prices (before October 2025) are
     * stored for each of the four 15min intervals of the hour.
     * @param from first day (inclusive)
     * @param to last day (exclusive)
     */
    public void importDayAheadPrices(LocalDate from, LocalDate to) throws IOException, InterruptedException
    {
        LocalDate start = from;
        while (start.isBefore(to))
        {
            LocalDate end = start.plusMonths(1).withDayOfMonth(1);
            if (end.isAfter(to))
            {
                end = to;
            }
            long startSeconds = start.atStartOfDay(ZONE_OF_CHARTS).toEpochSecond();
            long endSeconds = end.atStartOfDay(ZONE_OF_CHARTS).toEpochSecond() - 1;
            EnergyChartsPriceResponse response = downloadData(URI.create(PRICE_API_FORMAT.formatted(startSeconds, endSeconds)),
                            new TypeReference<>() {});
            Map<ZonedDateTime, Money> prices = new HashMap<>();
            mapPricesToIntervals(response).forEach((time, price) -> prices.put(time, new Money(BigDecimal.valueOf(price), CURRENCY)));
            storePrices(prices);
            logger.info("Imported {} day ahead prices from {} until {}", prices.size(), start, end);
            start = end;
            // be polite to the free service
            Thread.sleep(Duration.ofSeconds(1));
        }
    }

    /**
     * @return price (EUR/MWh) per 15min interval, intervals without price are skipped
     */
    static Map<ZonedDateTime, Double> mapPricesToIntervals(EnergyChartsPriceResponse response)
    {
        Map<ZonedDateTime, Double> result = new HashMap<>();
        List<Long> times = response.unixSeconds();
        List<Double> prices = response.price();
        if (times == null || prices == null)
        {
            return result;
        }
        for (int i = 0; i < times.size() && i < prices.size(); i++)
        {
            Double price = prices.get(i);
            if (price == null)
            {
                continue;
            }
            ZonedDateTime start = Instant.ofEpochSecond(times.get(i)).atZone(ZoneOffset.UTC);
            Duration length = getIntervalLength(times, i);
            for (ZonedDateTime time = start; time.isBefore(start.plus(length)); time = time.plus(INTERVAL))
            {
                result.put(time, price);
            }
        }
        return result;
    }

    /**
     * @return distance to the next timestamp, for the last timestamp the distance to the previous one
     */
    private static Duration getIntervalLength(List<Long> times, int index)
    {
        if (index + 1 < times.size())
        {
            return Duration.ofSeconds(times.get(index + 1) - times.get(index));
        }
        if (index > 0)
        {
            return Duration.ofSeconds(times.get(index) - times.get(index - 1));
        }
        return INTERVAL;
    }

    private void storePrices(Map<ZonedDateTime, Money> dayAheadPrices)
    {
        for (Map.Entry<ZonedDateTime, Money> dayAheadPrice : dayAheadPrices.entrySet())
        {
            EnergyStockKey key = EnergyStockKey.valueOf(dayAheadPrice.getKey());
            EnergyStockPO existingData = stockDao.get(key);
            if (existingData == null)
            {
                existingData = new EnergyStockPO();
            }
            existingData.setDayAheadPrice(dayAheadPrice.getValue());
            stockDao.update(key, existingData);
        }
    }

    private Map<ZonedDateTime, Double> mapDataToTime(ZonedDateTime startDate, List<Double> priceData)
    {
        // Calculate the start of the week (Monday 00:00)
        ZonedDateTime dateOfPrice = getStartOfWeek(startDate);
        Map<ZonedDateTime, Double> result = new HashMap<>();

        // Map each 15-minute interval to its price
        for (Double price : priceData)
        {
            result.put(dateOfPrice, price);
            dateOfPrice = dateOfPrice.plusMinutes(15);
        }
        return result;
    }

    private Integer getYearOfWeek(ZonedDateTime date)
    {
        // Use ISO week-based year to handle weeks that span years correctly
        return date.get(WeekFields.ISO.weekBasedYear());
    }

    private ZonedDateTime getStartOfWeek(ZonedDateTime date)
    {
        // Get Monday of the week at 00:00
        return date.with(DayOfWeek.MONDAY)
                   .withHour(0)
                   .withMinute(0)
                   .withSecond(0)
                   .withNano(0);
    }

    private Integer getWeekOfYear(ZonedDateTime date)
    {
        // Use ISO week fields where Monday is the first day of the week (German standard)
        WeekFields weekFields = WeekFields.ISO;
        return date.get(weekFields.weekOfWeekBasedYear());
    }

    private <T> T downloadData(URI dataUrl, TypeReference<T> type) throws IOException, InterruptedException
    {
        try (HttpClient httpClient = HttpClient.newBuilder()
                                               .connectTimeout(Duration.ofSeconds(30))
                                               .followRedirects(HttpClient.Redirect.NORMAL)
                                               .build())
        {
            HttpRequest request = HttpRequest.newBuilder()
                                             .uri(dataUrl)
                                             .timeout(Duration.ofSeconds(30))
                                             .header("User-Agent", "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36")
                                             .header("Accept", "application/json")
                                             .GET()
                                             .build();

            logger.debug("Sending HTTP request to: {}", dataUrl);

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());

            if (response.statusCode() != 200)
            {
                throw new IOException("HTTP request failed with status code: " + response.statusCode());
            }
            return objectMapper.readValue(response.body(), type);
        }
    }

    /**
     * Find the "Day Ahead Auction (DE-LU)" section
     * @param responses response from Url or resource
     * @return day ahead auction
     */
    static EnergyChartsResponse findDayAheadAuction(List<EnergyChartsResponse> responses)
    {
        for (EnergyChartsResponse response : responses)
        {
            if (response.getName() != null)
            {
                Object nameAttribute = response.getName();
                if (nameAttribute instanceof List<?> listAttribute)
                {
                    Object firstNameAttribute = listAttribute.getFirst();
                    if (firstNameAttribute instanceof Map<?,?> mapName)
                    {
                        for(Map.Entry<?, ?> entry : mapName.entrySet())
                        {
                            if (entry.getKey() instanceof String language && entry.getValue() instanceof String name)
                            {
                                if ("en".equals(language) && DAY_AHEAD_AUCTION_NAME_EN.equals(name))
                                {
                                    return response;
                                }
                            }
                        }
                    }
                }
            }
        }
        throw new RuntimeException("Can't find " + DAY_AHEAD_AUCTION_NAME_EN);
    }
}
