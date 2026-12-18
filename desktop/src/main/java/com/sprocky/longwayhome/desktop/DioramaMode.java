package com.sprocky.longwayhome.desktop;

import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * Restart-based Desktop Diorama coordinator using unified {@code longwayhome.lock}
 * and {@code --handoff} process handoff without sharing an OpenGL context between
 * desktop background and floating diorama surfaces.
 */
final class DioramaMode {
    enum Mode {
        WALLPAPER("wallpaper", ""),
        WINDOW("window", "--window"),
        DIORAMA("diorama", "--diorama");

        private final String label;
        private final String cliFlag;

        Mode(String label, String cliFlag) {
            this.label = label;
            this.cliFlag = cliFlag;
        }

        String label() {
            return this.label;
        }

        String cliFlag() {
            return this.cliFlag;
        }
    }

    static final int DIORAMA_WIDTH = 420;
    static final int DIORAMA_HEIGHT = 260;

    private DioramaMode() {
    }

    static Mode fromArgs(String[] args) {
        if (args == null) {
            return Mode.WALLPAPER;
        }
        for (String arg : args) {
            if ("--diorama".equals(arg)) {
                return Mode.DIORAMA;
            }
            if ("--window".equals(arg)) {
                return Mode.WINDOW;
            }
        }
        return Mode.WALLPAPER;
    }

    static Mode nextRestartTarget(Mode current) {
        return current == Mode.DIORAMA ? Mode.WALLPAPER : Mode.DIORAMA;
    }

    static List<String> buildHandoffCommand(List<String> baseCommand, Mode targetMode) {
        ArrayList<String> cmd = new ArrayList<>();
        if (baseCommand != null) {
            for (String token : baseCommand) {
                if (token != null && !token.isEmpty()) {
                    cmd.add(token);
                }
            }
        }
        if (targetMode != null && !targetMode.cliFlag().isEmpty()) {
            cmd.add(targetMode.cliFlag());
        }
        cmd.add("--handoff");
        return Collections.unmodifiableList(cmd);
    }

    static boolean launchHandoffRestart(
            Path home,
            Mode targetMode,
            Runnable exitCurrent,
            Consumer<String> log
    ) {
        try {
            if (home != null) {
                AtomicCheckpoint.writeUtf8(home.resolve("diorama_handoff.state"), targetMode.label());
            }
            List<String> cmd = buildHandoffCommand(currentProcessCommand(), targetMode);
            if (!cmd.isEmpty()) {
                new ProcessBuilder(cmd).start();
                if (exitCurrent != null) {
                    exitCurrent.run();
                }
                return true;
            }
        } catch (IOException e) {
            if (log != null) {
                log.accept("diorama handoff failed: " + e.getMessage());
            }
        }
        return false;
    }

    private static List<String> currentProcessCommand() {
        ProcessHandle.Info info = ProcessHandle.current().info();
        Optional<String> exec = info.command();
        if (exec.isEmpty()) {
            return Collections.emptyList();
        }
        String javaBin = exec.get();
        String name = Paths.get(javaBin).getFileName().toString().toLowerCase();
        ArrayList<String> cmd = new ArrayList<>();
        cmd.add(javaBin);
        if (name.startsWith("java")) {
            cmd.add("-cp");
            cmd.add(System.getProperty("java.class.path", ""));
            cmd.add(WallpaperLauncher.class.getName());
        } else {
            String cp = System.getProperty("java.class.path", "");
            if (!cp.isEmpty() && new File(cp).exists() && !cp.contains(File.pathSeparator)) {
                // Packaged launcher (.exe) needs no classpath override
            }
        }
        return cmd;
    }
}
