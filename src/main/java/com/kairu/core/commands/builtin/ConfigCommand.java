package com.kairu.core.commands.builtin;

import java.nio.file.Path;
import java.util.Comparator;
import java.util.Map;
import java.util.Scanner;
import java.util.function.Function;
import java.util.stream.Collectors;

import com.kairu.core.Bootstrap.ApplicationContext;
import com.kairu.core.Statistics.TagQuotaService.TagQuotaStatus;
import com.kairu.core.commands.BuiltinCommand;
import com.kairu.core.commands.CommandResult;
import com.kairu.core.config.ConfigService;
import com.kairu.core.config.UserConfig;
import com.kairu.core.session.Tag;

public class ConfigCommand extends BuiltinCommand {

    private final ApplicationContext context;
    private final ConfigService configService;
    private final Scanner scanner;

    public ConfigCommand(ApplicationContext context, Scanner scanner) {
        this.context = context;
        this.configService = new ConfigService(context);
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
                    tagMenu();
                    break;
                default:
                    System.out.println("Opcao invalida.");
            }
        }
    }

    private void tagMenu() {
        while (true) {
            printTags();
            System.out.println("1 - Criar tag");
            System.out.println("2 - Excluir tag");
            System.out.println("3 - Definir cota diaria (0 remove)");
            System.out.println("4 - Definir cota semanal (0 remove)");
            System.out.println("5 - Remover cota diaria");
            System.out.println("6 - Remover cota semanal");
            System.out.println("0 - Voltar");
            System.out.print("> ");

            String choice = scanner.nextLine().trim();
            switch (choice) {
                case "0":
                    return;
                case "1":
                    createTag();
                    break;
                case "2":
                    deleteTag();
                    break;
                case "3":
                    setQuota(true);
                    break;
                case "4":
                    setQuota(false);
                    break;
                case "5":
                    removeQuota(true);
                    break;
                case "6":
                    removeQuota(false);
                    break;
                default:
                    System.out.println("Opcao invalida.");
            }
        }
    }

    private void printTags() {
        Map<String, TagQuotaStatus> statusByTag = context.getQuotas().getStatus().stream()
                .collect(Collectors.toMap(TagQuotaStatus::tag, Function.identity()));
        var tags = context.getTagRepository().findAll().stream()
                .sorted(Comparator.comparing(Tag::getName))
                .toList();
        System.out.println("\n--- TAGS ---");
        if (tags.isEmpty()) {
            System.out.println("Vazio. Crie uma tag primeiro.");
            return;
        }
        for (Tag tag : tags) {
            TagQuotaStatus status = statusByTag.get(tag.getName());
            StringBuilder line = new StringBuilder("  " + tag.getName());
            if (status != null) {
                if (status.dailyQuota() != null) {
                    line.append(" | diaria ").append(status.dailyDone()).append("/").append(status.dailyQuota());
                }
                if (status.weeklyQuota() != null) {
                    line.append(" | semanal ").append(status.weeklyDone()).append("/").append(status.weeklyQuota());
                }
            } else {
                line.append(" | sem cota");
            }
            System.out.println(line);
        }
    }

    private void createTag() {
        System.out.print("Nome da tag: ");
        String name = scanner.nextLine();
        if (name == null || name.isBlank()) {
            System.out.println("Nome invalido.");
            return;
        }
        context.getTagRepository().save(new Tag(name));
        System.out.println("Tag '" + name.trim().toLowerCase() + "' salva.");
    }

    private void deleteTag() {
        Tag tag = readTag();
        if (tag == null) {
            System.out.println("Tag invalida.");
            return;
        }
        context.getTagRepository().deleteByName(tag.getName());
        System.out.println("Tag '" + tag.getName() + "' removida.");
    }

    private void setQuota(boolean daily) {
        String period = daily ? "diaria" : "semanal";
        Tag tag = readTag();
        if (tag == null) {
            System.out.println("Tag invalida.");
            return;
        }
        System.out.print("Cota " + period + " (0 remove): ");
        String input = scanner.nextLine().trim();
        int quota;
        try {
            quota = input.isBlank() ? 0 : Integer.parseInt(input);
        } catch (NumberFormatException e) {
            System.out.println("Cota invalida.");
            return;
        }
        if (quota < 0) {
            System.out.println("Cota invalida.");
            return;
        }
        saveQuota(tag, daily, quota == 0 ? null : quota);
        System.out.println(quota == 0
                ? "Cota " + period + " de " + tag.getName() + " removida."
                : "Cota " + period + " de " + tag.getName() + " definida para " + quota + ".");
    }

    private void removeQuota(boolean daily) {
        String period = daily ? "diaria" : "semanal";
        Tag tag = readTag();
        if (tag == null) {
            System.out.println("Tag invalida.");
            return;
        }
        saveQuota(tag, daily, null);
        System.out.println("Cota " + period + " de " + tag.getName() + " removida.");
    }

    private Tag readTag() {
        System.out.print("Tag: ");
        if (!scanner.hasNextLine()) return null;
        return context.getTagRepository().findByName(scanner.nextLine().toLowerCase().trim()).orElse(null);
    }

    private void saveQuota(Tag tag, boolean daily, Integer quota) {
        Tag updated = new Tag(
                tag.getName(),
                daily ? quota : tag.getDailyQuota(),
                daily ? tag.getWeeklyQuota() : quota);
        context.getTagRepository().save(updated);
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
