<img src="docs/hero.png" alt="CarOps: a clean home screen for Android car screens">

# CarOps

CarOps replaces the crowded launcher on an Android car head unit with one calm screen: the map, your speed, your music, and what your car needs next. No root, no account, no ads, and you can go back to the original home screen at any time.

**[Install it with an AI assistant](#install)** · [Problems and answers](FAQ.md) · [Reddit](https://www.reddit.com/r/CarOpsLauncher/) · [Latest release](https://github.com/homelouis/CarOpsLauncher/releases/latest)

## Your car reminds you before it is due

![Car care list with road tax due in 12 days and engine oil due in 750 km](docs/screenshots/car-care.png)

Road tax, insurance, engine oil, air filter, tyres, or anything you add. Each item counts down by date or by distance.

- The item due soonest is on the home screen, under the speedometer. Tap it to see the others; one that is nearly due comes back by itself. Press and hold to open the list.
- It changes colour when it is close: 7, 15 or 30 days before a date, or within 1,000 km.
- One tap after the service or renewal starts the next countdown.

<img src="docs/care-tap.gif" width="400" alt="Tapping the strip under the speedometer to see road tax, engine oil and insurance">

Enter your odometer once. CarOps adds the distance you drive from GPS while its home screen is showing. It does not count while another app fills the screen, so correct the number now and then. On cars that share their trip meter (see below) it follows the car instead and misses nothing.

## Your own car on the road

![A car driving along a road in the evening and following a bend](docs/road.gif)

The My road theme shows your car from behind, on a road that follows your real drive.

- It moves with your speed and stops when you stop.
- It bends with the steering wheel on cars that share the angle (see car data below), and with your GPS heading on the others.
- It is dry, wet, rainy, stormy or foggy like the weather outside, and the sun and light follow the clock.
- Choose one of forty-eight cars, sorted by make: Honda Civic (FD, FB, FC, FK and FE), Accord (G9 and G10), City, Jazz, HR-V (2019 and 2025), CR-V or StepWGN, Toyota Camry (2009, 2012, 2018 and 2024), Yaris, Yaris Ativ, Corolla Cross, Yaris Cross, Prius (2012 and 2023), Fortuner, Hilux Revo or Estima (2012 and 2018), Mitsubishi Space Wagon, Lancer EX, Pajero Sport, XForce or Triton, Isuzu D-Max, Ford Everest (2018 and 2024), Nissan March or Tiida, Suzuki Swift, MG ZS, Changan Lumin, NETA X, Omoda C5 EV (2024 and 2026), ORA Good Cat, an SUV, a pickup, an electric car or a sports car. Each comes in five colours, or in any colour you mix yourself.
- Choose the night sky too.

Set the movement to full, gentle or off.

## Seven layouts, for either side of the car

![Seven themes, each with the map, speed and music in a different place](docs/themes.gif)

Give the map most of the screen, put a big clock over a live sky, or keep it minimal. Pick one of four speedometers, or let the theme choose.

![The first-start question about the steering wheel, then the home screen for each side](docs/side.gif)

On the first start CarOps asks one question at a time: which side your steering wheel is on, in Thailand also what your car runs on, your map and music apps, and the permissions it needs, with a button to the right settings page. Skip any of it, and open it again in Settings > System.

## Two apps side by side

![Dragging the slider to resize the two apps, then swapping sides](docs/split.gif)

Keep the map open next to your music, or pair any two apps.

- Drag the slider to size them. Each app can take 30 to 70% of the width.
- Swap sides with one tap.
- Save up to three pairs with their sizes, and open one with a tap.
- Video apps pause above 5 km/h, if they accept the pause command. Music keeps playing.

Open it from Shortcuts or Apps, or put a Split screen button on the app bar. It is new and has only been tested in an emulator so far, and some apps may not fit a narrow window. If one half stays empty, see [FAQ.md](FAQ.md#split-screen).

## Glass you can tune

![The glass opacity slider moving from clear to solid](docs/glass.gif)

Slide from clear to nearly solid. Clear looks best at night, solid is easier to read in bright sun.

## A speedometer that warns you

![The speedometer rising to 100 km/h and turning red](docs/drive.gif)

Speed comes from GPS, so there is nothing to wire up. The number turns red above the limit you set, and the light behind the screen follows your speed.

<img src="docs/car-data.gif" width="400" alt="Tapping the speedometer to switch between trip A, trip B and the odometer">

**Trial: an OBD2 adapter.** With a Bluetooth ELM327 adapter, CarOps can show coolant, engine speed, battery voltage and, on some cars, gearbox temperature and odometer. It only reads. The first three have been read in one real car, a 2016 Honda Civic. The rest needs a good adapter: many cheap ones cannot do it. The values can also take the map's place on the home screen.

**The car's CAN bus.** A page in Settings finds the make from the unit's own setting and shows whether the car sends data, with a steering wheel that turns with yours. It has been tested with a simulated car, not on other makes yet.

**Car data, on some Honda cars.** If the unit has the `com.spd.carinfo` service and a Raise CAN box for Honda, average fuel use and trip distance appear under the speed. Tap the dial to switch between trip A, trip B and the odometer. CarOps only reads this data and never sends anything to the car. The box does not send the total odometer, trip B or temperatures, so CarOps counts the first two itself. New, and not yet checked on a long drive.

## A coffee break every hour

The speedometer shows how long you have been driving, counted in seconds from when the car starts. After each full hour CarOps asks if you would like to stop for a coffee.

- The question takes the place of the music card for a minute, or until you tap Got it. If another app is open, a short message shows on top of it.
- The time goes on while you use other apps. It starts again with the car, or when you drive on after standing for 15 minutes.
- Turn it off in Settings > Driving and care. It is new and has only been tested in an emulator so far.

## A compass above your speed

![The compass sliding from north to east and back while the car turns](docs/compass.gif)

See which way you are heading without looking at the map. The compass slides as the car turns, and layouts with a small speedometer show a needle in the corner instead.

It uses the GPS heading, so it starts once you drive faster than about 5 km/h and keeps the last heading, dimmed, while you are stopped. Turn it off in Settings > Look. It is new and has only been tested in an emulator so far.

## Fuel prices and road reports in Thailand

One button in the app bar shows what your fuel costs today. Tap it for the rest, or show it all the time with the Information theme or in place of the map.

- **Prices** of Bangchak, PTT, PT, Shell and Caltex, and of LPG. When Bangchak announces a change for tomorrow, you see it today.
- **Stations and EV chargers near you** open as a search in your map app. Tell CarOps once whether the car runs on petrol, diesel, LPG or electricity.
- **Accidents, closed roads and roadworks** within 10 km, placed around your car. A red dot on the button means something happened near you in the last day.
- The battery level of an electric car needs an OBD2 adapter.

Prices are for Bangkok and come from the [Energy Policy and Planning Office](https://www.eppo.go.th) and [Bangchak](https://www.bangchak.co.th). Road reports come from the [iTIC Foundation](https://traffic.longdo.com/opendata), CC BY 4.0. Not every accident is reported, so an empty list does not mean a clear road. Android 9 has prices of Bangchak and PTT only. Outside Thailand the button stays hidden.

## PM2.5 dust where you are

![PM2.5 at 22 with a green dot under the date, and the message with the station name after a tap. Below: the same number in the Real sky and Centre dial themes](docs/pm25.webp)

See the dust level at a glance, next to the time or the weather.

- In Thailand it comes from the nearest official [Air4Thai](https://air4thai.pcd.go.th) station within 30 km. Tap the number to see which one and how far away it is.
- Elsewhere, or when no station answers, it is an estimate from [Open-Meteo](https://open-meteo.com), which often reads lower than a real station.
- It is the average of the last 24 hours in µg/m³, so it can differ from apps that show the last hour.

| Dot | PM2.5 | Level in the Thai index |
|---|---|---|
| 🔵 Blue | up to 15 | Very good |
| 🟢 Green | up to 25 | Good |
| 🟡 Yellow | up to 37.5 | Moderate |
| 🟠 Orange | up to 75 | Starts to affect health |
| 🔴 Red | above 75 | Affects health |

The Map first and Minimal themes show it only in Settings > Map and weather, where you can also turn it off.

## Light, dark, and your own background

![Different backgrounds in light and dark mode](docs/backgrounds.gif)

Switch by hand or let it change with the time of day. Choose a moving background, a still one, or your own photo, with any layout.

![The Minimal theme with the light line background and metal icons](docs/minimal.jpg)

The metal icons were drawn for CarOps. If you prefer plain lines, switch in Settings > Look.

## Also on the screen

- **The real Google Maps app**, Waze or another map app, live inside the home screen. No API key.
- **Music from any app**, such as Spotify or YouTube Music, with cover art, volume and mute. If you like, it goes on by itself when the car starts, without the music app covering the screen.
- **Your apps** in a bar you arrange yourself, with large buttons. The map and music cards can use any app too.
- **Weather** for where you are.
- **Brightness, glass and car settings** one tap away in Shortcuts.
- **Updates from GitHub**, offered on their own only while parked, or whenever you open them from Shortcuts. Skip one for 24 hours if it is a bad time.
- **English and Thai**, following the unit's language.

## Will it work on my screen?

| | |
|---|---|
| Android | 9 or newer. On 9 the map opens full screen from a button instead of inside the card. Many units show a higher version than they really run, and the installer checks the real one. |
| Screen | Any shape. Wide, extra wide and square screens share one layout that stretches to fit. Upright screens get their own. |
| Used in a real car | 2000x1200 |
| Checked in an emulator | 1024x600, 1024x768, 1280x720, 1280x800, 1920x480, 1920x720, 1920x1080, 1080x1080, 768x1024, 800x1280 and 1080x1920 (upright), and Android 9 and 10 |

It has run on one real unit so far. If you try it on another, tell us how it went on [Reddit](https://www.reddit.com/r/CarOpsLauncher/) or in [GitHub issues](https://github.com/homelouis/CarOpsLauncher/issues).

## Install

You need a Mac or Windows computer and an AI assistant that can run commands on it, such as Claude Code, Codex, Gemini CLI or Cursor. Paste this:

```
Install CarOps on my car screen. Read https://raw.githubusercontent.com/homelouis/CarOpsLauncher/main/AI-INSTALL.md and follow it step by step.
```

It prepares the computer, remembers your original home screen, installs CarOps and checks the result. You park the car, turn on USB debugging on the unit, and answer its questions.

To go back, ask the same assistant to restore the original home screen. If something is wrong later, [FAQ.md](FAQ.md) has a message you can paste.

## Support: buy the developer a coffee

<img src="docs/coffee-qr.png" width="240" alt="Thai QR payment code to buy the CarOps developer a coffee">

Every feature of CarOps is free. If you like it, you can buy the developer a coffee: scan the code with your banking app and enter any amount.

**This code works with Thai banking apps only.**

## Privacy

CarOps sends your approximate location to [Open-Meteo](https://open-meteo.com) for the weather and for dust where no station is near, both of which you can turn off, and asks GitHub for updates. In Thailand it reads the list of stations from [Air4Thai](https://air4thai.pcd.go.th), and while the energy and road cards are on, fuel prices from EPPO and Bangchak (PTT's own service on Android 9) and road reports from iTIC without sending your location. It collects no usage statistics.

## For developers

Plain Java, no Gradle and no libraries. The scripts are for Windows.

| Script | What it does |
|---|---|
| `0-setup.cmd` | Downloads the build tools into `.tools`. Run it once. |
| `1-check.cmd` | Reads information from a connected unit without changing its settings. |
| `2-build.cmd` | Builds `dist\carops-launcher.apk`. |
| `3-install.cmd` | Installs the build, grants its permissions and makes it Home. Goes back if it does not start. |
| `restore.cmd` | Restores the original home screen. `-Uninstall` also removes CarOps. |
| `4-release.cmd` | For the repo owner. Publishes a release, with notes from `release-notes.md`. |

Add `-Ip ADDRESS:PORT` to connect over Wi-Fi.

- Every text on screen needs both languages: `Lang.t("ไทย", "English")`.
- In a fork, change `REPO` in `Update.java` to your repo. A unit accepts only updates signed with the key it was installed with, so keep your `keys` folder safe.
- `keys` and `backup` stay out of Git. They hold the signing key and screenshots that can show where you live.
- The banner is made from [docs/hero.html](docs/hero.html).

## License

[MIT](LICENSE). The Saira and Anuphan fonts use the SIL Open Font License. The list of OBD2 questions (`app/src/main/assets/obd-cars.txt`) comes from [OBDb](https://github.com/OBDb) and stays under CC BY-SA 4.0. Google Maps, Waze, Spotify and YouTube belong to their owners, and CarOps is not connected to them.
