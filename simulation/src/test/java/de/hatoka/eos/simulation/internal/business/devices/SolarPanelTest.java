package de.hatoka.eos.simulation.internal.business.devices;

import de.hatoka.eos.simulation.capi.business.config.DeviceConfig;
import de.hatoka.eos.simulation.capi.business.device.DeviceState;
import de.hatoka.eos.simulation.capi.business.forecast.Forecasts;
import de.hatoka.eos.simulation.capi.business.forecast.Irradiance;
import de.hatoka.eos.simulation.capi.business.forecast.WeatherForecast;
import de.hatoka.eos.simulation.capi.business.simulation.EnergySystem;
import de.hatoka.eos.simulation.capi.business.simulation.SimulationStep;
import de.hatoka.eos.simulation.capi.business.simulation.SimulationStepResult;
import de.hatoka.eos.simulation.internal.business.forecast.FlatPriceService;
import de.hatoka.eos.units.capi.Energy;
import de.hatoka.eos.units.capi.EnergyUnits;
import de.hatoka.eos.units.capi.Percentage;
import de.hatoka.eos.units.capi.Power;
import de.hatoka.eos.simulation.internal.business.DateTooling;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.ZonedDateTime;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

public class SolarPanelTest
{
    private DeviceConfig getStandardPanelConfig(double production)
    {
        DeviceConfig config = new DeviceConfig();
        config.setProduction(Power.ofKw(production));
        config.setPanelEfficiency(Percentage.ONE_HUNDRED); // 100% efficiency for test
        return config;
    }

    @Test
    public void testSimulateGeneratesPowerBasedOnProductionAndDuration()
    {
        // Arrange
        SolarPanel solarPanel = new SolarPanel(getStandardPanelConfig(2.5));

        SimulationStep step = SimulationStep.valueOf(DateTooling.SOMMER_SUN, Duration.ofHours(1));
        DeviceState deviceState = DeviceState.NO_STORAGE;
        EnergySystem system = EnergySystem.INIT;

        // Act
        SimulationStepResult result = solarPanel.simulate(step, system, deviceState);

        // Assert
        assertNotNull(result);
        assertEquals(Energy.ofKwh(2.5), result.system().produced()); // 2.5 kW * 1 hour = 2.5 kWh
        assertEquals(DeviceState.NO_STORAGE, result.deviceState());
    }

    @Test
    public void testSimulateWithHalfHourDuration()
    {
        // Arrange
        SolarPanel solarPanel = new SolarPanel(getStandardPanelConfig(4));

        SimulationStep step = SimulationStep.valueOf(DateTooling.SOMMER_SUN, Duration.ofMinutes(30));
        DeviceState deviceState = DeviceState.NO_STORAGE;
        EnergySystem system = EnergySystem.INIT;

        // Act
        SimulationStepResult result = solarPanel.simulate(step, system, deviceState);

        // Assert
        assertNotNull(result);
        assertEquals(Energy.ofKwh(2.0), result.system().produced()); // 4.0 kW * 0.5 hour = 2.0 kWh
        assertEquals(DeviceState.NO_STORAGE, result.deviceState());
    }

    @Test
    public void testSimulateWithZeroPowerProduction()
    {
        // Arrange
        SolarPanel solarPanel = new SolarPanel(getStandardPanelConfig(0));

        SimulationStep step = SimulationStep.valueOf(DateTooling.SOMMER_NIGHT, Duration.ofHours(2));
        DeviceState deviceState = DeviceState.NO_STORAGE;
        EnergySystem system = EnergySystem.INIT;

        // Act
        SimulationStepResult result = solarPanel.simulate(step, system, deviceState);

        // Assert
        assertNotNull(result);
        assertEquals(Energy.ZERO, result.system().produced());
        assertEquals(DeviceState.NO_STORAGE, result.deviceState());
    }

    @Test
    public void testSimulateWithNoSunlight()
    {
        // Arrange
        SolarPanel solarPanel = new SolarPanel(getStandardPanelConfig(5));

        SimulationStep step = SimulationStep.valueOf(DateTooling.SOMMER_NIGHT, Duration.ofHours(1));
        DeviceState deviceState = DeviceState.NO_STORAGE;
        EnergySystem system = EnergySystem.INIT;

        // Act
        SimulationStepResult result = solarPanel.simulate(step, system, deviceState);

        // Assert
        assertNotNull(result);
        assertEquals(Energy.ZERO, result.system().produced()); // No production due to weather
        assertEquals(DeviceState.NO_STORAGE, result.deviceState());
    }

    @Test
    public void testSimulateWithDefaultPanelEfficiency()
    {
        // Arrange - Test default 90% panel efficiency when not explicitly set
        DeviceConfig config = new DeviceConfig();
        config.setProduction(Power.ofKw(4.0)); // 4.0 kW max
        config.setPanelEfficiency(new Percentage(0.9)); // 90% (is default - but explicitly set for clarity)

        SolarPanel solarPanel = new SolarPanel(config);

        SimulationStep step = SimulationStep.valueOf(DateTooling.SOMMER_SUN, Duration.ofHours(1));
        DeviceState deviceState = DeviceState.NO_STORAGE;
        EnergySystem system = EnergySystem.INIT;

        // Act
        SimulationStepResult result = solarPanel.simulate(step, system, deviceState);

        // Assert
        assertNotNull(result);
        assertEquals(Energy.ofKwh(3.6), result.system().produced()); // 4.0 kW * 1 hour * 0.9 default efficiency = 3.6 kWh
        assertEquals(DeviceState.NO_STORAGE, result.deviceState());
    }

    @Test
    public void testTiltedPanelFollowsTheRadiationOnThePanel()
    {
        // Arrange - horizontal panel, so the radiation on the panel is direct + diffuse = 400 W/m²
        DeviceConfig config = getStandardPanelConfig(5.0);
        config.setTilt(0.0);
        WeatherForecast weather = new WeatherForecast()
        {
            @Override
            public Percentage getSunProbability(ZonedDateTime time)
            {
                return Percentage.ZERO;
            }

            @Override
            public Optional<Irradiance> getIrradiance(ZonedDateTime time)
            {
                return Optional.of(new Irradiance(300, 100, 60, 0));
            }
        };
        SimulationStep step = new SimulationStep(DateTooling.SOMMER_SUN, Duration.ofHours(1), new Forecasts(weather, FlatPriceService.GERMAN_RESIDENTIAL));

        // Act
        SimulationStepResult result = new SolarPanel(config).simulate(step, EnergySystem.INIT, DeviceState.NO_STORAGE);

        // Assert - 5 kW at 1000 W/m², so 2 kWh at 400 W/m² for one hour
        assertEquals(2000.0, result.system().produced().convert(EnergyUnits.WH).amount(), 0.001);
    }

    @Test
    public void testPanelWithoutTiltUsesTheSunProbability()
    {
        DeviceConfig config = getStandardPanelConfig(5.0);
        SimulationStep step = SimulationStep.valueOf(DateTooling.SOMMER_SUN, Duration.ofHours(1));
        SimulationStepResult result = new SolarPanel(config).simulate(step, EnergySystem.INIT, DeviceState.NO_STORAGE);
        assertEquals(Energy.ofKwh(5.0), result.system().produced());
    }

    @Test
    public void testProductionIsCutAtTheMaximumOutput()
    {
        DeviceConfig config = getStandardPanelConfig(0.45);
        config.setMaxOutput(Power.ofKw(0.38));
        SimulationStep step = SimulationStep.valueOf(DateTooling.SOMMER_SUN, Duration.ofHours(1));
        SimulationStepResult result = new SolarPanel(config).simulate(step, EnergySystem.INIT, DeviceState.NO_STORAGE);
        assertEquals(380.0, result.system().produced().convert(EnergyUnits.WH).amount(), 0.001);
    }

    @Test
    public void testCellTemperatureChangesTheProduction()
    {
        DeviceConfig config = getStandardPanelConfig(0.45);
        config.setTilt(0.0);
        config.setTemperatureCoefficient(-0.35);
        // 400 W/m² heat the cells by 10 K: 15 °C air gives 25 °C cells, 35 °C air gives 45 °C cells
        assertEquals(0.4, SolarPanel.getRelativeProduction(config, new Irradiance(300, 100, 60, 0, 15.0)), 0.0001);
        assertEquals(0.4 * (1 - 0.0035 * 20), SolarPanel.getRelativeProduction(config, new Irradiance(300, 100, 60, 0, 35.0)), 0.0001);
        assertEquals(0.4 * (1 + 0.0035 * 20), SolarPanel.getRelativeProduction(config, new Irradiance(300, 100, 60, 0, -5.0)), 0.0001);
        // without air temperature there is no correction
        assertEquals(0.4, SolarPanel.getRelativeProduction(config, new Irradiance(300, 100, 60, 0)), 0.0001);
    }
}