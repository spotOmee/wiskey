package com.akshaykadam.pixelboard.extension.wiskey.terminal;

import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;

/**
 * Termux & PRoot terminal adapter.
 * Handles Bash, Zsh, Fish, OpenCode TUI, Vim, Neovim, Tmux, Python & Node.js REPLs.
 * Enforces strict zero-auto-enter safety and handles multiline bracketed paste.
 *
 * Author: MD Hamee Ali (Wiskey Developer)
 */
public final class TermuxAdapter implements ITerminalAdapter {

    public static final String PACKAGE_TERMUX = "com.termux";
    private static final String BRACKETED_PASTE_START = "\u001B[200~";
    private static final String BRACKETED_PASTE_END = "\u001B[201~";

    @Override
    public boolean canHandle(String packageName, String className, EditorInfo editorInfo) {
        if (packageName == null) {
            return false;
        }
        return packageName.equals(PACKAGE_TERMUX)
                || (className != null && className.contains("termux"));
    }

    @Override
    public String sanitize(String text, boolean isTerminalMode) {
        if (text == null || text.isEmpty()) {
            return "";
        }
        // 1. Filter raw control characters except tab and newline
        StringBuilder clean = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '\t' || c == '\n' || c >= 32) {
                clean.append(c);
            }
        }
        String result = clean.toString();

        // 2. Strict Trailing Newline Stripping
        // Termux maps \n / \r immediately to Return/Enter which executes the command.
        // We strip any and all trailing newlines.
        while (result.endsWith("\r\n")) {
            result = result.substring(0, result.length() - 2);
        }
        while (result.endsWith("\n") || result.endsWith("\r")) {
            result = result.substring(0, result.length() - 1);
        }

        // 3. Neutralize destructive voice edit speech commands
        String lower = result.trim().toLowerCase();
        if (lower.equals("clear that") || lower.equals("clear line") || lower.equals("undo that")) {
            return ""; // Neutralized; do not inject as destructive shell command
        }

        return result;
    }

    @Override
    public boolean supportsBracketedPaste() {
        return true;
    }

    @Override
    public String wrapBracketedPaste(String text) {
        if (text == null || !text.contains("\n")) {
            return text;
        }
        return BRACKETED_PASTE_START + text + BRACKETED_PASTE_END;
    }

    @Override
    public boolean injectText(InputConnection inputConnection, String text, boolean isTerminalMode) {
        if (inputConnection == null || text == null || text.isEmpty()) {
            return false;
        }
        String prepared = sanitize(text, isTerminalMode);
        if (prepared.isEmpty()) {
            return false;
        }

        // Apply bracketed paste wrapping for multiline payloads
        if (prepared.contains("\n")) {
            prepared = wrapBracketedPaste(prepared);
        }

        return inputConnection.commitText(prepared, 1);
    }
}
