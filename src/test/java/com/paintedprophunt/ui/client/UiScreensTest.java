package com.paintedprophunt.ui.client;

import com.paintedprophunt.client.UiBox;

import java.util.ArrayList;
import java.util.List;

/** Runs the real drawing code of every screen and HUD state with real letter widths: no text and no control may leave the window, no two controls may cover each other. */
public final class UiScreensTest {
    public static void main(String[] a) throws Exception {
        Previews.setup(); Previews.screen.paint = false;
        int[][] windows = {{640, 480, 2}, {960, 720, 3}, {854, 480, 2}, {1280, 720, 1}, {1280, 720, 2}, {1280, 720, 3}, {1920, 1080, 4}, {2560, 1080, 3}, {3840, 2160, 4}, {3840, 2160, 9}};
        List<String> bad = new ArrayList<>(); int n = 0;
        for (var e : Previews.all().entrySet()) for (int[] w : windows) {
            Previews.last = null; Previews.run(e.getValue(), w[0], w[1], w[2]); n++;
            String at = e.getKey() + " " + w[0] + "x" + w[1] + "@" + w[2];
            for (String s : Previews.screen.stray) bad.add(at + ": text outside: " + s);
            if (Previews.last == null) continue;
            List<Controls.Base> c = Previews.last.controls; UiBox all = new UiBox(0, 0, w[0] / w[2], w[1] / w[2]);
            for (int i = 0; i < c.size(); i++) {
                if (c.get(i).clip == null && !all.contains(c.get(i).box())) bad.add(at + ": outside: " + c.get(i).getMessage().getString());
                for (int j = i + 1; j < c.size(); j++) if ((c.get(i).clip == null) == (c.get(j).clip == null) && c.get(i).box().overlaps(c.get(j).box())) bad.add(at + ": " + c.get(i).getMessage().getString() + " covers " + c.get(j).getMessage().getString());
            }
        }
        if (!bad.isEmpty()) throw new AssertionError(bad.size() + " problems\n" + String.join("\n", bad.subList(0, Math.min(25, bad.size()))));
        System.out.println(n + " pictures checked");
        System.exit(0);
    }
}
