package de.hatoka.eos.simulation.capi.business.config;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import de.hatoka.eos.simulation.capi.business.device.DeviceType;
import de.hatoka.eos.simulation.capi.business.statistics.SolarPanelStatistics;
import de.hatoka.eos.units.capi.Energy;
import de.hatoka.eos.units.capi.Percentage;
import de.hatoka.eos.units.capi.PercentageJsonConverter;
import de.hatoka.eos.units.capi.Power;
import de.hatoka.eos.simulation.internal.business.statistics.CurvePanelStatistic;
import de.hatoka.eos.simulation.internal.business.statistics.SolarPanelStatisticsImpl;
import de.hatoka.eos.simulation.internal.business.statistics.SolarPanelStatisticsLoader;

import java.io.IOException;

/**
 * The DeviceConfig provides the configuration for all devices. The device itself uses a sub set of configuration values.
 * The "implementation" is more a map with "named" and typed keys as a specific device configuration. May that needs to be improved if this configuration
 * is a mess.
 */
public class DeviceConfig
{
    @JsonProperty("type")
    @JsonPropertyDescription("Type of the device")
    private DeviceType type;
    
    @JsonProperty("name")
    @JsonPropertyDescription("Identifier or name of the device")
    private String name;
    
    @JsonProperty("production")
    @JsonPropertyDescription("Power generation/production of device")
    private Power production;

    @JsonProperty("maxOutput")
    @JsonPropertyDescription("Maximum output power of a solar panel, e.g. the continuous output power of its micro inverter; higher production is cut")
    private Power maxOutput;
    
    @JsonProperty("capacity")
    @JsonPropertyDescription("Energy storage capacity of the device (battery capacity)")
    private Energy capacity;
    
    @JsonProperty("chargeRate")
    @JsonPropertyDescription("Maximum charging power rate for batteries")
    private Power chargeRate;
    
    @JsonProperty("dischargeRate")
    @JsonPropertyDescription("Maximum discharging power rate for batteries")
    private Power dischargeRate;
    
    @JsonProperty("consumption")
    @JsonPropertyDescription("Power consumption rate for consuming devices")
    private Power consumption;
    
    @JsonProperty("count")
    @JsonPropertyDescription("Number of identical devices to create (default: 1)")
    private int count = 1;
    
    @JsonProperty("statisticsResource")
    @JsonPropertyDescription("Path to statistics resource for this device (solar panels only)")
    private String statisticsResource;
    
    @JsonProperty("chargingEfficiency")
    @JsonPropertyDescription("Charging efficiency (in percentage); default: 100%")
    @JsonSerialize(using = PercentageJsonConverter.Serializer.class)
    @JsonDeserialize(using = PercentageJsonConverter.Deserializer.class)
    private Percentage chargingEfficiency = new Percentage(0.90); // Default to 90% efficiency

    @JsonProperty("dischargingEfficiency")
    @JsonPropertyDescription("Discharging efficiency (in percentage); default: 100%")
    @JsonSerialize(using = PercentageJsonConverter.Serializer.class)
    @JsonDeserialize(using = PercentageJsonConverter.Deserializer.class)
    private Percentage dischargingEfficiency = new Percentage(0.90); // Default to 90% efficiency

    @JsonProperty("dailyStorageLoss")
    @JsonPropertyDescription("Daily storage loss rate (in percentage); energy lost per day due to self-discharge; default: 0%")
    @JsonSerialize(using = PercentageJsonConverter.Serializer.class)
    @JsonDeserialize(using = PercentageJsonConverter.Deserializer.class)
    private Percentage dailyStorageLoss = new Percentage(0.05); // Default to 5% daily loss

    @JsonProperty("panelEfficiency")
    @JsonPropertyDescription("Solar panel inverter efficiency (in percentage); energy conversion efficiency; default: 90%")
    @JsonSerialize(using = PercentageJsonConverter.Serializer.class)
    @JsonDeserialize(using = PercentageJsonConverter.Deserializer.class)
    private Percentage panelEfficiency = new Percentage(0.90); // Default to 90% inverter efficiency

    @JsonProperty("tilt")
    @JsonPropertyDescription("Tilt of solar panels in degrees (0 = horizontal); with a tilt the production follows the radiation on the panel")
    private Double tilt;

    @JsonProperty("azimuth")
    @JsonPropertyDescription("Direction of solar panels in degrees (0 = south, negative = east, positive = west); default: 0")
    private Double azimuth;

    @JsonProperty("temperatureCoefficient")
    @JsonPropertyDescription("Change of the power of solar panels in percent per Kelvin cell temperature above 25 °C (data sheet, e.g. -0.35)")
    private Double temperatureCoefficient;

    @JsonProperty("usageProfile")
    @JsonPropertyDescription("Usage profile for electric cars defining when the car is away from home")
    private CarUsageProfile usageProfile;

    @JsonProperty("startStorageLevel")
    @JsonPropertyDescription("Initial storage level for batteries and electric cars (in percentage); default: 0%")
    @JsonSerialize(using = PercentageJsonConverter.Serializer.class)
    @JsonDeserialize(using = PercentageJsonConverter.Deserializer.class)
    private Percentage startStorageLevel = Percentage.ZERO; // Default to 0% charge

    @JsonProperty("forceChargingLimit")
    @JsonPropertyDescription("Charge level threshold (in percentage); above this level charging from grid is disabled; default: 0% for batteries, 100% for electric cars")
    @JsonSerialize(using = PercentageJsonConverter.Serializer.class)
    @JsonDeserialize(using = PercentageJsonConverter.Deserializer.class)
    private Percentage forceChargingLimit = Percentage.ZERO; // Default to 0% - devices can override based on type

    public DeviceType getType()
    {
        return type;
    }

    public void setType(DeviceType type)
    {
        this.type = type;
    }

    public String getName()
    {
        return name;
    }

    public void setName(String name)
    {
        this.name = name;
    }

    public Power getProduction()
    {
        return production;
    }

    public void setProduction(Power production)
    {
        this.production = production;
    }

    public Energy getCapacity()
    {
        return capacity;
    }

    public void setCapacity(Energy capacity)
    {
        this.capacity = capacity;
    }

    public Power getChargeRate()
    {
        return chargeRate;
    }

    public void setChargeRate(Power chargeRate)
    {
        this.chargeRate = chargeRate;
    }

    public Power getDischargeRate()
    {
        return dischargeRate;
    }

    public void setDischargeRate(Power dischargeRate)
    {
        this.dischargeRate = dischargeRate;
    }

    public Power getConsumption()
    {
        return consumption;
    }

    public void setConsumption(Power consumption)
    {
        this.consumption = consumption;
    }

    public int getCount()
    {
        return count;
    }

    public void setCount(int count)
    {
        this.count = count;
    }

    public String getStatisticsResource()
    {
        return statisticsResource;
    }

    public void setStatisticsResource(String statisticsResource)
    {
        this.statisticsResource = statisticsResource;
    }

    public Percentage getChargingEfficiency()
    {
        return chargingEfficiency;
    }

    public void setChargingEfficiency(Percentage chargingEfficiency)
    {
        this.chargingEfficiency = chargingEfficiency;
    }

    public Percentage getDischargingEfficiency()
    {
        return dischargingEfficiency;
    }

    public void setDischargingEfficiency(Percentage dischargingEfficiency)
    {
        this.dischargingEfficiency = dischargingEfficiency;
    }

    public Percentage getDailyStorageLoss()
    {
        return dailyStorageLoss;
    }

    public void setDailyStorageLoss(Percentage dailyStorageLoss)
    {
        this.dailyStorageLoss = dailyStorageLoss;
    }

    public Percentage getPanelEfficiency()
    {
        return panelEfficiency;
    }

    public void setPanelEfficiency(Percentage panelEfficiency)
    {
        this.panelEfficiency = panelEfficiency;
    }

    public Double getTilt()
    {
        return tilt;
    }

    public Power getMaxOutput()
    {
        return maxOutput;
    }

    public Double getTemperatureCoefficient()
    {
        return temperatureCoefficient;
    }

    public void setTemperatureCoefficient(Double temperatureCoefficient)
    {
        this.temperatureCoefficient = temperatureCoefficient;
    }

    public void setMaxOutput(Power maxOutput)
    {
        this.maxOutput = maxOutput;
    }

    public void setTilt(Double tilt)
    {
        this.tilt = tilt;
    }

    public Double getAzimuth()
    {
        return azimuth;
    }

    public void setAzimuth(Double azimuth)
    {
        this.azimuth = azimuth;
    }

    public CarUsageProfile getUsageProfile()
    {
        return usageProfile;
    }

    public void setUsageProfile(CarUsageProfile usageProfile)
    {
        this.usageProfile = usageProfile;
    }

    public Percentage getStartStorageLevel()
    {
        return startStorageLevel;
    }

    public void setStartStorageLevel(Percentage startStorageLevel)
    {
        this.startStorageLevel = startStorageLevel;
    }

    public Percentage getForceChargingLimit()
    {
        return forceChargingLimit;
    }

    public void setForceChargingLimit(Percentage forceChargingLimit)
    {
        this.forceChargingLimit = forceChargingLimit;
    }

    /**
     * @return the solar panel statistic of that devices. If solar panels have different statistics, these must be declared separately.
     */
    @JsonIgnore
    public SolarPanelStatistics getSolarPanelStatistics()
    {
        if (getStatisticsResource() != null)
        {
            if (getStatisticsResource().equals("curved"))
            {
                return CurvePanelStatistic.CURVED;
            }
            if (getStatisticsResource().equals("full"))
            {
                return SolarPanelStatisticsImpl.FULL_EFFICIENCY;
            }
            final SolarPanelStatisticsLoader statisticsLoader = new SolarPanelStatisticsLoader();
            try
            {
                return SolarPanelStatisticsImpl.create(statisticsLoader.load(getStatisticsResource()));
            }
            catch(IOException e)
            {
                throw new RuntimeException(e);
            }
        }
        // Default statistics with full efficiency for all hours when no statistics file is provided
        return SolarPanelStatisticsImpl.FULL_EFFICIENCY;
    }
}