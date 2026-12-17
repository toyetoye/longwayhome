package com.sprocky.longwayhome.desktop;

import java.awt.CheckboxMenuItem;
import java.awt.Color;
import java.awt.EventQueue;
import java.awt.Graphics2D;
import java.awt.GraphicsEnvironment;
import java.awt.MenuItem;
import java.awt.PopupMenu;
import java.awt.RenderingHints;
import java.awt.SystemTray;
import java.awt.TrayIcon;
import java.awt.image.BufferedImage;
import java.util.function.Consumer;

final class Tray {
   private static final String[][] PLACES = new String[][]{{"lagos", "Lagos"}, {"nyc", "New York"}};
   private volatile TrayIcon icon;

   static Tray open(WallpaperLauncher.Settings settings, Runnable exit, Consumer<String> log) {
      Tray tray = new Tray();

      try {
         if (!GraphicsEnvironment.isHeadless() && SystemTray.isSupported()) {
            EventQueue.invokeLater(() -> {
               try {
                  PopupMenu menu = new PopupMenu();
                  CheckboxMenuItem[] places = new CheckboxMenuItem[PLACES.length];
                  String chosen = settings.text("city", "lagos");

                  for (int i = 0; i < PLACES.length; i++) {
                     int index = i;
                     places[i] = new CheckboxMenuItem(PLACES[i][1], PLACES[i][0].equals(chosen));
                     places[i].addItemListener(event -> {
                        settings.set("city", PLACES[index][0]);

                        for (int k = 0; k < places.length; k++) {
                           places[k].setState(k == index);
                        }
                     });
                     menu.add(places[i]);
                  }

                  menu.addSeparator();
                  CheckboxMenuItem pause = new CheckboxMenuItem("Pause the journey", settings.flag("paused", false));
                  pause.addItemListener(event -> settings.set("paused", String.valueOf(pause.getState())));
                  menu.add(pause);
                  menu.addSeparator();
                  MenuItem close = new MenuItem("Close the wallpaper");
                  close.addActionListener(event -> exit.run());
                  menu.add(close);
                  TrayIcon made = new TrayIcon(picture(), "The Long Way Home", menu);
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
