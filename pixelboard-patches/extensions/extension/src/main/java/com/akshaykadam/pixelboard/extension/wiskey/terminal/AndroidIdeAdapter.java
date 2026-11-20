package com.akshaykadam.pixelboard.extension.wiskey.terminal;

import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;

/**
 * AndroidIDE adapter.
 * Handles code editing, indentation preservation, and standard editor commit.
 *
 * Author: MD Hamee Ali (Wiskey Developer)
 */
public final class AndroidIdeAdapter implements ITerminalAdapter {

    public static final String PACKAGE_ANDROID_IDE = "com.itsaky.androidide";

    @Override
    public boolean canHandle(String packageName, String className, EditorInfo editorInfo) {
        if (packageName == null) {
            return false;
        }
        return packageName.equals(PACKAGE_ANDROID_IDE)
                || (className != null && className.contains("androidide"));
    }

    @Override
    public String sanitize(String text, boolean isTerminalMode) {
        if (text == null) {
            return "";
        }
        // In code editor mode, preserve internal newlines and formatting.
        // Strip carriage returns to keep uniform Unix newlines (\n).
        return text.replace("\r\n", "\n").replace("\r", "\n");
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
