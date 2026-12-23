package com.plainphone.app;

import android.content.Context;

import java.util.ArrayList;
import java.util.List;

/**
 * A quick engine pass over a game's main line: an evaluation after every move, an accuracy for
 * each side and the moves that cost the most. Run off the UI thread; it takes about half a second
 * per move.
 */
final class ChessReview {

    static final class Moment {
        final int ply;
        final String label, san;
        final double lost;

        Moment(int ply, String label, String san, double lost) {
            this.ply = ply;
            this.label = label;
            this.san = san;
            this.lost = lost;
        }
    }

    /** White's point of view, in centipawns, for the start position and after each move. */
    int[] evals = new int[0];
    /** ?!, ? or ?? for each move that cost something, "" otherwise; index = ply. */
    String[] glyphs = new String[0];
    double whiteAccuracy, blackAccuracy;
    final List<Moment> moments = new ArrayList<>();

    private ChessReview() {}

    interface Progress {
        void at(int done, int total);
    }

    static ChessReview run(Context c, ChessBoardView board, Progress progress) throws java.io.IOException {
        List<ChessBoardView.MoveNode> line = board.mainlineNodes();
        ChessReview r = new ChessReview();
        r.evals = new int[line.size()];
        r.glyphs = new String[line.size()];
        java.util.Arrays.fill(r.glyphs, "");
        StockfishEngine engine = StockfishEngine.getAnalysis(c);
        for (int i = 0; i < line.size(); i++) {
            ChessBoardView.MoveNode n = line.get(i);
            List<StockfishEngine.Analysis> a = engine.analyzeMultiPv(board.fenOf(n), 9, 1, null, 350);
            int cp = 0;
            if (!a.isEmpty()) {
                StockfishEngine.Analysis best = a.get(0);
                if (best.mateIn != null) cp = best.mateIn > 0 ? 3000 : -3000;
                else if (best.scoreCp != null) cp = best.scoreCp;
            }
            r.evals[i] = n.whiteTurn ? cp : -cp;
            if (progress != null) progress.at(i + 1, line.size());
        }
        double sumW = 0, sumB = 0;
        int cw = 0, cb = 0;
        for (int i = 1; i < line.size(); i++) {
            boolean whiteMoved = i % 2 == 1;
            double before = win(r.evals[i - 1]), after = win(r.evals[i]);
            double lost = Math.max(0, whiteMoved ? before - after : after - before);
            double acc = Math.max(0, Math.min(100, 103.1668 * Math.exp(-0.04354 * lost) - 3.1669));
            if (whiteMoved) { sumW += acc; cw++; } else { sumB += acc; cb++; }
            if (lost >= 5) r.glyphs[i] = lost >= 20 ? "??" : lost >= 10 ? "?" : "?!";
            if (lost >= 5) {
                String label = lost >= 20 ? "Blunder" : lost >= 10 ? "Mistake" : "Inaccuracy";
                r.moments.add(new Moment(i, label, line.get(i).san, lost));
            }
        }
        r.whiteAccuracy = cw == 0 ? 100 : sumW / cw;
        r.blackAccuracy = cb == 0 ? 100 : sumB / cb;
        r.moments.sort((x, y) -> Double.compare(y.lost, x.lost));
        while (r.moments.size() > 4) r.moments.remove(r.moments.size() - 1);
        return r;
    }

    /** White's winning chances, 0 to 100, from a centipawn score. */
    private static double win(int cp) {
        return 50 + 50 * (2 / (1 + Math.exp(-0.00368208 * cp)) - 1);
    }
}
