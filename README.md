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
| `.\gradlew windowsZip` | build the Windows program (`build/distributions/BetterThanBasic-windows.zip`) |
| `.\gradlew build` | compile, test and package (`build/distributions/`) |

### As a Windows program (.exe)

For people who should not need a terminal, Java or anything else installed. Build it on Windows with:

```powershell
.\gradlew windowsZip
```

Give others `build/distributions/BetterThanBasic-windows.zip`. They unzip it and double-click
`BetterThanBasic.exe`: the page opens in the browser, and a small window stays open to open the page
again or quit (closing it quits). The `.exe` needs the `app` and `runtime` folders next to it, so keep
the whole folder together; make a shortcut to put it on the desktop.

- Windows may warn about an unknown publisher the first time, because the program is not signed.
- Its data is in `%LOCALAPPDATA%\BetterThanBasic` (the **Open data folder** button), not in this
  project folder, so a new version can simply replace the old program folder. Use another folder
  with the environment variable `BTB_DATA_DIR`.
- To move athletes over from this project folder, quit both programs and copy `athletes/` and
  `athletes.txt` (and `sync-apps.json`, if you [sync](#sync-with-wahoo)) into that data folder.
- It uses port 8420, or the next free one, and can only be reached from the same computer.
- If something goes wrong, look in `log.txt` in the data folder.

### With Docker

Needs only Docker (Docker Desktop on Windows); no Java on the computer.

```powershell
docker compose up -d --build
```

Then open <http://localhost:8080>. Stop it with `docker compose down`.

- The container keeps everything (athletes, their settings and their uploaded rides) in this
  project folder, so it sees the same athletes as `run-server.ps1`. Don't run both at the same
  time. Use another folder: `$env:BTB_DATA = "D:\BetterThanBasic"`.
- Use another port: `$env:BTB_PORT = "9000"`.
- The page is reachable from other devices on your local network at
  `http://<computer-ip>:8080` (find the computer's local IP in your network settings).
  The app has no login, so only use this on a trusted network.

## What you can do

- **Calendar** – your rides on their dates with distance, time, speed, power and heart rate,
  plus weekly totals. Scroll to load earlier or later weeks.
- **Ride entered by hand** – for a ride that was not recorded: hover a day in the calendar (today or
  earlier) and click its **+**. The page that opens takes the start time, duration, distance, average and
  normalized power, average and max heart rate, average cadence, calories and elevation gain; leave what you
  don't know at 0. Without a normalized power the average power is used for it. The ride is saved like an
  upload (`athletes/<id>/rides/<year>/manual-<date>-<time>.json`), so the calendar, week totals, training load,
  dashboard totals and equipment km count it, and its IF and TSS are measured against your FTP or CP at the time.
  It has no recorded seconds, so no graphs, laps, best power or time in zones, and it never counts towards your
  FTP or CP. Its card in the calendar has a dashed icon; notes, distance, equipment and **Delete ride** work as
  for any ride. Not during a session with own files.
- **Ride page** – click a ride to open it on the **Summary** tab: elapsed, riding and paused time,
  distance, every average, maximum and minimum (power, heart rate, cadence, speed), NP, VI, IF,
  TSS, left/right balance, W′ (Critical Power and W′ from your best efforts in the 90 days up to the
  ride, the deepest W′ depletion, the lowest W′ balance, work above CP, and a W′ balance graph) and
  the best power for each duration in the whole ride and in each lap.
  The **Graphs** tab shows power, heart rate, speed and cadence; hover a graph to read the values.
  The **Laps** tab breaks the ride down lap by lap, and under the table one graph shows the whole
  ride, or the lap you click, with the metrics you choose drawn together.
  The **Equipment** tab chooses the bike, one of that bike's chains, wheelsets and tyres, and whether the ride was
  indoor or outdoor. By default those are the bike, chain, wheelset, tyres and standard in use when the ride started
  (set on the Equipment page).
  **Delete ride** (top right) deletes the ride from the server after asking: its training file (and any copy of the
  same ride in the rides folder), your notes, a typed-in distance and what was chosen on the Equipment tab; its km no
  longer count for its chain, wheelset and tyres. A ride fetched from Wahoo is not fetched again by later syncs (unless
  you disconnect the account and connect it again). In a session with own files it only removes the ride from the
  session: the file stays in your folder.
- **Dashboard** – your best power for every duration (1 s – 3 h) for the last 7, 42, 90 or
  365 days, all time or custom dates, compared with your best ever. Also shows an
  estimated FTP (95% of your best 20 minutes) or Critical Power (GoldenCheetah's envelope
  method: the 2-parameter curve touching your best 2–3:20 and 12–20 minute efforts), and a table of your seven
  Coggan power zones plus the sweet spot (88–94%), worked out from FTP or CP. FTP and CP only
  use the latest 42, 90 (default), 180 or 365 days of the chosen period, or the whole period, so
  old best efforts don't keep them high. FTP or CP for the tile and for the zones, and how far
  back they look, are chosen in the Athlete settings.
- **Upload** – rides get into the app by uploading them (or with *Sync*, below): in the Athlete menu
  (top right), upload `.fit` or `.json` files or a whole folder. Each file is saved with the athlete's other
  rides (`athletes/<id>/rides/<year>/`) and shows up on the calendar right away. A file whose name
  or ride is already saved is skipped, nothing is ever overwritten, and a ride saved both as FIT
  and JSON is shown once.
- **Sync** – *Sync with other services…* in the Athlete menu fetches the FIT files straight from the
  athlete's [Wahoo account](#sync-with-wahoo) and saves them like uploads.
- **Own files, this session only** – instead of uploading, *Use rides from a folder on this
  computer…* in the Athlete menu reads the rides from a folder on the athlete's own computer
  (Chrome or Edge). The browser sends each file once; the server works out the numbers and keeps
  only those, in memory: no file is saved. Opening a ride sends that one file again, to show it in
  full. The session ends with *End session*, when the tab is closed, after 2 hours unused, or when
  the server restarts; then its rides are forgotten and the folder has to be read again. The
  browser remembers the folder and the summaries it got back (in its own storage), so the next
  session only sends new or changed files. Notes, typed-in distances, equipment and settings are
  still saved for the athlete. While a session is open the top bar shows *own files*, and uploads
  are off.
- **Athletes** – in the same menu, switch between athletes, add new ones or rename them.
  Each athlete has their own rides.

### Sync with Wahoo

Wahoo only lets an app in that is registered with them, so you do that once for this program (it is
then set up for all athletes):

1. Open the sync page: *Sync with other services…* in the Athlete menu.
2. On [Wahoo's developer site](https://developers.wahooligan.com/applications), add an application
   with the redirect address the sync page shows (e.g. `https://localhost:8080/api/sync/callback`) and
   the scopes `user_read` and `workouts_read`.
3. Copy its client ID and client secret to the sync page and choose **Save**.

Then each athlete chooses **Connect to Wahoo**, logs in on Wahoo's own page (this program never sees
the password), and chooses **Sync now** whenever there are new rides.

- The redirect address must be written the same in both places. Wahoo only accepts one that starts
  with `https`, which this program does not have, so the browser shows an error page after the login:
  copy its address and paste it on the sync page to finish. This is only needed when connecting. It
  also works when the program runs on another port than in the redirect address (the `.exe` uses 8420,
  or the next free one).
- Only rides on a bike are fetched, latest first. Rides that are already here, e.g. uploaded before,
  are skipped, and nothing is ever overwritten.
- Wahoo allows a new application few requests (25 per 5 minutes, 100 per hour, 250 per day), so
  the first sync of many rides can take several visits. The page waits and goes on by itself while it
  is open, and otherwise the next sync goes on where the last one was.
- Wahoo does not pass on workouts that came to it from other services.
- **Disconnect** takes the access away again; the rides that were fetched stay.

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
| Rides (the uploaded and synced `.fit` and `.json` files, one sub-folder per year) | `athletes/<id>/rides/` |
| Settings (weight, thresholds) | `athletes/<id>/settings.properties` |
| Ride summaries, notes and typed-in distances | `athletes/<id>/ride-cache.db` |
| Equipment (bikes with their chains, wheelsets and tyres, the indoor/outdoor standard, and what was chosen for a ride) | `athletes/<id>/equipment.json` |
| The athlete's connected accounts: the access to them, and which rides were fetched | `athletes/<id>/sync.json` |
| List of athletes | `athletes.txt` |
| The applications registered at other services to sync with, for all athletes | `sync-apps.json` |
| Rides of a session with own files | only in the server's memory (summaries) until the session ends; the files stay on the athlete's computer, and their summaries are kept in the browser's storage |

The ride cache only remembers what was worked out from each file, so the files are not all read
on every start; delete it and it is rebuilt (only notes and typed-in distances are lost). All of
these are personal data and are ignored by git. Don't share `sync-apps.json` or a `sync.json`: they
hold the client secret and the access to the athlete's account, as plain text.

**Upgrading from the version with a training folder:** the first start copies every `.fit` and
`.json` file from the training folder an athlete had chosen into `athletes/<id>/rides/` (keeping
its sub-folders), once. The original folder is only read. If it cannot be found at that start (an
unplugged drive, or a Windows path inside Docker), the copy is tried again on the next start.

**Upgrading from the version with `training.db`:** the first start copies the notes and typed-in
distances out of `training.db` (and `athletes/<id>/training.db`). After that `training.db` and
`uploads/` are no longer used: upload the files in `uploads/`, check that the rides show up, then
delete them.

## How it is built

- **Backend** (`src/`, Java, no web framework): saves uploaded ride files in each athlete's own rides folder, reads them from there and
  does **all** calculations. One folder per subject:

  | Folder | Holds |
  |---|---|
  | `src/Fit` | finding and reading FIT and GoldenCheetah files and rides entered by hand (`ManualActivityFile`), the ride numbers (NP, IF, TSS …), JSON |
  | `src/Ftp` | FTP from the best 20 minutes, and training zones |
  | `src/CP` | Critical Power, W′ and PMax |
  | `src/Application` | best power per duration, ride summaries, graph data, calendar and dashboard, the console app |
  | `src/Athlete` | the athletes, their settings and rides folder, the ride cache (SQLite), and the in-memory sessions with own files (`Sessions`, `SessionRides`) |
  | `src/Equipment` | the athlete's bikes (when each was in use) and the parts that belong to each (`BikePart`: chains, wheelsets and tyres): the km stated for them and when, their last waxing and when each was in use; the indoor/outdoor standard (`IndoorOutdoor`) |
  | `src/Sync` | fetching rides from other services: one class per service (`WahooProvider`), and what is the same for all of them: logging in (`OAuth`), going through an account's rides step by step (`SyncRun`), and what is remembered of it (`SyncAccount`) |
  | `src/Server` | only the web server: each handler reads the request, calls the folders above and sends the answer |

  To sync with another service, write a class in `src/Sync` that implements `SyncProvider` (how to log
  in, list the rides and fetch a file there) and add it to `PROVIDERS` in `SyncService`. The sync page
  shows every service in that list, so the frontend stays as it is.
- **Frontend** (`frontend/`, plain HTML/CSS/JavaScript, no packages): only fetches the
  results from the backend and draws them. One folder per page, and inside it one folder per part
  of the page, each with its own `.js` and `.css`:

  | Folder | Holds |
  |---|---|
  | `frontend/Shared` | the look of every page, dates and numbers, API calls, the athlete menu and settings dialog, `Session/` (reading rides from a folder on the athlete's own computer for this session only), and `InfoTip/` (explanations as tool tips: give a heading or label `data-tip="…"` and it gets an "i" that shows the text) |
  | `frontend/Home` | the home page, the start page; `Welcome/` (the card with the welcome text), `TrainingLoad/` (the graph of CTL, ATL and TSB per day for the last 3 months, with an estimate for the next 2 weeks, from `/api/training-load/daily`), `EquipmentInUse/` (a card with the bike, chain, wheelset and tyres in use, their km and the time since the chain's last waxing) |
  | `frontend/Calendar` | the calendar page; `WeekSummary/` (the week's totals, CTL, ATL and TSB), `WorkoutCard/` (one training; a ride entered by hand has a dashed icon), `AddRide/` (the + on a day that opens the page to enter a ride by hand), `LoadChart/` (the collapsible weekly TSS / TSB / CTL chart at the bottom, from `/api/training-load`) |
  | `frontend/Dashboard` | the dashboard page; `PeriodPicker/`, `Tiles/`, `PowerCurve/`, `BestNumbers/`, `PowerZones/`, `TrainingLoad/` (today's CTL, ATL and TSB with their week trend) |
  | `frontend/Equipment` | the equipment page; `Bikes/` (add, name, choose and delete bikes: only the equipment of the bike shown there is listed), `Chains/` (add chains to that bike, their total km (the km stated plus the rides with them since, as worked out by the backend), their last waxing, and choose the one in use), `SinceWax/` (km since the last waxing in each chain's row, as worked out by the backend), `Wheels/` (the bike's wheelsets, like the chains but without waxing, and indoor rides do not count for them), `WheelTyre/` (the tick box and list in each wheelset's row that save which tyres are on it), `Tyres/` (the same for its sets of tyres, which can be tubeless with the date of the sealant), `DatedTick/` (the tick box with a date that chains and tyres use), `IndoorOutdoor/` (whether rides are indoor or outdoor by default from now on), `DeleteDialog/` (the popup that asks before a bike or chain is deleted, and tells what else that affects) |
  | `frontend/Ride` | the ride page; `Stats/` (tiles above the tabs), one folder per tab: `Summary/` (with `Notes/`, `DistanceEditor/`, `WPrimeBalance/`, `BestPower/`), `Graphs/`, `Laps/` (with `LapGraph/`), `Equipment/` (choose the chain of the ride, with `Bike/` for the bike, `Wheel/` and `Tyre/` for the wheelset and tyres and `IndoorOutdoor/` for indoor or outdoor), `Delete/` (the Delete ride button and the popup that asks first, telling what the backend says the deletion does), and `Charts/` for drawing shared by the tabs |
  | `frontend/ManualRide` | the page that enters a ride by hand on a day (`manual-ride.html?athlete=<id>#YYYY-MM-DD`): it sends the form to `/api/activities/manual`, and then opens the new ride's page |
  | `frontend/Sync` | the sync page; `Service/` (the panel of one service), `Setup/` (what to do at the service first, and the fields for its client ID and secret), `FinishLogin/` (finishing a login with the address of the page the browser could not open), `Progress/` (how far a sync is) |

  `frontend/index.html` only forwards to `Home/home.html` (or to the calendar for old `#YYYY-MM-DD`
  links); the logo on the left of the top bar links to the home page. Each page's own script
  (`home.js`, `calendar.js`, `dashboard.js`, `ride.js`, `manual-ride.js`) is loaded last and starts the page. A new ride tab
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
| `GET /api/training-load/daily` | CTL, ATL and TSB per day for the last 3 months, and estimated for the next 14 days from the average daily TSS of the last 28 days |
| `GET /api/activities` | all ride summaries |
| `POST /api/activities/manual?tz=<zone>` | save a ride entered by hand; the body is JSON `{date, time, hours, minutes, seconds, distanceKm, avgPower, normalizedPower, avgHeartRate, maxHeartRate, avgCadence, calories, elevationGainM}` (date and time in that time zone; 0 or empty = not known); answers `{ride}`, or 409 when a ride at that time is already saved |
| `GET /api/activities/{id}` | one ride, with the previous and next ride |
| `GET /api/activities/{id}/graph?points=N[&from=S&to=S]` | graph data for one ride, or only seconds S–S of it (e.g. a lap) |
| `GET /api/activities/{id}/laps` | lap breakdown for one ride |
| `GET /api/activities/{id}/analysis?points=N` | the ride's summary: all metrics, W′ balance, best power per lap |
| `GET /api/activities/{id}/equipment` | the bike and chain chosen for the ride and whether it was indoor or outdoor, and what can be chosen (only the chains of that bike) |
| `POST /api/activities/{id}/equipment?bike=<id>\|auto` | choose the bike of the ride (`auto`: the one in use when it started); another bike makes the chain automatic again |
| `POST /api/activities/{id}/equipment?chain=<id>\|none\|auto` | choose the chain of the ride, one of its bike (`auto`: the one in use on it when the ride started) |
| `POST /api/activities/{id}/equipment?wheel=<id>\|none\|auto` | choose the wheelset of the ride, one of its bike (`auto`: the one in use on it when the ride started), and with it the tyres saved on it; an indoor ride does not count for wheelsets |
| `POST /api/activities/{id}/equipment?tyre=<id>\|none\|auto` | choose the tyres of the ride, in the same way |
| `POST /api/activities/{id}/equipment?indoorOutdoor=indoor\|outdoor\|auto` | choose whether the ride was indoor or outdoor (`auto`: the standard when it started) |
| `GET /api/activities/{id}/deletion` | what deleting the ride would do: `{inSession, files, notes, km, chain, wheel, tyre}` (the files are paths inside the rides folder) |
| `POST /api/activities/{id}/delete` | delete the ride from the server: every file holding it, its notes, typed-in distance and equipment choices; in a session only the session forgets it |
| `GET /api/athletes/settings` / `POST …?weightKg=&…` | read or save an athlete's settings |
| `POST /api/upload?name=<file>` | upload a `.fit` or `.json` file (the body); it is saved in the athlete's rides folder |
| `POST /api/session/start` | start a session with own files: `{session, version}`; later requests carry `X-BetterThanBasic-Session: <session>` and then use the session's rides |
| `POST /api/session/files?name=<path>` | send a file of the own folder (the body): read in memory, only its summary is kept; answers the summary for the browser to keep |
| `POST /api/session/summaries?version=N` | send summaries kept from an earlier session, `{"<path>": "<summary>"}`; answers `needFiles`, the files to send instead |
| `GET /api/session/ride?id=` / `POST /api/session/open?id=` | which file holds a ride and whether it is read; send it to show the ride in full |
| `GET /api/session` / `POST /api/session/end` | how many rides the session holds (410 when it ended) / end it |
| `GET /api/sync` | the services to sync with, each with its setup (never the secret) and the state of the athlete's account, and the redirect address to register there |
| `POST /api/sync/app?service=wahoo` | save the application registered at a service: `{"clientId", "clientSecret", "redirectAddress"}` |
| `POST /api/sync/connect?service=` | start a login; answers the `address` of the service's page to log in on |
| `GET /api/sync/callback?state=&code=` | where the service sends the browser after the login; forwards to the sync page |
| `POST /api/sync/finish` | finish a login with the address the browser could not open, `{"address"}` |
| `POST /api/sync/start?service=` / `POST /api/sync/step?service=` | start fetching the new rides / do the next bit (one page of the list, or one ride); ask again while `running`, after `waitSeconds` |
| `POST /api/sync/disconnect?service=` | take away the access to the account; its rides stay |
| `GET /api/equipment` | the athlete's bikes (and which is in use), each with its chains: the km stated for them and `totalKm` (those plus the rides with them since), which one is in use and when each was, their last waxing and `sinceWax` (km and rides with the chain since then) |
| `GET /api/equipment/in-use` | the bike, chain, wheelset and tyres in use now, with their total km and, for a waxed chain, the km, rides and days since its last waxing, and for tubeless tyres the days since the sealant was put in |
| `POST /api/equipment/bikes?name=` | add a bike |
| `POST /api/equipment/bikes/name?id=&name=` | rename a bike |
| `POST /api/equipment/bikes/use?id=` | put a bike in use instead of the current one, from now |
| `POST /api/equipment/bikes/delete?id=` | delete a bike with its chains; rides chosen to be on it go back to automatic |
| `POST /api/equipment/chains/delete?id=` | delete a chain; rides chosen to be ridden with it go back to automatic |
| `POST /api/equipment/wheels?bike=&name=&km=` | add a wheelset to a bike, with the km already on it |
| `POST /api/equipment/wheels/use?id=` / `…/km?id=&km=` / `…/delete?id=` | put a wheelset in use on its bike, state its total km now, or delete it |
| `POST /api/equipment/wheels/tyre?id=&tyre=` | state which tyres are on a wheelset (empty: none); they then go in and out of use with it, and are taken off any other wheelset |
| `POST /api/equipment/tyres…` | the same four for sets of tyres; adding also takes `tubeless=` and `sealantDate=` |
| `POST /api/equipment/tyres/tubeless?id=&tubeless=&sealantDate=` | state whether tyres are tubeless and when the sealant was put in |
| `GET /api/equipment/deletion?bike=\|chain=\|wheel=\|tyre=` | what deleting that bike or part would do (its chains, whether it is in use, which rides lose it), shown before deleting |
| `POST /api/equipment/chains?bike=&name=&km=&waxed=&lastWaxed=` | add a chain to a bike, with the km already on it; `waxed=true` needs `lastWaxed=YYYY-MM-DD` |
| `POST /api/equipment/chains/use?id=` | put a chain in use on its bike instead of the current one, from now |
| `POST /api/equipment/chains/km?id=&km=` | state the total km on a chain now, the new starting point that later rides are added to |
| `POST /api/equipment/indoor-outdoor?standard=indoor\|outdoor` | make rides indoor or outdoor by default from now on |
| `POST /api/equipment/chains/wax?id=&waxed=&lastWaxed=` | state whether a chain is waxed and when it last was |
| `POST /api/reload` | look through the athlete's rides folder again |
| `POST /api/athletes?name=` | add an athlete |
| `POST /api/athletes/rename?athlete=&name=` | rename an athlete |

</details>
