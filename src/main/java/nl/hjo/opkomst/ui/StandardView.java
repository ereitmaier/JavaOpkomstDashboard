package nl.hjo.opkomst.ui;

import javafx.animation.PauseTransition;
import javafx.geometry.Insets;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.util.Duration;
import nl.hjo.opkomst.model.PlayerAttendance;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;

public class StandardView extends ScrollPane {

    private final DateTimeFormatter dtf = DateTimeFormatter.ofPattern("dd-MM-yyyy");

    public StandardView(List<PlayerAttendance> players, LocalDate selectedDate, String matchType) {
        VBox container = new VBox(6);
        container.setPadding(new Insets(4, 8, 8, 4));
        boolean isPast = selectedDate.isBefore(LocalDate.now());

        if ("T".equals(matchType)) {
            buildTrainingView(container, players, isPast);
        } else {
            buildMatchView(container, players, selectedDate);
        }

        setContent(container);
        setFitToWidth(true);
    }

    private void buildTrainingView(VBox container, List<PlayerAttendance> players, boolean isPast) {
        String targetCode = isPast ? "X" : "B";
        String title = isPast ? "Aanwezige Spelers ('X')" : "Bevestigde Spelers ('B')";

        List<PlayerAttendance> filtered = players.stream()
            .filter(p -> targetCode.equals(p.getStatus().getCode()))
            .toList();

        Label lbl = new Label("📋 " + title + " — " + filtered.size());
        lbl.getStyleClass().add("section-title");
        container.getChildren().add(lbl);

        if (filtered.isEmpty()) {
            container.getChildren().add(new Label("Geen spelers met status '" + targetCode + "' voor deze training."));
            return;
        }

        HBox columns = new HBox(20);
        Map<String, List<PlayerAttendance>> byGroup = filtered.stream()
            .collect(Collectors.groupingBy(PlayerAttendance::getGroupLabel, TreeMap::new, Collectors.toList()));

        byGroup.forEach((grp, list) -> {
            VBox col = new VBox(2);
            Label gLbl = new Label(grp + " - " + list.size());
            gLbl.getStyleClass().add("group-title");
            col.getChildren().add(gLbl);
            list.forEach(p -> col.getChildren().add(new Label("• " + p.getFirstName())));
            columns.getChildren().add(col);
        });
        container.getChildren().add(columns);
    }

    private void buildMatchView(VBox container, List<PlayerAttendance> players, LocalDate selectedDate) {
        // S1 bevat zowel "S1" als "S1 / S2", alfabetisch gesorteerd
        List<PlayerAttendance> s1 = filterByCodes(players, "S1", "S1 / S2");
        // S2 bevat zowel "S2" als "S1 / S2", alfabetisch gesorteerd
        List<PlayerAttendance> s2 = filterByCodes(players, "S2", "S1 / S2");
        List<PlayerAttendance> b  = filterByCodes(players, "B");

        // Uniek totaal aantal geselecteerde/bevestigde speelsters (voorkomt dubbeltelling bij S1 / S2)
        long uniqueTotal = players.stream()
            .filter(p -> List.of("S1", "S2", "S1 / S2", "B").contains(p.getStatus().getCode()))
            .count();

        Label lbl = new Label("📋 Geselecteerde / Bevestigde Spelers — " + uniqueTotal);
        lbl.getStyleClass().add("section-title");

        // Kopieerknoppen voor Vr1 en Vr2
        Button copyVr1Btn = createTeamCopyButton("🔵 Kopieer Vr1", "Selectie Vr1", selectedDate, s1);
        Button copyVr2Btn = createTeamCopyButton("🟡 Kopieer Vr2", "Selectie Vr2", selectedDate, s2);

        HBox copyBar = new HBox(10, copyVr1Btn, copyVr2Btn);
        copyBar.setPadding(new Insets(2, 0, 6, 0));

        container.getChildren().addAll(lbl, copyBar);

        HBox cols = new HBox(25);
        cols.getChildren().addAll(
            buildSimpleColumn("🔵 Vr1 (S1) - " + s1.size(), s1, "Geen spelers geselecteerd voor Vr1"),
            buildSimpleColumn("🟡 Vr2 (S2) - " + s2.size(), s2, "Geen spelers geselecteerd voor Vr2"),
            buildGroupedColumn("🟢 Bevestigd (B) - " + b.size(), b)
        );
        container.getChildren().add(cols);
    }

    private Button createTeamCopyButton(String buttonLabel, String teamHeader, LocalDate date, List<PlayerAttendance> teamList) {
        Button btn = new Button(buttonLabel);
        btn.setDisable(teamList.isEmpty());

        btn.setOnAction(e -> {
            String text = buildTeamClipboardText(teamHeader, date, teamList);
            ClipboardContent content = new ClipboardContent();
            content.putString(text);
            Clipboard.getSystemClipboard().setContent(content);

            btn.setText("✅ Gekopieerd!");
            PauseTransition pause = new PauseTransition(Duration.seconds(2));
            pause.setOnFinished(ev -> btn.setText(buttonLabel));
            pause.play();
        });
        return btn;
    }

    private String buildTeamClipboardText(String teamHeader, LocalDate date, List<PlayerAttendance> teamList) {
        String header = "*" + teamHeader + " (" + date.format(dtf) + ") - " + teamList.size() + " speelsters*";
        String names = teamList.stream()
            .map(p -> "• " + formatPlayerDisplayName(p))
            .collect(Collectors.joining("\n"));
        return header + "\n" + names;
    }

    private VBox buildSimpleColumn(String title, List<PlayerAttendance> list, String emptyMsg) {
        VBox box = new VBox(2);
        Label header = new Label(title);
        header.getStyleClass().add("group-title");
        box.getChildren().add(header);
        if (list.isEmpty()) {
            box.getChildren().add(new Label(emptyMsg));
        } else {
            list.forEach(p -> box.getChildren().add(new Label("• " + formatPlayerDisplayName(p))));
        }
        return box;
    }

    private VBox buildGroupedColumn(String title, List<PlayerAttendance> list) {
        VBox box = new VBox(2);
        Label header = new Label(title);
        header.getStyleClass().add("group-title");
        box.getChildren().add(header);
        if (list.isEmpty()) {
            box.getChildren().add(new Label("Geen spelers met status 'B'"));
        } else {
            Map<String, List<PlayerAttendance>> byGroup = list.stream()
                .collect(Collectors.groupingBy(PlayerAttendance::getGroupLabel, TreeMap::new, Collectors.toList()));
            byGroup.forEach((grp, players) -> {
                Label sub = new Label(grp + " (" + players.size() + ")");
                sub.setStyle("-fx-font-weight: bold; -fx-padding: 4 0 0 0;");
                box.getChildren().add(sub);
                players.forEach(p -> box.getChildren().add(new Label("• " + p.getFirstName())));
            });
        }
        return box;
    }

    private String formatPlayerDisplayName(PlayerAttendance p) {
        if ("S1 / S2".equals(p.getStatus().getCode())) {
            return p.getFirstName() + " *";
        }
        return p.getFirstName();
    }

    private List<PlayerAttendance> filterByCodes(List<PlayerAttendance> players, String... codes) {
        List<String> codeList = List.of(codes);
        return players.stream()
            .filter(p -> codeList.contains(p.getStatus().getCode()))
            .sorted(Comparator.comparing(PlayerAttendance::getFirstName, String.CASE_INSENSITIVE_ORDER))
            .toList();
    }
}