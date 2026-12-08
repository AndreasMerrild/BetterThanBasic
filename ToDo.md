- - - - - - - - - - - - - - - - - - - - - - - - - - - - - - - - - - - - - - -
- Input objects
  - [Done] Change the way it takes the FTP to be user input
  - [Done] Change the way it takes the weight to be user input.
  - [Done] Change the way the name is input. 

# Power Based
- [Done] Add a way to load fit files and extract the data from them.
- [Done] Add a way to view the powerdata from the fit files as a graph.
- [Done] Add a way to load a folder of fit files and extract the data from them.
- [Done] Add a way to view the best power graph with time on x axis and power on y axis.
- [Done] Add a way to view the best power graph with time on x axis and power/weight on y axis.
- [Done] Add a table view of best power data. 
- [Done] Add a table view of best power/weight data.
- [Done] Added a way to get FTP from the best 20 minute power over the entire history of fit files loaded.
- [Done] Add a way to show TSS
- [Done] Add a way to show IF
- [Done] Add a way to show the NP
- [Done] Add a way to show the VI
- [Done] Add a way to show the best power for each duration of time. 
  - [Done] Last 90 days
  - [Done] Last 30 days
  - [Done] Last 7 days
- [Done] Add a way of determining the Critical Power from the best power for each duration of time. 
  - [Done] Last 90 days
  - [Done] Last 30 days
  - [Done] Last 7 days
- [Done] Add a way of determining the PMax for the Critical Power
- [Done] Add a way to establish the w´ (watt prime) value for the Critical Power
- [Done] Add a way to establish the w´ balance for the Critical Power
- [Done] Add a way to establish the w´ balance for the Critical Power over time.
- [Done] Add a way to establish the w´ balance for the Critical Power over time with a graph.
- [Done] Add a table of data on each lap in the fit file. (Averages and Max)


# Training compound
- For a longer period of time, add a way to show the CTL, ATL, and TSB.
- Add a way to show the CTL
- Add a way to show the ATL
- Add a way to show the TSB
- Add a graph to show the CTL, ATL, and TSB over time.

# Heart Rate based
- [Done] Add a way to show the HR Graph over time.
- [Done] Add a way to show the HR Graph over time with the power data.
- [Done] Add a way to show the HR Graph over time with the power data and the cadence data
- [Done] Add a way to show the Avg HR, Max HR, and Min HR for the entire fit file.
- [Done] Add a way to show the Avg HR, Max HR, and Min HR for each lap
- [Done] Add a way to show the highest HR for each duration of time. 
  - [Done] Per session
  - [Done] Per All sessions

# Cadence based
- [Done] Add a way to show the Cadence Graph over the session.
- [Done] Add a way to show the avg cadence, max cadence, and min cadence for the entire session.
- [Done] Add a way to show the avg cadence, max cadence, and min cadence for each lap

# File loading 
- [Done] Change the way the program loads fit files to actually load the fit files into a database and then extract the data from the database instead of loading the fit files every time.
- Add a way to save the data to a file.
- Add a way to load the data from a file.
- Add a way to edit the data after it has been saved.
- Add a way to delete the data after it has been saved.
- Add a way to view the data after it has been saved.
- When saving data make it so that it is for a single athlete


# Graphical Interface
- [Done] Add a graphical user interface to the program.
- [Done] Add a calender function that shows the preavious training sessions. 
- [Done] Add a way to click into a training session and view the data from that session.
- Add a way of choosing parts of the training session to view the data from that part of the session.
- Add a way to get an overview of all the training sessions and the data from them. (CTL, ATL, TSB). 
- Add a way to quickly get a Critical Power Curve from the latest 90 days of training sessions.
- Add a way to quickly get a Critical Power Curve from the latest 30 days of training sessions.
- Add a way to quickly get a Critical Power Curve from the latest 7 days of training sessions.
- Add a way to quickly get a Functional Threshold Power from the latest 90 days of training sessions.
- Add a way to quickly get a Functional Threshold Power from the latest 30 days of training sessions.
- Add a way to quickly get a Functional Threshold Power from the latest 7 days of training sessions.
- [Done] Add a way to view the data as a graph in the graphical user interface.
- [Done] Add a way to view the data as a table in the graphical user interface.
- Add a way to view the all data as a graph.
- Add a way to view the all data in a table.
- [Done] Add a way to load fit files and extract the data from them in the graphical user interface.
- [Done] Add a way to view the powerdata from the fit files as a graph in the graphical user interface. 
- [Done] Add a way to view the best power graph with time on x axis and power on y axis in the graphical user interface.
- Add a way to view the best power graph with time on x axis and power/weight on y axis in the graphical user interface.


# Running the Application
- Add an EXE file for the front end to run the application.
- Make the application run through Docker so that it can be run on any platform, and on a server.
- Make the application automatically download new Fit files from Garmin Connect, Wahoo
- 

# FrontEnd
- Make the application use Data from wearables
- Make the application show CTL, ATL, and TSB in the week summary. 
- Make the dashboard show the CTL, ATL, and TSB as a graph over time.


# Ride Analysis
- [Done] Add a way to view the Lap data for each lap in the fit file. As a new tab. 
- [Done] Add a way to show the power numbers for each duration of time for each lap in the fit file. (In the Summary tab.)
- [Done] Add a view that shows all the metrics. (The Summary tab, the default view of a ride.)
  - avg. power
  - max. power
  - avg. cadence
  - max. cadence
  - avg. heart rate
  - max. heart rate
  - avg. speed
  - max. speed
  - distance
  - time
  - time paused
  - normalized power
  - intensity factor
  - training stress score
  - W' depletion score
  - W' balance
  - left/right balance
- [Done] There needs to be a field where the user can input notes on the ride in the Summary tab, and this needs to be saved to the database and shown when the ride is viewed again.
- Map the ride. use Leaflet to show the route on a map.
  - use the gps data to show the route on a map.
  - show the elevation profile of the ride.
  - show the laps on the map when chosen to view the lap data.
