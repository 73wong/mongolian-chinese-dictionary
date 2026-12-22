package org.example.mongoldictionary;

import android.app.*;
import android.os.*;
import android.widget.EditText;
import java.lang.reflect.*;

final class NavigationChecks {
    static Object field(Object target, String name) throws Exception {
        Field f = target.getClass().getDeclaredField(name);
        f.setAccessible(true);
        return f.get(target);
    }

    static void call(Object target, String name) throws Exception {
        Method m = target.getClass().getDeclaredMethod(name);
        m.setAccessible(true);
        m.invoke(target);
    }

    interface Check {
        boolean ready() throws Exception;
    }

    static void await(Instrumentation i, Check check) throws Exception {
        long end = SystemClock.uptimeMillis() + 30000;
        while (SystemClock.uptimeMillis() < end) {
            boolean[] ready = {false};
            Throwable[] error = {null};
            i.runOnMainSync(() -> {
                try {
                    ready[0] = check.ready();
                } catch (Throwable e) {
                    error[0] = e;
                }
            });
            if (error[0] != null) throw new AssertionError(error[0]);
            if (ready[0]) return;
            SystemClock.sleep(25);
        }
        throw new AssertionError("Navigation timed out");
    }

    static String run(Instrumentation i) throws Exception {
        long start = SystemClock.uptimeMillis();
        MainActivity main = (MainActivity) i.startActivitySync(
                new android.content.Intent(i.getTargetContext(), MainActivity.class)
                        .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK));
        await(i, () -> (Boolean) field(main, "loaded"));
        long readyMs = SystemClock.uptimeMillis() - start;

        // Search state must survive settings open/close and detail open/back cleanly.
        i.runOnMainSync(() -> {
            try {
                main.results.searching = true;
                call(main, "home");
                ((EditText) field(main.results, "search")).setText("kereg");
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        await(i, () -> !((java.util.List<?>) field(main.results, "visible")).isEmpty());
        Object mainRoot = field(main, "root");

        // Settings open and back must restore the existing home tree and query without rebuilding.
        i.runOnMainSync(main::settingsPage);
        await(i, () -> (Boolean) field(main, "settingsOpen"));
        i.runOnMainSync(main::onBackPressed);
        await(i, () -> !(Boolean) field(main, "settingsOpen"));
        if (field(main, "root") != mainRoot || !"kereg".equals(field(main.results, "query"))) {
            throw new AssertionError("Settings lost dictionary state");
        }

        // Detail -> Back must restore the search query and ListView scroll offset.
        i.runOnMainSync(() -> {
            try {
                android.widget.ListView list = (android.widget.ListView) field(main.results, "list");
                list.setSelectionFromTop(2, -8);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        i.waitForIdleSync();
        int[] position = {0};
        int[] top = {0};
        i.runOnMainSync(() -> {
            try {
                android.widget.ListView list = (android.widget.ListView) field(main.results, "list");
                position[0] = list.getFirstVisiblePosition();
                top[0] = list.getChildAt(0).getTop();
                list.performItemClick(list.getChildAt(0), position[0], position[0]);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        await(i, () -> main.details);
        i.runOnMainSync(main::onBackPressed);
        await(i, () -> !main.details
                && ((android.widget.ListView) field(main.results, "list")).getChildCount() > 0
                && ((android.widget.ListView) field(main.results, "list")).getFirstVisiblePosition() == position[0]);
        if (!"kereg".equals(field(main.results, "query"))) {
            throw new AssertionError("Back lost query");
        }
        i.runOnMainSync(() -> {
            try {
                android.widget.ListView list = (android.widget.ListView) field(main.results, "list");
                if (Math.abs(list.getChildAt(0).getTop() - top[0]) > 2) {
                    throw new AssertionError("Back lost list offset");
                }
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        return "Main ready=" + readyMs + " ms; PASS: settings round-trip and detail back preserved search query and scroll offset";
    }
}
