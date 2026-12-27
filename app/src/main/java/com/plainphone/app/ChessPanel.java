package com.plainphone.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Color;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** Chess in a Workspace window — same {@link ChessBoardView}/{@link MovesGrid} the Home
 *  chess panel uses, just framed as a {@link PanelContent} instead of a Home section. */
final class ChessPanel implements PanelContent {
    private Activity host;
    private ChessBoardView board;
    private TextView turnLine, moveLine, themeLine, openingLine;
    private TextView[] engineLines;
    private MovesGrid movesGrid;
    private String selectedBoard = "Slate Study";
    private String selectedPieces = "neo";

    @Override public String kind() { return "chess"; }
    @Override public String title() { return "Chess"; }

    /** In a Stage window: the way to the page with the library, puzzles and PGN files. */
    @Override public View[] titleButtons(Context ctx) {
        if (!Skin.cur().stage) return null;
        FrameLayout gear = StageViews.gearButton(ctx, "Chess settings", () -> {});
        gear.setOnClickListener(v -> StageMenu.show(gear, new String[]{"Board and pieces", "Library", "Puzzles"}, i -> {
            if (i == 0) chooseThemeType();
            else ctx.startActivity(new android.content.Intent(ctx, i == 1 ? ChessLibraryActivity.class : ChessPuzzleListActivity.class));
        }));
        return new View[]{gear};
    }

    @Override public View onCreate(Context ctx) {
        host = (Activity) ctx;

        LinearLayout content = new LinearLayout(host);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(UiKit.dp(host, 18), UiKit.dp(host, 8), UiKit.dp(host, 18), UiKit.dp(host, 22));
        content.setBackgroundColor(Skin.cur().bg);

        board = new ChessBoardView(host, this::updateUi, this::updateEngineLinesOnly);
        board.setPieceTheme(selectedPieces);
        content.addView(board, matchWrap());

        LinearLayout status = new LinearLayout(host);
        status.setGravity(Gravity.CENTER_VERTICAL);
        status.setPadding(48, UiKit.dp(host, 16), 48, UiKit.dp(host, 12));
        turnLine = text("White to move", 17, Tone.text(Color.WHITE));
        status.addView(turnLine, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        moveLine = text("Move 0 / 0", 15, Tone.text(0xFFDDDDDD));
        status.addView(moveLine, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        content.addView(status, matchWrap());

        openingLine = text("", 13, Tone.text(Color.WHITE));
        openingLine.setPadding(48, 0, 48, UiKit.dp(host, 8));
        openingLine.setSingleLine(true);
        openingLine.setEllipsize(android.text.TextUtils.TruncateAt.END);
        openingLine.setVisibility(View.GONE);
        content.addView(openingLine, matchWrap());

        engineLines = new TextView[3];
        for (int i = 0; i < engineLines.length; i++) {
            TextView line = text("", 13, Tone.text(0xFF8FBF8F));
            line.setPadding(48, 0, 48, i == engineLines.length - 1 ? UiKit.dp(host, 10) : 0);
            line.setSingleLine(true);
            line.setEllipsize(android.text.TextUtils.TruncateAt.END);
            line.setVisibility(View.GONE);
            engineLines[i] = line;
            content.addView(line, matchWrap());
        }

        content.addView(rule(), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1));

        LinearLayout transport = new LinearLayout(host);
        transport.setGravity(Gravity.CENTER);
        transport.setPadding(48, UiKit.dp(host, 12), 48, UiKit.dp(host, 12));
        String[] labels = {"|‹", "‹", "›", "›|"};
        for (int i = 0; i < labels.length; i++) {
            final int action = i;
            if (Skin.cur().stage) {
                String[] icons = {StageIcon.SKIP_FIRST, StageIcon.CHEVRON_LEFT, StageIcon.CHEVRON_RIGHT, StageIcon.SKIP_LAST};
                FrameLayout b = StageViews.iconButton(host, icons[i], Tone.text(0xFFFFFFFF), 22, new String[]{"First move", "Previous", "Next", "Last move"}[i], () -> {
                    if (action == 0) board.first();
                    else if (action == 1) board.previous();
                    else if (action == 2) board.next();
                    else board.last();
                });
                transport.addView(b, new LinearLayout.LayoutParams(0, UiKit.dp(host, 42), 1f));
                continue;
            }
            TextView button = text(labels[i], 25, Tone.text(Color.WHITE));
            // First/last icons line up with the moves grid's own left/right margin;
            // the two middle ones stay centered in their share of the row.
            if (i == 0) {
                button.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
                button.setTranslationX(-inkLeadIn(labels[i], 25f));
            } else if (i == labels.length - 1) {
                button.setGravity(Gravity.CENTER_VERTICAL | Gravity.END);
                button.setTranslationX(inkTrailOut(labels[i], 25f));
            } else {
                button.setGravity(Gravity.CENTER);
            }
            button.setOnClickListener(v -> {
                if (action == 0) board.first();
                else if (action == 1) board.previous();
                else if (action == 2) board.next();
                else board.last();
            });
            transport.addView(button, new LinearLayout.LayoutParams(0, UiKit.dp(host, 42), 1f));
        }
        ChessStyle.transport(transport);
        content.addView(transport, matchWrap());

        movesGrid = new MovesGrid(host, board, this::updateUi);
        movesGrid.setPadding(48, UiKit.dp(host, 12), 48, UiKit.dp(host, 12));
        content.addView(movesGrid, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        content.addView(rule(), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1));

        LinearLayout actions = new LinearLayout(host);
        actions.setGravity(Gravity.CENTER_VERTICAL);
        actions.setPadding(0, UiKit.dp(host, 12), 0, 0);
        TextView palette = text("◉", 25, Tone.text(Color.WHITE));
        palette.setGravity(Gravity.CENTER);
        palette.setContentDescription("Choose chess theme");
        palette.setOnClickListener(v -> chooseThemeType());
        actions.addView(palette, new LinearLayout.LayoutParams(UiKit.dp(host, 44), UiKit.dp(host, 48)));
        content.addView(actions, matchWrap());

        themeLine = text(selectedBoard + " · " + ChessBoardView.pretty(selectedPieces), 12, Tone.text(0xFFAAAAAA));
        themeLine.setGravity(Gravity.RIGHT);
        themeLine.setPadding(0, UiKit.dp(host, 2), UiKit.dp(host, 6), 0);
        content.addView(themeLine, matchWrap());

        updateUi();

        // Cold-starting Stockfish (process spawn + loading its bundled network) is the
        // expensive part, not the search itself — pay that cost now, off the UI thread,
        // so it's already paid by the time a double-tap needs an answer.
        new Thread(() -> {
            try { StockfishEngine.get(host); } catch (Exception ignored) { }
        }).start();

        ScrollView scroll = new ScrollView(host);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(Skin.cur().bg);
        scroll.addView(content, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        if (Skin.cur().stage) return stagePage(scroll, content);
        return scroll;
    }


    private View lobby;
    private LinearLayout game;

    /** Stage: a lobby of four cards; the game page keeps the board in view while the rest scrolls. */
    private View stagePage(ScrollView scroll, LinearLayout content) {
        content.setPadding(UiKit.dp(host, 6), UiKit.dp(host, 6), UiKit.dp(host, 6), UiKit.dp(host, 16));
        content.removeView(board);

        // Status line: the turn, and icon buttons for flip and theme in place of text buttons.
        View statusRow = content.getChildAt(0);
        if (statusRow instanceof LinearLayout) {
            LinearLayout line = (LinearLayout) statusRow;
            line.addView(StageViews.iconButton(host, StageIcon.UNDO, Tone.text(0xFFFFFFFF), 18, "Take back the last move", () -> {
                ChessBoardView.MoveNode n = board.currentNode();
                if (n != null && n.parent != null) { board.previous(); board.deleteNode(n); }
            }), new LinearLayout.LayoutParams(UiKit.dp(host, 38), UiKit.dp(host, 38)));
            line.addView(StageViews.iconButton(host, StageIcon.HINT, Tone.text(0xFFFFFFFF), 18, "Hint", () -> {
                board.requestAnalysis();
                new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(() -> {
                    List<String> lines = board.engineSummary();
                    android.widget.Toast.makeText(host, lines.isEmpty() ? "The engine is still thinking." : "Best: " + lines.get(0),
                            android.widget.Toast.LENGTH_LONG).show();
                }, 1500);
            }), new LinearLayout.LayoutParams(UiKit.dp(host, 38), UiKit.dp(host, 38)));
            line.addView(StageViews.iconButton(host, StageIcon.SYNC, Tone.text(0xFFFFFFFF), 18, "Flip the board", () -> board.toggleFlip()),
                    new LinearLayout.LayoutParams(UiKit.dp(host, 38), UiKit.dp(host, 38)));
            line.addView(StageViews.iconButton(host, StageIcon.GRID, Tone.text(0xFFFFFFFF), 18, "Choose chess theme", this::chooseThemeType),
                    new LinearLayout.LayoutParams(UiKit.dp(host, 38), UiKit.dp(host, 38)));
        }
        // The old theme row at the bottom is now the grid button above.
        for (int i = content.getChildCount() - 1; i >= 0; i--) {
            View v = content.getChildAt(i);
            if (v == themeLine || (v instanceof LinearLayout && ((LinearLayout) v).getChildCount() == 1
                    && ((LinearLayout) v).getChildAt(0) instanceof TextView
                    && "Choose chess theme".contentEquals(((TextView) ((LinearLayout) v).getChildAt(0)).getContentDescription() == null
                    ? "" : ((TextView) ((LinearLayout) v).getChildAt(0)).getContentDescription()))) content.removeView(v);
        }

        reviewBox = new LinearLayout(host);
        reviewBox.setOrientation(LinearLayout.VERTICAL);
        reviewBox.setPadding(UiKit.dp(host, 8), UiKit.dp(host, 4), UiKit.dp(host, 8), UiKit.dp(host, 4));
        TextView reviewBtn = StageViews.text(host, "Review game", 13, 0xFFFFFFFF, 700);
        reviewBtn.setGravity(Gravity.CENTER);
        reviewBtn.setPadding(0, UiKit.dp(host, 10), 0, UiKit.dp(host, 10));
        reviewBtn.setBackground(StageViews.pressable(host, StageUi.VIOLET, StageUi.VIOLET, 14));
        reviewBtn.setOnClickListener(v -> startReview(reviewBtn));
        reviewButton = reviewBtn;
        reviewBox.addView(reviewBtn);
        content.addView(reviewBox, 1);

        game = new LinearLayout(host);
        game.setOrientation(LinearLayout.VERTICAL);
        TextView back = StageViews.text(host, "Chess", 14, Tone.text(0xFFFFFFFF), 700);
        back.setGravity(Gravity.CENTER_VERTICAL);
        StageIcon arrow = new StageIcon(StageIcon.BACK, Tone.text(0xFFFFFFFF), 2.2f);
        arrow.setBounds(0, 0, UiKit.dp(host, 18), UiKit.dp(host, 18));
        back.setCompoundDrawables(arrow, null, null, null);
        back.setCompoundDrawablePadding(UiKit.dp(host, 10));
        back.setPadding(UiKit.dp(host, 14), UiKit.dp(host, 10), UiKit.dp(host, 14), UiKit.dp(host, 6));
        game.addView(back);
        FrameLayout boardHolder = new FrameLayout(host);
        boardHolder.addView(board, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL));
        game.addView(boardHolder, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        game.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        game.setVisibility(View.GONE);

        lobby = buildLobby();
        FrameLayout stack = new FrameLayout(host);
        stack.setBackgroundColor(Skin.cur().bg);
        stack.addView(game, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        stack.addView(lobby, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        back.setOnClickListener(v -> { lobby.setVisibility(View.VISIBLE); game.setVisibility(View.GONE); });
        stack.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            int w = r - l, h = b - t;
            if (w > 0 && h > 0) board.setMaxSide(Math.max(UiKit.dp(host, 180), Math.min(w - UiKit.dp(host, 12), (int) (h * 0.46f))));
        });
        return stack;
    }


    private LinearLayout reviewBox;
    private TextView reviewButton;
    private boolean reviewing;

    private void startReview(TextView button) {
        if (reviewing) return;
        if (board.totalMoves() < 2) {
            android.widget.Toast.makeText(host, "Play or open a game first.", android.widget.Toast.LENGTH_SHORT).show();
            return;
        }
        reviewing = true;
        button.setText("Reviewing… 0%");
        new Thread(() -> {
            ChessReview result = null;
            try {
                result = ChessReview.run(host, board, (done, total) -> host.runOnUiThread(() ->
                        button.setText("Reviewing… " + (done * 100 / total) + "%")));
            } catch (Exception ignored) { }
            final ChessReview done = result;
            host.runOnUiThread(() -> {
                reviewing = false;
                button.setText("Review game");
                if (done == null) {
                    android.widget.Toast.makeText(host, "The engine could not run.", android.widget.Toast.LENGTH_SHORT).show();
                    return;
                }
                java.util.List<ChessBoardView.MoveNode> line = board.mainlineNodes();
                java.util.Map<ChessBoardView.MoveNode, String> marks = new java.util.HashMap<>();
                for (int i = 1; i < line.size() && i < done.glyphs.length; i++) if (!done.glyphs[i].isEmpty()) marks.put(line.get(i), done.glyphs[i]);
                board.setGlyphs(marks);
                updateUi();
                showReview(done);
            });
        }).start();
    }

    private void showReview(ChessReview r) {
        while (reviewBox.getChildCount() > 1) reviewBox.removeViewAt(1);
        LinearLayout card = new LinearLayout(host);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(UiKit.dp(host, 14), UiKit.dp(host, 12), UiKit.dp(host, 14), UiKit.dp(host, 12));
        card.setBackground(StageUi.glass(host, StagePalette.cur().box, StagePalette.cur().edge, 14));
        LinearLayout acc = new LinearLayout(host);
        acc.addView(accuracy("White", r.whiteAccuracy), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        acc.addView(accuracy("Black", r.blackAccuracy), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        card.addView(acc);
        final java.util.List<ChessBoardView.MoveNode> line = board.mainlineNodes();
        View graph = new View(host) {
            private final android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
            @Override protected void onDraw(android.graphics.Canvas c) {
                int n = r.evals.length;
                if (n == 0) return;
                float w = getWidth() / (float) n, mid = getHeight() / 2f;
                for (int i = 0; i < n; i++) {
                    double v = Math.max(-1, Math.min(1, r.evals[i] / 600.0));
                    p.setColor(v >= 0 ? 0xFF8F9BFF : 0xFF4A5380);
                    float top = (float) (mid - v * mid * 0.95f);
                    c.drawRect(i * w + 1, Math.min(top, mid), (i + 1) * w - 1, Math.max(top, mid) + 1, p);
                }
                p.setColor(Tone.fill(0x55FFFFFF));
                c.drawRect(0, mid, getWidth(), mid + 1, p);
            }
            @Override public boolean onTouchEvent(android.view.MotionEvent e) {
                if (e.getAction() == android.view.MotionEvent.ACTION_UP || e.getAction() == android.view.MotionEvent.ACTION_DOWN) {
                    int i = (int) (e.getX() / (getWidth() / (float) r.evals.length));
                    i = Math.max(0, Math.min(line.size() - 1, i));
                    board.jumpToNode(line.get(i));
                    updateUi();
                }
                return true;
            }
        };
        LinearLayout.LayoutParams gp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, UiKit.dp(host, 64));
        gp.topMargin = UiKit.dp(host, 10);
        card.addView(graph, gp);
        if (!r.moments.isEmpty()) {
            TextView head = StageViews.text(host, "Key moments", 11, StagePalette.cur().dim, 800);
            head.setPadding(0, UiKit.dp(host, 12), 0, UiKit.dp(host, 2));
            card.addView(head);
            for (ChessReview.Moment m : r.moments) {
                int colour = m.label.equals("Blunder") ? 0xFFFF6B6B : m.label.equals("Mistake") ? 0xFFFFB347 : 0xFFFFD25A;
                TextView row = StageViews.text(host, "Move " + ((m.ply + 1) / 2) + (m.ply % 2 == 1 ? "" : "…") + " · " + m.label
                        + "   " + MovesGrid.figurine(m.san), 13.5f, Tone.text(0xFFFFFFFF), 600);
                row.setPadding(0, UiKit.dp(host, 8), 0, UiKit.dp(host, 8));
                row.setCompoundDrawablePadding(UiKit.dp(host, 8));
                android.graphics.drawable.GradientDrawable dot = new android.graphics.drawable.GradientDrawable();
                dot.setShape(android.graphics.drawable.GradientDrawable.OVAL);
                dot.setColor(colour);
                dot.setBounds(0, 0, UiKit.dp(host, 9), UiKit.dp(host, 9));
                row.setCompoundDrawables(dot, null, null, null);
                row.setOnClickListener(v -> { board.jumpToNode(line.get(m.ply)); updateUi(); });
                card.addView(row);
            }
        }
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cp.topMargin = UiKit.dp(host, 8);
        reviewBox.addView(card, cp);
    }

    private View accuracy(String who, double pct) {
        LinearLayout l = new LinearLayout(host);
        l.setOrientation(LinearLayout.VERTICAL);
        l.addView(StageViews.text(host, who, 11.5f, StagePalette.cur().dim, 600));
        l.addView(StageViews.text(host, Math.round(pct) + "% accuracy", 17, Tone.text(0xFFFFFFFF), 800));
        return l;
    }

    private View buildLobby() {
        ScrollView sv = new ScrollView(host);
        sv.setVerticalScrollBarEnabled(false);
        LinearLayout col = new LinearLayout(host);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(UiKit.dp(host, 12), UiKit.dp(host, 12), UiKit.dp(host, 12), UiKit.dp(host, 16));
        TextView hello = StageViews.text(host, "Chess", 20, Tone.text(0xFFFFFFFF), 800);
        hello.setPadding(UiKit.dp(host, 4), 0, 0, UiKit.dp(host, 10));
        col.addView(hello);
        String[][] cards = {
                {"Play", "Board and engine", StageIcon.PAWN, "0xFF8F7BFF"},
                {"Puzzles", "Rated tactics", StageIcon.BOLT_ICON, "0xFFFFB347"},
                {"Library", "Your games and PGN files", StageIcon.FILE, "0xFF38D0C7"},
                {"Analyse", "Find the best moves", StageIcon.BARS, "0xFFFF7AA8"}};
        LinearLayout line = null;
        for (int i = 0; i < cards.length; i++) {
            if (i % 2 == 0) {
                line = new LinearLayout(host);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                lp.topMargin = UiKit.dp(host, 8);
                col.addView(line, lp);
            }
            final int which = i;
            int tint = (int) Long.parseLong(cards[i][3].substring(2), 16);
            LinearLayout card = new LinearLayout(host);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setPadding(UiKit.dp(host, 14), UiKit.dp(host, 14), UiKit.dp(host, 14), UiKit.dp(host, 14));
            card.setBackground(StageUi.glass(host, StagePalette.cur().box, StagePalette.cur().edge, 16));
            FrameLayout tile = new FrameLayout(host);
            tile.setBackground(StageUi.glass(host, tint, tint, 12));
            tile.addView(StageViews.icon(host, cards[i][2], 0xFFFFFFFF, 2f, 22),
                    new FrameLayout.LayoutParams(UiKit.dp(host, 22), UiKit.dp(host, 22), Gravity.CENTER));
            card.addView(tile, new LinearLayout.LayoutParams(UiKit.dp(host, 42), UiKit.dp(host, 42)));
            TextView t = StageViews.text(host, cards[i][0], 15, Tone.text(0xFFFFFFFF), 700);
            t.setPadding(0, UiKit.dp(host, 10), 0, 0);
            card.addView(t);
            card.addView(StageViews.text(host, cards[i][1], 11.5f, StagePalette.cur().dim, 500));
            card.setOnClickListener(v -> openCard(which));
            LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            cp.leftMargin = i % 2 == 1 ? UiKit.dp(host, 8) : 0;
            line.addView(card, cp);
        }
        TextView recent = StageViews.text(host, "Recent games", 12, StagePalette.cur().dim, 800);
        recent.setPadding(UiKit.dp(host, 4), UiKit.dp(host, 18), 0, UiKit.dp(host, 6));
        col.addView(recent);
        recentBox = new LinearLayout(host);
        recentBox.setOrientation(LinearLayout.VERTICAL);
        col.addView(recentBox);
        loadRecent();
        sv.addView(col);
        return sv;
    }

    private LinearLayout recentBox;

    /** The last few imported or saved games; tap one to open it on the board. */
    private void loadRecent() {
        new Thread(() -> {
            List<ChessLibrary.Entry> games = ChessLibrary.loadAll(host);
            host.runOnUiThread(() -> {
                recentBox.removeAllViews();
                if (games.isEmpty()) {
                    recentBox.addView(StageViews.text(host, "No games yet. Import a PGN in the Library.", 12.5f, StagePalette.cur().dim, 500));
                    return;
                }
                for (int i = 0; i < Math.min(4, games.size()); i++) {
                    ChessLibrary.Entry g = games.get(i);
                    LinearLayout row = new LinearLayout(host);
                    row.setGravity(Gravity.CENTER_VERTICAL);
                    row.setPadding(UiKit.dp(host, 12), UiKit.dp(host, 10), UiKit.dp(host, 12), UiKit.dp(host, 10));
                    row.setBackground(StageUi.glass(host, StagePalette.cur().box, StagePalette.cur().edge, 14));
                    LinearLayout words = new LinearLayout(host);
                    words.setOrientation(LinearLayout.VERTICAL);
                    words.addView(StageViews.line(host, g.white + " vs " + g.black, 14, Tone.text(0xFFFFFFFF), 700));
                    String sub = (g.event == null || g.event.isEmpty() ? g.src : g.event)
                            + (g.date == null || g.date.isEmpty() || g.date.startsWith("?") ? "" : " · " + g.date);
                    words.addView(StageViews.line(host, sub, 11.5f, StagePalette.cur().dim, 500));
                    row.addView(words, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                    row.addView(StageViews.text(host, g.result == null ? "" : g.result, 13, Tone.text(0xFFFFFFFF), 800));
                    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                    lp.bottomMargin = UiKit.dp(host, 6);
                    row.setOnClickListener(v -> openGame(g.id));
                    recentBox.addView(row, lp);
                }
            });
        }).start();
    }

    private void openGame(String id) {
        new Thread(() -> {
            ChessLibrary.Entry e = ChessLibrary.findById(host, id);
            if (e == null) return;
            host.runOnUiThread(() -> {
                board.loadSanMovesAsync(e.sans(), e.commentsForSans(), e.result, () -> {
                    updateUi();
                    if (reviewButton != null) startReview(reviewButton);
                });
                lobby.setVisibility(View.GONE);
                game.setVisibility(View.VISIBLE);
            });
        }).start();
    }

    private void openCard(int which) {
        if (which == 1) { host.startActivity(new android.content.Intent(host, ChessPuzzleListActivity.class)); return; }
        if (which == 2) { host.startActivity(new android.content.Intent(host, ChessLibraryActivity.class)); return; }
        lobby.setVisibility(View.GONE);
        game.setVisibility(View.VISIBLE);
        if (which == 3) {
            // Analyse: review the game on the board, or start the engine on the position if it is empty.
            if (board.totalMoves() >= 2 && reviewButton != null) startReview(reviewButton);
            else board.requestAnalysis();
        }
    }

    private LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    private TextView text(String value, float size, int color) {
        TextView v = new TextView(host);
        v.setText(value);
        v.setTextSize(size);
        v.setTextColor(color);
        v.setTypeface(Fonts.current(host));
        v.setIncludeFontPadding(false);
        return v;
    }

    private float inkLeadIn(String text, float sp) {
        android.graphics.Paint p = new android.graphics.Paint();
        p.setTypeface(Fonts.current(host));
        p.setTextSize(android.util.TypedValue.applyDimension(
                android.util.TypedValue.COMPLEX_UNIT_SP, sp, host.getResources().getDisplayMetrics()));
        android.graphics.Rect bounds = new android.graphics.Rect();
        p.getTextBounds(text, 0, text.length(), bounds);
        return bounds.left;
    }

    private float inkTrailOut(String text, float sp) {
        android.graphics.Paint p = new android.graphics.Paint();
        p.setTypeface(Fonts.current(host));
        p.setTextSize(android.util.TypedValue.applyDimension(
                android.util.TypedValue.COMPLEX_UNIT_SP, sp, host.getResources().getDisplayMetrics()));
        android.graphics.Rect bounds = new android.graphics.Rect();
        p.getTextBounds(text, 0, text.length(), bounds);
        return p.measureText(text) - bounds.right;
    }

    private View rule() {
        View v = new View(host);
        v.setBackgroundColor(Tone.fill(0xFF303030));
        return v;
    }

    private void chooseThemeType() {
        new AlertDialog.Builder(host)
                .setTitle("Themes")
                .setItems(new String[]{"Boards (37)", "Pieces (36 + Fritz)"}, (d, which) -> {
                    if (which == 0) chooseBoard(); else choosePieces();
                }).show();
    }

    private void chooseBoard() {
        List<String[]> options = new ArrayList<>(); // {slug, label}
        try {
            for (String name : host.getAssets().list("chess_theme/board")) {
                if (!name.endsWith(".png")) continue;
                String slug = name.substring(6, name.length() - 4);
                options.add(new String[]{slug, ChessBoardView.pretty(slug)});
            }
        } catch (Exception ignored) { }
        Collections.sort(options, (a, b) -> a[1].compareTo(b[1]));
        options.add(0, new String[]{"default", "Slate Study"});
        String[] labels = new String[options.size()];
        for (int i = 0; i < labels.length; i++) labels[i] = options.get(i)[1];
        new AlertDialog.Builder(host).setTitle("Board theme")
                .setItems(labels, (d, which) -> {
                    selectedBoard = options.get(which)[1];
                    board.setBoardTheme(options.get(which)[0]);
                    updateThemeLine();
                }).show();
    }

    private void choosePieces() {
        List<String> folders = new ArrayList<>();
        try { folders.addAll(Arrays.asList(host.getAssets().list("chess_theme/pieces"))); } catch (Exception ignored) { }
        Collections.sort(folders);
        String[] labels = new String[folders.size()];
        for (int i = 0; i < labels.length; i++) labels[i] = ChessBoardView.pretty(folders.get(i));
        new AlertDialog.Builder(host).setTitle("Piece theme")
                .setItems(labels, (d, which) -> {
                    selectedPieces = folders.get(which);
                    board.setPieceTheme(selectedPieces);
                    updateThemeLine();
                }).show();
    }

    private void updateThemeLine() {
        themeLine.setText(selectedBoard + " · " + ChessBoardView.pretty(selectedPieces));
    }

    private void updateUi() {
        if (board == null || turnLine == null) return;
        String gameOver = board.gameOverText();
        turnLine.setText(gameOver != null ? gameOver : board.whiteToMove() ? "White to move" : "Black to move");
        moveLine.setText("Move " + board.cursor() + " / " + board.totalMoves());
        String[] opening = OpeningBook.classify(host, board.currentLineSans());
        openingLine.setVisibility(opening == null ? View.GONE : View.VISIBLE);
        if (opening != null) openingLine.setText(opening[0] + " · " + opening[1]);
        List<String> lines = board.engineSummary();
        for (int i = 0; i < engineLines.length; i++) {
            boolean has = i < lines.size();
            engineLines[i].setVisibility(has ? View.VISIBLE : View.GONE);
            if (has) engineLines[i].setText(lines.get(i));
        }
        movesGrid.refresh();
    }

    /** Just the engine-eval lines — {@link ChessBoardView}'s dedicated callback for a pure
     *  analysis-progress tick, as opposed to {@link #updateUi}'s full refresh (status lines
     *  + moves grid) for when the position/move tree itself actually changed. See
     *  {@code MainActivity#updateChessEngineLinesOnly} for why rebuilding the whole moves
     *  grid on every one of those ticks matters. */
    private void updateEngineLinesOnly() {
        if (board == null) return;
        List<String> lines = board.engineSummary();
        for (int i = 0; i < engineLines.length; i++) {
            boolean has = i < lines.size();
            engineLines[i].setVisibility(has ? View.VISIBLE : View.GONE);
            if (has) engineLines[i].setText(lines.get(i));
        }
    }
}
