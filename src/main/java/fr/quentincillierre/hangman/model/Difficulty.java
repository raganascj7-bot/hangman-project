package fr.quentincillierre.hangman.model;

/** The three difficulty levels available in the main menu. */
public enum Difficulty {
    EASY,    // Full, descriptive hint shown at all times
    MEDIUM,  // Vague / cryptic hint (first sentence only, or category only)
    HARD     // No hint shown at all
}
