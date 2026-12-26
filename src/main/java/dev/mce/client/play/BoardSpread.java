package dev.mce.client.play;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Where clues hang on a wall before the player moves them: in two rows, or three when there are very many; the same mess each time. */
record BoardSpread(double from, double to, double low, double top) {
    /** Middles of so many clues, each so wide, row by row from the top. */
    List<double[]> at(int n, double w, Random random) {
        double all = to - from;
        int fit = Math.max(1, (int) (all / w + 0.02));
        int rows = n <= Math.min(3, fit) ? 1 : n <= 2 * Math.max(fit, 6) ? 2 : 3;
        List<double[]> out = new ArrayList<>();
        for (int r = 0; r < rows; r++) {
            int many = (n - out.size() + rows - r - 1) / (rows - r);
            double step = all / Math.max(1, many), room = Math.max(0, step - w);
            for (int k = 0; k < many; k++)
                out.add(new double[] {
                    from + step * (k + 0.5) + (random.nextDouble() - 0.5) * Math.min(0.35, room * 0.6),
                    top - (top - low) * (r + 0.5) / rows + (k % 2 == 0 ? 0.05 : -0.05) + (random.nextDouble() - 0.5) * 0.06
                });
        }
        return out;
    }
}
