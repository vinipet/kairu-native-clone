package com.kairu.core.commands.builtin;

import java.util.Comparator;
import java.util.Map;
import java.util.Scanner;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import com.kairu.core.Bootstrap.ApplicationContext;
import com.kairu.core.Statistics.TagQuotaService.TagQuotaStatus;
import com.kairu.core.commands.BuiltinCommand;
import com.kairu.core.commands.CommandResult;
import com.kairu.core.session.Tag;

public class TagQuotaCommand extends BuiltinCommand {

    private final ApplicationContext context;
    private final Scanner scanner;

    public TagQuotaCommand(ApplicationContext context, Scanner scanner) {
        this.context = context;
        this.scanner = scanner;
    }

    @Override
    public String name() {
        return "quotas";
    }

    @Override
    public Set<String> aliases() {
        return Set.of();
    }

    @Override
    public String description() {
        return "Define cotas de sessoes por tag";
    }

    @Override
    protected CommandResult<String> run(String[] args) {
        if (context.getManager().getCurrentRuntime() != null) {
            return CommandResult.failure(new IllegalStateException("Vai estudar, FOCO!!!"));
        }

        Map<String, TagQuotaStatus> statusByTag = context.getQuotas().getStatus().stream()
                .collect(Collectors.toMap(TagQuotaStatus::tag, Function.identity()));

        System.out.println("\n--- COTAS POR TAG ---");
        var tags = context.getTagRepository().findAll().stream()
                .sorted(Comparator.comparing(Tag::getName))
                .toList();
        if (tags.isEmpty()) {
            System.out.println("Vazio. Crie uma tag primeiro.");
        } else {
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

        System.out.println("1 - Definir cota diaria (0 remove)");
        System.out.println("2 - Definir cota semanal (0 remove)");
        System.out.println("3 - Remover cota diaria");
        System.out.println("4 - Remover cota semanal");
        System.out.println("0 - Voltar");
        System.out.print("> ");

        String choice = scanner.nextLine().trim();
        return switch (choice) {
            case "0" -> CommandResult.success("");
            case "1" -> setQuota(true);
            case "2" -> setQuota(false);
            case "3" -> removeQuota(true);
            case "4" -> removeQuota(false);
            default -> CommandResult.failure(new IllegalArgumentException("Opcao invalida."));
        };
    }

    private CommandResult<String> setQuota(boolean daily) {
        String period = daily ? "diaria" : "semanal";
        Tag tag = readTag();
        if (tag == null) {
            return CommandResult.failure(new IllegalArgumentException("Tag invalida."));
        }

        System.out.print("Cota " + period + " (0 remove): ");
        int quota;
        try {
            String input = scanner.nextLine().trim();
            quota = input.isBlank() ? 0 : Integer.parseInt(input);
        } catch (NumberFormatException e) {
            return CommandResult.failure(new IllegalArgumentException("Cota invalida."));
        }
        if (quota < 0) {
            return CommandResult.failure(new IllegalArgumentException("Cota invalida."));
        }

        saveQuota(tag, daily, quota == 0 ? null : quota);
        return CommandResult.success(quota == 0
                ? "Cota " + period + " de " + tag.getName() + " removida."
                : "Cota " + period + " de " + tag.getName() + " definida para " + quota + ".");
    }

    private CommandResult<String> removeQuota(boolean daily) {
        String period = daily ? "diaria" : "semanal";
        Tag tag = readTag();
        if (tag == null) {
            return CommandResult.failure(new IllegalArgumentException("Tag invalida."));
        }
        saveQuota(tag, daily, null);
        return CommandResult.success("Cota " + period + " de " + tag.getName() + " removida.");
    }

    private Tag readTag() {
        System.out.print("Tag: ");
        return context.getTagRepository().findByName(scanner.nextLine().toLowerCase().trim()).orElse(null);
    }

    private void saveQuota(Tag tag, boolean daily, Integer quota) {
        Tag updated = new Tag(
                tag.getName(),
                daily ? quota : tag.getDailyQuota(),
                daily ? tag.getWeeklyQuota() : quota);
        context.getTagRepository().save(updated);
    }
}
