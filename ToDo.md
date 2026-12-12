- - - - - - - - - - - - - - - - - - - - - - - - - - - - - - - - - - - - - - -
# About
- Add an about the program page to the program. 
- Add a way to show the version of the program in the about page.
- 


# Training compound
- For a longer period of time, add a way to show the CTL, ATL, and TSB.
- [Done] Add a way to show the CTL
- Add a way to show the ATL
- Add a way to show the TSB
- Add a graph to show the CTL, ATL, and TSB over time.


# File loading 
- [Done] Change the way the program loads fit files to actually load the fit files into a database and then extract the data from the database instead of loading the fit files every time.
- Add a way to save the data to a file.
- Add a way to load the data from a file.
- Add a way to edit the data after it has been saved.
- Add a way to delete the data after it has been saved.
- Add a way to view the data after it has been saved.
- [Done] When saving data make it so that it is for a single athlete



# Running the Application
- Add an EXE file for the front end to run the application.
- [Done] Make the application run through Docker so that it can be run on any platform, and on a server.
- Make the application automatically download new Fit files from Garmin Connect, Wahoo
- Make the application work faster at loading the data to view the ride data. 

# FrontEnd
- Make the application use Data from wearables
- Make the application show CTL, ATL, and TSB in the week summary. 
- Make the dashboard show the CTL, ATL, and TSB as a graph over time.
- Make the filename for the calender to calender.html instead of index.html
- Add a way to plan training sessions and show them in the calender.
- Add a way to manually add training sessions to the calender in the past.
- Add a way to get an overview of all the training sessions and the data from them. (CTL, ATL, TSB).
- Add a way to view the best power graph with time on x axis and power/weight on y axis in the graphical user interface.
- Auto sizes the page to the size of the window.
- Add a label to each Ride in the calender. 
- Add a label of where the ride took place. (example, "Aarhus, Denmark" or "Indoor") using the GPS data from the ride.


# Ride Analysis
- Map the ride. use Leaflet to show the route on a map.
  - use the gps data to show the route on a map.
  - show the elevation profile of the ride.
  - show the laps on the map when chosen to view the lap data.
- Add a way to quickly select equipment used for the ride, "Wheels and tyres", "Chain". 
  - Add a way to save equipment used for rides to quickly add them to future rides.
  - Add a way to view the equipment used for each ride in the Summary tab.
- Allow the user to change distance of a ride in the Summary tab. (example if the user rides indoor or the distance is not correct for some reason.)
- Make the rides use the calculated FTP/CP for the rides, with it being calculated from the last 90 days of rides. 
- Show the time in zones for the ride. (Time spent in each power zone, and time spent in each heart rate zone.)
- Add a way to specify the heart rate zones for the user. (Default to 5 zones, but allow the user to specify their own zones.)
- Add a way to specify the power zones for the user. (Default to 7 zones, but allow the user to specify their own zones.)
- Change the explanations in the Summary tab to be tooltips on the overall header. 
- Add a way of choosing parts of the training session to view the data from that part of the session.

  
# Equipment info - primarily for chain waxing purposes
- Add equipment to the user interface.
- Add a button to add new equipment to the user interface.
- Add groups of equipment to the user interface. (Wheels, Tyres, Chains, inside or outside, etc.)
- Add a way to show equipment kms and time used in a new dashboard called "Equipment info"
- Add a way to calculate the distance covered by chains to make waxing of chains easier to know when to wax them.
- Add a way to indicate a new waxing of a chain has occured. 
- Add a way to indicate that a chain needs rewaxing or replacing.

# Algorithms
- Add a way to use algorithms to label training sessions based on training zone data (example, if the training session is a recovery ride, or a tempo ride, or a threshold ride, etc.)
- Add a way to use algorithms to label training intensity based on the training as Pyramid, Polarized, Threshold, etc.
- Add a way to use algorithms to label training intensity based on the week as Pyramid, Polarized, Threshold, etc.