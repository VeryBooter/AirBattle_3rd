/*
 * EN: Standalone main entry for running the full regression suite without JUnit runner.
 * 中文：独立命令行入口，用于不依赖 JUnit 运行器执行完整回归测试套件。
 */
package airbattle.model;

public final class RegressionScenariosMain {
    private RegressionScenariosMain() {
    }

    public static void main(String[] args) throws Exception {
        RegressionScenarioChecks.runAll();
        System.out.println("All regression scenario tests passed.");
    }
}
