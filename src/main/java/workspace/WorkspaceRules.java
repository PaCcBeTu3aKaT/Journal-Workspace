package workspace;

import java.io.File;
import java.util.Locale;
import java.util.Objects;

/** Platform-independent naming and filtering policy. */
public final class WorkspaceRules {
    private WorkspaceRules() {}

    public static String safeName(String text) {
        String result = Objects.requireNonNull(text).replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", "_").strip().replaceAll("[. ]+$", "");
        if (result.isEmpty()) return "Без названия";
        if (result.matches("(?i)(CON|PRN|AUX|NUL|COM[1-9¹²³]|LPT[1-9¹²³])(?:\\..*)?")) result = "_" + result;
        if (result.codePointCount(0, result.length()) > 100) result = result.substring(0, result.offsetByCodePoints(0, 100));
        // Bound UTF-8 bytes as well as code points, leaving space for a suffix.
        while (result.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 180) result = result.substring(0, result.offsetByCodePoints(result.length(), -1));
        result = result.replaceAll("[. ]+$", "");
        return result.isEmpty() ? "Без названия" : result;
    }

    public static File subject(File root, String subject) { return new File(root, safeName(subject)); }
    public static File section(File root, String subject, boolean mine) {
        return new File(subject(root, subject), mine ? "Мои работы" : "Материалы преподавателя");
    }
    public static String fileName(String title, String original, boolean rename) { return rename ? safeName(title) + " - " + original : original; }
    public static String type(int code) { return code == 1 ? "Лабораторная" : "Домашняя"; }
    public static String workTitle(String title, int code) { return safeName(title) + (code == 1 ? " - Лабораторная работа" : " - Домашняя работа"); }
    public static boolean matches(String subject, String status, String title, String subjectFilter, String statusFilter, String query) {
        return (subjectFilter.equals("Все предметы") || subject.equals(subjectFilter))
                && (statusFilter.equals("Все статусы") || status.equals(statusFilter))
                && (subject + " " + title).toLowerCase(Locale.ROOT).contains(query.toLowerCase(Locale.ROOT));
    }
}
