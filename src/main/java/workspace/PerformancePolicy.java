package workspace;

import java.util.prefs.Preferences;

/** Device-specific resource budgets. No user documents or credentials are stored here. */
final class PerformancePolicy {
    enum Mode {
        ECONOMY("Экономичный", 4, 8, 1, 0, 60, 20, false),
        BALANCED("Сбалансированный", 12, 16, 2, 2, 30, 60, false),
        FAST("Максимальная производительность", 32, 32, 3, 4, 15, 120, true);
        final String label;
        final long thumbnailBytes, pdfBytes;
        final int thumbnailWorkers, adjacentPages, pollSeconds, idleSeconds;
        final boolean prewarm;
        Mode(String label, int thumbnails, int pdf, int workers, int adjacent, int poll, int idle, boolean prewarm) {
            this.label=label; thumbnailBytes=thumbnails*1024L*1024; pdfBytes=pdf*1024L*1024;
            thumbnailWorkers=workers; adjacentPages=adjacent; pollSeconds=poll; idleSeconds=idle; this.prewarm=prewarm;
        }
        @Override public String toString(){return label;}
    }
    private static volatile Mode mode=Mode.BALANCED;
    static Mode mode(){return mode;}
    static Mode load(Preferences p){try{return Mode.valueOf(p.get("performance.mode", "BALANCED"));}catch(IllegalArgumentException ex){return Mode.BALANCED;}}
    static void select(Mode value, Preferences p){mode=value;p.put("performance.mode", value.name());}
    static void initialize(Preferences p){mode=load(p);}
}
