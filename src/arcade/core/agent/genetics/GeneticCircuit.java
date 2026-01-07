package arcade.core.agent.genetics;

import arcade.core.util.Solver;
import java.util.Map;

/**
 * Interface representing an ODE-based genetic circuit within a cell.
 */
public interface GeneticCircuit {
    /**
     * Returns the names of chemical species / state variables in this circuit in index order.
     */
    String[] getSpeciesNames();

    /** Returns current state vector (concentrations) in same ordering as getSpeciesNames(). */
    double[] getState();

    /** Sets the state vector. */
    void setState(double[] state);

    /** Returns an ODE system representing the circuit dynamics. */
    Solver.Equations getEquations();

    /** Steps the circuit forward by dt minutes using the available Solver. */
    default void step(double dt) {
        double[] y0 = getState();
        double[] y1 = Solver.rungeKutta(getEquations(), 0, y0, dt, Math.min(1.0, dt));
        setState(y1);
    }

    /** Returns a map from species name to concentration (mM). */
    Map<String, Double> getSpeciesMap();
}
