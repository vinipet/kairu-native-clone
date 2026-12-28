package com.kairu.ui;

import java.util.Scanner;

import com.kairu.core.Bootstrap.ApplicationContext;
import com.kairu.core.commands.CommandResult;
import com.kairu.core.commands.Dispatcher;
import com.kairu.core.persistence.PersistencePaths;
import com.kairu.core.session.SessionManager;

public class CliApp {

    private final ApplicationContext context;
    private final SessionManager manager;
    private final Dispatcher dispatcher;
    private final Scanner scanner;

    public CliApp(ApplicationContext context, Dispatcher dispatcher, Scanner scanner) {
        this.context = context;
        this.manager = context.getManager();
        this.dispatcher = dispatcher;
        this.scanner = scanner;
    }

    public void run() {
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
    }
}
