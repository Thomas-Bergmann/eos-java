package de.hatoka.eos.service;

import de.hatoka.eos.persistence.capi.usage.UsageDao;
import de.hatoka.eos.persistence.capi.usage.UsagePO;
import de.hatoka.eos.persistence.capi.weather.WeatherModelDao;
import de.hatoka.eos.persistence.capi.weather.WeatherModelValues;
import de.hatoka.eos.persistence.capi.weather.WeatherStation;
import de.hatoka.eos.simulation.capi.business.config.DeviceConfig;
import de.hatoka.eos.simulation.capi.business.config.InstallationConfig;
import de.hatoka.eos.simulation.capi.business.device.DeviceType;
import de.hatoka.eos.simulation.capi.business.forecast.Irradiance;
import de.hatoka.eos.simulation.internal.business.config.ConfigurationLoader;
import de.hatoka.eos.simulation.internal.business.devices.SolarPanel;
import de.hatoka.eos.simulation.internal.business.forecast.SunPosition;
import de.hatoka.eos.simulation.internal.business.forecast.WeatherModelForecast;
import de.hatoka.eos.units.capi.EnergyUnits;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.ToDoubleFunction;

/**
 * Fits tilt, azimuth and efficiency of the solar panels on the measured production: the radiation on the panel is
 * calculated like in the simulation from the former forecasts of a weather model.
 */
@Singleton
public class PanelCalibration
{
    private static final Logger LOGGER = LoggerFactory.getLogger(PanelCalibration.class);
    private static final ZoneId ZONE_OF_BERLIN = ZoneId.of("Europe/Berlin");
    // hourly values of the weather model are averages, so the sun position is taken in the middle of the hour
    private static final Duration HALF_HOUR = Duration.ofMinutes(30);

    /**
     * @param time start of the hour
     * @param measured measured production in kWh
     * @param irradiance radiation of the weather model and sun position in the middle of the hour
     */
    record Hour(Instant time, double measured, Irradiance irradiance)
    {
    }

    /**
     * @param tilt tilt in degrees
     * @param azimuth azimuth in degrees (0 = south)
     * @param factor production in kW at 1000 W/m² on the panel
     * @param rmse root mean square error per hour in kWh
     * @param maeDay mean absolute error per day in kWh
     */
    record Fit(int tilt, int azimuth, double factor, double rmse, double maeDay)
    {
    }

    @Inject
    UsageDao usageDao;
    @Inject
    WeatherModelDao weatherModelDao;
    @Inject
    ConfigurationLoader configurationLoader;

    /**
     * Logs the best orientations and the resulting configuration of the panels.
     * @param from first day (inclusive)
     * @param to last day (exclusive)
     * @param model weather model, e.g. icon_d2
     */
    public void calibrate(LocalDate from, LocalDate to, String model) throws Exception
    {
        InstallationConfig config = configurationLoader.loadInstallation("installation-without-car.yaml");
        WeatherStation station = config.getWeatherStation();
        Instant start = from.atStartOfDay(ZONE_OF_BERLIN).toInstant();
        Instant end = to.atStartOfDay(ZONE_OF_BERLIN).toInstant();
        List<Hour> hours = collectHours(usageDao.get(start, end), weatherModelDao.get(station, model, start, end), station);
        LOGGER.info("Calibrating {} hours with {} at {}", hours.size(), model, station);
        List<Fit> fits = fit(hours);
        fits.stream().limit(5).forEach(f -> LOGGER.info("tilt {} azimuth {}: {} kW at 1000 W/m², error per hour {} kWh, per day {} kWh",
                        f.tilt(), f.azimuth(), round(f.factor()), round(f.rmse()), round(f.maeDay())));
        Fit best = fits.getFirst();
        double nominal = config.getDevices().stream()
                               .filter(d -> d.getType() == DeviceType.SOLAR_PANEL)
                               .mapToDouble(d -> d.getProduction().amount() * Math.max(1, d.getCount()))
                               .sum();
        LOGGER.info("Proposal for the solar panels ({} kW nominal): tilt: {}, azimuth: {}, panelEfficiency: {}", round(nominal), best.tilt(),
                        best.azimuth(), round(best.factor() / nominal));
        List<DeviceConfig> panels = config.getDevices().stream().filter(d -> d.getType() == DeviceType.SOLAR_PANEL && d.getTilt() != null).toList();
        if (!panels.isEmpty())
        {
            Fit configured = fitEfficiency(hours, panels);
            LOGGER.info("Configured orientation of the panels: panelEfficiency: {}, error per hour {} kWh, per day {} kWh", round(configured.factor()),
                            round(configured.rmse()), round(configured.maeDay()));
            Map<Integer, List<Hour>> months = new TreeMap<>();
            hours.forEach(h -> months.computeIfAbsent(h.time().atZone(ZONE_OF_BERLIN).getMonthValue(), m -> new ArrayList<>()).add(h));
            months.forEach((month, monthHours) -> LOGGER.info("month {}: panelEfficiency {} ({} hours)", month,
                            round(fitEfficiency(monthHours, panels).factor()), monthHours.size()));
        }
    }

    /**
     * Fits only the efficiency for the configured panels (tilt, azimuth, nominal production and maximum output of each
     * panel group). The maximum output cuts the production, so the efficiency is searched instead of solved.
     * @return fit with the efficiency as factor
     */
    static Fit fitEfficiency(List<Hour> hours, List<DeviceConfig> panels)
    {
        Fit best = null;
        for (int permille = 500; permille <= 1100; permille += 5)
        {
            double efficiency = permille / 1000.0;
            double[] predicted = hours.stream().mapToDouble(hour -> production(hour, panels, efficiency)).toArray();
            Fit fit = errors(hours, 0, 0, efficiency, predicted);
            if (best == null || fit.rmse() < best.rmse())
            {
                best = fit;
            }
        }
        return best;
    }

    /**
     * @return production of all panels in the hour in kWh, each panel cut at its maximum output
     */
    private static double production(Hour hour, List<DeviceConfig> panels, double efficiency)
    {
        double result = 0;
        for (DeviceConfig panel : panels)
        {
            double perPanel = panel.getProduction().amount() * efficiency * SolarPanel.getRelativeProduction(panel, hour.irradiance());
            if (panel.getMaxOutput() != null)
            {
                perPanel = Math.min(perPanel, panel.getMaxOutput().amount());
            }
            result += perPanel * Math.max(1, panel.getCount());
        }
        return result;
    }

    private static double round(double value)
    {
        return Math.round(value * 100) / 100.0;
    }

    static List<Hour> collectHours(Map<Instant, UsagePO> usages, List<WeatherModelValues> modelValues, WeatherStation station)
    {
        Map<Instant, Double> measured = new TreeMap<>();
        usages.forEach((time, usage) -> {
            if (usage.getProduction() != null)
            {
                measured.merge(time.truncatedTo(ChronoUnit.HOURS), usage.getProduction().convert(EnergyUnits.K_WH).amount(), Double::sum);
            }
        });
        Map<Instant, Map<String, Double>> history = new HashMap<>();
        modelValues.stream().filter(v -> WeatherModelValues.KIND_HISTORY.equals(v.kind())).forEach(v -> history.put(v.time(), v.values()));
        List<Hour> result = new ArrayList<>();
        measured.forEach((time, kwh) -> {
            Map<String, Double> values = history.get(time);
            if (values != null && values.get(WeatherModelForecast.FIELD_DIRECT) != null && values.get(WeatherModelForecast.FIELD_DIFFUSE) != null)
            {
                SunPosition sun = SunPosition.of(station.getLatitude(), station.getLongitude(), time.plus(HALF_HOUR));
                result.add(new Hour(time, kwh, new Irradiance(values.get(WeatherModelForecast.FIELD_DIRECT),
                                values.get(WeatherModelForecast.FIELD_DIFFUSE), sun.zenith(), sun.azimuth(),
                                values.getOrDefault(WeatherModelForecast.FIELD_TEMPERATURE, Double.NaN))));
            }
        });
        return result;
    }

    /**
     * @return fits of all tested orientations, best first (smallest error per hour)
     */
    static List<Fit> fit(List<Hour> hours)
    {
        if (hours.isEmpty())
        {
            throw new IllegalArgumentException("No hours with measured production and radiation");
        }
        List<Fit> fits = new ArrayList<>();
        for (int tilt = 0; tilt <= 70; tilt += 5)
        {
            for (int azimuth = -90; azimuth <= 90; azimuth += 15)
            {
                int panelTilt = tilt;
                int panelAzimuth = azimuth;
                fits.add(fit(hours, tilt, azimuth, hour -> hour.irradiance().onPlane(panelTilt, panelAzimuth) / 1000.0));
            }
        }
        fits.sort(Comparator.comparingDouble(Fit::rmse));
        return fits;
    }

    /**
     * Fits the factor between measured production and predictor with least squares.
     */
    private static Fit fit(List<Hour> hours, int tilt, int azimuth, ToDoubleFunction<Hour> predictor)
    {
        double[] onPanel = hours.stream().mapToDouble(predictor).toArray();
        double product = 0;
        double square = 0;
        for (int i = 0; i < onPanel.length; i++)
        {
            product += hours.get(i).measured() * onPanel[i];
            square += onPanel[i] * onPanel[i];
        }
        double factor = square > 0 ? product / square : 0;
        double[] predicted = new double[onPanel.length];
        for (int i = 0; i < onPanel.length; i++)
        {
            predicted[i] = factor * onPanel[i];
        }
        return errors(hours, tilt, azimuth, factor, predicted);
    }

    private static Fit errors(List<Hour> hours, int tilt, int azimuth, double factor, double[] predicted)
    {
        double squaredError = 0;
        Map<LocalDate, double[]> days = new HashMap<>();
        for (int i = 0; i < predicted.length; i++)
        {
            double measured = hours.get(i).measured();
            squaredError += (measured - predicted[i]) * (measured - predicted[i]);
            double[] day = days.computeIfAbsent(hours.get(i).time().atZone(ZONE_OF_BERLIN).toLocalDate(), d -> new double[2]);
            day[0] += measured;
            day[1] += predicted[i];
        }
        double maeDay = days.values().stream().mapToDouble(d -> Math.abs(d[0] - d[1])).average().orElse(0);
        return new Fit(tilt, azimuth, factor, Math.sqrt(squaredError / predicted.length), maeDay);
    }
}
