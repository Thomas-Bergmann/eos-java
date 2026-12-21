package de.hatoka.eos.persistence.capi.weather;

/**
 * Weather stations with their MeteoMedia station numbers and geographic coordinates for OpenMeteo API.
 */
public enum WeatherStation
{
    APOLDA("095550", 51.0262, 11.5164),
    LEIPZIG_STADTWERKE("104700", 51.3397, 12.3731),
    // location of the installation (city center), station number of Jena (Sternwarte), WMO 10554
    JENA("105540", 50.93, 11.59);

    private final String stationNumber;
    private final double latitude;
    private final double longitude;

    WeatherStation(String stationNumber, double latitude, double longitude)
    {
        this.stationNumber = stationNumber;
        this.latitude = latitude;
        this.longitude = longitude;
    }

    public String getStationNumber()
    {
        return stationNumber;
    }

    public double getLatitude()
    {
        return latitude;
    }

    public double getLongitude()
    {
        return longitude;
    }
}
