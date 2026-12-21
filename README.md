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
| `daily` (default) | imports prices since the last stored price until tomorrow, the weather forecast and the telemetry since the last stored value; at most `eos.enphase.import.max-weeks` (default 4) weeks per run |
| `prices <from> <to>` | imports the day ahead prices of the days from (inclusive) until to (exclusive), e.g. `2025-01-01 2026-01-01` |
| `telemetry <from> <to>` | imports the Enphase telemetry backwards, starting with the latest week |
| `simulation` | runs the simulation of today |

`daily` is meant to run once a day, e.g. by cron or a systemd timer, after the day ahead auction (around 13:00).
It returns exit code 1 if one of the imports failed.

## AI Support
- [AI Instructions](.claude/ai-intructions.md) for project context and guidelines
- [AI Project Summary](.claude/project-summary.md) for high-level overview