package fr.quentincillierre.hangman.model;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * WordRepository — tiered word bank for "Letters on the Line"
 *
 * Words are stored in words_with_hints.txt with the format:
 *   WORD;DIFFICULTY;Full hint text
 *
 * Difficulty tiers define the vocabulary level — ALL tiers get full hints:
 *   EASY   → High-school vocabulary  (everyday, familiar words)
 *   MEDIUM → College-level words     (~2× harder than Easy)
 *   HARD   → Advanced English        (~4× harder than Easy, graduate/literary)
 *
 * Lines starting with '#' or blank lines are ignored.
 */
public class WordRepository {

    // ── Public data class ──────────────────────────────────────

    public static class HangmanWord {
        private final String word;
        private final String hint;

        public HangmanWord(String word, String hint) {
            this.word = word.trim().toUpperCase();
            this.hint = hint.trim();
        }

        public String getWord() { return word; }
        public String getHint() { return hint; }
    }

    // ── Fallback words per tier ────────────────────────────────

    private static final Map<Difficulty, HangmanWord> FALLBACKS =
            new EnumMap<>(Difficulty.class);

    static {
        FALLBACKS.put(Difficulty.EASY,   new HangmanWord("SUNSET",
                "The time of day when the sun goes below the horizon"));
        FALLBACKS.put(Difficulty.MEDIUM, new HangmanWord("CATALYST",
                "A substance or event that triggers a rapid process or change"));
        FALLBACKS.put(Difficulty.HARD,   new HangmanWord("EPHEMERAL",
                "Lasting for a very short time, transient and fleeting in nature"));
    }

    // ── Word pool cache (loaded once) ──────────────────────────

    private static Map<Difficulty, List<HangmanWord>> pool = null;
    private static final Object LOCK = new Object();

    private static final Random rng = new Random();

    // ── Public API ─────────────────────────────────────────────

    /**
     * Returns a random word appropriate for the given difficulty tier.
     * All difficulties include a full, descriptive hint.
     */
    public HangmanWord getRandomWord(Difficulty difficulty) {
        Map<Difficulty, List<HangmanWord>> wordPool = getPool();
        List<HangmanWord> tier = wordPool.get(difficulty);

        if (tier == null || tier.isEmpty())
            return FALLBACKS.get(difficulty);

        return tier.get(rng.nextInt(tier.size()));
    }

    /** Legacy fallback — defaults to EASY. */
    public HangmanWord getRandomWord() {
        return getRandomWord(Difficulty.EASY);
    }

    // ── Pool initialisation ────────────────────────────────────

    /** Lazily loads and caches the word pool on first call (thread-safe). */
    private static Map<Difficulty, List<HangmanWord>> getPool() {
        if (pool != null) return pool;
        synchronized (LOCK) {
            if (pool != null) return pool;
            pool = loadPool();
        }
        return pool;
    }

    private static Map<Difficulty, List<HangmanWord>> loadPool() {
        Map<Difficulty, List<HangmanWord>> result = new EnumMap<>(Difficulty.class);
        for (Difficulty d : Difficulty.values()) result.put(d, new ArrayList<>());

        InputStream is = WordRepository.class.getResourceAsStream("/words_with_hints.txt");
        if (is == null) return result;

        try (BufferedReader br = new BufferedReader(new InputStreamReader(is, "UTF-8"))) {
            String line;
            while ((line = br.readLine()) != null) {
                line = line.trim();

                // Skip comments and blank lines
                if (line.isEmpty() || line.startsWith("#")) continue;

                // Expected format: WORD;DIFFICULTY;Hint text
                String[] parts = line.split(";", 3);
                if (parts.length < 3) continue;

                String word = parts[0].trim();
                String tierStr = parts[1].trim().toUpperCase();
                String hint = parts[2].trim();

                if (word.isEmpty() || hint.isEmpty()) continue;

                Difficulty tier;
                try {
                    tier = Difficulty.valueOf(tierStr);
                } catch (IllegalArgumentException e) {
                    continue; // Skip unknown tier tags
                }

                result.get(tier).add(new HangmanWord(word, hint));
            }
        } catch (Exception e) {
            // Pool will be empty; callers fall back to FALLBACKS
        }
        return result;
    }
}
