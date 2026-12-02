# Knights Armor

A map-based campus awareness app for UCF, made by students for students.

UCF is a huge campus, and things like police activity, protests, construction, gas leaks and bad weather can come up with little warning. Right now that information is spread across UCF's official sites, social media and Reddit, so it's hard to find when you need it.

Knights Armor puts it in one place. Students can report and view incidents with photos and GPS pins, check the weather, and see what's happening around campus on one map.

Disclaimer: Knights Armor is a student convenience tool. It does not replace UCF's official services or emergency alerts. In an emergency, use UCF Alert and UCFPD.

## Features

### Base features
- Incident reporting: report what's happening on campus (an ambulance, a gas leak, a protest) with a category, description, optional photo and GPS location.
- Campus map: color-coded pins from user reports, with a filter to show only the categories you want.
- Weather: current UCF weather and an hourly forecast.

### Possible extras
- Campus events, like Wednesday Market, concerts and sports
- Parking garage availability
- Open classrooms for studying or club meetings
- Bathrooms, water fountains, microwaves and other amenities

## Team

| Name | Role |
|---|---|
| Chris Anthony Pavia | Group Leader |
| Matthew Mirfield | Software Engineer |
| Frank Yang | Software Engineer |

## Running the app

1. Open the project in Android Studio and run it on an emulator with Google Play. The Maps API key is in `local.properties`.
2. For shared reports, start the report server from the project folder:

   ```
   python server/reports.py
   ```

   It needs Python 3 and nothing else. Reports and photos are stored in `knights-reports.sqlite3`. The emulator reaches the server at `http://10.0.2.2:8765`, and the app asks once for permission to reach devices on the local network.
3. If the server isn't running, reports are still saved on the phone and get sent the next time the server is reachable.
4. To have GPS pins land on campus, set the emulator's location to UCF (Extended controls, Location, `28.6024, -81.2001`). Otherwise the app asks you to tap the map to place the pin.

For a real phone on the same Wi-Fi, run `python server/reports.py --host 0.0.0.0`, add `reportServerUrl=http://YOUR_COMPUTER_LAN_IP:8765` to your Gradle properties, and rebuild. The server has no logins, so only run it on a network you trust.
