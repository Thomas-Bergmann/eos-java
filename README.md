# Energy System Simulation

* ![Build & Test](https://github.com/Thomas-Bergmann/eos-java/actions/workflows/build.yml/badge.svg)
* ![Dependencies](https://github.com/Thomas-Bergmann/eos-java/actions/workflows/depsubmission.yml/badge.svg)

This project is a re-implementation [Akkudoctor/EOS](https://github.com/Akkudoktor-EOS/EOS) in Java.

## Planned Features

- Device Setup
- Simulation Setup
- Simulation
- actions or configuration of energy system

## Getting Started

This section describes how a working copy of this project can be set up on your local machine for testing and development purposes. If you just want to use the library you can skip this part.

### Prerequisites
- [Java JDK 21](https://adoptium.net/temurin/releases/) needs to be installed and JAVA_HOME must be set

### Build and Testing
The test requires a InfluxDB, the docker-compose.yml creates that instance.

```
docker compose up
./gradlew test
```
Runs all JUnit-Tests specified in this project.

### Import of prices and telemetry

The service imports the day ahead prices (Energy Charts), the weather forecast (OpenMeteo) and the telemetry of the
Enphase installation into the InfluxDB. The Enphase configuration comes from environment variables (see `.envrc`).

```
./gradlew :service:quarkusBuild
java -jar service/build/quarkus-app/quarkus-run.jar daily
```

| Command | Description |
| --- | --- |
| `daily` (default) | imports prices since the last stored price until tomorrow, the weather forecast and the telemetry since the last stored value; at most `eos.enphase.import.max-weeks` (default 4) weeks per run. Stores the forecast from now until the end of tomorrow |
| `prices <from> <to>` | imports the day ahead prices of the days from (inclusive) until to (exclusive), e.g. `2025-01-01 2026-01-01` |
| `telemetry <from> <to>` | imports the Enphase telemetry backwards, starting with the latest week |
| `weather-history <from> <to>` | imports former forecasts of all weather models (OpenMeteo historical forecast API) for Apolda, Jena and Leipzig |
| `calibrate <from> <to> [model]` | fits tilt, azimuth and efficiency of the solar panels on the measured production with the former forecasts of a weather model (default `icon_d2`) |
| `simulation` | stores the forecast from now until the end of tomorrow |
| `simulation <from> <to>` | simulates a period as `hindcast-FROM_TO`, past days with the former forecasts of the weather model |

Forecasts are kept: each day gets its own simulation id `forecast-YYYY-MM-DD` in the bucket `metrics`. The tags
`issued` (day of the forecast) and `lead` (days ahead, 0 = same day, 1 = next day) allow to compare a forecast with the
measured values; the Grafana dashboard *Telemetry* shows the forecast of the day before (`lead == "1"`).

The raw values of several weather models (sunshine duration, radiation, cloud cover, visibility) are stored in the
measurement `weather_model` (bucket `forecast`) with the tags `station`, `model`, `kind` (`forecast` or `history`) and
`issued`. `daily` imports the forecast of all models (`eos.weather.models`), `weather-history` the former forecasts.
Each value is stored at the start of the hour it describes. The forecast simulation uses the model
`eos.simulation.weather.model` (default `icon_d2`, the best model for the installation) at the weather station of the
installation; the panels calculate the radiation on their surface (see [configuration](README-configuration.md)).

`daily` is meant to run once a day, e.g. by cron or a systemd timer, after the day ahead auction (around 13:00).
It returns exit code 1 if one of the imports failed.

## AI Support
- [AI Instructions](.claude/ai-intructions.md) for project context and guidelines
- [AI Project Summary](.claude/project-summary.md) for high-level overview