package arcade.patch.agent.process;

import ec.util.MersenneTwisterFast;
import arcade.core.agent.genetics.GeneticCircuit;
import arcade.core.agent.process.Process;
import arcade.core.sim.Simulation;
import arcade.core.util.Solver;
import arcade.patch.agent.cell.PatchBacteria;

/**
 * Implementation of {@link Process} for integrating genetic circuits in bacterial cells.
 *
 * <p>The {@code PatchProcessGeneticCircuit} process:
 *
 * <ul>
 *   <li>accesses the cell's {@link GeneticCircuit} instance
 *   <li>integrates the circuit's ODE system for one timestep using the Runge-Kutta method
 *   <li>updates the circuit's state (gene expression levels and chemical species)
 *   <li>synchronizes intracellular chemical concentrations in the cell for access by other modules
 *       and processes (e.g., lysis detection)
 * </ul>
 *
 * <p>Each bacterial cell has at most one genetic circuit process that steps once per simulation
 * tick. The timestep (dt) is typically 1 minute in simulation units.
 */
public class PatchProcessGeneticCircuit implements Process {
    /** Timestep for ODE integration [min]. */
    private final double dt;

    /** The genetic circuit instance for this cell. */
    private final GeneticCircuit circuit;

    /** Reference to the bacterial cell. */
    private final PatchBacteria bacterium;

    /**
     * Creates a genetic circuit {@link Process} for the given bacterial cell.
     *
     * <p>Process parameters are specific for the cell population. Loaded parameters include:
     *
     * <ul>
     *   <li>{@code TIMESTEP} = timestep for ODE integration (default: 1.0 min)
     * </ul>
     *
     * @param cell the {@link PatchBacteria} the process is associated with
     */
    public PatchProcessGeneticCircuit(PatchBacteria cell) {
        this.bacterium = cell;
        this.circuit = cell.getGeneticCircuit();
        this.dt = cell.getParameters().getDouble("TIMESTEP");
    }

    /**
     * Steps the genetic circuit ODE integration.
     *
     * <p>This method integrates the circuit's ODE system for one timestep (dt), updates the
     * circuit's internal state, and synchronizes the intracellular chemical concentrations into
     * the cell's chemical inventory for use by other modules.
     *
     * @param random the random number generator (unused)
     * @param sim the simulation instance (unused)
     */
    @Override
    public void step(MersenneTwisterFast random, Simulation sim) {
        if (circuit == null) {
            return;
        }

        // Get current circuit state
        double[] y0 = circuit.getState();

        // Integrate ODE using Runge-Kutta for one timestep
        Solver.Equations equations = circuit.getEquations();
        double[] yf = Solver.rungeKutta(equations, 0.0, y0, dt, dt);

        // Update circuit state with integrated values
        circuit.setState(yf);

        // Synchronize circuit species into cell's intracellular chemicals
        for (String species : circuit.getSpeciesNames()) {
            double concentration = circuit.getSpeciesMap().get(species);
            bacterium.setIntracellularConcentration(species, concentration);
        }
    }

    /**
     * Updates the process with values from the given process.
     *
     * @param process the reference process
     */
    public void update(Process process) {
        if (process instanceof PatchProcessGeneticCircuit) {
            PatchProcessGeneticCircuit other = (PatchProcessGeneticCircuit) process;
            if (this.circuit != null && other.circuit != null) {
                this.circuit.setState(other.circuit.getState());
            }
        }
    }
}
