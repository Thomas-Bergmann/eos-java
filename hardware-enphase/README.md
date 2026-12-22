# hardware-enphase

This subproject provides integration for reading telemetries from Enphase hardware via their http service.

## Important Classes
- `EnphaseTelemetry`: collects consumption, production, grid transfer and battery for a day or a week in a 15min interval

## Authentication

* your-client-id is the API client identifier for accessing the [Enphase Energy REST API](https://developer-v4.enphase.com/docs.html)
* redirect_uri must be the redirect URL registered for the application; localhost is rejected. The page itself does not need to work, the code can be taken from the URL
* open the browser and goto https://api.enphaseenergy.com/oauth/authorize?response_type=code&client_id=your-client-id&redirect_uri=https://www.hatoka.de/oauth/redirect_uri
* login with your Enphase account (solar installation is registered with)
* grab your authentication code from redirect url
* POST https://api.enphaseenergy.com/oauth/token?grant_type=authorization_code&redirect_uri=https://www.hatoka.de/oauth/redirect_uri&code=your_code with basic authentication (client id and secret)
* store the tokens on ./enphase_token.json (contains access and refresh token)
* the application refreshes the tokens itself; the refresh token is valid for one month, so the import must run at least monthly

## Rate limit

The API limits the requests per minute and per month (depending on the plan). The telemetry is imported with weekly
granularity: five requests return the 15min values of a week. The import waits one minute between weeks.
