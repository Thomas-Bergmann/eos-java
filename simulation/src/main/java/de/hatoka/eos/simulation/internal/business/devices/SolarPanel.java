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
        Power adjustedProduction = getProduction()
            .multiply(getSunFactor(step))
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
     * @return share of the nominal production (at 1000 W/m²): the radiation on the panel if the panel has a tilt and the
     *         forecast knows the radiation, otherwise the sun probability of the forecast
     */
    private Percentage getSunFactor(SimulationStep step)
    {
        Double tilt = config.getTilt();
        Optional<Irradiance> irradiance = tilt == null ? Optional.empty() : step.services().weather().getIrradiance(step.startDate());
        if (irradiance.isEmpty())
        {
            return step.services().weather().getSunProbability(step.startDate());
        }
        double azimuth = config.getAzimuth() == null ? 0.0 : config.getAzimuth();
        return new Percentage(Math.min(1.0, irradiance.get().onPlane(tilt, azimuth) / STANDARD_IRRADIANCE));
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
