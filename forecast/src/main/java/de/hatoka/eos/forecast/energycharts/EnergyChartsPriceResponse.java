package de.hatoka.eos.forecast.energycharts;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

/**
 * Response of https://api.energy-charts.info/price
 * @param unixSeconds start of each interval (epoch seconds)
 * @param price price of each interval, may contain null for undefined values
 * @param unit unit of the prices, e.g. "EUR / MWh"
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record EnergyChartsPriceResponse(
    @JsonProperty("unix_seconds") List<Long> unixSeconds,
    @JsonProperty("price") List<Double> price,
    @JsonProperty("unit") String unit)
{
}
