package com.kairu.core.commands.builtin;

import java.util.Scanner;
import java.util.function.Function;

import com.kairu.core.Bootstrap.ApplicationContext;
import com.kairu.core.commands.BuiltinCommand;
import com.kairu.core.commands.CommandResult;
import com.kairu.core.config.ConfigService;
import com.kairu.core.config.UserConfig;
import com.kairu.core.session.TagService;
import com.kairu.ui.TagMenu;

public class ConfigCommand extends BuiltinCommand {

    private final ApplicationContext context;
    private final ConfigService configService;
    private final TagMenu tagMenu;
    private final Scanner scanner;

    public ConfigCommand(ApplicationContext context, Scanner scanner) {
        this.context = context;
        this.configService = new ConfigService(context);
        this.tagMenu = new TagMenu(new TagService(context.getTagRepository()), context.getQuotas(), scanner);
        this.scanner = scanner;
    }

    @Override
    public String name() {
        return "config";
    }

    @Override
    public String description() {
        return "Configuracoes e tags";
    }

    @Override
    protected CommandResult<String> run(String[] args) {
        if (context.getManager().getCurrentRuntime() != null) {
            return CommandResult.failure(new IllegalStateException("Vai estudar, FOCO!!!"));
        }

        while (true) {
            UserConfig config = configService.current();
            System.out.println("\n--- CONFIG ---");
            System.out.println("1 - dailyGoal: " + config.dailyGoal());
            System.out.println("2 - timezone: " + config.timezone());
            System.out.println("3 - focusMinutes: " + config.focusMinutes());
            System.out.println("4 - shortBreakMinutes: " + config.shortBreakMinutes());
            System.out.println("5 - focusCountPerCycle: " + config.focusCountPerCycle());
            System.out.println("6 - minSessionMinutes: " + config.minSessionMinutes());
            System.out.println("7 - luaDir: " + config.luaDir());
            System.out.println("8 - dataDir: " + config.dataDir());
            System.out.println("9 - tags");
            System.out.println("0 - voltar");
            System.out.print("> ");

            String choice = scanner.nextLine().trim();
            switch (choice) {
                case "0":
                    return CommandResult.success("");
                case "1":
                    editInt("dailyGoal", config.dailyGoal(), configService::updateDailyGoal);
                    break;
                case "2":
                    editTimezone();
                    break;
                case "3":
                    editInt("focusMinutes", config.focusMinutes(), configService::updateFocusMinutes);
                    break;
                case "4":
                    editInt("shortBreakMinutes", config.shortBreakMinutes(), configService::updateShortBreakMinutes);
                    break;
                case "5":
                    editInt("focusCountPerCycle", config.focusCountPerCycle(), configService::updateFocusCountPerCycle);
                    break;
                case "6":
                    editInt("minSessionMinutes", config.minSessionMinutes(), configService::updateMinSessionMinutes);
                    break;
                case "7":
                    editLuaDir();
                    break;
                case "8":
                    editDataDir();
                    break;
                case "9":
                    tagMenu.run();
                    break;
                default:
                    System.out.println("Opcao invalida.");
            }
        }
    }

    private void editTimezone() {
        System.out.print("timezone (IANA, ex: America/Sao_Paulo): ");
        String value = scanner.nextLine().trim();
        if (value.isBlank()) {
            return;
        }
        try {
            configService.updateTimezone(value);
            System.out.println("timezone salvo. Reinicie o app para aplicar no relogio.");
        } catch (IllegalArgumentException e) {
            System.out.println("Timezone invalido.");
        }
    }

    private void editLuaDir() {
        System.out.print("luaDir (caminho absoluto): ");
        String value = scanner.nextLine().trim();
        if (value.isBlank()) {
            return;
        }
        try {
            configService.updateLuaDir(value);
            System.out.println("luaDir salvo.");
        } catch (IllegalArgumentException e) {
            System.out.println("Caminho invalido.");
        }
    }

    private void editDataDir() {
        System.out.print("dataDir (caminho absoluto): ");
        String value = scanner.nextLine().trim();
        if (value.isBlank()) {
            return;
        }
        try {
            configService.updateDataDir(value);
            System.out.println("dataDir salvo. Reinicie o app para usar o novo caminho (nao migra dados).");
        } catch (IllegalArgumentException e) {
            System.out.println("Caminho invalido.");
        }
    }

    private void editInt(String name, int current, Function<Integer, UserConfig> updater) {
        System.out.print(name + " (atual " + current + "): ");
        String value = scanner.nextLine().trim();
        if (value.isBlank()) {
            return;
        }
        try {
            int parsed = Integer.parseInt(value);
            updater.apply(parsed);
            System.out.println(name + " salvo. Reinicie o app para aplicar no timer/meta.");
        } catch (NumberFormatException e) {
            System.out.println("Valor invalido.");
        } catch (IllegalArgumentException e) {
            System.out.println("Valor invalido.");
        } catch (IllegalStateException e) {
            System.out.println(e.getMessage());
        }
    }
}
