- - - - - - - - - - - - - - - - - - - - - - - - - - - - - - - - - - - - - - -
# About
- Add an about the program page to the program. 
- Add a way to show the version of the program in the about page.
- Add a way to show the copyright information in the about page.


# Running the Application
- [Done] Add an EXE file for the front end to run the application.
- [Done] Make the application run through Docker so that it can be run on any platform, and on a server.
- [Done] Add a way to sync the rides (Fit files) from a Wahoo account, built so that more services can be added.
- Make the application automatically download new Fit files from Garmin Connect, Wahoo
- Make it possible to delete an activity. 
- Make it possible to delete an athlete and their data from the application. (For example if the athlete is no longer using the application.)


# FrontEnd
- Make the application use Data from wearables
- [Done] Make the application show CTL, ATL, and TSB in the week summary. 
- [Done] Make the homepage show the CTL, ATL, and TSB as a graph over time.
- Make the filename for the calender to calender.html instead of index.html
- [Done] Add a way to manually add training sessions to the calender in the past.
- [Done] Add a way to get an overview of all the training sessions and the data from them. (CTL, ATL, TSB).
- Add a way to view the best power graph with time on x axis and power/weight on y axis in the graphical user interface.
- [Done] Make a homepage for the application. 
- [Done] Make the logo for the application be a link to the homepage.


# Homepage
- Add a better way to show the CTL, ATL, and TSB. 
- Show all your bikes with their equipment and their total kms ridden.
- Show a summary of the last activity, with the ability to click into it and view the data from that activity.
- 

# Ride Analysis
- Map the ride. use Leaflet to show the route on a map.
  - use the gps data to show the route on a map.
  - show the elevation profile of the ride.
  - show the laps on the map when chosen to view the lap data.
- [Done] Add a way to quickly select equipment used for the ride, "Wheels and tyres", "Chain". 
  - [Done] Add a way to save equipment used for rides to quickly add them to future rides.
  - [Done] Add a way to view the equipment used for each ride in the Summary tab.
- [Done] Allow the user to change distance of a ride in the Summary tab. (example if the user rides indoor or the distance is not correct for some reason.)
- [Done] Make the rides use the calculated FTP/CP for the rides, with it being calculated from the last 90 days of rides. 
- [Done] Show the time in zones for the ride. (Time spent in each power zone, and time spent in each heart rate zone.)
- Add a way to specify the heart rate zones for the user. (Default to 5 zones, but allow the user to specify their own zones.)
- Add a way to specify the power zones for the user. (Default to 7 zones, but allow the user to specify their own zones.)
- [Done] Change the explanations in the Summary tab to be tooltips on the overall header. 
- Add a way of choosing parts of the training session to view the data from that part of the session.
- Add a way to include self reported data from the user, such as RPE, fatigue, soreness and Self evaluated performance for each training session.
- 

  
# Equipment info - primarily for chain waxing purposes
- [Done] Add equipment to the user interface.
- [Done] Add a button to add new equipment to the user interface.
- [Done] Add groups of equipment to the user interface. (Wheels, Tyres, Chains, inside or outside, etc.)
  - [Done] bikes
  - [Done] chains
  - [Done] wheels
  - [Done] tyres
  - [Done] inside or outside
- [Done] Add a way to show equipment kms and time used in a new dashboard called "Equipment info"
- [Done] Add a way to calculate the distance covered by chains to make waxing of chains easier to know when to wax them.
- [Done] Add a way to indicate if a tyre is a tubeless tyre or not.
- [Done] Add a way to show how old the sealent is if its a tubeless tyre. 
- Add a way to indicate a new waxing of a chain has occured. 
- Add a way to indicate that a chain needs rewaxing or replacing.
- [Done] Fix the total kms for a chain on a secondary bike, not showing the total kms for that chain, the kms since last waxing is higher than the total kms for that chain.
- [Done] Save a tyre and wheel together, so that when wheels change the tyre is changed with it. 

# Consider
- [Done] change the way files are loaded again, as it is very slow, and there needs to be a simple way when running on a server to load the files into the application. 
- [Done] There needs to be a way of still uploading to the server. 
- Login Screen for the application, so that multiple users can use the same server.
- Adding aditional training types to the application, such as swimming, running, strength training, and other sports.
- Adding a way to include non exercise sessions, such as Heat training (Sauna), Altitude training, and alike. 


# Training planning
- Add a way to make a plan for a single training session. 
- Add a way to save single training sessions, to be used later. 
- Add a way to add a training to the calendar, and have it show up in the calendar.
- Add the planned training sessions to the CTL, ATL, and TSB calculations, so that the user can see how the planned training will affect their training load.
- Add a different page for a planned training session.
- 