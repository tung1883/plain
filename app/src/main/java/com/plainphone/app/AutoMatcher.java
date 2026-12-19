package com.plainphone.app;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Finds the element a recorded step meant among those on screen now. When unsure it finds
 * nothing: a flow that stops is better than one that taps the wrong thing.
 */
final class AutoMatcher {

    private AutoMatcher() {}

    /** An element on screen, as far as matching cares. */
    static final class Seen {
        String id = "", label = "", desc = "", cls = "", hint = "";
        boolean editable;
        /** Whether it takes presses itself. */
        boolean presses;
        int x, y;
        int left, top, right, bottom;
    }

    /** A row is often described as several things, "name, preview, time": the first names it. */
    static String title(String words) {
        int end = words.length();
        for (String cut : new String[]{", ", "\n"}) {
            int i = words.indexOf(cut);
            if (i >= 0 && i < end) end = i;
        }
        return words.substring(0, end).trim();
    }

    /** Whether an element goes by this name. */
    static boolean called(Seen s, String name) {
        return same(name, s.label) || same(name, s.desc) || same(name, title(s.label))
                || same(name, title(s.desc));
    }

    /**
     * The one element a check looks at: the smallest of its kind covering the place it was picked
     * at, or with the same id there. Null when nothing is there.
     */
    static Seen at(AutoScript.Target want, List<Seen> screen) {
        Seen best = null;
        long smallest = Long.MAX_VALUE;
        for (Seen s : screen) {
            boolean here = want.x >= s.left && want.x < s.right && want.y >= s.top && want.y < s.bottom;
            boolean kind = want.id.isEmpty() ? want.cls.isEmpty() || want.cls.equals(s.cls)
                    : want.id.equals(s.id);
            if (!here || !kind) continue;
            long area = (long) (s.right - s.left) * (s.bottom - s.top);
            if (area < smallest) {
                smallest = area;
                best = s;
            }
        }
        return best;
    }

    static final class Result {
        /** Index of the element, or -1. */
        final int index;
        /** Several elements fit equally and nothing tells them apart. */
        final boolean unsure;

        private Result(int index, boolean unsure) {
            this.index = index;
            this.unsure = unsure;
        }
    }

    private static final Result NOTHING = new Result(-1, false);

    private static boolean same(String a, String b) {
        return a.trim().equalsIgnoreCase(b.trim());
    }

    /**
     * @param typing whether the step types into the element: a field's text changes, so its label
     *               says nothing then
     */
    static Result find(AutoScript.Target want, Map<String, String> values, List<Seen> screen,
                       boolean typing) {
        String label = typing ? "" : AutoScript.fill(want.label, values);
        String desc = AutoScript.fill(want.desc, values);
        String any = want.any;
        boolean named = AutoScript.hasInput(want.label) || AutoScript.hasInput(want.desc) || !any.isEmpty();
        List<Integer> best = new ArrayList<>();
        List<Integer> pressable = new ArrayList<>();
        int top = 0, fitting = 0;
        // Filled in from an input: the name may be the first part of a longer description.
        boolean input = AutoScript.hasInput(want.label) || AutoScript.hasInput(want.desc);
        for (int i = 0; i < screen.size(); i++) {
            Seen s = screen.get(i);
            if (typing && !s.editable) continue;
            boolean id = !want.id.isEmpty() && want.id.equals(s.id);
            // A message must never land in whatever other field happens to be showing.
            if (typing && !want.id.isEmpty() && !id) continue;
            // A name still sitting in the search box is not the row that carries it.
            if (!typing && s.editable && (!label.isEmpty() || !any.isEmpty())) continue;
            // What the element is called must still fit; an id alone is shared by every row of a list.
            if (!any.isEmpty()) {
                if (!same(any, s.label) && !same(any, s.desc)) continue;
            } else if (input && !typing) {
                if (!called(s, label.isEmpty() ? desc : label)) continue;
            } else if (!label.isEmpty()) {
                if (!same(label, s.label)) continue;
            } else if (!desc.isEmpty()) {
                if (!same(desc, s.desc) && !(typing && id)) continue;
            } else if (!id && !typing) {
                continue;
            }
            int score = (id ? 8 : 0)
                    + (!any.isEmpty() ? 4 : 0)
                    + (!label.isEmpty() && same(label, s.label) ? 4 : 0)
                    + (!desc.isEmpty() && same(desc, s.desc) ? 3 : 0)
                    + (!want.cls.isEmpty() && want.cls.equals(s.cls) ? 1 : 0);
            fitting++;
            if (s.presses) pressable.add(i);
            if (best.isEmpty() || score > top) {
                best.clear();
                top = score;
                best.add(i);
            } else if (score == top) {
                best.add(i);
            }
        }
        if (best.isEmpty()) return NOTHING;
        // Two things carry a name that was filled in (two people called the same): do not guess,
        // however much more one looks like what was recorded.
        // A row and the words inside it are one thing: the row is the one to press.
        if (input && fitting > 1 && pressable.size() == 1) return new Result(pressable.get(0), false);
        if (named && fitting > 1) return new Result(-1, true);
        if (best.size() == 1) return new Result(best.get(0), false);
        if (want.x < 0) return new Result(-1, true);
        int nearest = -1;
        long distance = Long.MAX_VALUE;
        boolean tied = false;
        for (int i : best) {
            Seen s = screen.get(i);
            long dx = s.x - want.x, dy = s.y - want.y, d = dx * dx + dy * dy;
            if (d < distance) {
                distance = d;
                nearest = i;
                tied = false;
            } else if (d == distance) {
                tied = true;
            }
        }
        return tied ? new Result(-1, true) : new Result(nearest, false);
    }
}
