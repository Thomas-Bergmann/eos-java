package de.hatoka.eos.simulation.internal.business.devices;

import de.hatoka.eos.simulation.capi.business.config.DeviceConfig;
import de.hatoka.eos.simulation.capi.business.device.Device;
import de.hatoka.eos.simulation.capi.business.device.DeviceState;
import de.hatoka.eos.simulation.capi.business.forecast.Irradiance;
import de.hatoka.eos.simulation.capi.business.simulation.EnergySystem;
import de.hatoka.eos.simulation.capi.business.simulation.SimulationStepResult;
import de.hatoka.eos.simulation.capi.business.simulation.SimulationStep;
import de.hatoka.eos.simulation.capi.business.statistics.SolarPanelStatistics;
import de.hatoka.eos.units.capi.Percentage;
import de.hatoka.eos.units.capi.Power;

import java.util.Optional;

public class SolarPanel implements Device
{
    // irradiance of the standard test conditions, the production of the panel is given for it
    private static final double STANDARD_IRRADIANCE = 1000.0;
    private static final double STANDARD_CELL_TEMPERATURE = 25.0;
    // heating of the cells above the air temperature in Kelvin per W/m² on the panel (NOCT 45 °C at 800 W/m² and 20 °C)
    private static final double HEATING_PER_IRRADIANCE = 0.025;
    private final DeviceConfig config;
    private final SolarPanelStatistics statistics;

    public SolarPanel(DeviceConfig config)
    {
        this.config = config;
        this.statistics = config.getSolarPanelStatistics();
    }

    @Override
    public SimulationStepResult simulate(SimulationStep step, EnergySystem system, DeviceState deviceState)
    {
        Percentage statisticsEfficiency = statistics.getEfficiency(step.startDate());
        Percentage panelEfficiency = getPanelEfficiency();
        Power adjustedProduction = new Power(getProduction().amount() * getRelativeProduction(step), getProduction().unit())
            .multiply(statisticsEfficiency)
            .multiply(panelEfficiency);
        Power maxOutput = config.getMaxOutput();
        if (maxOutput != null && adjustedProduction.amount() > maxOutput.amount())
        {
            adjustedProduction = maxOutput;
        }
        return SimulationStepResult.build(system.produce(adjustedProduction.multiply(step.duration())));
    }

    /**
     * @return production relative to the nominal production: calculated from the radiation on the panel if the panel
     *         has a tilt and the forecast knows the radiation, otherwise the sun probability of the forecast
     */
    private double getRelativeProduction(SimulationStep step)
    {
        Optional<Irradiance> irradiance = config.getTilt() == null ? Optional.empty() : step.services().weather().getIrradiance(step.startDate());
        if (irradiance.isEmpty())
        {
            return step.services().weather().getSunProbability(step.startDate()).value();
        }
        return getRelativeProduction(config, irradiance.get());
    }

    /**
     * Production of a panel relative to its nominal production (at 1000 W/m² and 25 °C cell temperature), without
     * efficiency and maximum output.
     * <ul>
     * <li>radiation on the panel / 1000 W/m²</li>
     * <li>with temperature coefficient and known air temperature: cell temperature = air temperature + 25 K per
     * 1000 W/m² on the panel (NOCT 45 °C), production changes by the coefficient per Kelvin above or below 25 °C</li>
     * </ul>
     */
    public static double getRelativeProduction(DeviceConfig config, Irradiance irradiance)
    {
        double onPanel = irradiance.onPlane(config.getTilt(), config.getAzimuth() == null ? 0.0 : config.getAzimuth());
        double relative = onPanel / STANDARD_IRRADIANCE;
        if (config.getTemperatureCoefficient() != null && irradiance.hasTemperature())
        {
            double cellTemperature = irradiance.temperature() + HEATING_PER_IRRADIANCE * onPanel;
            relative *= 1 + config.getTemperatureCoefficient() / 100.0 * (cellTemperature - STANDARD_CELL_TEMPERATURE);
        }
        return Math.max(0.0, relative);
    }

    private Power getProduction()
    {
        return config.getProduction();
    }

    private Percentage getPanelEfficiency()
    {
        return config.getPanelEfficiency();
    }
}
