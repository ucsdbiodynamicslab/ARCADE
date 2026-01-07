package arcade.core.agent.genetics;

import arcade.core.util.Solver;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

/**
 * A minimal two-node synthetic genetic circuit for tests / examples.
 *
 * Species: X, Y (both concentrations in arbitrary units - treated as mM here).
 * Equations (example):
 *   dX/dt = alphaX + kYX * Y / (K + Y) - deltaX * X
 *   dY/dt = alphaY + kXY * X / (K + X) - deltaY * Y
 */
public class SimpleTwoNodeCircuit implements GeneticCircuit {
    private final String[] names = new String[] {"X", "Y"};
    private double[] state = new double[] {0.0, 0.0};

    // Parameters
    private double alphaX = 0.0;
    private double alphaY = 0.0;
    private double kYX = 1.0; // activation of X by Y
    private double kXY = 1.0; // activation of Y by X
    private double K = 1.0; // Hill constant (simple Michaelis-Menten)
    private double deltaX = 0.1; // degradation
    private double deltaY = 0.1;

    public SimpleTwoNodeCircuit() {}

    public SimpleTwoNodeCircuit(double x0, double y0) {
        this.state = new double[] {x0, y0};
    }

    // Parameter setters (for tests)
    public void setAlphaX(double a) { this.alphaX = a; }
    public void setAlphaY(double a) { this.alphaY = a; }
    public void setActivation(double kXY, double kYX) { this.kXY = kXY; this.kYX = kYX; }
    public void setDegradation(double dX, double dY) { this.deltaX = dX; this.deltaY = dY; }
    public void setK(double k) { this.K = k; }

    @Override
    public String[] getSpeciesNames() { return names; }

    @Override
    public double[] getState() { return state.clone(); }

    @Override
    public void setState(double[] state) { this.state = state.clone(); }

    @Override
    public Solver.Equations getEquations() {
        return new Solver.Equations() {
            @Override
            public double[] dydt(double t, double[] y) {
                double X = y[0];
                double Y = y[1];
                double dX = alphaX + kYX * Y / (K + Y) - deltaX * X;
                double dY = alphaY + kXY * X / (K + X) - deltaY * Y;
                return new double[] {dX, dY};
            }
        };
    }

    @Override
    public Map<String, Double> getSpeciesMap() {
        Map<String, Double> map = new HashMap<>();
        double[] s = getState();
        for (int i = 0; i < names.length; i++) map.put(names[i], s[i]);
        return map;
    }

    @Override
    public String toString() {
        return "SimpleTwoNodeCircuit{" + Arrays.toString(state) + "}";
    }
}
