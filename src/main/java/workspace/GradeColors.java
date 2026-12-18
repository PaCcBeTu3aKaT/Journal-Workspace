package workspace;

/** Semantic five-point scale. Other scales are deliberately neutral. */
final class GradeColors {
    private GradeColors() {}
    static String color(Integer grade, Theme theme, String surface) {
        String raw = grade == null ? theme.muted() : switch (grade) {
            case 5 -> "#58b878";
            case 4 -> "#5fb9b1";
            case 3 -> "#dfad56";
            case 1, 2 -> "#e37979";
            default -> theme.text();
        };
        return SubjectColors.readable(raw, surface, theme.text());
    }
}
