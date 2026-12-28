package com.kairu.ui;

import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Scanner;
import java.util.StringJoiner;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

import com.kairu.core.Bootstrap.ApplicationContext;
import com.kairu.core.session.SessionManager;
import com.kairu.core.time.PomodoroTimer;
import com.kairu.core.time.Timer;

public final class CliUi {

    private static final String SAVE_CURSOR = "\033[s";
    private static final String RESTORE_CURSOR = "\033[u";
    private static final String MOVE_UP = "\033[1A";
    private static final String ERASE_LINE = "\033[2K";
    private static final String RESET = "\u001B[0m";
    private static final String YELLOW = "\u001B[33m";
    private static final String BLUE = "\u001B[34m";
    private static final String GREEN = "\u001B[32m";
    private static final String CYAN = "\u001B[36m";
    private static final String RED = "\u001B[31m";
    private static final String BOLD = "\u001B[1m";

    private static ScheduledExecutorService scheduler;
    private static String statusMessage;
    private static Instant messageExpiry;

    private CliUi() {
    }

    public static void showBanner(String env, ApplicationContext context) {
        System.out.println(BOLD + GREEN + "=== KAIRU PRODUCTIVITY TIMER ===" + RESET);

        if ("dev".equalsIgnoreCase(env)) {
            System.out.println(BOLD + BLUE + "KAIRU DEV VERSION" + RESET);
        }

        var quotas = context.getQuotas().getStatus();
        if (!quotas.isEmpty()) {
            StringJoiner tags = new StringJoiner(" | ");
            for (var status : quotas) {
                StringJoiner parts = new StringJoiner(" · ");
                if (status.dailyQuota() != null) {
                    parts.add("diaria " + status.dailyDone() + "/" + status.dailyQuota());
                }
                if (status.weeklyQuota() != null) {
                    parts.add("semanal " + status.weeklyDone() + "/" + status.weeklyQuota());
                }
                tags.add(status.tag() + " " + parts);
            }
            System.out.println(CYAN + "Cotas: " + tags + RESET);
        }

        int streak = context.getAnalytics().getCurrentStreak();
        System.out.println(YELLOW + BOLD + "󰈸 Streak: " + streak + " dia(s) 󰈸" + RESET);

        ZoneId zone = context.getConfig() != null ? context.getConfig().zoneId() : ZoneId.systemDefault();
        LocalDate yesterday = LocalDate.now(zone).minusDays(1);
        var summary = context.getAnalytics().getDaySummary(yesterday);
        if (summary.totalSessions() == 0) {
            System.out.println(RED + "Ontem (" + summary.date() + ") voce nao focou nada. Vergonha.󰱶" + RESET);
        } else {
            System.out.println(CYAN + "Resumo de ontem (" + summary.date() + "):" + RESET);
            for (var tagStat : summary.byTag()) {
                System.out.println(CYAN + "  " + tagStat.tag() + " | " + tagStat.totalMinutes()
                        + " min | " + tagStat.sessionCount() + " sessões" + RESET);
            }
            System.out.println(CYAN + "Total: " + summary.totalMinutes() + " min | "
                    + summary.totalSessions() + " sessões" + RESET);
        }
    }

    public static String prompt(SessionManager manager) {
        var runtime = manager.getCurrentRuntime();
        String tagSuffix = runtime == null ? "" : " " + YELLOW + "[" + runtime.getTag().getName() + "]" + CYAN;
        return BOLD + CYAN + "kairu " + com.kairu.core.persistence.PersistencePaths.env + tagSuffix + "> " + RESET;
    }

    public static void handleSuccessResult(String data, ApplicationContext context, SessionManager manager,
            Scanner scanner) {
        if (data == null || data.isEmpty() || data.equals("pomodoro-mode")) {
            return;
        }
        if (data.equals("list-sessions")) {
            printListSessions(context);
        } else if (data.equals("TOO_SHORT")) {
            handleTooShortStop(manager, scanner);
        } else if (data.equals("SUCCESS")) {
            System.out.println(BLUE + "\r✔ Sessao salva!" + RESET + "\n\n");
        } else {
            System.out.println(data);
        }
    }

    public static void setStatusMessage(String message, int seconds, SessionManager manager) {
        if (manager.getCurrentRuntime() != null) {
            statusMessage = message;
            messageExpiry = Instant.now().plusSeconds(seconds);
        } else {
            System.out.println(message);
        }
    }

    public static void showFailure(Throwable error, SessionManager manager) {
        if (error == null) {
            return;
        }
        if (error instanceof IllegalArgumentException && error.getMessage() != null
                && error.getMessage().startsWith("unknown command:")) {
            setStatusMessage(YELLOW + "Comando desconhecido." + RESET, 3, manager);
        } else {
            setStatusMessage(RED + "Erro: " + error.getMessage() + RESET, 5, manager);
        }
    }

    public static void showGoodbye() {
        System.out.println(BLUE + "Ate logo!" + RESET);
    }

    public static boolean confirmExit(SessionManager manager, Scanner scanner) {
        if (manager.getCurrentRuntime() == null) {
            return true;
        }
        stopLiveTimer();
        System.out.print(RED + BOLD + "\r* Sessao em progresso! Deseja cancelar e sair? [s/n]: " + RESET);
        String choice = scanner.nextLine().toLowerCase().trim();

        if (choice.equals("s")) {
            return true;
        }
        System.out.print(MOVE_UP + "\r" + ERASE_LINE);
        startLiveTimer(manager);
        return false;
    }

    public static void startLiveTimer(SessionManager manager) {
        if (scheduler != null) {
            scheduler.shutdownNow();
        }
        scheduler = Executors.newSingleThreadScheduledExecutor();
        String[] spinner = {"⏳", "⌛"};

        scheduler.scheduleAtFixedRate(() -> {
            System.out.print(SAVE_CURSOR);
            System.out.print(MOVE_UP + "\r" + ERASE_LINE);

            if (statusMessage != null && Instant.now().isBefore(messageExpiry)) {
                System.out.print(statusMessage);
            } else if (manager.getCurrentRuntime() != null) {
                Duration totalDisplay = manager.getCurrentRuntime().getDuration();
                String time = formatClock(totalDisplay);

                if (Timer.State.PAUSED != manager.getTimer().getState()) {
                    String icon = spinner[(int) (System.currentTimeMillis() / 500 % spinner.length)];
                    System.out.print(YELLOW + icon + " Foco: " + BOLD + time + RESET + " | 'stop' para encerrar");
                } else {
                    System.out.print(RED + BOLD + "|| PAUSADO (" + time + ")" + RESET);
                }
            }

            System.out.print(RESTORE_CURSOR);
            System.out.flush();
        }, 0, 250, TimeUnit.MILLISECONDS);
    }

    public static void stopLiveTimer() {
        if (scheduler != null) {
            scheduler.shutdownNow();
            scheduler = null;
        }
        clearStatusLine();
    }

    public static void runPomodoroLoop(SessionManager manager, Scanner scanner) {
        boolean flushOnFocus = true;
        Instant breakWindowStart = null;

        while (manager.getCurrentRuntime() != null) {
            if (!(manager.getTimer() instanceof PomodoroTimer pomodoro)) {
                break;
            }

            Timer.State state = pomodoro.getState();
            if (state == Timer.State.RUNNING) {
                if (flushOnFocus) {
                    flushStdin();
                    flushOnFocus = false;
                }
                breakWindowStart = null;
            } else if (state == Timer.State.PAUSED && breakWindowStart == null) {
                flushStdin();
                breakWindowStart = pomodoro.getPhaseStart();
            }

            drawPomodoro(pomodoro);

            PomodoroTimer.TickResult tick = pomodoro.tick();
            if (tick == PomodoroTimer.TickResult.CYCLE_COMPLETE) {
                manager.stopSession();
                break;
            }
            if (tick == PomodoroTimer.TickResult.TRANSITIONED) {
                flushStdin();
                if (pomodoro.getState() == Timer.State.PAUSED) {
                    breakWindowStart = pomodoro.getPhaseStart();
                } else {
                    breakWindowStart = null;
                    flushOnFocus = false;
                }
            }

            if (breakWindowStart != null && !pomodoro.isBreakWindowActive()) {
                breakWindowStart = null;
            }

            if (hasInput()) {
                String token = readStdinLine();
                if ("stop".equals(token)) {
                    if (breakWindowStart != null) {
                        manager.stopSession();
                        break;
                    }
                    handlePomodoroStop(manager, scanner);
                    if (manager.getCurrentRuntime() == null) {
                        break;
                    }
                    flushStdin();
                    continue;
                }
            }

            try {
                Thread.sleep(250);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
        }

        flushStdin();
        clearStatusLine();
    }

    private static void drawPomodoro(PomodoroTimer pomodoro) {
        System.out.print(SAVE_CURSOR + MOVE_UP + "\r" + ERASE_LINE);

        if (pomodoro.getState() == Timer.State.RUNNING || pomodoro.getState() == Timer.State.PAUSED) {
            Duration phaseDuration = pomodoro.getState() == Timer.State.RUNNING
                    ? pomodoro.getConfig().getFocusDuration()
                    : pomodoro.getConfig().getShortBreakDuration();
            Duration remaining = phaseDuration.minus(Duration.between(pomodoro.getPhaseStart(), Instant.now()));
            if (remaining.isNegative()) {
                remaining = Duration.ZERO;
            }
            String time = formatClock(remaining);
            String[] spinner = {"⏳", "⌛"};
            String icon = spinner[(int) (System.currentTimeMillis() / 500 % spinner.length)];

            if (pomodoro.getState() == Timer.State.RUNNING) {
                System.out.print(YELLOW + icon + " Pomodoro Foco: " + BOLD + time + RESET
                        + " | 'stop' para encerrar");
            } else {
                System.out.print(RED + BOLD + "|| DESCANSO (" + time + ")" + RESET
                        + (pomodoro.isBreakWindowActive() ? " | 'stop' direto" : ""));
            }
        }

        System.out.print(RESTORE_CURSOR);
        System.out.flush();
    }

    private static void handlePomodoroStop(SessionManager manager, Scanner scanner) {
        Duration duration = manager.getCurrentRuntime().getDuration();

        if (duration.compareTo(Duration.ofMinutes(5)) <= 0) {
            System.out.print(RED + BOLD + "\r* Sessao muito curta (" + duration.toMinutes() + "min). "
                    + "Deseja descarta-la? Digite EXATAMENTE: SIM" + RESET + "\n> ");
            if (scanner.nextLine().trim().equals("SIM")) {
                manager.cancelSession();
                System.out.println(YELLOW + "\r" + ERASE_LINE + "Sessao descartada." + RESET + "\n");
            }
            return;
        }

        System.out.println(RED + BOLD + "[1/3] Voce ja fez " + duration.toMinutes() + " minuto(s) focando." + RESET);
        System.out.println(YELLOW + "[2/3] Parar agora significa perder o momentum. Tem certeza?" + RESET);
        System.out.println(RED + BOLD + "[3/3] Para confirmar, digite EXATAMENTE: SIM" + RESET);
        System.out.print("> ");
        if (scanner.nextLine().trim().equals("SIM")) {
            manager.stopSession();
            System.out.println(BLUE + "\r✔ Sessao salva!" + RESET + "\n\n");
        } else {
            System.out.println(YELLOW + "Cancelado. Continuando sessao..." + RESET);
        }
    }

    private static void handleTooShortStop(SessionManager manager, Scanner scanner) {
        while (true) {
            System.out.print(RED + BOLD + "\r* Sessao muito curta (" + manager.getCurrentRuntime().getDuration().toMinutes() + "min). " +
                    "Deseja descarta-la e encerrar? [s/n]: " + RESET);
            String choice = scanner.nextLine().toLowerCase().trim();

            if (choice.equals("s")) {
                manager.cancelSession();
                System.out.println(YELLOW + "\r" + ERASE_LINE + "Sessao descartada." + RESET + "\n");
                break;
            } else if (choice.equals("n")) {
                System.out.print(MOVE_UP + "\r" + ERASE_LINE);
                startLiveTimer(manager);
                break;
            } else {
                System.out.print(YELLOW + "\r* Opcao invalida! Digite 's' ou 'n'." + RESET);
                try {
                    Thread.sleep(2000);
                } catch (InterruptedException ignored) {
                }
                System.out.print("\r" + ERASE_LINE);
            }
        }
    }

    private static void printListSessions(ApplicationContext context) {
        var sessions = context.getSessionRepository().findAll();
        System.out.println(BOLD + "\n--- HISTORICO ---" + RESET);
        if (sessions.isEmpty()) {
            System.out.println("Vazio.");
        } else {
            sessions.forEach(s -> System.out.printf(
                    "[%s] | %s | %d min | %d intervalos%n",
                    s.getTag() != null ? s.getTag().getName() : "Sem Tag",
                    s.getStartedAt(),
                    s.getTotalDuration().toMinutes(),
                    s.getIntervals().size()));
        }
        System.out.println();
    }

    private static String formatClock(Duration duration) {
        return String.format("%02d:%02d:%02d",
                duration.toHours(), duration.toMinutesPart(), duration.toSecondsPart());
    }

    private static boolean hasInput() {
        try {
            return System.in.available() > 0;
        } catch (IOException ignored) {
            return false;
        }
    }

    private static String readStdinLine() {
        StringBuilder line = new StringBuilder();
        try {
            int ch;
            while ((ch = System.in.read()) != -1 && ch != '\n') {
                if (ch != '\r') {
                    line.append((char) ch);
                }
            }
        } catch (IOException ignored) {
        }
        return line.toString().toLowerCase().trim();
    }

    private static void flushStdin() {
        try {
            while (System.in.available() > 0) {
                if (System.in.read() == -1) {
                    break;
                }
            }
        } catch (IOException ignored) {
        }
    }

    private static void clearStatusLine() {
        System.out.print(SAVE_CURSOR + MOVE_UP + "\r" + ERASE_LINE + RESTORE_CURSOR);
        System.out.flush();
    }
}
