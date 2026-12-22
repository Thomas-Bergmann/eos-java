package de.hatoka.eos.forecast.energycharts;

import org.junit.jupiter.api.Test;

import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

public class EnergyChartsPriceMappingTest
{
    private static final ZonedDateTime HOURLY_START = ZonedDateTime.of(2025, 9, 30, 21, 0, 0, 0, ZoneOffset.UTC);

    @Test
    void testHourlyPricesAreSplitIntoQuarters()
    {
        long start = HOURLY_START.toEpochSecond();
        // two hourly prices followed by 15min prices (switch of the day ahead auction on 2025-10-01)
        EnergyChartsPriceResponse response = new EnergyChartsPriceResponse(
                        List.of(start, start + 3600, start + 7200, start + 8100),
                        List.of(80.0, 90.0, 100.0, 110.0), "EUR / MWh");
        Map<ZonedDateTime, Double> prices = EnergyChartsImporter.mapPricesToIntervals(response);
        assertEquals(10, prices.size());
        assertEquals(80.0, prices.get(HOURLY_START));
        assertEquals(80.0, prices.get(HOURLY_START.plusMinutes(45)));
        assertEquals(90.0, prices.get(HOURLY_START.plusMinutes(60)));
        assertEquals(90.0, prices.get(HOURLY_START.plusMinutes(105)));
        assertEquals(100.0, prices.get(HOURLY_START.plusMinutes(120)));
        assertEquals(110.0, prices.get(HOURLY_START.plusMinutes(135)));
    }

    @Test
    void testLastHourlyPriceCoversWholeHour()
    {
        long start = HOURLY_START.toEpochSecond();
        EnergyChartsPriceResponse response = new EnergyChartsPriceResponse(List.of(start, start + 3600), List.of(80.0, 90.0), "EUR / MWh");
        Map<ZonedDateTime, Double> prices = EnergyChartsImporter.mapPricesToIntervals(response);
        assertEquals(8, prices.size());
        assertEquals(90.0, prices.get(HOURLY_START.plusMinutes(105)));
    }

    @Test
    void testUndefinedPricesAreSkipped()
    {
        long start = HOURLY_START.toEpochSecond();
        EnergyChartsPriceResponse response = new EnergyChartsPriceResponse(List.of(start, start + 900, start + 1800),
                        Arrays.asList(80.0, null, 90.0), "EUR / MWh");
        Map<ZonedDateTime, Double> prices = EnergyChartsImporter.mapPricesToIntervals(response);
        assertEquals(2, prices.size());
        assertFalse(prices.containsKey(HOURLY_START.plusMinutes(15)));
    }
}
