/*
 * EN: JUnit entry point that runs the full regression checks suite.
 * 中文：JUnit 回归入口，执行完整回归断言套件。
 */
package airbattle.model;

import org.junit.jupiter.api.Test;

final class RegressionScenariosJunitTest {
    @Test
    void allRegressionScenariosPass() throws Exception {
        RegressionScenarioChecks.runAll();
    }
}
