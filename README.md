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

- The container can only see folders you mount. Your training files are mounted at
  `/rides`: set `$env:BTB_RIDES = "D:\Rides"` before `docker compose up` (default: `rides/` in
  this project folder), then choose a folder under `/rides` in each athlete's settings.
- The container uses this project folder for its own files (athletes and their settings), so it
  sees the same athletes as `run-server.ps1`. Don't run both at the same time. Use another folder:
  `$env:BTB_DATA = "D:\BetterThanBasic"`.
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
  The **Equipment** tab chooses whether the ride was indoor or outdoor, and the chain it was ridden
  with. By default those are the standard and the chain in use when the ride started (set on the
  Equipment page).
- **Dashboard** – your best power for every duration (1 s – 3 h) for the last 7, 42, 90 or
  365 days, all time or custom dates, compared with your best ever. Also shows an
  estimated FTP (95% of your best 20 minutes) or Critical Power (GoldenCheetah's envelope
  method: the 2-parameter curve touching your best 2–3:20 and 12–20 minute efforts), and a table of your seven
  Coggan power zones plus the sweet spot (88–94%), worked out from FTP or CP. FTP and CP only
  use the latest 42, 90 (default), 180 or 365 days of the chosen period, or the whole period, so
  old best efforts don't keep them high. FTP or CP for the tile and for the zones, and how far
  back they look, are chosen in the Athlete settings.
- **Training folder** – in the Athlete menu (top right) → *Athlete settings*, type or browse to
  the folder holding the athlete's `.fit` and `.json` files (sub-folders are included). The
  files are read straight from there and existing files are never changed. Put new rides in the
  folder and press Reload on the calendar. A ride saved both as FIT and JSON is shown once.
- **Upload** – in the same menu, upload `.fit` or `.json` files or a whole folder. Each file is
  saved in the athlete's training folder (in its year sub-folder, e.g. `2026/`, when there is one)
  and shows up on the calendar right away. A file whose name or ride is already in the folder is
  skipped, and nothing is ever overwritten.
- **Athletes** – in the same menu, switch between athletes, add new ones or rename them.
  Each athlete has their own training folder.

### Console app

The original console app (`Main`) still works: FTP zones from a 20-minute test, analysing one
ride (summary, laps, graphs and tables) and analysing every ride in a folder (best power, FTP,
Critical Power from the best 3 + 20 min, PMax, W′, best heart rate). It only reads the files.

```powershell
powershell -ExecutionPolicy Bypass -File .\run-console.ps1
```

Or `.\gradlew runConsole`, or the **FTPCalc** run configuration in IntelliJ. IntelliJ needs to
know the project is built with Gradle: if it still shows it as a Maven project, open
`build.gradle.kts` and choose **Load Gradle Project** (or right-click it → *Link Gradle Project*).

## Where your data is

| What | Where |
|---|---|
| Rides | the training folder each athlete chose (uploads are saved there too) |
| Settings (weight, thresholds, training folder) | `athletes/<id>/settings.properties` |
| Ride summaries, notes and typed-in distances | `athletes/<id>/ride-cache.db` |
| Equipment (chains, the indoor/outdoor standard, and what was chosen for a ride) | `athletes/<id>/equipment.json` |
| List of athletes | `athletes.txt` |

The ride cache only remembers what was worked out from each file, so the files are not all read
on every start; delete it and it is rebuilt (only notes and typed-in distances are lost). All of
these are personal data and are ignored by git.

**Upgrading from the version with uploads:** the first start copies the notes and typed-in
distances out of `training.db` (and `athletes/<id>/training.db`). After that `training.db` and
`uploads/` are no longer used: point the athlete's training folder at your own ride files (or at
`uploads/`), check that the rides show up, then delete them.

## How it is built

- **Backend** (`src/`, Java, no web framework): reads the ride files from each athlete's folder (and saves uploads there) and
  does **all** calculations. One folder per subject:

  | Folder | Holds |
  |---|---|
  | `src/Fit` | finding and reading FIT and GoldenCheetah files, the ride numbers (NP, IF, TSS …), JSON |
  | `src/Ftp` | FTP from the best 20 minutes, and training zones |
  | `src/CP` | Critical Power, W′ and PMax |
  | `src/Application` | best power per duration, ride summaries, graph data, calendar and dashboard, the console app |
  | `src/Athlete` | the athletes, their settings and training folder, the ride cache (SQLite) |
  | `src/Equipment` | the athlete's chains: the km stated for them and when, their last waxing and when each was in use; the indoor/outdoor standard (`IndoorOutdoor`) |
  | `src/Server` | only the web server: each handler reads the request, calls the folders above and sends the answer |
- **Frontend** (`frontend/`, plain HTML/CSS/JavaScript, no packages): only fetches the
  results from the backend and draws them. One folder per page, and inside it one folder per part
  of the page, each with its own `.js` and `.css`:

  | Folder | Holds |
  |---|---|
  | `frontend/Shared` | the look of every page, dates and numbers, API calls, the athlete menu and settings dialog, and `InfoTip/` (explanations as tool tips: give a heading or label `data-tip="…"` and it gets an "i" that shows the text) |
  | `frontend/Home` | the home page, the start page; empty for now |
  | `frontend/Calendar` | the calendar page; `WeekSummary/` (the week's totals, CTL, ATL and TSB), `WorkoutCard/` (one training), `LoadChart/` (the collapsible weekly TSS / TSB / CTL chart at the bottom, from `/api/training-load`) |
  | `frontend/Dashboard` | the dashboard page; `PeriodPicker/`, `Tiles/`, `PowerCurve/`, `BestNumbers/`, `PowerZones/`, `TrainingLoad/` (today's CTL, ATL and TSB with their week trend) |
  | `frontend/Equipment` | the equipment page; `Chains/` (add chains, their total km (the km stated plus the rides with them since, as worked out by the backend), their last waxing, and choose the one in use), `SinceWax/` (km since the last waxing in each chain's row, as worked out by the backend), `IndoorOutdoor/` (whether rides are indoor or outdoor by default from now on); tyres and wheels are empty for now |
  | `frontend/Ride` | the ride page; `Stats/` (tiles above the tabs), one folder per tab: `Summary/` (with `Notes/`, `DistanceEditor/`, `WPrimeBalance/`, `BestPower/`), `Graphs/`, `Laps/` (with `LapGraph/`), `Equipment/` (choose the chain of the ride, with `IndoorOutdoor/` for indoor or outdoor), and `Charts/` for drawing shared by the tabs |

  `frontend/index.html` only forwards to `Home/home.html` (or to the calendar for old `#YYYY-MM-DD`
  links); the logo on the left of the top bar links to the home page. Each page's own script
  (`home.js`, `calendar.js`, `dashboard.js`, `ride.js`) is loaded last and starts the page. A new ride tab
  needs its folder, a tab and a section in `ride.html`, and a `registerPane()` call (see `Ride/ride-common.js`).

Only two libraries are used: Garmin's FIT SDK and SQLite (for the small ride cache).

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
| `GET /api/activities/{id}/equipment` | the chain chosen for the ride and whether it was indoor or outdoor, and what can be chosen |
| `POST /api/activities/{id}/equipment?chain=<id>\|none\|auto` | choose the chain of the ride (`auto`: the one in use when it started) |
| `POST /api/activities/{id}/equipment?indoorOutdoor=indoor\|outdoor\|auto` | choose whether the ride was indoor or outdoor (`auto`: the standard when it started) |
| `GET /api/athletes/settings` / `POST …?dataDirectory=<folder>&…` | read or save an athlete's settings |
| `GET /api/folders?path=<folder>` | the sub-folders of a folder (no path: the drives), for the folder picker |
| `POST /api/upload?name=<file>` | upload a `.fit` or `.json` file (the body) into the training folder |
| `GET /api/equipment` | the athlete's chains: the km stated for them and `totalKm` (those plus the rides with them since), which one is in use and when each was, their last waxing and `sinceWax` (km and rides with the chain since then) |
| `POST /api/equipment/chains?name=&km=&waxed=&lastWaxed=` | add a chain with the km already on it; `waxed=true` needs `lastWaxed=YYYY-MM-DD` |
| `POST /api/equipment/chains/use?id=` | put a chain in use instead of the current one, from now |
| `POST /api/equipment/chains/km?id=&km=` | state the total km on a chain now, the new starting point that later rides are added to |
| `POST /api/equipment/indoor-outdoor?standard=indoor\|outdoor` | make rides indoor or outdoor by default from now on |
| `POST /api/equipment/chains/wax?id=&waxed=&lastWaxed=` | state whether a chain is waxed and when it last was |
| `POST /api/reload` | look through the training folder again |
| `POST /api/athletes?name=` | add an athlete |
| `POST /api/athletes/rename?athlete=&name=` | rename an athlete |

</details>
