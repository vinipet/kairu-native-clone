package com.kairu;

import java.util.Scanner;

import com.kairu.core.Bootstrap.ApplicationContext;
import com.kairu.core.Bootstrap.Bootstrap;
import com.kairu.core.Bootstrap.CommandBootstrap;
import com.kairu.core.commands.Dispatcher;
import com.kairu.core.session.SessionManager;
import com.kairu.ui.CliApp;

public class Application {

    private static SessionManager manager;
    private static ApplicationContext context;
    private static Dispatcher dispatcher;
    private static Scanner scanner = new Scanner(System.in);
    private static String statusMessage;

    public static void main(String[] args) {
        context = Bootstrap.createFileContext();
        manager = context.getManager();
        dispatcher = CommandBootstrap.createDispatcher(context, scanner);

        new CliApp(context, dispatcher, scanner).run();
        System.exit(0);
    }
}
