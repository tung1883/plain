package com.plainphone.app;

import java.util.Locale;

/** What {@link ViewerActivity} can show, decided from a type and a name. */
enum ViewerKind {
    IMAGE, VIDEO, AUDIO, PDF, TEXT, NONE;

    private static final String[] TEXT_EXT = {"txt", "md", "log", "json", "csv", "xml", "html", "htm", "yaml", "yml",
            "ini", "conf", "java", "kt", "py", "js", "ts", "c", "h", "cpp", "rs", "go", "sh", "toml", "srt", "tsv"};

    static ViewerKind of(String mime, String name) {
        String m = mime == null ? "" : mime.toLowerCase(Locale.ROOT);
        if (m.equals("*/*") || m.equals("application/octet-stream")) m = "";
        if (m.isEmpty() && name != null) {
            int dot = name.lastIndexOf('.');
            String ext = dot < 0 ? "" : name.substring(dot + 1).toLowerCase(Locale.ROOT);
            switch (ext) {
                case "jpg": case "jpeg": case "png": case "gif": case "webp": case "bmp": case "heic": case "heif": return IMAGE;
                case "mp4": case "mkv": case "webm": case "3gp": case "mov": return VIDEO;
                case "mp3": case "m4a": case "wav": case "ogg": case "opus": case "flac": case "aac": return AUDIO;
                case "pdf": return PDF;
                default:
                    for (String t : TEXT_EXT) if (t.equals(ext)) return TEXT;
                    return NONE;
            }
        }
        if (m.startsWith("image/")) return IMAGE;
        if (m.startsWith("video/")) return VIDEO;
        if (m.startsWith("audio/")) return AUDIO;
        if (m.equals("application/pdf")) return PDF;
        if (m.startsWith("text/") || m.equals("application/json") || m.equals("application/xml")) return TEXT;
        return NONE;
    }

    /** True for a file path an outside app must not make Plain display: Plain's own private storage. */
    static boolean privatePath(String canonicalPath, String dataDir) {
        if (canonicalPath == null) return true;
        return canonicalPath.startsWith(dataDir) || canonicalPath.startsWith("/data/") || canonicalPath.startsWith("/proc/")
                || canonicalPath.startsWith("/system/");
    }
}
