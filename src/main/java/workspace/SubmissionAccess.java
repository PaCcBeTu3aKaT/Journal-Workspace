package workspace;

import ru.javajournal.core.model.Homework;
import ru.javajournal.core.model.HomeworkStatus;

/** A local precondition, not a claim that the Academy has granted permission. */
final class SubmissionAccess {
    record Decision(boolean enabled, String explanation) {}

    static Decision assess(Homework task, boolean connected, boolean busy) {
        if (task == null) return new Decision(false, "Задание отсутствует в текущем списке. Обновите задания.");
        if (task.id() == null || !task.id().matches("[0-9]{1,10}"))
            return new Decision(false, "Это не официальное задание Академии.");
        if (task.status() == HomeworkStatus.review) return new Decision(false, "Работа уже на проверке.");
        if (task.status() == HomeworkStatus.done) return new Decision(false, "Работа уже проверена.");
        if (!connected) return new Decision(false, "Нет действующего соединения с Академией. Откройте настройки профиля.");
        if (busy) return new Decision(false, "Дождитесь завершения текущей операции.");
        if (task.status() == HomeworkStatus.deleted)
            return new Decision(true, "Задание удалено преподавателем. Возможность сдачи определяет сервер; проверьте перед отправкой.");
        return new Decision(true, "Окончательное разрешение на сдачу определяет Академия.");
    }

    static boolean canPlan(Homework task) {
        return task != null && (task.status() == HomeworkStatus.pending || task.status() == HomeworkStatus.overdue
                || task.status() == HomeworkStatus.returned);
    }
}
