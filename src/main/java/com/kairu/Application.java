package com.kairu;

import java.time.ZoneId;
import java.util.Scanner;

import com.kairu.core.Bootstrap.ApplicationContext;
import com.kairu.core.Bootstrap.Bootstrap;
import com.kairu.core.Bootstrap.CommandBootstrap;
import com.kairu.core.commands.CommandResult;
import com.kairu.core.commands.Dispatcher;
import com.kairu.core.persistence.PersistencePaths;
import com.kairu.core.session.SessionManager;
import com.kairu.core.time.RealClock;
import com.kairu.ui.CliUi;

public class Application {

    private static SessionManager manager;
    private static ApplicationContext context;
    private static Dispatcher dispatcher;
    private static Scanner scanner = new Scanner(System.in);
    private static String statusMessage;

    public static void main(String[] args) {
        context = Bootstrap.createFileContext(new RealClock(ZoneId.systemDefault()));
        manager = context.getManager();
        dispatcher = CommandBootstrap.createDispatcher(context, scanner);

        CliUi.showBanner(PersistencePaths.env, context);
        System.out.println("\n\n");

        while (true) {
            System.out.print(CliUi.prompt(manager));
            if (!scanner.hasNextLine()) break;
            String input = scanner.nextLine().toLowerCase().trim();

            if (input.isEmpty()) continue;

            if (input.equals("exit")) {
                if (CliUi.confirmExit(manager, scanner)) break;
                else continue;
            }

            CliUi.stopLiveTimer();

            CommandResult<?> result = dispatcher.dispatch(input, new String[]{});
            Object data = null;

            if (result.isSuccess()) {
                data = result.getData().orElse(null);
                CliUi.handleSuccessResult(data instanceof String text ? text : null,
                        context, manager, scanner);
            } else {
                CliUi.showFailure(result.getError().orElse(null), manager);
            }

            if (manager.getCurrentRuntime() != null) {
                if (data instanceof String text && "pomodoro-mode".equals(text)) {
                    CliUi.runPomodoroLoop(manager, scanner);
                    continue;
                }
                CliUi.startLiveTimer(manager);
            }
        }

        CliUi.stopLiveTimer();
        CliUi.showGoodbye();
        System.exit(0);
    }
}
