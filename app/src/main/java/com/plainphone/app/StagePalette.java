package com.plainphone.app;

/** The text colours of the two grounds Stage content sits on: pale windows and dark glass. */
final class StagePalette {

    final boolean light;
    final int ink;
    final int dim;
    final int hair;
    /** A quiet fill, for chips and secondary controls. */
    final int soft;
    /** A box to type or tap in, and its edge. */
    final int box, edge;
    /** A page laid over a window's list; opaque, to hide it. */
    final int page;

    private StagePalette(boolean light, int ink, int dim, int hair, int soft, int box, int edge, int page) {
        this.light = light;
        this.ink = ink;
        this.dim = dim;
        this.hair = hair;
        this.soft = soft;
        this.box = box;
        this.edge = edge;
        this.page = page;
    }

    static final StagePalette LIGHT = new StagePalette(true, 0xFF1B2030, 0xFF4F596D, 0x14000000, 0x14283250,
            0xFFFFFFFF, 0x24283250, 0xFFF1F2F8);
    static final StagePalette DARK = new StagePalette(false, 0xFFFFFFFF, 0xA6FFFFFF, 0x1FFFFFFF, 0x24FFFFFF,
            0x24FFFFFF, 0x38FFFFFF, 0xFF161C31);

    /** The one for the current mode. */
    static StagePalette cur() {
        return Skin.cur().light ? LIGHT : DARK;
    }
}
