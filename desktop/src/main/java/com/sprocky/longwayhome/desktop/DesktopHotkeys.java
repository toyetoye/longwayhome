package com.sprocky.longwayhome.desktop;

import java.util.function.Consumer;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.windows.MSG;
import org.lwjgl.system.windows.User32;

/**
 * Windows global hotkey listener backed strictly by Win32 {@code RegisterHotKey}
 * + thread-scoped {@code WM_HOTKEY} PeekMessage pump and deterministic
 * {@code UnregisterHotKey} cleanup (no low-level keyboard hooks).
 */
final class DesktopHotkeys implements AutoCloseable {
    static final int HOTKEY_PRESENTER_FREEZE = 1;
    static final int HOTKEY_NEXT_CITY = 2;

    static final int MOD_ALT = 0x0001;
    static final int MOD_CONTROL = 0x0002;
    static final int MOD_NOREPEAT = 0x4000;
    static final int MODIFIERS = MOD_CONTROL | MOD_ALT | MOD_NOREPEAT;

    static final int VK_P = 0x50; // Ctrl+Alt+P -> toggle Presenter Freeze
    static final int VK_N = 0x4E; // Ctrl+Alt+N -> cycle City

    private static final int PM_REMOVE = 1;
    private static final int POLL_MS = 40;

    private final WindowsDesktop windows;
    private final Runnable onTogglePresenterFreeze;
    private final Runnable onNextCity;
    private final Consumer<String> log;
    private volatile boolean running;
    private Thread thread;

    DesktopHotkeys(
            WindowsDesktop windows,
            Runnable onTogglePresenterFreeze,
            Runnable onNextCity,
            Consumer<String> log
    ) {
        this.windows = windows;
        this.onTogglePresenterFreeze = onTogglePresenterFreeze;
        this.onNextCity = onNextCity;
        this.log = log == null ? msg -> {} : log;
    }

    static DesktopHotkeys start(
            WindowsDesktop windows,
            Runnable onTogglePresenterFreeze,
            Runnable onNextCity,
            Consumer<String> log
    ) {
        DesktopHotkeys hotkeys = new DesktopHotkeys(windows, onTogglePresenterFreeze, onNextCity, log);
        if (windows == null) {
            return hotkeys;
        }
        hotkeys.running = true;
        hotkeys.thread = new Thread(hotkeys::pumpLoop, "LongWayHome-Hotkeys");
        hotkeys.thread.setDaemon(true);
        hotkeys.thread.start();
        return hotkeys;
    }

    private void pumpLoop() {
        boolean freezeRegistered = false;
        boolean cityRegistered = false;
        try {
            freezeRegistered = this.windows.registerHotKey(HOTKEY_PRESENTER_FREEZE, MODIFIERS, VK_P);
            cityRegistered = this.windows.registerHotKey(HOTKEY_NEXT_CITY, MODIFIERS, VK_N);
            while (this.running) {
                try (MemoryStack stack = MemoryStack.stackPush()) {
                    MSG msg = MSG.calloc(stack);
                    while (this.running
                            && User32.PeekMessage(msg, 0L, User32.WM_HOTKEY, User32.WM_HOTKEY, PM_REMOVE)) {
                        if (msg.message() == User32.WM_HOTKEY) {
                            long id = msg.wParam();
                            if (id == HOTKEY_PRESENTER_FREEZE && this.onTogglePresenterFreeze != null) {
                                this.onTogglePresenterFreeze.run();
                            } else if (id == HOTKEY_NEXT_CITY && this.onNextCity != null) {
                                this.onNextCity.run();
                            }
                        }
                    }
                } catch (Throwable t) {
                    this.log.accept("hotkey pump error: " + t.getMessage());
                }
                try {
                    Thread.sleep(POLL_MS);
                } catch (InterruptedException ignored) {
                    if (!this.running) {
                        break;
                    }
                }
            }
        } finally {
            if (freezeRegistered) {
                try {
                    this.windows.unregisterHotKey(HOTKEY_PRESENTER_FREEZE);
                } catch (Throwable ignored) {
                }
            }
            if (cityRegistered) {
                try {
                    this.windows.unregisterHotKey(HOTKEY_NEXT_CITY);
                } catch (Throwable ignored) {
                }
            }
        }
    }

    @Override
    public void close() {
        this.running = false;
        Thread t = this.thread;
        if (t != null) {
            t.interrupt();
            try {
                t.join(500L);
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            }
        }
    }
}
