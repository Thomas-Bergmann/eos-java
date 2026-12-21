package de.hatoka.eos.persistence.capi.weather;

import de.hatoka.eos.units.capi.Percentage;

import java.time.LocalDate;

public class WeatherForecastPO
{
    public static final String COLUMN_SUN_PROBABILITY = "sun_probability";
    public static final String COLUMN_ISSUED = "issued";
    private Percentage sunProbability;
    // day the forecast was made, null for forecasts imported before it was stored
    private LocalDate issued;

    public LocalDate getIssued()
    {
        return issued;
    }

    public void setIssued(LocalDate issued)
    {
        this.issued = issued;
    }

    public Percentage getSunProbability()
    {
        return sunProbability;
    }

    public void setSunProbability(Percentage sunProbability)
    {
        this.sunProbability = sunProbability;
    }
}
