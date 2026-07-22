package fr.quentincillierre.hangman.application;

import javafx.application.Application;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Stage;

public class MainApp extends Application {

    @Override
    public void start(Stage primaryStage) throws Exception {
        // Start at the main menu
        FXMLLoader loader = new FXMLLoader(
                getClass().getResource("menu-view.fxml"));
        Parent root = loader.load();

        Scene scene = new Scene(root, 800, 800);

        primaryStage.setTitle("Hangman Game");
        primaryStage.setScene(scene);
        primaryStage.setResizable(false);

        // Clean up audio resources when the window is closed
        primaryStage.setOnCloseRequest(event -> SoundManager.stopBackgroundMusic());

        primaryStage.show();
    }

    public static void main(String[] args) {
        launch(args);
    }
}
