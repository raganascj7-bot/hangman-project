package fr.quentincillierre.hangman.controller;

import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.effect.DropShadow;
import javafx.scene.paint.Color;
import javafx.scene.paint.CycleMethod;
import javafx.scene.paint.LinearGradient;
import javafx.scene.paint.RadialGradient;
import javafx.scene.paint.Stop;
import javafx.scene.shape.StrokeLineCap;
import javafx.scene.shape.StrokeLineJoin;

/**
 * HangmanRenderer — Clean, modern, visually appealing hangman.
 *
 *  Gallows : dark slate wood with gradient shading and drop shadows
 *  Rope    : warm tan twisted rope with knot wraps
 *  Figure  : smooth rounded figure
 *              Circle head with calm blue eyes / grim X eyes
 *              Blue shirt torso, dark trousers, black shoes
 *              Rounded arms/legs with subtle joint dots
 *
 *  Canvas  : 300 x 260
 */
public class HangmanRenderer {

    // -- Canvas --
    private static final double W = 300, H = 260;

    // -- Gallows --
    private static final double BASE_Y = 238, POLE_X = 72, BEAM_Y = 22, ROPE_X = 200;

    // -- Figure pivots --
    private static final double HEAD_CX = ROPE_X, HEAD_CY = 86, HEAD_R = 20;
    private static final double NECK_TOP = HEAD_CY + HEAD_R, NECK_BOT = NECK_TOP + 7;
    private static final double TORSO_W = 17, TORSO_H = 42;
    private static final double TORSO_TOP = NECK_BOT, TORSO_BOT = TORSO_TOP + TORSO_H;
    // Arms
    private static final double L_ARM_X = HEAD_CX - 35, L_ARM_Y = TORSO_TOP + 20;
    private static final double R_ARM_X = HEAD_CX + 35, R_ARM_Y = TORSO_TOP + 20;
    // Legs
    private static final double L_KNEE_X = HEAD_CX - 13, L_KNEE_Y = TORSO_BOT + 24;
    private static final double R_KNEE_X = HEAD_CX + 13, R_KNEE_Y = TORSO_BOT + 24;
    private static final double L_FOOT_X = HEAD_CX - 20, L_FOOT_Y = TORSO_BOT + 46;
    private static final double R_FOOT_X = HEAD_CX + 20, R_FOOT_Y = TORSO_BOT + 46;

    // -- Colour palette --
    // Gallows slate wood
    private static final Color WD = Color.web("#28283A");
    private static final Color WM = Color.web("#44445E");
    private static final Color WL = Color.web("#6A6A88");
    private static final Color WE = Color.web("#9090A8");
    // Rope
    private static final Color RD = Color.web("#9A7850");
    private static final Color RM = Color.web("#C8A870");
    private static final Color RL = Color.web("#E0C896");
    // Skin (alive)
    private static final Color SK  = Color.web("#EEC9A6");
    private static final Color SKD = Color.web("#C8946A");
    private static final Color SKL = Color.web("#F8DEC4");
    // Skin (dead)
    private static final Color DSK  = Color.web("#C8B0A8");
    private static final Color DSKD = Color.web("#9E8888");
    // Shirt
    private static final Color SH_A = Color.web("#3E72A0");
    private static final Color SH_B = Color.web("#5E96C8");
    // Trousers
    private static final Color LG_A = Color.web("#252535");
    private static final Color LG_B = Color.web("#38384E");
    // Shoe
    private static final Color SHOE = Color.web("#18101E");
    // Face
    private static final Color IRIS  = Color.web("#2E5888");
    private static final Color PUPIL = Color.web("#12121E");

    // =========================================================
    //  Public API
    // =========================================================

    public static Canvas createCanvas() { return new Canvas(W, H); }

    /** Redraws for wrong count 0-10. */
    public static void draw(Canvas canvas, int stage) {
        GraphicsContext gc = canvas.getGraphicsContext2D();
        gc.clearRect(0, 0, W, H);
        gc.setLineCap(StrokeLineCap.ROUND);
        gc.setLineJoin(StrokeLineJoin.ROUND);
        boolean dead = (stage >= 10);

        if (stage >= 1) drawBase(gc);
        if (stage >= 2) drawPole(gc);
        if (stage >= 3) drawBeam(gc);
        if (stage >= 4) drawRope(gc, stage >= 5);

        // Person -- back to front
        if (stage >= 9)  drawLegs(gc, dead, stage);
        if (stage >= 6)  drawTorso(gc, dead);
        if (stage >= 7)  drawLeftArm(gc, dead);
        if (stage >= 8)  drawRightArm(gc, dead);
        if (stage >= 5)  drawHead(gc, dead);
    }

    // =========================================================
    //  Gallows
    // =========================================================

    private static void drawBase(GraphicsContext gc) {
        gc.save();
        double bx1 = POLE_X - 64, bx2 = POLE_X + 88;
        gc.setEffect(shadow(8, 0, 5, 0.28));
        gc.setFill(lgV(WL, WM, WD));
        gc.fillRoundRect(bx1, BASE_Y - 8, bx2 - bx1, 18, 9, 9);
        gc.setEffect(null);
        gc.setStroke(WE.deriveColor(0, 1, 1, 0.45)); gc.setLineWidth(1.3);
        gc.strokeLine(bx1 + 6, BASE_Y - 5, bx2 - 6, BASE_Y - 5);
        gc.restore();
    }

    private static void drawPole(GraphicsContext gc) {
        gc.save();
        double pw = 11;
        gc.setEffect(shadow(5, 3, 0, 0.20));
        gc.setFill(new LinearGradient(0, 0, 1, 0, true, CycleMethod.NO_CYCLE,
                new Stop(0, WD), new Stop(0.28, WM), new Stop(0.65, WL), new Stop(1, WM)));
        gc.fillRoundRect(POLE_X - pw / 2, BEAM_Y - 4, pw, BASE_Y - BEAM_Y + 4, 4, 4);
        gc.setEffect(null);
        gc.setStroke(WE.deriveColor(0, 1, 1, 0.3)); gc.setLineWidth(1);
        gc.strokeLine(POLE_X - pw / 2 + 2, BEAM_Y + 12, POLE_X - pw / 2 + 2, BASE_Y - 14);
        gc.restore();
    }

    private static void drawBeam(GraphicsContext gc) {
        gc.save();
        gc.setEffect(shadow(5, 0, 3, 0.22));
        gc.setFill(lgV(WL, WM, WD));
        gc.fillRoundRect(POLE_X, BEAM_Y - 5, ROPE_X - POLE_X + 10, 10, 4, 4);
        gc.setEffect(null);
        gc.setStroke(new LinearGradient(0, 0, 1, 1, true, CycleMethod.NO_CYCLE,
                new Stop(0, WL), new Stop(1, WD)));
        gc.setLineWidth(7.5);
        gc.strokeLine(POLE_X + 6, BEAM_Y + 42, POLE_X + 46, BEAM_Y + 4);
        gc.setFill(WD); gc.fillOval(ROPE_X + 2, BEAM_Y - 7, 12, 12);
        gc.setStroke(WL.deriveColor(0, 1, 1, 0.5)); gc.setLineWidth(1.2);
        gc.strokeOval(ROPE_X + 2, BEAM_Y - 7, 12, 12);
        gc.restore();
    }

    private static void drawRope(GraphicsContext gc, boolean personAttached) {
        gc.save();
        double rtX = ROPE_X + 7, rtY = BEAM_Y + 5;
        double nY = personAttached ? HEAD_CY - HEAD_R - 2 : HEAD_CY - 48;
        gc.setStroke(new LinearGradient(0, 0, 1, 0, true, CycleMethod.NO_CYCLE,
                new Stop(0, RD), new Stop(0.4, RL), new Stop(1, RD)));
        gc.setLineWidth(3.5);
        gc.setEffect(shadow(3, 1, 0, 0.14));
        gc.strokeLine(rtX, rtY, HEAD_CX, nY);
        gc.setEffect(null);
        for (int i = 0; i < 4; i++) {
            double wy = nY + i * 2.8;
            gc.setStroke(RM.deriveColor(0, 1, 1, 0.9 - i * 0.12));
            gc.setLineWidth(2.4 - i * 0.2);
            gc.strokeOval(HEAD_CX - 8, wy, 16, 6.5 - i * 0.5);
        }
        gc.restore();
    }

    // =========================================================
    //  Head
    // =========================================================

    private static void drawHead(GraphicsContext gc, boolean dead) {
        gc.save();
        Color skin = dead ? DSK : SK, skinD = dead ? DSKD : SKD, skinL = dead ? DSK : SKL;

        // Neck
        gc.setFill(new LinearGradient(0, 0, 1, 0, true, CycleMethod.NO_CYCLE,
                new Stop(0, skinD), new Stop(0.5, skin), new Stop(1, skinD)));
        gc.fillRoundRect(HEAD_CX - 5, NECK_TOP, 10, NECK_BOT - NECK_TOP + 2, 3, 3);

        // Head sphere
        gc.setEffect(shadow(10, 0, 4, 0.28));
        gc.setFill(new RadialGradient(0, 0, HEAD_CX - 7, HEAD_CY - 8, HEAD_R * 1.7,
                false, CycleMethod.NO_CYCLE,
                new Stop(0, skinL), new Stop(0.55, skin), new Stop(1, skinD)));
        gc.fillOval(HEAD_CX - HEAD_R, HEAD_CY - HEAD_R, HEAD_R * 2, HEAD_R * 2);
        gc.setEffect(null);
        gc.setStroke(skinD); gc.setLineWidth(1.5);
        gc.strokeOval(HEAD_CX - HEAD_R, HEAD_CY - HEAD_R, HEAD_R * 2, HEAD_R * 2);

        drawFace(gc, dead);
        gc.restore();
    }

    private static void drawFace(GraphicsContext gc, boolean dead) {
        double ey = HEAD_CY - 3;

        if (!dead) {
            for (double ex : new double[]{HEAD_CX - 8, HEAD_CX + 8}) {
                gc.setFill(Color.WHITE);    gc.fillOval(ex - 5, ey - 5, 10, 9);
                gc.setFill(IRIS);           gc.fillOval(ex - 3, ey - 3, 6,  6);
                gc.setFill(PUPIL);          gc.fillOval(ex - 2, ey - 2, 4,  4);
                gc.setFill(Color.WHITE);    gc.fillOval(ex,     ey - 2, 2,  2);
                gc.setStroke(PUPIL.deriveColor(0, 1, 1, 0.6)); gc.setLineWidth(1);
                gc.strokeOval(ex - 5, ey - 5, 10, 9);
            }
            gc.setStroke(SKD); gc.setLineWidth(1.5);
            gc.beginPath();
            gc.moveTo(HEAD_CX - 7, HEAD_CY + 10);
            gc.quadraticCurveTo(HEAD_CX, HEAD_CY + 13, HEAD_CX + 7, HEAD_CY + 10);
            gc.stroke();
        } else {
            gc.setStroke(Color.web("#C02020")); gc.setLineWidth(2.8);
            for (double ex : new double[]{HEAD_CX - 8, HEAD_CX + 8}) {
                gc.strokeLine(ex - 5, ey - 4, ex + 5, ey + 4);
                gc.strokeLine(ex + 5, ey - 4, ex - 5, ey + 4);
            }
            gc.setStroke(Color.web("#A03030")); gc.setLineWidth(1.8);
            gc.beginPath();
            gc.moveTo(HEAD_CX - 8, HEAD_CY + 12);
            gc.quadraticCurveTo(HEAD_CX, HEAD_CY + 8, HEAD_CX + 8, HEAD_CY + 12);
            gc.stroke();
        }
    }

    // =========================================================
    //  Torso
    // =========================================================

    private static void drawTorso(GraphicsContext gc, boolean dead) {
        gc.save();
        Color a = dead ? SH_A.desaturate().darker() : SH_A;
        Color b = dead ? SH_B.desaturate().darker() : SH_B;
        gc.setEffect(shadow(6, 1, 2, 0.22));
        gc.setFill(new LinearGradient(0, 0, 1, 0, true, CycleMethod.NO_CYCLE,
                new Stop(0, a), new Stop(0.5, b), new Stop(1, a)));
        gc.beginPath();
        gc.moveTo(HEAD_CX - TORSO_W,     TORSO_TOP);
        gc.lineTo(HEAD_CX + TORSO_W,     TORSO_TOP);
        gc.lineTo(HEAD_CX + TORSO_W - 4, TORSO_BOT);
        gc.lineTo(HEAD_CX - TORSO_W + 4, TORSO_BOT);
        gc.closePath(); gc.fill();
        gc.setEffect(null);
        gc.setStroke(a.darker()); gc.setLineWidth(1.2);
        gc.beginPath();
        gc.moveTo(HEAD_CX - TORSO_W,     TORSO_TOP);
        gc.lineTo(HEAD_CX + TORSO_W,     TORSO_TOP);
        gc.lineTo(HEAD_CX + TORSO_W - 4, TORSO_BOT);
        gc.lineTo(HEAD_CX - TORSO_W + 4, TORSO_BOT);
        gc.closePath(); gc.stroke();
        gc.setStroke(a.brighter().deriveColor(0, 1, 1, 0.5)); gc.setLineWidth(1.5);
        gc.strokeLine(HEAD_CX - 4, TORSO_TOP, HEAD_CX, TORSO_TOP + 6);
        gc.strokeLine(HEAD_CX + 4, TORSO_TOP, HEAD_CX, TORSO_TOP + 6);
        gc.restore();
    }

    // =========================================================
    //  Arms
    // =========================================================

    private static void drawLeftArm(GraphicsContext gc, boolean dead) {
        gc.save();
        Color sleeve = dead ? SH_A.desaturate().darker() : SH_A;
        Color skin   = dead ? DSK : SK;
        Color skinD  = dead ? DSKD : SKD;
        gc.setStroke(sleeve); gc.setLineWidth(9);
        gc.strokeLine(HEAD_CX - TORSO_W + 2, TORSO_TOP + 6, L_ARM_X, L_ARM_Y);
        gc.setStroke(skin); gc.setLineWidth(7);
        gc.strokeLine(L_ARM_X, L_ARM_Y, L_ARM_X - 5, L_ARM_Y + 16);
        gc.setFill(skinD); gc.fillOval(L_ARM_X - 4, L_ARM_Y - 4, 8, 8);
        gc.setFill(skin); gc.setStroke(skinD); gc.setLineWidth(1);
        gc.fillOval(L_ARM_X - 11, L_ARM_Y + 14, 13, 10);
        gc.strokeOval(L_ARM_X - 11, L_ARM_Y + 14, 13, 10);
        gc.restore();
    }

    private static void drawRightArm(GraphicsContext gc, boolean dead) {
        gc.save();
        Color sleeve = dead ? SH_A.desaturate().darker() : SH_A;
        Color skin   = dead ? DSK : SK;
        Color skinD  = dead ? DSKD : SKD;
        gc.setStroke(sleeve); gc.setLineWidth(9);
        gc.strokeLine(HEAD_CX + TORSO_W - 2, TORSO_TOP + 6, R_ARM_X, R_ARM_Y);
        gc.setStroke(skin); gc.setLineWidth(7);
        gc.strokeLine(R_ARM_X, R_ARM_Y, R_ARM_X + 5, R_ARM_Y + 16);
        gc.setFill(skinD); gc.fillOval(R_ARM_X - 4, R_ARM_Y - 4, 8, 8);
        gc.setFill(skin); gc.setStroke(skinD); gc.setLineWidth(1);
        gc.fillOval(R_ARM_X - 2, R_ARM_Y + 14, 13, 10);
        gc.strokeOval(R_ARM_X - 2, R_ARM_Y + 14, 13, 10);
        gc.restore();
    }

    // =========================================================
    //  Legs
    // =========================================================

    private static void drawLegs(GraphicsContext gc, boolean dead, int stage) {
        gc.save();
        if (stage >= 9)  drawOneLeg(gc, dead, -1);
        if (stage >= 10) drawOneLeg(gc, dead,  1);
        gc.restore();
    }

    private static void drawOneLeg(GraphicsContext gc, boolean dead, int dir) {
        double kx = dir < 0 ? L_KNEE_X : R_KNEE_X;
        double ky = dir < 0 ? L_KNEE_Y : R_KNEE_Y;
        double fx = dir < 0 ? L_FOOT_X : R_FOOT_X;
        double fy = dir < 0 ? L_FOOT_Y : R_FOOT_Y;
        Color la = dead ? LG_A.brighter() : LG_A;
        Color lb = dead ? LG_B.brighter() : LG_B;

        gc.setStroke(lb); gc.setLineWidth(11);
        gc.strokeLine(HEAD_CX + dir * 10, TORSO_BOT, kx, ky);
        gc.setFill(la); gc.fillOval(kx - 5, ky - 5, 10, 10);
        gc.setStroke(la); gc.setLineWidth(9);
        gc.strokeLine(kx, ky, fx, fy - 4);
        gc.setFill(SHOE);
        gc.beginPath();
        gc.moveTo(fx - 5,        fy - 4);
        gc.lineTo(fx - 5,        fy + 7);
        gc.lineTo(fx + dir * 14, fy + 7);
        gc.lineTo(fx + dir * 16, fy + 2);
        gc.lineTo(fx + dir * 12, fy - 4);
        gc.closePath(); gc.fill();
        gc.setStroke(Color.web("#2E1E3A")); gc.setLineWidth(1);
        gc.stroke();
        gc.setStroke(Color.web("#FFFFFF22")); gc.setLineWidth(1);
        gc.strokeLine(fx - 3, fy - 1, fx + dir * 9, fy - 1);
    }

    // =========================================================
    //  Helpers
    // =========================================================

    private static LinearGradient lgV(Color top, Color mid, Color bot) {
        return new LinearGradient(0, 0, 0, 1, true, CycleMethod.NO_CYCLE,
                new Stop(0, top), new Stop(0.5, mid), new Stop(1, bot));
    }

    private static DropShadow shadow(double r, double ox, double oy, double a) {
        int alpha = (int) Math.round(a * 255);
        String hex = String.format("#000000%02X", alpha);
        return new DropShadow(r, ox, oy, Color.web(hex));
    }
}
