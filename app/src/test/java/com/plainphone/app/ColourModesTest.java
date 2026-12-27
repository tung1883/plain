package com.plainphone.app;

import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Keeps black, white and grey out of the places that colour a view, where they would look right in one
 * mode only. Use {@link Skin#cur()}, or wrap the dark colour in {@link Tone}. A colour that really is
 * the same in both modes (white words on violet) says so on its line with {@code // both modes}.
 */
public class ColourModesTest {

    /** Dark in either mode, or a drawing with colours of its own. */
    private static final Set<String> EXEMPT = new HashSet<>(Arrays.asList(
            "ArtViewerActivity", "VaultImageViewerActivity", "PhotoCropActivity", "QrScanActivity", "ViewerActivity",
            "DevScreenActivity", "DevTerminalActivity", "TerminalActivity", "DocsShellActivity", "RemoteScreenView",
            "ScreenSurface", "ShellSurface", "TerminalView", "KeyBar", "SketchView",
            // Small bars over other apps, whose colours are not known.
            "AutoPicker", "AutomationService"));

    private static final String COLOUR =
            "(0x[0-9A-Fa-f]{8}|(?:android\\.graphics\\.)?Color\\.(?:WHITE|BLACK|GRAY|DKGRAY|LTGRAY))";
    private static final Pattern RAW = Pattern.compile(
            "\\.(?:setTextColor|setHintTextColor|setBackgroundColor)\\((?:Skin\\.pick\\()?" + COLOUR);

    @Test
    public void viewsTakeTheirGreysFromTheMode() throws Exception {
        File[] sources = new File("src/main/java/com/plainphone/app").listFiles((dir, name) -> name.endsWith(".java"));
        assertTrue("sources not found", sources != null && sources.length > 100);
        List<String> wrong = new ArrayList<>();
        for (File f : sources) {
            if (EXEMPT.contains(f.getName().replace(".java", ""))) continue;
            List<String> lines = Files.readAllLines(f.toPath(), StandardCharsets.UTF_8);
            for (int i = 0; i < lines.size(); i++) {
                Matcher m = RAW.matcher(lines.get(i));
                if (m.find() && isGrey(m.group(1)) && !lines.get(i).contains("// both modes")) {
                    wrong.add(f.getName() + ":" + (i + 1) + "  " + lines.get(i).trim());
                }
            }
        }
        assertTrue("Colours for one mode only:\n" + String.join("\n", wrong), wrong.isEmpty());
    }

    private static boolean isGrey(String colour) {
        if (!colour.startsWith("0x")) return true;
        long v = Long.parseLong(colour.substring(2), 16);
        long r = v >> 16 & 255, g = v >> 8 & 255, b = v & 255;
        return v >>> 24 != 0 && Math.max(r, Math.max(g, b)) - Math.min(r, Math.min(g, b)) <= 52;
    }
}
