package fr.quentincillierre.hangman.controller;

import fr.quentincillierre.hangman.model.Difficulty;
import fr.quentincillierre.hangman.model.HangmanModel;
import fr.quentincillierre.hangman.model.WordRepository;
import fr.quentincillierre.hangman.application.SoundManager;
import javafx.animation.FadeTransition;
import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.PauseTransition;
import javafx.animation.ScaleTransition;
import javafx.animation.Timeline;
import javafx.animation.TranslateTransition;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Bounds;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.canvas.Canvas;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.stage.Stage;
import javafx.util.Duration;

import java.util.HashMap;
import java.util.Map;

/**
 * GameController — "Letters on the Line"
 *
 * Manages all gameplay state:
 *   - Difficulty selection (set by MenuController before scene load)
 *   - Letter input tracking
 *   - Gallows stage progression (0–10 wrongs → HangmanRenderer)
 *   - Hint visibility (Easy=full, Medium=vague, Hard=hidden)
 *   - Win/Loss detection → animated game-over overlay
 *   - Seamless transitions back to menu
 */
public class GameController {

    // ── FXML — gameplay nodes ──
    @FXML private HBox      wordContainer;
    @FXML private Label     wrongCountLabel;
    @FXML private Canvas    hangmanCanvas;
    @FXML private GridPane  keyboardGrid;
    @FXML private Button    newGameBtn;
    @FXML private Label     hintLabel;
    @FXML private Label     difficultyBadge;
    @FXML private StackPane hangmanCard;
    @FXML private Pane      animationLayer;

    // ── FXML — timer ──
    @FXML private VBox      timerBox;
    @FXML private Label     timerLabel;

    // ── FXML — game-over overlay ──
    @FXML private StackPane gameOverOverlay;
    @FXML private Label     overlayIcon;
    @FXML private Label     overlayTitle;
    @FXML private Label     overlayMessage;
    @FXML private HBox      overlayWordRow;
    @FXML private Label     overlayWordLabel;

    // ── State ──
    private Difficulty difficulty        = Difficulty.EASY;
    private HangmanModel model;
    private final Map<Character, Button> keyboardButtons = new HashMap<>();
    private int     previousWrongs       = 0;
    private int     previousGuessedSize  = 0;
    private boolean gameOverProcessed    = false;
    /** Prevents the Platform.runLater fallback from double-starting the game. */
    private boolean gameStarted          = false;

    // ── Hard mode timer state ──
    private Timeline hardTimer           = null;
    private int      timerSeconds        = 120;   // 2 minutes
    private long     lastGuessMillis     = 0;      // epoch ms of last guess
    private long     lastPenaltyMillis   = 0;      // epoch ms of last 5-sec penalty

    // ────────────────────────────────────────────────────────────
    //  Public API — called by MenuController before scene is shown
    // ────────────────────────────────────────────────────────────

    // ────────────────────────────────────────────────────────────
    //  JavaFX lifecycle
    /**
     * Called by JavaFX immediately after FXML injection.
     * Does NOT start the game yet — defers to setDifficulty() which is called
     * synchronously by MenuController right after loader.load(). The
     * Platform.runLater fallback handles the edge case where no caller sets
     * the difficulty (direct game start).
     */
    @FXML
    public void initialize() {
        hideOverlay();
        // Defer: setDifficulty() runs first (synchronous), then this fires on next pulse
        Platform.runLater(this::startIfNeeded);
    }

    /**
     * Called by MenuController AFTER loader.load() — FXML nodes are already
     * injected at this point, so resetGame() is safe to call immediately.
     */
    public void setDifficulty(Difficulty difficulty) {
        this.difficulty = difficulty;
        gameStarted = true;
        resetGame();
    }

    /** Fallback start with default difficulty if setDifficulty() was never called. */
    private void startIfNeeded() {
        if (!gameStarted) {
            gameStarted = true;
            resetGame();
        }
    }
    private void resetGame() {
        WordRepository repo = new WordRepository();
        WordRepository.HangmanWord hw = repo.getRandomWord(difficulty);
        this.model = new HangmanModel(hw.getWord(), hw.getHint());

        this.previousWrongs      = 0;
        this.previousGuessedSize = 0;
        this.gameOverProcessed   = false;

        hideOverlay();

        if (animationLayer != null) animationLayer.getChildren().clear();

        updateDifficultyBadge();
        generateKeyboard();
        refreshUI();

        // ── Hard mode timer ──
        stopHardTimer();
        if (difficulty == Difficulty.HARD) {
            timerSeconds      = 120;
            lastGuessMillis   = System.currentTimeMillis();
            lastPenaltyMillis = System.currentTimeMillis();
            showTimerBox(true);
            updateTimerLabel();
            startHardTimer();
        } else {
            showTimerBox(false);
        }
    }

    private void updateDifficultyBadge() {
        if (difficultyBadge == null) return;
        switch (difficulty) {
            case EASY   -> { difficultyBadge.setText("😊 BEGINNER");  difficultyBadge.getStyleClass().setAll("difficulty-badge", "badge-easy");   }
            case MEDIUM -> { difficultyBadge.setText("😤 STUDENT");   difficultyBadge.getStyleClass().setAll("difficulty-badge", "badge-medium"); }
            case HARD   -> { difficultyBadge.setText("💀 EXPERT");    difficultyBadge.getStyleClass().setAll("difficulty-badge", "badge-hard");   }
        }
    }

    // ────────────────────────────────────────────────────────────
    //  UI refresh — called after every letter guess
    // ────────────────────────────────────────────────────────────

    private void refreshUI() {
        // Mistake counter
        if (wrongCountLabel != null)
            wrongCountLabel.setText("%d / 10".formatted(model.getCurrentWrongs()));

        // Hint — always shown for all difficulties (hint text changes, word changes)
        if (hintLabel != null) {
            hintLabel.setVisible(true);
            hintLabel.setManaged(true);
            hintLabel.setText("💡 " + model.getHint());
        }

        // Word slots
        wordContainer.getChildren().clear();
        String word      = model.getWordToGuess();
        boolean gameOver = model.isLose() || model.isWin();

        for (int i = 0; i < word.length(); i++) {
            char c = word.charAt(i);

            VBox slot = new VBox();
            slot.getStyleClass().add("letter-slot");

            Label charLabel = new Label();
            charLabel.getStyleClass().add("letter-char");

            if (model.getGuessedLetter().contains(c)) {
                charLabel.setText(String.valueOf(c));
            } else if (gameOver) {
                // Reveal missed letters in red on game over
                charLabel.setText(String.valueOf(c));
                charLabel.setStyle("-fx-text-fill: #e879a0;");
            } else {
                charLabel.setText("");
            }

            Region underline = new Region();
            underline.getStyleClass().add("letter-underline");
            if (model.getGuessedLetter().contains(c))
                underline.setStyle("-fx-background-color: #5bb5e0;");
            else if (gameOver && !model.getGuessedLetter().contains(c))
                underline.setStyle("-fx-background-color: #e879a0;");

            slot.getChildren().addAll(charLabel, underline);
            wordContainer.getChildren().add(slot);
        }

        // Hangman canvas — gallows stage progression
        if (hangmanCanvas != null)
            HangmanRenderer.draw(hangmanCanvas, model.getCurrentWrongs());

        // Sound + shake on guess change
        int guesses = model.getGuessedLetter().size();
        if (guesses > previousGuessedSize) {
            boolean wasCorrect = model.getCurrentWrongs() == previousWrongs;
            if (!wasCorrect) {
                shake(hangmanCard);
                SoundManager.playIncorrect();
            } else {
                SoundManager.playCorrect();
                // arc fly is orchestrated by animateKeyCorrect (fired before refreshUI)
            }
            previousWrongs      = model.getCurrentWrongs();
            previousGuessedSize = guesses;
        }

        // Keyboard lock when game over
        keyboardGrid.setDisable(gameOver);

        // Game-over overlay
        if (gameOver && !gameOverProcessed) {
            gameOverProcessed = true;
            SoundManager.stopBackgroundMusic();

            if (model.isWin()) {
                SoundManager.playWin();
                ConfettiEffect.spawn(animationLayer);
                showOverlay(true);
            } else {
                SoundManager.playLose();
                shake(hangmanCard);
                showOverlay(false);
            }
        }

        updateKeyboardStyles();
    }

    // ────────────────────────────────────────────────────────────
    //  Game-Over Overlay
    // ────────────────────────────────────────────────────────────

    /**
     * Populates and fades in the overlay card.
     *
     * @param win  true = victory screen; false = loss screen
     */
    private void showOverlay(boolean win) {
        if (gameOverOverlay == null) return;

        // ── Populate content ──
        if (win) {
            overlayIcon.setText("🎉");
            overlayTitle.setText("You Win!");
            overlayTitle.getStyleClass().setAll("overlay-title", "overlay-title-win");
            overlayMessage.setText(pickWinMessage());
            overlayWordRow.setVisible(false);
            overlayWordRow.setManaged(false);
        } else {
            overlayIcon.setText("😔");
            overlayTitle.setText("Game Over");
            overlayTitle.getStyleClass().setAll("overlay-title", "overlay-title-lose");
            overlayMessage.setText(pickLoseMessage());
            overlayWordRow.setVisible(true);
            overlayWordRow.setManaged(true);
            overlayWordLabel.setText(model.getWordToGuess());
        }

        // ── Animate in ──
        gameOverOverlay.setVisible(true);
        gameOverOverlay.setMouseTransparent(false);

        // Fade backdrop
        FadeTransition ft = new FadeTransition(Duration.millis(320), gameOverOverlay);
        ft.setFromValue(0.0); ft.setToValue(1.0);
        ft.play();

        // Pop-in the card (first child of VBox inside StackPane)
        gameOverOverlay.getChildrenUnmodifiable()
                .stream()
                .filter(n -> n instanceof VBox)
                .findFirst()
                .ifPresent(card -> {
                    card.setScaleX(0.82); card.setScaleY(0.82);
                    ScaleTransition st = new ScaleTransition(Duration.millis(380), card);
                    st.setDelay(Duration.millis(80));
                    st.setFromX(0.82); st.setToX(1.0);
                    st.setFromY(0.82); st.setToY(1.0);
                    st.play();
                });
    }

    /** Hides and resets the overlay instantly (no animation). */
    private void hideOverlay() {
        if (gameOverOverlay == null) return;
        gameOverOverlay.setVisible(false);
        gameOverOverlay.setOpacity(0.0);
        gameOverOverlay.setMouseTransparent(true);
    }

    // ── Flavour messages ──
    private static final String[] WIN_MSGS  = {
        "You're a word wizard! 🧙",
        "Brilliant! The letters never stood a chance!",
        "Outstanding vocabulary skills! 🌟",
        "You cracked the code. Impressive! 🔓",
        "Word master detected! 🏆"
    };
    private static final String[] LOSE_MSGS = {
        "So close! Give it another try! 💪",
        "The word escaped you this time... 🌫️",
        "Don't give up — next round is yours!",
        "Tricky one! You'll get it next time. 🎯",
        "Knowledge grows one word at a time! 📖"
    };
    private static final java.util.Random rng = new java.util.Random();
    private String pickWinMessage()  { return WIN_MSGS[rng.nextInt(WIN_MSGS.length)]; }
    private String pickLoseMessage() { return LOSE_MSGS[rng.nextInt(LOSE_MSGS.length)]; }

    // ────────────────────────────────────────────────────────────
    //  Keyboard
    // ────────────────────────────────────────────────────────────

    private void generateKeyboard() {
        keyboardGrid.getChildren().clear();
        keyboardButtons.clear();

        for (char c = 'A'; c <= 'Z'; c++) {
            Button btn = new Button(String.valueOf(c));
            btn.setPrefSize(50, 50);
            btn.getStyleClass().add("key-btn");
            final String cs = String.valueOf(c);
            btn.setOnAction(e -> handleKeyboardInput(cs));
            int idx = c - 65;
            keyboardGrid.add(btn, idx % 13, idx / 13);
            keyboardButtons.put(c, btn);
        }
    }

    private void updateKeyboardStyles() {
        for (char c = 'A'; c <= 'Z'; c++) {
            Button btn = keyboardButtons.get(c);
            if (btn == null) continue;
            btn.getStyleClass().removeAll("used-correct", "used-wrong");
            if (model.getGuessedLetter().contains(c)) {
                btn.setDisable(true);
                btn.getStyleClass().add(
                    model.getWordToGuess().contains(String.valueOf(c))
                        ? "used-correct" : "used-wrong");
            } else {
                btn.setDisable(model.isWin() || model.isLose());
            }
        }
    }

    /** Called by both on-screen keyboard buttons and physical keyboard events. */
    public void handleKeyboardInput(String character) {
        if (model.isWin() || model.isLose()) return;
        if (character != null && character.length() == 1) {
            char letter = Character.toUpperCase(character.charAt(0));
            if ('A' <= letter && letter <= 'Z') {
                // Ignore already-guessed letters
                if (model.getGuessedLetter().contains(letter)) return;

                // Determine outcome BEFORE updating model (for animation routing)
                boolean isCorrect = model.getWordToGuess().contains(String.valueOf(letter));
                Button btn = keyboardButtons.get(letter);

                model.tryLetter(letter);
                lastGuessMillis   = System.currentTimeMillis();
                lastPenaltyMillis = System.currentTimeMillis();

                // Fire per-key animation immediately — before full UI refresh
                if (isCorrect) {
                    animateKeyCorrect(btn, letter);
                } else {
                    animateKeyWrong(btn);
                }

                refreshUI();
            }
        }
    }

    // ────────────────────────────────────────────────────────────
    //  FXML Button Handlers
    // ────────────────────────────────────────────────────────────

    /** "Play Again" — resets without leaving the scene. */
    @FXML
    private void handleNewGame() {
        stopHardTimer();
        resetGame();
        if (SoundManager.isBgmEnabled()) SoundManager.startBackgroundMusic(difficulty);
    }

    /** "← Menu" — fades back to the main menu. */
    @FXML
    private void handleBackToMenu() {
        stopHardTimer();
        try {
            SoundManager.stopBackgroundMusic();

            FXMLLoader loader = new FXMLLoader(
                    getClass().getResource("/fr/quentincillierre/hangman/application/menu-view.fxml"));
            Parent root = loader.load();
            Scene scene = new Scene(root, 800, 800);

            Stage stage = (Stage) newGameBtn.getScene().getWindow();

            FadeTransition out = new FadeTransition(Duration.millis(210),
                    newGameBtn.getScene().getRoot());
            out.setFromValue(1.0); out.setToValue(0.0);
            out.setOnFinished(e -> {
                stage.setScene(scene);
                FadeTransition in = new FadeTransition(Duration.millis(290), root);
                in.setFromValue(0.0); in.setToValue(1.0);
                in.play();
            });
            out.play();
        } catch (Exception ex) {
            ex.printStackTrace();
        }
    }

    // ────────────────────────────────────────────────────────────
    //  Animations
    // ────────────────────────────────────────────────────────────

    private void shake(javafx.scene.Node node) {
        if (node == null) return;
        TranslateTransition tt = new TranslateTransition(Duration.millis(50), node);
        tt.setFromX(0); tt.setByX(9);
        tt.setAutoReverse(true); tt.setCycleCount(6);
        tt.setOnFinished(e -> node.setTranslateX(0));
        tt.play();
    }

    /**
     * Full high-polish correct-key animation sequence:
     *   Phase 1 (0–110ms)  — key instantly turns green, scales up to 1.22×
     *   Phase 2 (0–280ms)  — key hovers/floats up then settles
     *   Phase 3 (180ms)    — sparkle particle burst dissolves from the key
     *   Phase 4 (300ms)    — key scales back to 1×, graceful fade begins
     *   Phase 5 (300–780ms)— letter glides along a cubic-bezier arc to its word slot
     *   Phase 6 (780ms)    — fly label snaps out; slot node pops in with spring scale
     */
    private void animateKeyCorrect(Button btn, char letter) {
        if (btn == null) return;

        // ── Phase 1: Immediate green highlight + scale up ──
        btn.getStyleClass().removeAll("used-correct", "used-wrong");
        btn.getStyleClass().add("used-correct");

        ScaleTransition scaleUp = new ScaleTransition(Duration.millis(110), btn);
        scaleUp.setToX(1.22); scaleUp.setToY(1.22);
        scaleUp.play();

        // ── Phase 2: Hover float (bob up then settle) ──
        TranslateTransition hover = new TranslateTransition(Duration.millis(140), btn);
        hover.setByY(-8);
        hover.setAutoReverse(true);
        hover.setCycleCount(2);
        hover.setOnFinished(e -> btn.setTranslateY(0));
        hover.play();

        // ── Phase 3: Particle burst at 180ms ──
        PauseTransition particleDelay = new PauseTransition(Duration.millis(180));
        particleDelay.setOnFinished(e -> spawnParticles(btn));
        particleDelay.play();

        // ── Phase 4 + 5: Scale back + launch bezier arc after 300ms hover ──
        PauseTransition launchDelay = new PauseTransition(Duration.millis(300));
        launchDelay.setOnFinished(e -> {
            // Key returns to 1× scale
            ScaleTransition scaleBack = new ScaleTransition(Duration.millis(230), btn);
            scaleBack.setToX(1.0); scaleBack.setToY(1.0);
            scaleBack.play();

            // Graceful fade-out (CSS disabled opacity resets it after)
            FadeTransition keyFade = new FadeTransition(Duration.millis(380), btn);
            keyFade.setFromValue(1.0);
            keyFade.setToValue(0.45);
            keyFade.setOnFinished(fe -> btn.setOpacity(1.0));
            keyFade.play();

            flyLetterAlongArc(letter);
        });
        launchDelay.play();
    }

    /**
     * Immediately styles the key red and plays a rapid side-to-side vibration
     * directly on the key button, confirming a wrong guess.
     */
    private void animateKeyWrong(Button btn) {
        if (btn == null) return;

        btn.getStyleClass().removeAll("used-correct", "used-wrong");
        btn.getStyleClass().add("used-wrong");

        TranslateTransition shakeKey = new TranslateTransition(Duration.millis(38), btn);
        shakeKey.setFromX(0); shakeKey.setByX(7);
        shakeKey.setAutoReverse(true);
        shakeKey.setCycleCount(6);
        shakeKey.setOnFinished(e -> btn.setTranslateX(0));
        shakeKey.play();
    }

    // ────────────────────────────────────────────────────────────
    //  Hard Mode Timer
    // ────────────────────────────────────────────────────────────

    private void startHardTimer() {
        hardTimer = new Timeline(new KeyFrame(Duration.seconds(1), e -> onTimerTick()));
        hardTimer.setCycleCount(Timeline.INDEFINITE);
        hardTimer.play();
    }

    private void stopHardTimer() {
        if (hardTimer != null) {
            hardTimer.stop();
            hardTimer = null;
        }
    }

    private void onTimerTick() {
        if (model == null || model.isWin() || model.isLose()) {
            stopHardTimer();
            return;
        }

        // Inactivity penalty: every 2 seconds without a guess → -5 seconds
        long now = System.currentTimeMillis();
        if (now - lastGuessMillis >= 2000 && now - lastPenaltyMillis >= 2000) {
            timerSeconds     = Math.max(0, timerSeconds - 5);
            lastPenaltyMillis = now;
        }

        timerSeconds = Math.max(0, timerSeconds - 1);
        updateTimerLabel();

        if (timerSeconds <= 0) {
            stopHardTimer();
            // Force a loss — inject 10 wrong guesses via the model
            forceTimerLoss();
        }
    }

    private void updateTimerLabel() {
        if (timerLabel == null) return;
        int m = timerSeconds / 60;
        int s = timerSeconds % 60;
        timerLabel.setText(String.format("%d:%02d", m, s));

        // Style: warning (red pulse) when <= 30 seconds
        if (timerSeconds <= 30) {
            timerLabel.getStyleClass().removeAll("timer-label-warning");
            timerLabel.getStyleClass().add("timer-label-warning");
        } else {
            timerLabel.getStyleClass().remove("timer-label-warning");
        }
    }

    private void showTimerBox(boolean show) {
        if (timerBox == null) return;
        timerBox.setVisible(show);
        timerBox.setManaged(show);
    }

    /** Called when the timer reaches 0 — forces a game-over loss. */
    private void forceTimerLoss() {
        // Exhaust all remaining guesses in the model
        String word = model.getWordToGuess();
        for (char c = 'A'; c <= 'Z' && !model.isLose(); c++) {
            if (!word.contains(String.valueOf(c)) && !model.getGuessedLetter().contains(c)) {
                model.tryLetter(c);
            }
        }
        keyboardGrid.setDisable(true);
        gameOverProcessed = true;
        SoundManager.stopBackgroundMusic();
        SoundManager.playLose();
        shake(hangmanCard);
        // Update canvas to full gallows
        if (hangmanCanvas != null)
            HangmanRenderer.draw(hangmanCanvas, model.getCurrentWrongs());
        showOverlay(false);
    }

    // ────────────────────────────────────────────────────────────
    //  Bezier Arc Fly System
    // ────────────────────────────────────────────────────────────

    /**
     * Finds every slot in wordContainer that matches `letter` and launches a
     * staggered bezier arc fly label to each one.
     */
    private void flyLetterAlongArc(char letter) {
        if (animationLayer == null) return;
        Button srcBtn = keyboardButtons.get(letter);
        if (srcBtn == null) return;

        Bounds srcScene = srcBtn.localToScene(srcBtn.getBoundsInLocal());
        double srcX = animationLayer.sceneToLocal(srcScene).getCenterX();
        double srcY = animationLayer.sceneToLocal(srcScene).getCenterY();

        String word = model.getWordToGuess();
        int matchIdx = 0;
        for (int i = 0; i < wordContainer.getChildren().size(); i++) {
            if (i >= word.length()) break;
            if (Character.toUpperCase(word.charAt(i)) != letter) continue;

            javafx.scene.Node slot = wordContainer.getChildren().get(i);
            Bounds slotScene = slot.localToScene(slot.getBoundsInLocal());
            double tX = animationLayer.sceneToLocal(slotScene).getCenterX();
            double tY = animationLayer.sceneToLocal(slotScene).getCenterY();

            final int slotIdx   = i;
            final int stagger   = matchIdx * 90;
            final double fSrcX  = srcX;
            final double fSrcY  = srcY;
            final double fTX    = tX;
            final double fTY    = tY;

            PauseTransition staggerPause = new PauseTransition(Duration.millis(stagger));
            staggerPause.setOnFinished(e ->
                    launchOneFlyLabel(letter, fSrcX, fSrcY, fTX, fTY, slotIdx));
            staggerPause.play();
            matchIdx++;
        }
    }

    /**
     * Creates a single fly label and animates it along a cubic bezier arc from
     * (srcX, srcY) to (tX, tY), then triggers a spring pop on the destination slot.
     */
    private void launchOneFlyLabel(char letter,
                                    double srcX, double srcY,
                                    double tX,   double tY,
                                    int slotIdx) {
        Label fly = new Label(String.valueOf(letter));
        fly.getStyleClass().add("fly-letter");
        fly.setLayoutX(srcX - 18);
        fly.setLayoutY(srcY - 18);
        fly.setOpacity(0);
        fly.setScaleX(0.85);
        fly.setScaleY(0.85);
        animationLayer.getChildren().add(fly);

        // Fade + scale in at origin
        FadeTransition fadeIn = new FadeTransition(Duration.millis(90), fly);
        fadeIn.setFromValue(0); fadeIn.setToValue(1.0);
        fadeIn.play();
        ScaleTransition scaleIn = new ScaleTransition(Duration.millis(90), fly);
        scaleIn.setFromX(0.85); scaleIn.setToX(1.0);
        scaleIn.setFromY(0.85); scaleIn.setToY(1.0);
        scaleIn.play();

        // Cubic bezier control points — elegant upward arc
        double dx = tX - srcX;
        double dy = tY - srcY;
        double arcLift = Math.max(70, Math.abs(dy) * 0.55 + Math.abs(dx) * 0.18);
        double cp1X = srcX + dx * 0.18;
        double cp1Y = srcY - arcLift;
        double cp2X = srcX + dx * 0.82;
        double cp2Y = tY  - arcLift * 0.45;

        // Build Timeline with 50 keyframes along the bezier
        int flightMs = 480;
        int steps    = 50;
        Timeline arc = new Timeline();
        for (int s = 0; s <= steps; s++) {
            double t  = s / (double) steps;
            // Cubic ease-in-out
            double te = t < 0.5 ? 4*t*t*t : 1 - Math.pow(-2*t + 2, 3) / 2.0;
            double bx = cubicBezier(te, srcX, cp1X, cp2X, tX);
            double by = cubicBezier(te, srcY, cp1Y, cp2Y, tY);
            // Scale swells at arc midpoint (perspective lift effect)
            double scl = 1.0 + 0.28 * Math.sin(Math.PI * t);
            final double fx   = bx - 18;
            final double fy   = by - 18;
            final double fscl = scl;
            arc.getKeyFrames().add(new KeyFrame(
                    Duration.millis((long)(flightMs * t)),
                    ev -> {
                        fly.setLayoutX(fx);
                        fly.setLayoutY(fy);
                        fly.setScaleX(fscl);
                        fly.setScaleY(fscl);
                    }
            ));
        }

        arc.setOnFinished(ev -> {
            // Snap out: fly label shrinks to 0
            ScaleTransition snapOut = new ScaleTransition(Duration.millis(110), fly);
            snapOut.setToX(0); snapOut.setToY(0);
            snapOut.setOnFinished(fe -> animationLayer.getChildren().remove(fly));
            snapOut.play();

            // Spring pop on the word slot (the letter just "landed")
            if (wordContainer.getChildren().size() > slotIdx) {
                javafx.scene.Node slotNode = wordContainer.getChildren().get(slotIdx);
                slotNode.setScaleX(1.4); slotNode.setScaleY(1.4);
                ScaleTransition slotPop = new ScaleTransition(Duration.millis(240), slotNode);
                slotPop.setToX(1.0); slotPop.setToY(1.0);
                slotPop.setInterpolator(Interpolator.SPLINE(0.25, 0.46, 0.45, 0.94));
                slotPop.play();
            }
        });

        arc.play();
    }

    /**
     * Bursts 8 sparkle particles outward from the given button's position on the
     * animation layer — the "particle dissolve" effect for a correct key press.
     */
    private void spawnParticles(Button btn) {
        if (animationLayer == null) return;
        Bounds btnScene = btn.localToScene(btn.getBoundsInLocal());
        double cx = animationLayer.sceneToLocal(btnScene).getCenterX();
        double cy = animationLayer.sceneToLocal(btnScene).getCenterY();

        String[] glyphs  = {"\u2726", "\u2727", "\u2022", "\u2605", "\u25c6", "\u2726", "\u2022", "\u2727"};
        String[] colours = {"#4cde80", "#27ae60", "#a8f0c6", "#2ecc71", "#1abc9c",
                            "#55efc4", "#00b894", "#81ecec"};
        int n = 8;
        for (int p = 0; p < n; p++) {
            Label particle = new Label(glyphs[p]);
            int   fontSize = 8 + (p % 3) * 3;
            particle.setStyle("-fx-text-fill: " + colours[p] + ";"
                    + "-fx-font-size: " + fontSize + "px;"
                    + "-fx-font-weight: bold;");
            particle.setLayoutX(cx - fontSize / 2.0);
            particle.setLayoutY(cy - fontSize / 2.0);
            animationLayer.getChildren().add(particle);

            double angle = p * (2 * Math.PI / n) + (p % 2 == 0 ? 0.2 : -0.15);
            double dist  = 22 + (p % 3) * 9.0;
            double dX    = Math.cos(angle) * dist;
            double dY    = Math.sin(angle) * dist;
            long   dur   = 280 + p * 18L;

            TranslateTransition move = new TranslateTransition(Duration.millis(dur), particle);
            move.setByX(dX); move.setByY(dY);
            move.setInterpolator(Interpolator.EASE_OUT);

            FadeTransition fade = new FadeTransition(Duration.millis(dur), particle);
            fade.setFromValue(1.0); fade.setToValue(0.0);
            fade.setOnFinished(e -> animationLayer.getChildren().remove(particle));

            ScaleTransition shrink = new ScaleTransition(Duration.millis(dur), particle);
            shrink.setToX(0.2); shrink.setToY(0.2);

            move.play(); fade.play(); shrink.play();
        }
    }

    /** Standard cubic bezier interpolation for one axis. */
    private static double cubicBezier(double t, double p0, double p1,
                                       double p2, double p3) {
        double mt = 1 - t;
        return mt*mt*mt*p0 + 3*mt*mt*t*p1 + 3*mt*t*t*p2 + t*t*t*p3;
    }
}