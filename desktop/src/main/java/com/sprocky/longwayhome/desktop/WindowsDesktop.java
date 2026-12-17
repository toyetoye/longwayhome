package com.sprocky.longwayhome.desktop;

import java.nio.ByteBuffer;
import java.util.Locale;
import org.lwjgl.system.APIUtil;
import org.lwjgl.system.JNI;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.system.SharedLibrary;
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
   private final SharedLibrary user32 = APIUtil.apiCreateLibrary("user32");
   private final SharedLibrary kernel32 = APIUtil.apiCreateLibrary("kernel32");
   private final long findWindow = this.user32.getFunctionAddress("FindWindowW");
   private final long findWindowEx = this.user32.getFunctionAddress("FindWindowExW");
   private final long setParent = this.user32.getFunctionAddress("SetParent");
   private final long isWindow = this.user32.getFunctionAddress("IsWindow");
   private final long powerStatus = this.kernel32.getFunctionAddress("GetSystemPowerStatus");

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
