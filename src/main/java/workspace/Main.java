package workspace;
public final class Main {
    private Main() {}
    public static void main(String[] args) {
        PerformanceMetrics.begin();
        javafx.application.Application.launch(FxWorkspace.class,args);
    }
}
