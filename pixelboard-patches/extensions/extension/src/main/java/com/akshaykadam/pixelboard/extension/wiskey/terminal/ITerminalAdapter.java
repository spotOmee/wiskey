package com.akshaykadam.pixelboard.extension.wiskey.terminal;

import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;

/**
 * Modular interface for target-specific terminal and editor text insertion.
 * Guarantees command safety, strips accidental execution triggers,
 * and handles multiline bracketed paste.
 *
 * Author: MD Hamee Ali (Wiskey Developer)
 */
public interface ITerminalAdapter {

    /**
     * Checks if this adapter can handle the current foreground application.
     */
    boolean canHandle(String packageName, String className, EditorInfo editorInfo);

    /**
     * Sanitizes dictated text by stripping dangerous trailing newlines,
     * filtering control sequences, and neutralizing voice edit commands.
     */
    String sanitize(String text, boolean isTerminalMode);

    /**
     * Injects the sanitized text into the active InputConnection safely.
     * Never automatically executes commands.
     */
    boolean injectText(InputConnection inputConnection, String text, boolean isTerminalMode);

    /**
     * Indicates whether this target supports bracketed paste escape sequences.
     */
    boolean supportsBracketedPaste();

    /**
     * Wraps multiline text in bracketed paste escape codes (\e[200~ ... \e[201~).
     */
    String wrapBracketedPaste(String text);
}
