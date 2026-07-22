package fr.quentincillierre.hangman.controller;

import fr.quentincillierre.hangman.application.SoundManager;
import fr.quentincillierre.hangman.model.Difficulty;
import javafx.animation.FadeTransition;
import javafx.animation.ScaleTransition;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.input.KeyEvent;
import javafx.stage.Stage;
import javafx.util.Duration;

public class MenuController {

    // ── FXML nodes ──
    @FXML private Button easyBtn;
    @FXML private Button mediumBtn;
    @FXML private Button hardBtn;
    @FXML private Button startBtn;
    @FXML private Label  diffDescLabel;

    // ── State ──
    private Difficulty selectedDifficulty = Difficulty.EASY;

    // ── Difficulty descriptions ──
    private static final String DESC_EASY   =
            "📚 High-school words everyone knows — great to warm up!\nHint always shown. ✨";
    private static final String DESC_MEDIUM =
            "🏷️ College-level vocabulary — a step up from everyday words.\nStill got your hint! 🤔";
    private static final String DESC_HARD   =
            "🎓 Graduate & literary English — advanced and rare words.\nHint is still shown — you'll need it! 💀";

    // ────────────────────────────────────────────────
    //  Lifecycle
    // ────────────────────────────────────────────────

    @FXML
    public void initialize() {
        selectDifficulty(Difficulty.EASY);

        animateEntrance(easyBtn,   0);
        animateEntrance(mediumBtn, 80);
        animateEntrance(hardBtn,   160);
        animateEntrance(startBtn,  260);
    }

    // ────────────────────────────────────────────────
    //  Difficulty selection
    // ────────────────────────────────────────────────

    @FXML private void handleEasy()   { selectDifficulty(Difficulty.EASY);   }
    @FXML private void handleMedium() { selectDifficulty(Difficulty.MEDIUM); }
    @FXML private void handleHard()   { selectDifficulty(Difficulty.HARD);   }

    private void selectDifficulty(Difficulty d) {
        selectedDifficulty = d;

        easyBtn.getStyleClass()  .removeAll("pill-selected-easy", "pill-selected-medium", "pill-selected-hard");
        mediumBtn.getStyleClass().removeAll("pill-selected-easy", "pill-selected-medium", "pill-selected-hard");
        hardBtn.getStyleClass()  .removeAll("pill-selected-easy", "pill-selected-medium", "pill-selected-hard");

        switch (d) {
            case EASY   -> easyBtn.getStyleClass().add("pill-selected-easy");
            case MEDIUM -> mediumBtn.getStyleClass().add("pill-selected-medium");
            case HARD   -> hardBtn.getStyleClass().add("pill-selected-hard");
        }

        if (diffDescLabel != null) {
            FadeTransition ft = new FadeTransition(Duration.millis(180), diffDescLabel);
            ft.setFromValue(0.0); ft.setToValue(1.0);
            diffDescLabel.setText(switch (d) {
                case EASY   -> DESC_EASY;
                case MEDIUM -> DESC_MEDIUM;
                case HARD   -> DESC_HARD;
            });
            ft.play();
        }
    }

    // ────────────────────────────────────────────────
    //  Start game
    // ────────────────────────────────────────────────

    @FXML
    private void handleStart() {
        try {
            FXMLLoader loader = new FXMLLoader(
                    getClass().getResource("/fr/quentincillierre/hangman/application/game-view.fxml"));
            Parent root = loader.load();

            GameController gc = loader.getController();
            gc.setDifficulty(selectedDifficulty);

            Scene scene = new Scene(root, 800, 800);
            scene.setOnKeyTyped((KeyEvent e) -> gc.handleKeyboardInput(e.getCharacter()));

            Stage stage = (Stage) startBtn.getScene().getWindow();

            FadeTransition out = new FadeTransition(Duration.millis(220),
                    startBtn.getScene().getRoot());
            out.setFromValue(1.0); out.setToValue(0.0);
            out.setOnFinished(e -> {
                stage.setScene(scene);
                if (!SoundManager.isMuted()) SoundManager.startBackgroundMusic(selectedDifficulty);
                FadeTransition in = new FadeTransition(Duration.millis(320), root);
                in.setFromValue(0.0); in.setToValue(1.0);
                in.play();
            });
            out.play();

        } catch (Exception ex) {
            ex.printStackTrace();
        }
    }

    // ────────────────────────────────────────────────
    //  Entrance animation
    // ────────────────────────────────────────────────

    private void animateEntrance(javafx.scene.Node node, double delayMs) {
        if (node == null) return;
        node.setOpacity(0);
        node.setScaleX(0.88); node.setScaleY(0.88);

        ScaleTransition st = new ScaleTransition(Duration.millis(380), node);
        st.setDelay(Duration.millis(delayMs));
        st.setFromX(0.88); st.setToX(1.0);
        st.setFromY(0.88); st.setToY(1.0);

        FadeTransition ft = new FadeTransition(Duration.millis(380), node);
        ft.setDelay(Duration.millis(delayMs));
        ft.setFromValue(0.0); ft.setToValue(1.0);

        st.play(); ft.play();
    }
}
