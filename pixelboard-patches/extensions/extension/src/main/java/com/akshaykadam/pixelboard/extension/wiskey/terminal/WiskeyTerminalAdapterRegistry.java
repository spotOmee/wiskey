package com.akshaykadam.pixelboard.extension.wiskey.terminal;

import android.view.inputmethod.EditorInfo;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Registry resolving the appropriate terminal adapter for the active input context.
 *
 * Author: MD Hamee Ali (Wiskey Developer)
 */
public final class WiskeyTerminalAdapterRegistry {

    private static final List<ITerminalAdapter> ADAPTERS;
    private static final ITerminalAdapter DEFAULT_ADAPTER;

    static {
        List<ITerminalAdapter> list = new ArrayList<ITerminalAdapter>();
        list.add(new TermuxAdapter());
        list.add(new AndroidIdeAdapter());
        list.add(new GenericTerminalAdapter());
        ADAPTERS = Collections.unmodifiableList(list);
        DEFAULT_ADAPTER = new GenericTerminalAdapter();
    }

    private WiskeyTerminalAdapterRegistry() {
    }

    public static ITerminalAdapter resolve(String packageName, String className, EditorInfo editorInfo) {
        for (ITerminalAdapter adapter : ADAPTERS) {
            try {
                if (adapter.canHandle(packageName, className, editorInfo)) {
                    return adapter;
                }
            } catch (Throwable ignored) {
            }
        }
        return DEFAULT_ADAPTER;
    }
}
