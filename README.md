# BetterThanBasic

A personal power-analysis tool for cycling, inspired by the old Today's Plan calendar.
It reads your FIT and GoldenCheetah JSON ride files and shows them in a web app.

## Start it

From the project folder.

**Windows** (PowerShell):

```powershell
powershell -ExecutionPolicy Bypass -File .\run-server.ps1
```

**macOS / Linux** (Terminal):

```sh
./run-server.sh
```

Then open <http://localhost:8080>. Stop the server with Ctrl+C.
Add `-Port 9000` (Windows) or `--port 9000` (macOS/Linux) to use another port.
On macOS/Linux, write `./gradlew` instead of `.\gradlew` in the commands below.

The project is built with Gradle through the wrapper, so only a Java 17+ is needed to start it.
The first run downloads Gradle, the libraries and (if none is installed) a JDK 25.
You can also use Gradle directly:

| Command | Does |
|---|---|
| `.\gradlew run` | start the web server on port 8080 |
| `.\gradlew run --args="9000"` | start it on another port |
| `.\gradlew runConsole` | start the console app (`Main`) |
| `.\gradlew test` | run the tests |
| `.\gradlew build` | compile, test and package (`build/distributions/`) |

### With Docker

Needs only Docker (Docker Desktop on Windows); no Java on the computer.

```powershell
docker compose up -d --build
```

Then open <http://localhost:8080>. Stop it with `docker compose down`.

- The container uses this project folder as its data folder, so it sees the same `training.db`,
  `uploads/` and athletes as `run-server.ps1`. Don't run both at the same time.
- Use another data folder: `$env:BTB_DATA = "D:\Rides"` before `docker compose up`.
- Use another port: `$env:BTB_PORT = "9000"`.
- The page is reachable from other devices on your local network at
  `http://<computer-ip>:8080` (find the computer's local IP in your network settings).
  The app has no login, so only use this on a trusted network.

## What you can do

- **Calendar** – your rides on their dates with distance, time, speed, power and heart rate,
  plus weekly totals. Scroll to load earlier or later weeks.
- **Ride page** – click a ride to open it on the **Summary** tab: elapsed, riding and paused time,
  distance, every average, maximum and minimum (power, heart rate, cadence, speed), NP, VI, IF,
  TSS, left/right balance, W′ (Critical Power and W′ from your best efforts in the 90 days up to the
  ride, the deepest W′ depletion, the lowest W′ balance, work above CP, and a W′ balance graph) and
  the best power for each duration in the whole ride and in each lap.
  The **Graphs** tab shows power, heart rate, speed and cadence; hover a graph to read the values.
  The **Laps** tab breaks the ride down lap by lap, and under the table one graph shows the whole
  ride, or the lap you click, with the metrics you choose drawn together.
- **Dashboard** – your best power for every duration (1 s – 3 h) for the last 7, 42, 90 or
  365 days, all time or custom dates, compared with your best ever. Also shows an
  estimated FTP (95% of your best 20 minutes) or Critical Power (GoldenCheetah's envelope
  method: the 2-parameter curve touching your best 2–3:20 and 12–20 minute efforts), and a table of your seven
  Coggan power zones plus the sweet spot (88–94%), worked out from FTP or CP. FTP and CP only
  use the latest 42, 90 (default), 180 or 365 days of the chosen period, or the whole period, so
  old best efforts don't keep them high. FTP or CP for the tile and for the zones, and how far
  back they look, are chosen in the Athlete settings.
- **Upload** – in the Athlete menu (top right), upload `.fit` or `.json` files or a whole
  folder. Rides that are already stored are skipped.
- **Athletes** – in the same menu, switch between athletes, add new ones or rename them.
  Each athlete has their own rides.

### Console app

The original console app (`Main`) still works on the same `training.db`: FTP zones from a
20-minute test, analysing one ride (summary, laps, graphs and tables) and analysing every stored
ride (best power, FTP, Critical Power from the best 3 + 20 min, PMax, W′, best heart rate).

```powershell
powershell -ExecutionPolicy Bypass -File .\run-console.ps1
```

Or `.\gradlew runConsole`, or the **FTPCalc** run configuration in IntelliJ. IntelliJ needs to
know the project is built with Gradle: if it still shows it as a Maven project, open
`build.gradle.kts` and choose **Load Gradle Project** (or right-click it → *Link Gradle Project*).

## Where your data is

| What | Where |
|---|---|
| First athlete's rides | `training.db` and `uploads/` |
| Other athletes | `athletes/<name>/` |
| List of athletes | `athletes.txt` |

All of these are personal data and are ignored by git.

## How it is built

- **Backend** (`src/`, Java, no web framework): reads ride files, stores them in SQLite and
  does **all** calculations. One folder per subject:

  | Folder | Holds |
  |---|---|
  | `src/Fit` | reading FIT and GoldenCheetah files, the SQLite database, the ride numbers (NP, IF, TSS …), JSON |
  | `src/Ftp` | FTP from the best 20 minutes, and training zones |
  | `src/CP` | Critical Power, W′ and PMax |
  | `src/Application` | best power per duration, ride summaries, graph data, calendar and dashboard, the console app |
  | `src/Athlete` | the athletes, their data folders and settings, uploading rides |
  | `src/Server` | only the web server: each handler reads the request, calls the folders above and sends the answer |
- **Frontend** (`frontend/`, plain HTML/CSS/JavaScript, no packages): only fetches the
  results from the backend and draws them.

Only two libraries are used: Garmin's FIT SDK and SQLite.

<details>
<summary>API reference</summary>

Every request takes `?athlete=<id>` (default: the first athlete). A ride's id is its start time
in milliseconds. Changing requests need the header `X-BetterThanBasic-Upload: 1`.

| Request | Answer |
|---|---|
| `GET /api/athletes` | the athletes |
| `GET /api/calendar?from=YYYY-MM-DD&weeks=N` | rides per day and totals per week |
| `GET /api/dashboard?period=7\|42\|90\|365\|all` or `?from=…&to=…` | best power and totals for a period |
| `GET /api/activities` | all ride summaries |
| `GET /api/activities/{id}` | one ride, with the previous and next ride |
| `GET /api/activities/{id}/graph?points=N[&from=S&to=S]` | graph data for one ride, or only seconds S–S of it (e.g. a lap) |
| `GET /api/activities/{id}/laps` | lap breakdown for one ride |
| `GET /api/activities/{id}/analysis?points=N` | the ride's summary: all metrics, W′ balance, best power per lap |
| `POST /api/upload?name=<file>` | upload a `.fit` or `.json` file |
| `POST /api/reload` | re-read the database |
| `POST /api/athletes?name=` | add an athlete |
| `POST /api/athletes/rename?athlete=&name=` | rename an athlete |

</details>
