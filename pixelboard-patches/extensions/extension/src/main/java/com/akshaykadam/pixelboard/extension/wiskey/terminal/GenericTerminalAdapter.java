package com.akshaykadam.pixelboard.extension.wiskey.terminal;

import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;

/**
 * Generic terminal fallback adapter.
 * Supports UserLAnd, ConnectBot, JuiceSSH, and other terminal emulators.
 *
 * Author: MD Hamee Ali (Wiskey Developer)
 */
public final class GenericTerminalAdapter implements ITerminalAdapter {

    @Override
    public boolean canHandle(String packageName, String className, EditorInfo editorInfo) {
        if (packageName == null) {
            return false;
        }
        String lower = packageName.toLowerCase();
        return lower.contains("terminal") || lower.contains("shell")
                || lower.contains("userland") || lower.contains("connectbot")
                || lower.contains("juicessh");
    }

    @Override
    public String sanitize(String text, boolean isTerminalMode) {
        if (text == null) {
            return "";
        }
        String clean = text;
        while (clean.endsWith("\r\n")) {
            clean = clean.substring(0, clean.length() - 2);
        }
        while (clean.endsWith("\n") || clean.endsWith("\r")) {
            clean = clean.substring(0, clean.length() - 1);
        }
        return clean;
    }

    @Override
    public boolean supportsBracketedPaste() {
        return false;
    }

    @Override
    public String wrapBracketedPaste(String text) {
        return text;
    }

    @Override
    public boolean injectText(InputConnection inputConnection, String text, boolean isTerminalMode) {
        if (inputConnection == null || text == null || text.isEmpty()) {
            return false;
        }
        String prepared = sanitize(text, isTerminalMode);
        return inputConnection.commitText(prepared, 1);
    }
}
