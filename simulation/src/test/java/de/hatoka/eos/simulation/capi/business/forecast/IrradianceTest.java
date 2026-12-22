package de.hatoka.eos.simulation.capi.business.forecast;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class IrradianceTest
{
    @Test
    void testHorizontalPlaneGetsTheHorizontalRadiation()
    {
        Irradiance irradiance = new Irradiance(300, 100, 60, 0);
        assertEquals(400, irradiance.onPlane(0, 0), 0.001);
    }

    @Test
    void testTiltedPlaneFacingTheLowSunGetsMoreDirectRadiation()
    {
        // winter noon: sun 15° above the horizon in the south
        Irradiance irradiance = new Irradiance(150, 50, 75, 0);
        double south = irradiance.onPlane(55, 0);
        double north = irradiance.onPlane(55, 180);
        assertTrue(south > 2.5 * 200, "south facing panel " + south);
        assertTrue(north < 50, "north facing panel gets only diffuse light " + north);
    }

    @Test
    void testOnlyDiffuseLightNearTheHorizon()
    {
        Irradiance irradiance = new Irradiance(20, 40, 89, 0);
        assertEquals(40 * (1 + Math.cos(Math.toRadians(30))) / 2 + 60 * 0.2 * (1 - Math.cos(Math.toRadians(30))) / 2,
                        irradiance.onPlane(30, 0), 0.001);
    }
}
