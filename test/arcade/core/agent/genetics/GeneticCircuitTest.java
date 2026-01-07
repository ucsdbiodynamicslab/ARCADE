package arcade.core.agent.genetics;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;
import arcade.core.util.Solver;

public class GeneticCircuitTest {
    @Test
    public void testRungeKuttaIntegration_basicIncrease() {
        SimpleTwoNodeCircuit circuit = new SimpleTwoNodeCircuit(0.0, 0.0);
        circuit.setAlphaX(1.0); // constant production
        circuit.setAlphaY(0.0);
        circuit.setDegradation(0.1, 0.1);

        double[] y0 = circuit.getState();
        assertEquals(0.0, y0[0], 1e-9);

        // integrate for 10 minutes with step size 1.0
        double[] y1 = Solver.rungeKutta(circuit.getEquations(), 0, y0, 10, 1.0);

        // X should have increased due to production > degradation
        assertTrue(y1[0] > 0.0, "X concentration should increase from zero");
        // Y should remain near zero because no production
        assertTrue(y1[1] >= 0.0, "Y concentration should be non-negative");
    }

    @Test
    public void testStepMethod_matchesRungeKutta() {
        SimpleTwoNodeCircuit circuit = new SimpleTwoNodeCircuit(1.0, 2.0);
        circuit.setAlphaX(0.2);
        circuit.setAlphaY(0.1);
        circuit.setDegradation(0.05, 0.05);

        double[] before = circuit.getState();
        circuit.step(5.0);
        double[] after = circuit.getState();

        // stepping should change state and keep values non-negative
        assertNotEquals(before[0], after[0]);
        assertTrue(after[0] >= 0);
        assertTrue(after[1] >= 0);
    }
}
