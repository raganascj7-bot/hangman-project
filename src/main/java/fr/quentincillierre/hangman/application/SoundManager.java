package fr.quentincillierre.hangman.application;

import fr.quentincillierre.hangman.model.Difficulty;

import javax.sound.sampled.*;
import java.io.ByteArrayInputStream;
import java.util.Random;

/**
 * SoundManager — Hangman Game Audio Engine
 *
 * Difficulty-specific background music:
 *   EASY   → Relaxing solo piano (slow, C major, gentle bell tones, 80 BPM)
 *   MEDIUM → Breezy pop/jazz feel (moderate, G major, mixed energy, 115 BPM)
 *   HARD   → Intense driving arcade theme (fast, A minor, aggressive, 172 BPM)
 *   null   → Menu theme (same as current Hard/arcade upbeat)
 *
 * SFX (all vastly improved):
 *   playCorrect()   — sparkling triple bell chime
 *   playIncorrect() — heavy kick + dissonant buzz + descending sweep
 *   playWin()       — ascending fanfare → triumph chord → crowd roar
 *   playLose()      — dissonant stab → dramatic trombone slide → boo crowd
 */
public class SoundManager {

    private static final float SR = 44100f;  // sample rate
    private static final Random rng = new Random();

    private static volatile Clip    bgClip      = null;
    private static volatile boolean bgmEnabled  = true;
    private static volatile boolean sfxEnabled  = true;
    private static volatile Difficulty lastDiff = null;

    // ── Public API ─────────────────────────────────────────────────

    public static boolean isBgmEnabled() { return bgmEnabled; }
    public static boolean isSfxEnabled() { return sfxEnabled; }
    public static boolean isMuted()      { return !bgmEnabled && !sfxEnabled; }

    public static synchronized void setBgmEnabled(boolean on) {
        bgmEnabled = on;
        if (!on) stopBackgroundMusic();
    }
    public static void setSfxEnabled(boolean on) { sfxEnabled = on; }

    public static synchronized void setMuted(boolean mute) {
        bgmEnabled = !mute;
        sfxEnabled = !mute;
        if (mute) stopBackgroundMusic();
    }

    /** Start BGM for a specific difficulty (stops whatever is currently playing). */
    public static synchronized void startBackgroundMusic(Difficulty d) {
        if (!bgmEnabled) return;
        stopBackgroundMusic();               // stop old track immediately
        lastDiff = d;
        final Difficulty diff = (d != null) ? d : Difficulty.EASY;
        new Thread(() -> {
            try {
                byte[] data = switch (diff) {
                    case EASY   -> buildEasyBgm();
                    case MEDIUM -> buildMediumBgm();
                    case HARD   -> buildHardBgm();
                };
                AudioFormat fmt = new AudioFormat(SR, 16, 1, true, false);
                AudioInputStream ais = new AudioInputStream(
                        new ByteArrayInputStream(data), fmt, data.length / 2L);
                Clip clip = AudioSystem.getClip();
                clip.open(ais);
                try { ((FloatControl) clip.getControl(FloatControl.Type.MASTER_GAIN)).setValue(0f); }
                catch (Exception ignored) {}
                synchronized (SoundManager.class) { bgClip = clip; }
                clip.loop(Clip.LOOP_CONTINUOUSLY);
            } catch (Exception ignored) {}
        }, "bg-music").start();
    }

    /** Start BGM with previously used difficulty (or menu theme if none). */
    public static synchronized void startBackgroundMusic() {
        startBackgroundMusic(lastDiff);
    }

    public static synchronized void stopBackgroundMusic() {
        if (bgClip != null) {
            bgClip.stop();
            bgClip.close();
            bgClip = null;
        }
    }

    // ═══════════════════════════════════════════════════
    //  Core Synthesis Primitives
    // ═══════════════════════════════════════════════════

    private static double env(double t, double dur, double att, double rel) {
        double ae = dur * att, rs = dur * (1 - rel);
        if (t < ae && ae > 0) return t / ae;
        if (t > rs && rel > 0) return Math.max(0, (dur - t) / (dur - rs));
        return 1.0;
    }

    private static void add(byte[] b, int idx, double v) {
        int bi = idx * 2;
        if (bi + 1 >= b.length) return;
        int ex  = (short)((b[bi+1] << 8) | (b[bi] & 0xFF));
        int mix = Math.max(-32768, Math.min(32767, (int)(ex + v * 32767)));
        b[bi]   = (byte)(mix & 0xFF);
        b[bi+1] = (byte)((mix >> 8) & 0xFF);
    }

    private static int ms(double millis) { return (int)(millis * SR / 1000.0); }

    /** Pure sine. */
    private static void sine(byte[] b, int s, int n,
                              double freq, double vol, double att, double rel) {
        for (int i = 0; i < n; i++) {
            int idx = s + i;
            if (idx*2+1 >= b.length) break;
            double t = i / (double) SR;
            add(b, idx, Math.sin(2*Math.PI*freq*t) * vol * env(t, n/(double)SR, att, rel));
        }
    }

    /** Warm tone: fundamental + harmonics. */
    private static void rich(byte[] b, int s, int n,
                              double freq, double vol, double att, double rel) {
        sine(b, s, n, freq,       vol*0.58, att, rel);
        sine(b, s, n, freq*2,     vol*0.26, att, rel);
        sine(b, s, n, freq*3,     vol*0.11, att, rel);
        sine(b, s, n, freq*4,     vol*0.05, att, rel);
    }

    /** Piano-like tone: softer, quicker decay on highs. */
    private static void piano(byte[] b, int s, int n,
                               double freq, double vol, double att, double rel) {
        sine(b, s, n, freq,       vol*0.52, att, rel+0.05);
        sine(b, s, n, freq*2,     vol*0.28, att, rel+0.10);
        sine(b, s, n, freq*3,     vol*0.12, att, rel+0.15);
        sine(b, s, n, freq*4,     vol*0.05, att, rel+0.20);
        sine(b, s, n, freq*5,     vol*0.02, att, rel+0.25);
        // Gentle percussive noise attack
        noise(b, s, Math.min(ms(8), n), vol*0.06, 0.005, 0.85);
    }

    /** Bell tone with inharmonic partials (shimmer). */
    private static void bell(byte[] b, int s, int n,
                              double freq, double vol, double att, double rel) {
        sine(b, s, n, freq,        vol*0.55, att, rel);
        sine(b, s, n, freq*2.76,   vol*0.22, att, rel);
        sine(b, s, n, freq*5.40,   vol*0.13, att, rel);
        sine(b, s, n, freq*8.93,   vol*0.06, att, rel);
        sine(b, s, n, freq*13.5,   vol*0.02, att, rel);
    }

    /** White noise. */
    private static void noise(byte[] b, int s, int n,
                               double vol, double att, double rel) {
        for (int i = 0; i < n; i++) {
            int idx = s + i;
            if (idx*2+1 >= b.length) break;
            double t = i / (double) SR;
            add(b, idx, (rng.nextDouble()*2-1) * vol * env(t, n/(double)SR, att, rel));
        }
    }

    /** Band-limited crowd noise. */
    private static void crowd(byte[] b, int s, int n,
                               double vol, double att, double rel,
                               double lo, double hi) {
        int V = 36;
        double[] f = new double[V], p = new double[V];
        for (int v = 0; v < V; v++) { f[v]=lo+rng.nextDouble()*(hi-lo); p[v]=rng.nextDouble()*2*Math.PI; }
        for (int i = 0; i < n; i++) {
            int idx = s+i;
            if (idx*2+1 >= b.length) break;
            double t = i/(double)SR, ev = env(t, n/(double)SR, att, rel), sum = 0;
            for (int v = 0; v < V; v++) sum += Math.sin(2*Math.PI*f[v]*t+p[v]);
            add(b, idx, (sum/V+(rng.nextDouble()*2-1)*0.28)*vol*ev);
        }
    }

    private static void play(byte[] buf) {
        try {
            AudioFormat fmt = new AudioFormat(SR, 16, 1, true, false);
            SourceDataLine sdl = AudioSystem.getSourceDataLine(fmt);
            sdl.open(fmt, buf.length);
            sdl.start();
            sdl.write(buf, 0, buf.length);
            sdl.drain();
            sdl.close();
        } catch (Exception ignored) {}
    }

    // ═══════════════════════════════════════════════════
    //  EASY BGM — Relaxing Solo Piano  (80 BPM, C major)
    //  Slow, gentle, lyrical — like a peaceful lullaby.
    //  Piano tones, soft bass, no drums, 8-bar loop.
    // ═══════════════════════════════════════════════════

    private static byte[] buildEasyBgm() {
        double BPM = 80, beat = 60000.0 / BPM;
        int total = 32;   // 8 bars × 4/4
        byte[] b = new byte[ms(total * beat) * 2];

        // C major notes
        double C3=130.81,D3=146.83,E3=164.81,F3=174.61,G3=196.00,A3=220.00,B3=246.94;
        double C4=261.63,D4=293.66,E4=329.63,F4=349.23,G4=392.00;
        double A4=440.00,B4=493.88,C5=523.25,D5=587.33,E5=659.25;
        double F5=698.46,G5=783.99,A5=880.00,C6=1046.50;

        // ── Gentle melody ──
        double[][] mel = {
            // Bar 1 — opening statement: C, E, G, C5
            {0, 1.2, C4}, {1.2, 0.8, E4}, {2, 1.0, G4}, {3, 1.0, C5},
            // Bar 2 — descend gently
            {4, 1.5, B4}, {5.5, 0.5, A4}, {6, 2.0, G4},
            // Bar 3 — moving phrase
            {8, 0.5, G4}, {8.5, 0.5, A4}, {9, 0.5, B4}, {9.5, 0.5, C5},
            {10, 1.0, D5}, {11, 1.0, E5},
            // Bar 4 — resolution
            {12, 1.5, C5}, {13.5, 0.5, B4}, {14, 2.0, C5},
            // Bar 5 — softer phrase, lower register
            {16, 1.0, E4}, {17, 1.0, G4}, {18, 1.0, A4}, {19, 1.0, G4},
            // Bar 6 — floaty feeling
            {20, 0.75, F4}, {20.75, 0.25, G4}, {21, 1.0, A4}, {22, 2.0, G4},
            // Bar 7 — ascending run, leading to climax
            {24, 0.5, C4}, {24.5, 0.5, E4}, {25, 0.5, G4}, {25.5, 0.5, C5},
            {26, 0.5, E5}, {26.5, 0.5, G5}, {27, 1.0, C5},
            // Bar 8 — peaceful resolution
            {28, 1.5, E5}, {29.5, 0.5, D5}, {30, 1.0, C5}, {31, 1.0, G4},
        };
        for (double[] n : mel) {
            int s = ms(n[0]*beat), d = ms(n[1]*beat*0.88);
            piano(b, s, d, n[2], 0.28, 0.006, 0.38);
        }

        // ── Alberti bass (C3-G3-E3-G3 pattern per bar) ──
        double[][] bassChords = {
            {C3,G3,E3}, {C3,G3,E3}, {C3,G3,E3}, {C3,G3,E3}, // bars 1-4
            {C3,G3,E3}, {F3,A3,C4*0.5}, {G3,B3,D4*0.5}, {C3,G3,E3}  // bars 5-8
        };
        for (int bar = 0; bar < 8; bar++) {
            double[] ch = bassChords[bar % bassChords.length];
            for (int beat8 = 0; beat8 < 8; beat8++) {
                double pos = bar*4 + beat8*0.5;
                double note = ch[beat8 % 3];
                int s = ms(pos*beat), d = ms(0.45*beat);
                piano(b, s, d, note, 0.13, 0.01, 0.55);
            }
        }

        // ── Soft sustaining pad chords (whole notes) ──
        double[][] pads = {
            {0, C4,E4,G4}, {4, C4,E4,G4}, {8, C4,F4,A4}, {12, C4,E4,G4},
            {16, A3,E4,G4}, {20, F3,A3,C4}, {24, G3,B3,D4}, {28, C4,E4,G4},
        };
        for (double[] p : pads) {
            int s = ms(p[0]*beat), d = ms(3.8*beat);
            sine(b, s, d, p[1], 0.04, 0.12, 0.50);
            sine(b, s, d, p[2], 0.035, 0.12, 0.50);
            sine(b, s, d, p[3], 0.03, 0.12, 0.50);
        }

        // ── Gentle high bell accents on downbeats ──
        double[] bells = {0, 4, 8, 12, 16, 20, 24, 28};
        for (double bt : bells) {
            int s = ms(bt*beat);
            bell(b, s, ms(1.5*beat), C5, 0.06, 0.01, 0.55);
        }

        return b;
    }

    // ═══════════════════════════════════════════════════
    //  MEDIUM BGM — Breezy Pop/Jazz  (115 BPM, G major)
    //  Moderate energy — has drive but stays melodic.
    //  Warm tones, gentle percussion, 8-bar loop.
    // ═══════════════════════════════════════════════════

    private static byte[] buildMediumBgm() {
        double BPM = 115, beat = 60000.0 / BPM;
        int total = 32;
        byte[] b = new byte[ms(total * beat) * 2];

        // G major / D major notes
        double G2=98.00,D3=146.83,G3=196.00,A3=220.00,B3=246.94;
        double C4=261.63,D4=293.66,E4=329.63,G4=392.00,A4=440.00;
        double B4=493.88,C5=523.25,D5=587.33,E5=659.25;
        double G5=783.99,A5=880.00,B5=987.77;

        // ── Melody ──
        double[][] mel = {
            // Bar 1
            {0, 0.5, G4}, {0.5, 0.5, A4}, {1, 1.0, B4}, {2, 0.5, D5}, {2.5, 0.5, E5},
            {3, 1.0, D5},
            // Bar 2
            {4, 0.5, B4}, {4.5, 0.5, A4}, {5, 1.0, G4}, {6, 0.5, A4}, {6.5, 0.5, B4},
            {7, 1.0, D5},
            // Bar 3
            {8, 0.5, G4}, {8.5, 0.5, B4}, {9, 0.5, D5}, {9.5, 0.5, G5},
            {10, 0.5, E5}, {10.5, 0.5, D5}, {11, 1.0, B4},
            // Bar 4
            {12, 0.5, A4}, {12.5, 0.5, B4}, {13, 0.5, C5}, {13.5, 0.5, D5},
            {14, 2.0, G4},
            // Bar 5
            {16, 0.5, D5}, {16.5, 0.5, E5}, {17, 0.5, G5}, {17.5, 0.5, A5},
            {18, 0.5, G5}, {18.5, 0.5, E5}, {19, 1.0, D5},
            // Bar 6
            {20, 0.5, B4}, {20.5, 0.5, C5}, {21, 0.5, D5}, {21.5, 0.5, E5},
            {22, 0.5, D5}, {22.5, 0.5, B4}, {23, 1.0, A4},
            // Bar 7
            {24, 0.5, B4}, {24.5, 0.5, D5}, {25, 0.5, E5}, {25.5, 0.5, G5},
            {26, 0.5, E5}, {26.5, 0.5, D5}, {27, 0.5, B4}, {27.5, 0.5, G4},
            // Bar 8
            {28, 0.5, A4}, {28.5, 0.5, B4}, {29, 0.5, D5}, {29.5, 0.5, E5},
            {30, 0.5, G5}, {30.5, 0.5, E5}, {31, 1.0, G4},
        };
        for (double[] n : mel) {
            int s = ms(n[0]*beat), d = ms(n[1]*beat*0.80);
            rich(b, s, d, n[2], 0.22, 0.01, 0.30);
        }

        // ── Walking bass ──
        double[][] bass = {
            {0,0.4,G2},{1,0.4,G2},{2,0.4,D3},{3,0.4,G3},
            {4,0.4,G2},{5,0.4,G2},{6,0.4,D3},{7,0.4,G3},
            {8,0.4,G2},{9,0.4,B3},{10,0.4,D3},{11,0.4,A3},
            {12,0.4,D3},{13,0.4,A3},{14,0.4,G2},{15,0.4,D3},
            {16,0.4,G2},{17,0.4,D3},{18,0.4,G2},{19,0.4,D3},
            {20,0.4,A3},{21,0.4,E4*0.5},{22,0.4,D3},{23,0.4,A3},
            {24,0.4,G2},{25,0.4,B3},{26,0.4,D3},{27,0.4,G3},
            {28,0.4,D3},{29,0.4,G2},{30,0.4,B3},{31,0.4,G2},
        };
        for (double[] n : bass) {
            int s = ms(n[0]*beat), d = ms(n[1]*beat);
            sine(b, s, d, n[2], 0.18, 0.015, 0.35);
            sine(b, s, d, n[2]*2, 0.06, 0.015, 0.42);
        }

        // ── Moderate percussion (snare on 2&4, light hi-hat) ──
        for (int bar = 0; bar < 8; bar++) {
            double base = bar * 4.0;
            // Kick (beats 1 and 3)
            for (double kb : new double[]{0, 2}) {
                int ks = ms((base+kb)*beat), kl = ms(75);
                for (int i = 0; i < kl && (ks+i)*2+1 < b.length; i++) {
                    double t = i/(double)SR, f = 100*Math.exp(-t*25), e = Math.exp(-t*15);
                    add(b, ks+i, Math.sin(2*Math.PI*f*t)*0.22*e);
                }
            }
            // Snare (beats 2 and 4)
            for (double sb : new double[]{1, 3}) {
                int ss = ms((base+sb)*beat);
                noise(b, ss, ms(35), 0.14, 0.01, 0.68);
                sine(b, ss, ms(50), 185, 0.08, 0.02, 0.72);
            }
            // Gentle hi-hat every beat
            for (double hh = 0; hh < 4; hh += 1.0) {
                noise(b, ms((base+hh)*beat), ms(10), 0.04, 0.01, 0.88);
            }
        }

        // ── Off-beat chord pings ──
        double[][] chords = {
            {0.5, G4,B4},{2.5, G4,D5},{4.5, G4,B4},{6.5, D4,G4},
            {8.5, E4,G4},{10.5, D4,A4},{12.5, G4,B4},{14.5, D4,G4},
            {16.5,G4,D5},{18.5,G4,D5},{20.5,A4,C5},{22.5,D4,A4},
            {24.5,G4,B4},{26.5,D4,A4},{28.5,G4,D5},{30.5,D4,G4},
        };
        for (double[] c : chords) {
            int s = ms(c[0]*beat), d = ms(0.30*beat);
            sine(b, s, d, c[1], 0.055, 0.02, 0.40);
            sine(b, s, d, c[2], 0.050, 0.02, 0.40);
        }

        return b;
    }

    // ═══════════════════════════════════════════════════
    //  HARD BGM — Intense Driving Theme  (172 BPM, A minor)
    //  Fast, tense, relentless — minor key, heavy percussion,
    //  chromatic bass, driving ostinato. 8-bar loop.
    // ═══════════════════════════════════════════════════

    private static byte[] buildHardBgm() {
        double BPM = 172, beat = 60000.0 / BPM;
        int total = 32;
        byte[] b = new byte[ms(total * beat) * 2];

        // A natural minor notes
        double A1=55.00,A2=110.00,E3=164.81,G3=196.00,A3=220.00,B3=246.94,C4=261.63;
        double D4=293.66,E4=329.63,F4=349.23,G4=392.00,A4=440.00,B4=493.88;
        double C5=523.25,D5=587.33,E5=659.25,F5=698.46,G5=783.99,A5=880.00;

        // ── Intense melody (staccato, aggressive) ──
        double[][] mel = {
            // Bar 1 — fast ascending
            {0, 0.25, A4},{0.25, 0.25, B4},{0.5, 0.25, C5},{0.75, 0.25, E5},
            {1, 0.5, A5},{1.5, 0.5, G5},{2, 0.5, E5},{2.5, 0.5, D5},
            {3, 1.0, C5},
            // Bar 2
            {4, 0.25, B4},{4.25, 0.25, C5},{4.5, 0.5, D5},{5, 0.5, E5},
            {5.5, 0.5, F5},{6, 0.5, E5},{6.5, 0.25, D5},{6.75, 0.25, C5},
            {7, 1.0, B4},
            // Bar 3 — chromatic tension
            {8, 0.25, A4},{8.25, 0.25, G4},{8.5, 0.25, F4},{8.75, 0.25, E4},
            {9, 0.5, A4},{9.5, 0.5, C5},{10, 0.5, E5},{10.5, 0.5, G5},
            {11, 1.0, A5},
            // Bar 4 — fast run down
            {12, 0.25, G5},{12.25, 0.25, F5},{12.5, 0.25, E5},{12.75, 0.25, D5},
            {13, 0.25, C5},{13.25, 0.25, B4},{13.5, 0.25, A4},{13.75, 0.25, G4},
            {14, 2.0, A4},
            // Bar 5
            {16, 0.5, E5},{16.5, 0.5, D5},{17, 0.5, C5},{17.5, 0.5, B4},
            {18, 0.5, A4},{18.5, 0.5, G4},{19, 0.5, F4},{19.5, 0.5, E4},
            // Bar 6 — power phrase
            {20, 0.25, A4},{20.25, 0.25, C5},{20.5, 0.25, E5},{20.75, 0.25, A5},
            {21, 0.5, G5},{21.5, 0.5, E5},{22, 0.5, D5},{22.5, 0.5, C5},
            {23, 1.0, B4},
            // Bar 7 — intense climb
            {24, 0.5, C5},{24.5, 0.5, D5},{25, 0.5, E5},{25.5, 0.5, F5},
            {26, 0.25, G5},{26.25, 0.25, A5},{26.5, 0.5, G5},{27, 0.5, F5},
            {27.5, 0.5, E5},
            // Bar 8 — dramatic resolution
            {28, 0.25, E5},{28.25, 0.25, D5},{28.5, 0.25, C5},{28.75, 0.25, B4},
            {29, 0.5, A4},{29.5, 0.5, G4},{30, 0.5, F4},{30.5, 0.5, E4},
            {31, 1.0, A4},
        };
        for (double[] n : mel) {
            int s = ms(n[0]*beat), d = ms(n[1]*beat*0.72);
            rich(b, s, d, n[2], 0.25, 0.005, 0.22);
        }

        // ── Heavy driving bass ostinato (16th-note pattern) ──
        // Alternates root, fifth, chromatic run
        double[] bassRoots = {A2,A2,A2,A2, A2,A2,E3,E3, A2,A2,C4*0.5,C4*0.5,
                               A2,A2,A2,A2, D4*0.25,D4*0.25,A2,A2, A2,A2,E3,E3,
                               A2,A2,G3,G3, A2,A2,A2,A2};
        for (int i = 0; i < 32*2; i++) {  // 32 beats × 2 eighth-notes
            double pos = i * 0.5;
            if (pos >= total) break;
            double note = bassRoots[Math.min(i/2, bassRoots.length-1)];
            int s = ms(pos*beat), d = ms(0.35*beat);
            sine(b, s, d, note, 0.22, 0.008, 0.32);
            sine(b, s, d, note*2, 0.09, 0.008, 0.38);
        }

        // ── Aggressive percussion ──
        for (int bar = 0; bar < 8; bar++) {
            double base = bar * 4.0;
            // Heavy kick: beat 1, and 2.5 every other bar
            for (double kb : new double[]{0, (bar%2==0 ? 2.5 : 2)}) {
                int ks = ms((base+kb)*beat), kl = ms(100);
                for (int i = 0; i < kl && (ks+i)*2+1 < b.length; i++) {
                    double t = i/(double)SR, f = 130*Math.exp(-t*30), e = Math.exp(-t*20);
                    add(b, ks+i, Math.sin(2*Math.PI*f*t)*0.35*e);
                }
                noise(b, ks, ms(20), 0.14, 0.01, 0.80);
            }
            // Snare on 2 and 4 (heavier)
            for (double sb : new double[]{1, 3}) {
                int ss = ms((base+sb)*beat);
                noise(b, ss, ms(45), 0.24, 0.005, 0.60);
                sine(b, ss, ms(70), 210, 0.12, 0.01, 0.65);
                sine(b, ss, ms(50), 350, 0.07, 0.01, 0.72);
            }
            // Fast hi-hat: every 8th note
            for (double hh = 0; hh < 4; hh += 0.5) {
                noise(b, ms((base+hh)*beat), ms(12), 0.07, 0.005, 0.85);
            }
            // Open hi-hat accent on beat 2.5
            noise(b, ms((base+2.5)*beat), ms(40), 0.10, 0.01, 0.72);
        }

        // ── Dissonant chord stabs (off-beat, tense) ──
        double[][] stabs = {
            {0.5,A4,C5},{1.5,E4,G4},{2.5,A4,C5},{3.5,E4,B4},
            {4.5,A4,D5},{5.5,F4,A4},{6.5,G4,B4},{7.5,E4,A4},
            {8.5,A4,C5},{9.5,C5,E5},{10.5,A4,D5},{11.5,G4,B4},
            {12.5,A4,C5},{13.5,E4,G4},{14.5,A4,E5},{15.5,G4,D5},
            {16.5,A4,C5},{17.5,G4,B4},{18.5,F4,A4},{19.5,E4,G4},
            {20.5,A4,C5},{21.5,A4,E5},{22.5,G4,B4},{23.5,F4,A4},
            {24.5,C5,E5},{25.5,D5,F5},{26.5,E5,G5},{27.5,D5,A5},
            {28.5,A4,C5},{29.5,G4,B4},{30.5,F4,A4},{31.5,E4,G4},
        };
        for (double[] st : stabs) {
            int s = ms(st[0]*beat), d = ms(0.22*beat);
            sine(b, s, d, st[1], 0.080, 0.01, 0.38);
            sine(b, s, d, st[2], 0.072, 0.01, 0.38);
        }

        return b;
    }

    // ═══════════════════════════════════════════════════
    //  SFX
    // ═══════════════════════════════════════════════════

    // ── ✅ CORRECT — sparkling triple bell chime ──
    public static void playCorrect() {
        if (!sfxEnabled) return;
        new Thread(() -> {
            byte[] buf = new byte[ms(650) * 2];
            double C5=523.25, E5=659.25, G5=783.99, C6=1046.50;
            bell(buf, 0,        ms(450), C5, 0.26, 0.005, 0.42);
            bell(buf, ms(130),  ms(400), E5, 0.23, 0.005, 0.44);
            bell(buf, ms(250),  ms(360), G5, 0.20, 0.005, 0.46);
            sine(buf, ms(20),   ms(500), C6,      0.08, 0.01, 0.60);
            sine(buf, ms(150),  ms(420), C6*1.5,  0.05, 0.01, 0.65);
            sine(buf, ms(270),  ms(360), C6*2.0,  0.03, 0.01, 0.70);
            noise(buf, 0,       ms(10),  0.10, 0.01, 0.85);
            noise(buf, ms(130), ms(8),   0.07, 0.01, 0.85);
            noise(buf, ms(250), ms(6),   0.05, 0.01, 0.85);
            play(buf);
        }, "sfx-correct").start();
    }

    // ── ❌ INCORRECT — heavy kick + buzz + pitch sweep ──
    public static void playIncorrect() {
        if (!sfxEnabled) return;
        new Thread(() -> {
            byte[] buf = new byte[ms(550) * 2];
            int kl = ms(140);
            for (int i = 0; i < kl && i*2+1 < buf.length; i++) {
                double t=i/(double)SR, f=110*Math.exp(-t*32), e=Math.exp(-t*16);
                add(buf, i, Math.sin(2*Math.PI*f*t)*0.35*e);
            }
            noise(buf, 0, ms(45), 0.22, 0.01, 0.72);
            sine(buf, 0, ms(420), 116.54, 0.22, 0.02, 0.32);
            sine(buf, 0, ms(400), 110.00, 0.18, 0.02, 0.35);
            sine(buf, 0, ms(350), 233.08, 0.09, 0.02, 0.40);
            int sl = ms(360); double fSt=300, fEd=45;
            for (int i = 0; i < sl && (i+ms(30))*2+1 < buf.length; i++) {
                double t=i/(double)SR, pg=i/(double)sl;
                double f=fSt*Math.pow(fEd/fSt,pg), e=Math.max(0,1.0-pg*1.05);
                add(buf, i+ms(30), Math.sin(2*Math.PI*f*t)*0.14*e);
            }
            play(buf);
        }, "sfx-incorrect").start();
    }

    // ── 🎉 WIN — ascending run → triumph chord → crowd ──
    public static void playWin() {
        if (!sfxEnabled) return;
        new Thread(() -> {
            int total = ms(4200);
            byte[] buf = new byte[total * 2];
            double G4=392,A4=440,B4=493.88,D5=587.33,E5=659.25,G5=783.99;
            double C5=523.25,C6=1046.50,G6=1567.98;
            crowd(buf, 0, ms(4000), 0.15, 0.10, 0.16, 180, 3800);
            crowd(buf, ms(400), ms(3400), 0.09, 0.08, 0.20, 450, 2200);
            double[] run = {G4,A4,B4,D5,E5,G5};
            for (int i = 0; i < run.length; i++) {
                int rs = ms(i*95);
                rich(buf, rs, ms(200), run[i], 0.25, 0.005, 0.35);
                noise(buf, rs, ms(10), 0.06, 0.01, 0.90);
            }
            int c1 = ms(680);
            rich(buf,c1,ms(550),G4,0.24,0.02,0.38); rich(buf,c1,ms(550),B4,0.22,0.02,0.38);
            rich(buf,c1,ms(550),D5,0.20,0.02,0.38); rich(buf,c1,ms(550),G5,0.17,0.02,0.38);
            int c2 = ms(1320);
            rich(buf,c2,ms(500),C5,0.22,0.02,0.38); rich(buf,c2,ms(500),E5,0.20,0.02,0.38);
            rich(buf,c2,ms(500),G5,0.18,0.02,0.38);
            int c3 = ms(1920);
            rich(buf,c3,ms(2000),G4,0.26,0.03,0.45); rich(buf,c3,ms(2000),B4,0.23,0.03,0.45);
            rich(buf,c3,ms(2000),D5,0.21,0.03,0.45); rich(buf,c3,ms(2000),G5,0.18,0.03,0.45);
            bell(buf,c3,ms(2000),C6,0.10,0.03,0.50); sine(buf,c3,ms(2000),G6,0.06,0.03,0.52);
            for (int w = 0; w < 6; w++) {
                int wS=ms(700+w*480), wD=ms(420); double base=1500+rng.nextInt(900);
                for (int i=0; i<wD && (wS+i)*2+1<buf.length; i++) {
                    double t=i/(double)SR, ev=env(t,wD/(double)SR,0.08,0.25);
                    double vib=Math.sin(2*Math.PI*7*t)*70;
                    add(buf,wS+i,Math.sin(2*Math.PI*(base+vib)*t)*0.075*ev);
                }
            }
            double[] claps = {220,380,540,700,860,1040,1240,1440,
                              1620,1780,1940,2120,2320,2520,2720,2920,3120,3320,3520,3720};
            for (double c : claps) {
                noise(buf,ms(c),ms(30),0.19,0.01,0.42);
                crowd(buf,ms(c),ms(25),0.10,0.01,0.52,700,5000);
            }
            play(buf);
        }, "sfx-win").start();
    }

    // ── 😔 LOSE — dissonant stab → trombone slide → boo crowd ──
    public static void playLose() {
        if (!sfxEnabled) return;
        new Thread(() -> {
            int total = ms(4500);
            byte[] buf = new byte[total * 2];
            crowd(buf, 0, ms(4200), 0.13, 0.10, 0.20, 65, 800);
            crowd(buf, ms(400), ms(3500), 0.08, 0.08, 0.26, 110, 420);
            int op = ms(60);
            rich(buf,op,ms(600),196.00,0.17,0.02,0.38);
            rich(buf,op,ms(600),233.08,0.15,0.02,0.38);
            rich(buf,op,ms(600),293.66,0.13,0.02,0.38);
            noise(buf,op,ms(40),0.14,0.01,0.75);
            double[] wahNotes={311.13,293.66,277.18}; double[] wahDurs={480,480,480,1300};
            double cursor=480;
            for (int n=0; n<4; n++) {
                int nS=ms(cursor), nLen=ms(wahDurs[n]);
                if (n<3) {
                    double freq=wahNotes[n];
                    for (int i=0; i<nLen && (nS+i)*2+1<buf.length; i++) {
                        double t=i/(double)SR, ev=env(t,nLen/(double)SR,0.04,0.24);
                        double vib=Math.sin(2*Math.PI*5.5*t)*5;
                        double s=Math.sin(2*Math.PI*(freq+vib)*t)*0.22*ev
                                +Math.sin(2*Math.PI*(freq*2+vib)*t)*0.10*ev
                                +Math.sin(2*Math.PI*(freq*3)*t)*0.05*ev
                                +Math.sin(2*Math.PI*(freq*4)*t)*0.025*ev;
                        add(buf,nS+i,s);
                    }
                } else {
                    double fSt=277.18,fEd=116.54;
                    for (int i=0; i<nLen && (nS+i)*2+1<buf.length; i++) {
                        double t=i/(double)SR, dur=nLen/(double)SR, pg=t/dur;
                        double freq=fSt*Math.pow(fEd/fSt,pg*pg);
                        double ev=env(t,dur,0.02,0.40), vib=Math.sin(2*Math.PI*5*t)*(4+pg*14);
                        double s=Math.sin(2*Math.PI*(freq+vib)*t)*0.25*ev
                                +Math.sin(2*Math.PI*(freq*2+vib)*t)*0.11*ev
                                +Math.sin(2*Math.PI*(freq*3)*t)*0.055*ev;
                        add(buf,nS+i,s);
                    }
                }
                cursor+=wahDurs[n];
            }
            sine(buf,ms(150),ms(3800),49.00,0.13,0.16,0.36);
            sine(buf,ms(150),ms(3800),98.00,0.08,0.16,0.38);
            sine(buf,ms(150),ms(3800),116.54,0.06,0.16,0.40);
            double[] booMs={100,650,1200,1750,2300,2850,3400};
            for (double bm : booMs) {
                int bs=ms(bm), bLen=ms(510); double p=112+rng.nextDouble()*38;
                sine(buf,bs,bLen,p,0.12,0.08,0.30);
                sine(buf,bs,bLen,p*4.5,0.055,0.08,0.30);
                sine(buf,bs,bLen,p*8.0,0.025,0.08,0.30);
            }
            play(buf);
        }, "sfx-lose").start();
    }
}
