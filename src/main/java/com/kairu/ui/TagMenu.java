package com.kairu.ui;

import java.util.Comparator;
import java.util.Map;
import java.util.Scanner;
import java.util.function.Function;
import java.util.stream.Collectors;

import com.kairu.core.Statistics.TagQuotaService;
import com.kairu.core.Statistics.TagQuotaService.TagQuotaStatus;
import com.kairu.core.session.Tag;
import com.kairu.core.session.TagService;

public class TagMenu {

    private final TagService tagService;
    private final TagQuotaService quotaService;
    private final Scanner scanner;

    public TagMenu(TagService tagService, TagQuotaService quotaService, Scanner scanner) {
        this.tagService = tagService;
        this.quotaService = quotaService;
        this.scanner = scanner;
    }

    public void run() {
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
        Map<String, TagQuotaStatus> statusByTag = quotaService.getStatus().stream()
                .collect(Collectors.toMap(TagQuotaStatus::tag, Function.identity()));
        var tags = tagService.listAll();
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
        try {
            Tag tag = tagService.create(name);
            System.out.println("Tag '" + tag.getName() + "' salva.");
        } catch (IllegalArgumentException e) {
            System.out.println("Nome invalido.");
        }
    }

    private void deleteTag() {
        System.out.print("Tag: ");
        String name = readLine();
        try {
            Tag tag = tagService.delete(name);
            System.out.println("Tag '" + tag.getName() + "' removida.");
        } catch (IllegalArgumentException e) {
            System.out.println("Tag invalida.");
        }
    }

    private void setQuota(boolean daily) {
        String period = daily ? "diaria" : "semanal";
        System.out.print("Tag: ");
        String name = readLine();
        if (tagService.find(name).isEmpty()) {
            System.out.println("Tag invalida.");
            return;
        }
        System.out.print("Cota " + period + " (0 remove): ");
        String input = readLine();
        Integer quota;
        try {
            quota = input.isBlank() ? 0 : Integer.parseInt(input.trim());
        } catch (NumberFormatException e) {
            System.out.println("Cota invalida.");
            return;
        }
        if (quota < 0) {
            System.out.println("Cota invalida.");
            return;
        }
        try {
            if (daily) {
                tagService.setDailyQuota(name, quota == 0 ? null : quota);
            } else {
                tagService.setWeeklyQuota(name, quota == 0 ? null : quota);
            }
            String normalized = name.toLowerCase().trim();
            System.out.println(quota == 0
                    ? "Cota " + period + " de " + normalized + " removida."
                    : "Cota " + period + " de " + normalized + " definida para " + quota + ".");
        } catch (IllegalArgumentException e) {
            System.out.println("Cota invalida.");
        }
    }

    private void removeQuota(boolean daily) {
        String period = daily ? "diaria" : "semanal";
        System.out.print("Tag: ");
        String name = readLine();
        if (tagService.find(name).isEmpty()) {
            System.out.println("Tag invalida.");
            return;
        }
        try {
            if (daily) {
                tagService.setDailyQuota(name, null);
            } else {
                tagService.setWeeklyQuota(name, null);
            }
            System.out.println("Cota " + period + " de " + name.toLowerCase().trim() + " removida.");
        } catch (IllegalArgumentException e) {
            System.out.println("Tag invalida.");
        }
    }

    private String readLine() {
        if (!scanner.hasNextLine()) return "";
        return scanner.nextLine();
    }
}
