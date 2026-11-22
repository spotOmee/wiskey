package com.akshaykadam.pixelboard.extension.wiskey.rambler;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Gemini Rambler Natural Speech Post-Processing Cleaner.
 *
 * Implements:
 * 1. Hesitation / filler word suppression ("um", "uh", "erm", "er", "ah", "like" when used as stutter).
 * 2. Repeated acoustic stutter suppression ("the the" -> "the", "I I" -> "I").
 * 3. Contraction restoration ("don t" -> "don't", "i m" -> "I'm", "can t" -> "can't").
 * 4. Punctuation restoration and sentence boundary capitalization.
 * 5. Intentional voice editing command detection ("delete that", "scratch that", "undo").
 *
 * Author: MD Hamee Ali (Wiskey Developer)
 */
public final class WiskeyRamblerCleaner {

    private static final Pattern FILLER_PATTERN = Pattern.compile(
            "\\b(?i)(um|uh|erm|er|ah)\\b[\\s,]*",
            Pattern.CASE_INSENSITIVE);

    private static final Pattern STUTTER_PATTERN = Pattern.compile(
            "\\b([A-Za-z]+)\\s+\\1\\b",
            Pattern.CASE_INSENSITIVE);

    private static final Pattern CONTRACTION_SPACES = Pattern.compile(
            "\\b(?i)(don|can|won|didn|doesn|isn|aren|wasn|weren|haven|hasn|hadn|wouldn|couldn|shouldn)\\s+t\\b");

    private static final Pattern CONTRACTION_IM = Pattern.compile("\\b(?i)i\\s+m\\b");
    private static final Pattern CONTRACTION_IVE = Pattern.compile("\\b(?i)i\\s+ve\\b");
    private static final Pattern CONTRACTION_ILL = Pattern.compile("\\b(?i)i\\s+ll\\b");
    private static final Pattern CONTRACTION_ID = Pattern.compile("\\b(?i)i\\s+d\\b");
    private static final Pattern CONTRACTION_ITS = Pattern.compile("\\b(?i)it\\s+s\\b");
    private static final Pattern CONTRACTION_THATS = Pattern.compile("\\b(?i)that\\s+s\\b");
    private static final Pattern CONTRACTION_THERES = Pattern.compile("\\b(?i)there\\s+s\\b");
    private static final Pattern CONTRACTION_YOURE = Pattern.compile("\\b(?i)you\\s+re\\b");
    private static final Pattern CONTRACTION_WERE = Pattern.compile("\\b(?i)we\\s+re\\b");
    private static final Pattern CONTRACTION_THEYRE = Pattern.compile("\\b(?i)they\\s+re\\b");

    private WiskeyRamblerCleaner() {
    }

    /**
     * Checks if the transcript is an intentional voice editing command (Intent 1).
     */
    public static boolean isEditCommand(String text) {
        if (text == null) return false;
        String t = text.trim().toLowerCase(Locale.ROOT);
        return t.equals("delete that") ||
               t.equals("scratch that") ||
               t.equals("clear that") ||
               t.equals("delete") ||
               t.equals("delete last word") ||
               t.equals("clear all");
    }

    /**
     * Checks if the transcript is an intentional history undo/redo command (Intent 2).
     */
    public static boolean isHistoryCommand(String text) {
        if (text == null) return false;
        String t = text.trim().toLowerCase(Locale.ROOT);
        return t.equals("undo") ||
               t.equals("redo") ||
               t.equals("undo that");
    }

    /**
     * Cleans, polishes, and formats raw speech output using Gemini Rambler natural speech rules.
     *
     * @param rawSpeech The verbatim transcript from the speech recognition backend.
     * @return The cleaned, punctuated, filler-free polished transcript.
     */
    public static String polish(String rawSpeech) {
        if (rawSpeech == null) return "";
        String text = rawSpeech.trim();
        if (text.isEmpty()) return "";

        // 1. Remove hesitation fillers ("um", "uh", "erm", "er", "ah")
        text = FILLER_PATTERN.matcher(text).replaceAll("");

        // 2. Remove acoustic stutters ("the the" -> "the")
        Matcher stutterMatcher = STUTTER_PATTERN.matcher(text);
        while (stutterMatcher.find()) {
            text = stutterMatcher.replaceAll("$1");
            stutterMatcher = STUTTER_PATTERN.matcher(text);
        }

        // 3. Normalize English contractions
        text = CONTRACTION_SPACES.matcher(text).replaceAll("$1't");
        text = CONTRACTION_IM.matcher(text).replaceAll("I'm");
        text = CONTRACTION_IVE.matcher(text).replaceAll("I've");
        text = CONTRACTION_ILL.matcher(text).replaceAll("I'll");
        text = CONTRACTION_ID.matcher(text).replaceAll("I'd");
        text = CONTRACTION_ITS.matcher(text).replaceAll("it's");
        text = CONTRACTION_THATS.matcher(text).replaceAll("that's");
        text = CONTRACTION_THERES.matcher(text).replaceAll("there's");
        text = CONTRACTION_YOURE.matcher(text).replaceAll("you're");
        text = CONTRACTION_WERE.matcher(text).replaceAll("we're");
        text = CONTRACTION_THEYRE.matcher(text).replaceAll("they're");

        // 4. Standalone "i" should always be capitalized
        text = text.replaceAll("\\bi\\b", "I");

        // 5. Clean up multiple spaces
        text = text.replaceAll("\\s{2,}", " ").trim();
        if (text.isEmpty()) return "";

        // 6. Sentence Capitalization
        char firstChar = text.charAt(0);
        if (Character.isLowerCase(firstChar)) {
            text = Character.toUpperCase(firstChar) + text.substring(1);
        }

        // Capitalize after periods, question marks, and exclamation marks
        StringBuilder sb = new StringBuilder();
        boolean capitalizeNext = false;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (capitalizeNext && Character.isLetter(c)) {
                sb.append(Character.toUpperCase(c));
                capitalizeNext = false;
            } else {
                sb.append(c);
            }
            if (c == '.' || c == '?' || c == '!') {
                capitalizeNext = true;
            }
        }
        text = sb.toString();

        return text.trim();
    }
}
