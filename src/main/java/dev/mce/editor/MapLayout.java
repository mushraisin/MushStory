package dev.mce.editor;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.List;

/**
 * Places the documents of a story in columns, what comes later further to the right (D44). Parts of
 * the story that have nothing to do with each other go one under another. Pure math.
 */
final class MapLayout {
    /** An arrow between two places in the list; {@code strong} ones decide first when there is a circle. */
    record Arrow(int from, int to, boolean strong) {}

    private static final int SWEEPS = 6, LOOSE = 5;
    final int[] column, row;
    private final int n;
    private final List<Arrow> arrows = new ArrayList<>();
    private final int[] mark;

    MapLayout(int n, List<Arrow> all) {
        this.n = n;
        column = new int[n];
        row = new int[n];
        mark = new int[n];
        List<List<Arrow>> out = new ArrayList<>();
        for (int i = 0; i < n; i++) out.add(new ArrayList<>());
        boolean[] entered = new boolean[n];
        for (Arrow a : all) {
            if (!a.strong) continue;
            out.get(a.from).add(a);
            entered[a.to] = true;
        }
        for (int i = 0; i < n; i++) if (!entered[i]) forward(i, out);
        for (int i = 0; i < n; i++) forward(i, out);
        for (Arrow a : all) if (!a.strong && !leads(a.to, a.from)) arrows.add(a);
        columns();
        place(all);
    }

    /** Keeps the arrows that do not close a circle; mark: 0 new, 1 on the way, 2 done. */
    private void forward(int start, List<List<Arrow>> out) {
        if (mark[start] != 0) return;
        Deque<int[]> way = new ArrayDeque<>();
        way.push(new int[] {start, 0});
        mark[start] = 1;
        while (!way.isEmpty()) {
            int[] at = way.peek();
            List<Arrow> next = out.get(at[0]);
            if (at[1] == next.size()) {
                mark[at[0]] = 2;
                way.pop();
                continue;
            }
            Arrow a = next.get(at[1]++);
            if (mark[a.to] == 1) continue;
            arrows.add(a);
            if (mark[a.to] == 0) {
                mark[a.to] = 1;
                way.push(new int[] {a.to, 0});
            }
        }
    }

    /** There is a way along the kept arrows. */
    private boolean leads(int from, int to) {
        boolean[] seen = new boolean[n];
        Deque<Integer> open = new ArrayDeque<>(List.of(from));
        while (!open.isEmpty()) {
            int at = open.pop();
            if (at == to) return true;
            if (seen[at]) continue;
            seen[at] = true;
            for (Arrow a : arrows) if (a.from == at) open.push(a.to);
        }
        return false;
    }

    /** Each one stands right after the last of those that lead to it. */
    private void columns() {
        boolean changed = true;
        for (int i = 0; changed && i <= n; i++) {
            changed = false;
            for (Arrow a : arrows) {
                if (column[a.to] > column[a.from]) continue;
                column[a.to] = column[a.from] + 1;
                changed = true;
            }
        }
        // the first ones stand next to what they lead to, not all at the left edge
        for (int i = 0; i < n; i++) {
            int me = i;
            if (arrows.stream().anyMatch(a -> a.to == me)) continue;
            arrows.stream()
                    .filter(a -> a.from == me)
                    .mapToInt(a -> column[a.to])
                    .min()
                    .ifPresent(c -> column[me] = c - 1);
        }
    }

    private void place(List<Arrow> all) {
        int[] part = new int[n];
        for (int i = 0; i < n; i++) part[i] = i;
        for (Arrow a : all) {
            int from = part[a.from], to = part[a.to];
            for (int i = 0; i < n; i++) if (part[i] == from) part[i] = to;
        }
        int top = 0;
        List<Integer> loose = new ArrayList<>();
        List<int[]> parts = new ArrayList<>();
        for (int p = 0; p < n; p++) {
            int me = p;
            int[] own = java.util.stream.IntStream.range(0, n)
                    .filter(i -> part[i] == me)
                    .toArray();
            if (own.length == 1) loose.add(own[0]);
            else if (own.length > 1) parts.add(own);
        }
        parts.sort((a, b) -> b.length - a.length);
        for (int[] own : parts) top += part(own, top) + 1;
        for (int i = 0; i < loose.size(); i++) {
            column[loose.get(i)] = i % LOOSE;
            row[loose.get(i)] = top + i / LOOSE;
        }
    }

    /** One part of the story from a row down; returns how many rows it takes. */
    private int part(int[] own, int top) {
        int first = Arrays.stream(own).map(i -> column[i]).min().orElse(0);
        for (int i : own) column[i] -= first;
        int last = Arrays.stream(own).map(i -> column[i]).max().orElse(0), most = 0;
        List<List<Integer>> cols = new ArrayList<>();
        for (int c = 0; c <= last; c++) {
            List<Integer> col = new ArrayList<>();
            for (int i : own) if (column[i] == c) col.add(i);
            cols.add(col);
            most = Math.max(most, col.size());
        }
        double[] at = new double[n];
        for (List<Integer> col : cols) spread(col, at, most);
        for (int s = 0; s < SWEEPS; s++) {
            for (int k = 0; k <= last; k++) {
                List<Integer> col = cols.get(s % 2 == 0 ? k : last - k);
                double[] want = at.clone();
                for (int i : col) want[i] = middle(i, at);
                col.sort((a, b) -> Double.compare(want[a], want[b]));
                spread(col, at, most);
            }
        }
        for (int i : own) row[i] = top + (int) Math.round(at[i]);
        return most;
    }

    private static void spread(List<Integer> col, double[] at, int most) {
        double from = Math.floorDiv(most - col.size(), 2);
        for (int k = 0; k < col.size(); k++) at[col.get(k)] = from + k;
    }

    /** The middle of those it is tied to. */
    private double middle(int me, double[] at) {
        return arrows.stream()
                .filter(a -> a.from == me || a.to == me)
                .mapToDouble(a -> at[a.from == me ? a.to : a.from])
                .average()
                .orElse(at[me]);
    }
}
