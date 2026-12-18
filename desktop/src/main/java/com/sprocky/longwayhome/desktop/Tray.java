package com.sprocky.longwayhome.desktop;

import com.sprocky.longwayhome.core.CityHost;
import java.awt.CheckboxMenuItem;
import java.awt.Color;
import java.awt.EventQueue;
import java.awt.Graphics2D;
import java.awt.GraphicsEnvironment;
import java.awt.Menu;
import java.awt.MenuItem;
import java.awt.PopupMenu;
import java.awt.RenderingHints;
import java.awt.SystemTray;
import java.awt.TrayIcon;
import java.awt.image.BufferedImage;
import java.util.function.Consumer;

final class Tray {
   private static final String[] CARS = new String[]{"Tourer", "Compact", "Trail SUV"};
   private static final String[] WEATHERS = new String[]{"Clear skies", "Overcast / Harmattan", "Rain / Snow"};
   private volatile TrayIcon icon;

   static Tray open(WallpaperLauncher.Settings settings, Runnable exit, Consumer<String> log) {
      return open(settings, exit, null, false, log);
   }

   static Tray open(
      WallpaperLauncher.Settings settings,
      Runnable exit,
      Runnable toggleDiorama,
      boolean dioramaActive,
      Consumer<String> log
   ) {
      Tray tray = new Tray();

      try {
         if (!GraphicsEnvironment.isHeadless() && SystemTray.isSupported()) {
            EventQueue.invokeLater(() -> {
               try {
                  PopupMenu menu = new PopupMenu();

                  Menu cityMenu = new Menu("City");
                  String[] cityIds = CityHost.CITIES;
                  String[] cityTitles = CityHost.TITLES;
                  CheckboxMenuItem[] cityItems = new CheckboxMenuItem[cityIds.length];
                  String chosenCity = settings.text("city", "lagos");
                  for (int i = 0; i < cityIds.length; i++) {
                     int index = i;
                     cityItems[i] = new CheckboxMenuItem(cityTitles[i], cityIds[i].equals(chosenCity));
                     cityItems[i].addItemListener(event -> {
                        settings.set("city", cityIds[index]);
                        for (int k = 0; k < cityItems.length; k++) {
                           cityItems[k].setState(k == index);
                        }
                     });
                     cityMenu.add(cityItems[i]);
                  }
                  menu.add(cityMenu);

                  Menu carMenu = new Menu("Car");
                  CheckboxMenuItem[] carItems = new CheckboxMenuItem[CARS.length];
                  int chosenCar = settings.number("car_model", 0);
                  for (int i = 0; i < CARS.length; i++) {
                     int index = i;
                     carItems[i] = new CheckboxMenuItem(CARS[i], i == chosenCar);
                     carItems[i].addItemListener(event -> {
                        settings.set("car_model", String.valueOf(index));
                        for (int k = 0; k < carItems.length; k++) {
                           carItems[k].setState(k == index);
                        }
                     });
                     carMenu.add(carItems[i]);
                  }
                  menu.add(carMenu);

                  Menu weatherMenu = new Menu("Weather");
                  boolean seasonalWeather = settings.flag("weather_seasonal", true);
                  CheckboxMenuItem seasonalItem = new CheckboxMenuItem("Seasonal (automatic)", seasonalWeather);
                  CheckboxMenuItem[] weatherItems = new CheckboxMenuItem[WEATHERS.length];
                  seasonalItem.addItemListener(event -> {
                     boolean active = seasonalItem.getState();
                     settings.set("weather_seasonal", String.valueOf(active));
                     int chosen = Math.max(0, Math.min(WEATHERS.length - 1, settings.number("weather", 0)));
                     for (int k = 0; k < weatherItems.length; k++) {
                        weatherItems[k].setState(!active && k == chosen);
                     }
                  });
                  weatherMenu.add(seasonalItem);
                  weatherMenu.addSeparator();

                  int chosenWeather = settings.number("weather", 0);
                  for (int i = 0; i < WEATHERS.length; i++) {
                     int index = i;
                     weatherItems[i] = new CheckboxMenuItem(WEATHERS[i], !seasonalWeather && i == chosenWeather);
                     weatherItems[i].addItemListener(event -> {
                        settings.set("weather_seasonal", "false");
                        settings.set("weather", String.valueOf(index));
                        seasonalItem.setState(false);
                        for (int k = 0; k < weatherItems.length; k++) {
                           weatherItems[k].setState(k == index);
                        }
                     });
                     weatherMenu.add(weatherItems[i]);
                  }
                  menu.add(weatherMenu);

                  menu.addSeparator();
                  CheckboxMenuItem music = new CheckboxMenuItem(
                     "Music cue (billboard EQ & glow)",
                     settings.flag("media_active", false)
                  );
                  music.addItemListener(event -> settings.set("media_active", String.valueOf(music.getState())));
                  menu.add(music);

                  CheckboxMenuItem pause = new CheckboxMenuItem("Pause the journey", settings.flag("paused", false));
                  pause.addItemListener(event -> settings.set("paused", String.valueOf(pause.getState())));
                  menu.add(pause);

                  CheckboxMenuItem freeze = new CheckboxMenuItem(
                     "Presenter freeze (Ctrl+Alt+P)",
                     settings.flag("presenter_freeze", false)
                  );
                  freeze.addItemListener(event -> settings.set("presenter_freeze", String.valueOf(freeze.getState())));
                  menu.add(freeze);

                  if (toggleDiorama != null) {
                     MenuItem dioramaItem = new MenuItem(dioramaActive ? "Switch to Wallpaper" : "Switch to Desktop Diorama");
                     dioramaItem.addActionListener(event -> toggleDiorama.run());
                     menu.add(dioramaItem);
                  }

                  menu.addSeparator();
                  MenuItem close = new MenuItem("Close the wallpaper");
                  close.addActionListener(event -> exit.run());
                  menu.add(close);

                  TrayIcon made = new TrayIcon(picture(), "The Long Way Home · 1.0.0", menu);
                  made.setImageAutoSize(true);
                  SystemTray.getSystemTray().add(made);
                  tray.icon = made;
               } catch (Throwable var10) {
                  log.accept("tray unavailable: " + var10);
               }
            });
            return tray;
         } else {
            log.accept("no tray on this system");
            return null;
         }
      } catch (Throwable var5) {
         log.accept("tray unavailable: " + var5);
         return null;
      }
   }

   private static BufferedImage picture() {
      BufferedImage image = new BufferedImage(64, 64, 2);
      Graphics2D g = image.createGraphics();
      g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      g.setColor(new Color(36, 44, 58));
      g.fillRoundRect(2, 2, 60, 60, 16, 16);
      g.setColor(new Color(244, 196, 48));
      g.fillRoundRect(10, 28, 44, 16, 8, 8);
      g.fillRoundRect(20, 17, 24, 14, 8, 8);
      g.setColor(new Color(191, 227, 245));
      g.fillRoundRect(24, 20, 16, 8, 4, 4);
      g.setColor(new Color(18, 20, 26));
      g.fillOval(15, 39, 12, 12);
      g.fillOval(37, 39, 12, 12);
      g.dispose();
      return image;
   }

   void close() {
      TrayIcon made = this.icon;
      if (made != null) {
         try {
            EventQueue.invokeLater(() -> SystemTray.getSystemTray().remove(made));
         } catch (Throwable var3) {
         }
      }
   }
}
