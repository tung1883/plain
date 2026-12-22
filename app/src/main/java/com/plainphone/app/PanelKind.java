package com.plainphone.app;

import android.content.Context;

import java.util.Arrays;
import java.util.List;

/**
 * The catalogue of things a {@link WorkspaceActivity} window can be. The {@code +}
 * menu is built from this, and {@link WorkspaceStore} restores through it.
 */
final class PanelKind {

    interface Factory {
        PanelContent create(Context ctx, String hostId, String extra);
    }

    final String id;
    final String label;
    final boolean needsDevice;
    /** Non-null for the cloud-service kinds — the {@link DevAccount} kind they bind to. */
    final String accountKind;
    final Factory factory;

    private PanelKind(String id, String label, boolean needsDevice, Factory factory) {
        this(id, label, needsDevice, null, factory);
    }

    private PanelKind(String id, String label, boolean needsDevice, String accountKind, Factory factory) {
        this.id = id;
        this.label = label;
        this.needsDevice = needsDevice;
        this.accountKind = accountKind;
        this.factory = factory;
    }

    static String devLabel(Context c, String hostId) {
        DevHost h = DevHost.find(c, hostId);
        return h != null ? h.label : hostId;
    }

    private static long parseId(String s) {
        try { return Long.parseLong(s); } catch (NumberFormatException e) { return -1; }
    }

    static final List<PanelKind> ALL = Arrays.asList(
            new PanelKind("shell", "Shell", true,
                    (c, h, x) -> new DevLockedPanel(new ShellPanel(devLabel(c, h), h, parseId(x)))),
            new PanelKind("screen", "Screen", true,
                    (c, h, x) -> new DevLockedPanel(new ScreenPanel(devLabel(c, h), h))),
            new PanelKind("notes", "Notes", false,
                    (c, h, x) -> new NotesPanel()),
            new PanelKind("chess", "Chess", false,
                    (c, h, x) -> new ChessPanel()),
            new PanelKind("todo", "To-do", false,
                    (c, h, x) -> new TodoPanel()),
            new PanelKind("recorder", "Recorder", false,
                    (c, h, x) -> new RecorderPanel()),
            new PanelKind("vault", "Vault", false,
                    (c, h, x) -> new VaultPanel()),
            new PanelKind("web", "Web", false,
                    (c, h, x) -> new WebPanel(x)),
            new PanelKind("cloud", "Cloud", false,
                    (c, h, x) -> new CloudPanel()),
            new PanelKind("github", "GitHub", false, "github",
                    (c, h, x) -> new GithubPanel(x)),
            new PanelKind("vercel", "Vercel", false, "vercel",
                    (c, h, x) -> new VercelPanel(x)),
            new PanelKind("supabase", "Supabase", false, "supabase",
                    (c, h, x) -> new SupabasePanel(x)),
            new PanelKind("auth", "Authenticator", false,
                    (c, h, x) -> new AuthPanel()),
            new PanelKind("money", "Money", false,
                    (c, h, x) -> new MoneyPanel()),
            new PanelKind("notifs", "Notifications", false,
                    (c, h, x) -> new NotifPanel()),
            new PanelKind("perf", "Perf", true,
                    (c, h, x) -> new DevLockedPanel(new PerfPanel(devLabel(c, h), h)))
    );

    static PanelKind byId(String id) {
        for (PanelKind k : ALL) if (k.id.equals(id)) return k;
        return null;
    }
}
