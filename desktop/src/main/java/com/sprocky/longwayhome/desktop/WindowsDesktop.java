package com.sprocky.longwayhome.desktop;

import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.util.Locale;
import org.lwjgl.system.APIUtil;
import org.lwjgl.system.JNI;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.system.SharedLibrary;
import org.lwjgl.system.windows.MONITORINFOEX;
import org.lwjgl.system.windows.RECT;
import org.lwjgl.system.windows.User32;

final class WindowsDesktop {
   private static final int GWL_STYLE = -16;
   private static final int GWL_EXSTYLE = -20;
   private static final long WS_CHILD = 1073741824L;
   private static final long WS_POPUP = 2147483648L;
   private static final long WS_EX_LAYERED = 524288L;
   private static final long WS_EX_TOOLWINDOW = 128L;
   private static final long WS_EX_NOACTIVATE = 134217728L;
   private static final long WS_EX_APPWINDOW = 262144L;
   private static final int SWP_NOSIZE = 1;
   private static final int SWP_NOMOVE = 2;
   private static final int SWP_NOZORDER = 4;
   private static final int SWP_NOACTIVATE = 16;
   private static final int SWP_FRAMECHANGED = 32;
   private static final int SW_SHOWNA = 8;
   private static final int SM_XVIRTUALSCREEN = 76;
   private static final int SM_YVIRTUALSCREEN = 77;
   private static final int SPAWN_WORKER = 1324;
   static final int QUNS_NOT_PRESENT = 1;
   static final int QUNS_BUSY = 2;
   static final int QUNS_RUNNING_D3D_FULL_SCREEN = 3;
   static final int ACTIVE_POLL_MS = 25;
   static final int QUIESCENT_SLEEP_MS = 250;
   private static final int COVERAGE_TOLERANCE_PX = 8;
   private final SharedLibrary user32 = APIUtil.apiCreateLibrary("user32");
   private final SharedLibrary kernel32 = APIUtil.apiCreateLibrary("kernel32");
   private final SharedLibrary shell32 = openLibrary("shell32");
   private final long findWindow = this.user32.getFunctionAddress("FindWindowW");
   private final long findWindowEx = this.user32.getFunctionAddress("FindWindowExW");
   private final long setParent = this.user32.getFunctionAddress("SetParent");
   private final long isWindow = this.user32.getFunctionAddress("IsWindow");
   private final long getForegroundWindow = this.user32.getFunctionAddress("GetForegroundWindow");
   private final long getClassNameW = this.user32.getFunctionAddress("GetClassNameW");
   private final long registerHotKey = this.user32.getFunctionAddress("RegisterHotKey");
   private final long unregisterHotKey = this.user32.getFunctionAddress("UnregisterHotKey");
   private final long powerStatus = this.kernel32.getFunctionAddress("GetSystemPowerStatus");
   private final long queryUserNotificationState = this.shell32 == null ? 0L : this.shell32.getFunctionAddress("SHQueryUserNotificationState");

   private static SharedLibrary openLibrary(String name) {
      try {
         return APIUtil.apiCreateLibrary(name);
      } catch (Throwable ignored) {
         return null;
      }
   }

   static boolean isDesktopShellClass(String className) {
      return "Progman".equals(className)
         || "WorkerW".equals(className)
         || "Shell_TrayWnd".equals(className)
         || "Shell_SecondaryTrayWnd".equals(className);
   }

   static boolean rectCoversMonitor(int fgL, int fgT, int fgR, int fgB, int monL, int monT, int monR, int monB) {
      if (monR <= monL || monB <= monT || fgR <= fgL || fgB <= fgT) {
         return false;
      }
      return fgL <= monL + COVERAGE_TOLERANCE_PX
         && fgT <= monT + COVERAGE_TOLERANCE_PX
         && fgR >= monR - COVERAGE_TOLERANCE_PX
         && fgB >= monB - COVERAGE_TOLERANCE_PX;
   }

   static boolean shouldQuiesce(
      int notificationState,
      boolean minimized,
      boolean foregroundVisible,
      boolean foregroundIsSelf,
      boolean foregroundIsShell,
      boolean foregroundCoversMonitor
   ) {
      if (notificationState == QUNS_NOT_PRESENT || minimized) {
         return true;
      }
      return foregroundVisible && !foregroundIsSelf && !foregroundIsShell && foregroundCoversMonitor;
   }

   static boolean available() {
      return System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("windows");
   }

   private long find(long parent, long after, String type) {
      MemoryStack stack = MemoryStack.stackPush();

      long var9;
      try {
         long name = MemoryUtil.memAddress(stack.UTF16(type));
         var9 = parent == 0L && after == 0L && this.findWindowEx == 0L
            ? JNI.invokePPP(name, 0L, this.findWindow)
            : JNI.invokePPPPP(parent, after, name, 0L, this.findWindowEx);
      } catch (Throwable var12) {
         if (stack != null) {
            try {
               stack.close();
            } catch (Throwable var11) {
               var12.addSuppressed(var11);
            }
         }

         throw var12;
      }

      if (stack != null) {
         stack.close();
      }

      return var9;
   }

   boolean alive(long window) {
      return window != 0L && this.isWindow != 0L && JNI.invokePI(window, this.isWindow) != 0;
   }

   boolean registerHotKey(int id, int modifiers, int vk) {
      return this.registerHotKey != 0L && JNI.invokePI(0L, id, modifiers, vk, this.registerHotKey) != 0;
   }

   boolean unregisterHotKey(int id) {
      return this.unregisterHotKey != 0L && JNI.invokePI(0L, id, this.unregisterHotKey) != 0;
   }

   boolean setTopMost(long window, boolean topMost) {
      return window != 0L && User32.SetWindowPos(
         window,
         topMost ? User32.HWND_TOPMOST : User32.HWND_NOTOPMOST,
         0,
         0,
         0,
         0,
         SWP_NOMOVE | SWP_NOSIZE | SWP_NOACTIVATE
      );
   }

   int notificationState() {
      if (this.queryUserNotificationState == 0L) {
         return 0;
      }
      try (MemoryStack stack = MemoryStack.stackPush()) {
         IntBuffer state = stack.callocInt(1);
         int hr = JNI.invokePI(MemoryUtil.memAddress(state), this.queryUserNotificationState);
         return hr == 0 ? state.get(0) : 0;
      } catch (Throwable ignored) {
         return 0;
      }
   }

   private String windowClass(long hwnd, MemoryStack stack) {
      if (hwnd == 0L || this.getClassNameW == 0L) {
         return "";
      }
      ByteBuffer buf = stack.calloc(256);
      int len = JNI.invokePPI(hwnd, MemoryUtil.memAddress(buf), 128, this.getClassNameW);
      if (len <= 0) {
         return "";
      }
      int clamped = Math.min(len, 127);
      char[] chars = new char[clamped];
      for (int i = 0; i < clamped; i++) {
         chars[i] = buf.getChar(i * 2);
      }
      return new String(chars);
   }

   boolean isQuiescent(long selfHwnd, boolean behind) {
      int notificationState = this.notificationState();
      boolean minimized = !behind && selfHwnd != 0L && User32.IsIconic(selfHwnd);
      long fg = this.getForegroundWindow == 0L ? 0L : JNI.invokeP(this.getForegroundWindow);
      boolean foregroundIsSelf = fg != 0L && fg == selfHwnd;
      boolean foregroundVisible = fg != 0L && User32.IsWindowVisible(fg) && !User32.IsIconic(fg);
      boolean foregroundIsShell = false;
      boolean foregroundCoversMonitor = false;
      if (foregroundVisible && !foregroundIsSelf) {
         try (MemoryStack stack = MemoryStack.stackPush()) {
            String className = this.windowClass(fg, stack);
            foregroundIsShell = isDesktopShellClass(className);
            if (!foregroundIsShell) {
               long fgMonitor = User32.MonitorFromWindow(fg, User32.MONITOR_DEFAULTTONEAREST);
               long selfMonitor = selfHwnd != 0L ? User32.MonitorFromWindow(selfHwnd, User32.MONITOR_DEFAULTTONEAREST) : fgMonitor;
               if (fgMonitor != 0L && fgMonitor == selfMonitor) {
                  RECT fgRect = RECT.calloc(stack);
                  if (User32.GetWindowRect(fg, fgRect)) {
                     if (!behind && selfHwnd != 0L) {
                        RECT selfRect = RECT.calloc(stack);
                        if (User32.GetWindowRect(selfHwnd, selfRect)) {
                           foregroundCoversMonitor = rectCoversMonitor(
                              fgRect.left(), fgRect.top(), fgRect.right(), fgRect.bottom(),
                              selfRect.left(), selfRect.top(), selfRect.right(), selfRect.bottom()
                           );
                        }
                     } else {
                        MONITORINFOEX mi = MONITORINFOEX.calloc(stack);
                        mi.cbSize(MONITORINFOEX.SIZEOF);
                        if (User32.GetMonitorInfo(fgMonitor, mi)) {
                           RECT work = mi.rcWork();
                           foregroundCoversMonitor = rectCoversMonitor(
                              fgRect.left(), fgRect.top(), fgRect.right(), fgRect.bottom(),
                              work.left(), work.top(), work.right(), work.bottom()
                           );
                        }
                     }
                  }
                  if (!foregroundCoversMonitor && notificationState == QUNS_RUNNING_D3D_FULL_SCREEN) {
                     foregroundCoversMonitor = true;
                  }
               }
            }
         } catch (Throwable ignored) {
         }
      }
      return shouldQuiesce(
         notificationState,
         minimized,
         foregroundVisible,
         foregroundIsSelf,
         foregroundIsShell,
         foregroundCoversMonitor
      );
   }

   long embed(long window, int width, int height, StringBuilder log) {
      if (this.findWindowEx != 0L && this.setParent != 0L) {
         long progman = this.find(0L, 0L, "Progman");
         log.append("progman=").append(Long.toHexString(progman)).append('\n');
         if (progman == 0L) {
            return 0L;
         } else {
            User32.SendMessage(progman, 1324, 13L, 0L);
            User32.SendMessage(progman, 1324, 13L, 1L);
            long picture = 0L;
            long worker = this.find(0L, 0L, "WorkerW");

            for (long guard = 0L; worker != 0L && guard < 64L; guard++) {
               if (this.find(worker, 0L, "SHELLDLL_DefView") != 0L) {
                  picture = this.find(0L, worker, "WorkerW");
                  break;
               }

               worker = this.find(0L, worker, "WorkerW");
            }

            int x = -User32.GetSystemMetrics(76);
            int y = -User32.GetSystemMetrics(77);
            long style = User32.GetWindowLongPtr(window, -16);
            long extended = User32.GetWindowLongPtr(window, -20);
            extended = (extended | 128L | 134217728L) & -262145L;
            if (picture != 0L) {
               log.append("layout=older picture=").append(Long.toHexString(picture)).append('\n');
               User32.SetWindowLongPtr(window, -20, extended);
               User32.SetWindowLongPtr(window, -16, style & -2147483649L | 1073741824L);
               JNI.invokePPP(window, picture, this.setParent);
               User32.SetWindowPos(window, 0L, x, y, width, height, 52);
               User32.ShowWindow(window, 8);
               return picture;
            } else {
               long icons = this.find(progman, 0L, "SHELLDLL_DefView");
               long inner = this.find(progman, 0L, "WorkerW");
               log.append("layout=raised icons=").append(Long.toHexString(icons)).append(" inner=").append(Long.toHexString(inner)).append('\n');
               if (icons == 0L) {
                  return 0L;
               } else {
                  User32.SetWindowLongPtr(window, -20, extended | 524288L);
                  User32.SetLayeredWindowAttributes(window, 0, (byte)-1, 2);
                  User32.SetWindowLongPtr(window, -16, style & -2147483649L | 1073741824L);
                  JNI.invokePPP(window, progman, this.setParent);
                  User32.SetWindowPos(window, icons, x, y, width, height, 48);
                  if (inner != 0L) {
                     User32.SetWindowPos(inner, window, 0, 0, 0, 0, 19);
                  }

                  User32.ShowWindow(window, 8);
                  return progman;
               }
            }
         }
      } else {
         log.append("user32 calls unavailable\n");
         return 0L;
      }
   }

   int[] power() {
      if (this.powerStatus == 0L) {
         return new int[]{-1, -1};
      } else {
         MemoryStack stack = MemoryStack.stackPush();

         int[] var10;
         label67: {
            int[] var7;
            try {
               ByteBuffer status = stack.calloc(12);
               if (JNI.invokePI(MemoryUtil.memAddress(status), this.powerStatus) == 0) {
                  var10 = new int[]{-1, -1};
                  break label67;
               }

               int line = status.get(0) & 255;
               int flag = status.get(1) & 255;
               int percent = status.get(2) & 255;
               boolean none = (flag & 128) != 0 || percent > 100;
               var7 = new int[]{line == 1 ? 1 : (line == 0 ? 0 : -1), none ? -1 : percent};
            } catch (Throwable var9) {
               if (stack != null) {
                  try {
                     stack.close();
                  } catch (Throwable var8) {
                     var9.addSuppressed(var8);
                  }
               }

               throw var9;
            }

            if (stack != null) {
               stack.close();
            }

            return var7;
         }

         if (stack != null) {
            stack.close();
         }

         return var10;
      }
   }
}
