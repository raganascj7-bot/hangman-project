package fr.quentincillierre.hangman.controller;

import javafx.animation.AnimationTimer;
import javafx.scene.layout.Pane;
import javafx.scene.paint.Color;
import javafx.scene.shape.Rectangle;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

public class ConfettiEffect {

    private static class Confetto {
        Rectangle shape;
        double x;
        double y;
        double vy; // vertical velocity
        double vx; // horizontal velocity
        double angle;
        double va; // angular velocity
        double swaySpeed;
        double swayAmount;
        double time;
    }

    public static void spawn(Pane pane) {
        pane.getChildren().clear();
        Random rand = new Random();
        List<Confetto> list = new ArrayList<>();
        Color[] colors = {
            Color.web("#3b82f6"), // Calm Blue
            Color.web("#10b981"), // Emerald Green
            Color.web("#f59e0b"), // Warm Amber
            Color.web("#ec4899"), // Soft Pink
            Color.web("#8b5cf6"), // Soft Purple
            Color.web("#06b6d4")  // Cyan
        };

        for (int i = 0; i < 90; i++) {
            Confetto c = new Confetto();
            double w = rand.nextDouble() * 8 + 6;
            double h = rand.nextDouble() * 8 + 6;
            c.shape = new Rectangle(w, h, colors[rand.nextInt(colors.length)]);
            c.shape.setArcWidth(4);
            c.shape.setArcHeight(4);
            
            c.x = rand.nextDouble() * (pane.getWidth() > 0 ? pane.getWidth() : 800);
            c.y = -20 - rand.nextDouble() * 200; // stagger start above screen
            c.vy = rand.nextDouble() * 3.5 + 2.0; // fall velocity
            c.vx = rand.nextDouble() * 1.5 - 0.75;
            c.angle = rand.nextDouble() * 360;
            c.va = rand.nextDouble() * 6 - 3;
            c.swaySpeed = rand.nextDouble() * 0.06 + 0.02;
            c.swayAmount = rand.nextDouble() * 1.6 + 0.6;
            c.time = rand.nextDouble() * 10;

            c.shape.setTranslateX(c.x);
            c.shape.setTranslateY(c.y);
            c.shape.setRotate(c.angle);
            pane.getChildren().add(c.shape);
            list.add(c);
        }

        new AnimationTimer() {
            private int frames = 0;
            @Override
            public void handle(long now) {
                frames++;
                List<Confetto> toRemove = new ArrayList<>();
                for (Confetto c : list) {
                    c.time += c.swaySpeed;
                    c.y += c.vy;
                    c.x += c.vx + Math.sin(c.time) * c.swayAmount;
                    c.angle += c.va;

                    c.shape.setTranslateX(c.x);
                    c.shape.setTranslateY(c.y);
                    c.shape.setRotate(c.angle);

                    if (c.y > pane.getHeight() + 20) {
                        toRemove.add(c);
                    }
                }

                for (Confetto c : toRemove) {
                    pane.getChildren().remove(c.shape);
                    list.remove(c);
                }

                if (list.isEmpty() || frames > 450) { // end loop on empty or timeout (7.5s)
                    for (Confetto c : list) {
                        pane.getChildren().remove(c.shape);
                    }
                    pane.getChildren().clear();
                    this.stop();
                }
            }
        }.start();
    }
}
