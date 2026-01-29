package arcade.patch.agent.process;

import arcade.core.agent.process.Process;
import arcade.core.env.location.Location;
import arcade.core.agent.cell.Cell;
import ec.util.MersenneTwisterFast;
import arcade.core.sim.Simulation;
import arcade.core.util.Parameters;
import arcade.patch.agent.cell.PatchBacteria;
import arcade.patch.env.lattice.PatchLattice;
import arcade.patch.env.location.PatchLocation;

/**
 * Process for bacterial lysis triggered by exceeding lysis inducer concentration threshold.
 *
 * <p>When the intracellular concentration of a lysis inducer chemical (e.g., autoinducer)
 * exceeds a threshold, the bacterium undergoes lysis. The intracellular chemical inventory is
 * released to the environment using the titration equation, which transforms intracellular
 * concentrations into environmental concentrations accounting for the volume ratio between the
 * cell and the location.
 *
 * <p>The titration equation is: {@code [QS]_env = [QS]_cell * (V_cell / V_location)}
 *
 * <p>This process supports a single QS molecule species. The lysis inducer is specified in
 * parameters.
 *
 * <p>Loaded parameters include:
 *
 * <ul>
 *   <li>{@code LYSIS_INDUCER} = name of lysis inducer chemical species
 *   <li>{@code LYSIS_THRESHOLD} = intracellular threshold concentration for lysis [mM]
 *   <li>{@code QS_MOLECULE} = name of QS molecule to be released [default: "QS"]
 * </ul>
 */
public class PatchProcessLysis implements Process {
    /** Name of the lysis inducer chemical species. */
    private final String lysisInducer;

    /** Threshold intracellular concentration for lysis triggering [mM]. */
    private final double lysisThreshold;

    /** Name of the QS molecule released to environment. */
    private final String qsMolecule;

    /** Bacterial cell this process is associated with. */
    protected PatchBacteria bacteria;

    /** Cell location. */
    protected PatchLocation location;

    /**
     * Creates a lysis process for the given bacterial cell.
     *
     * <p>Initializes lysis inducer name, lysis threshold, and QS molecule name from parameters.
     *
     * @param cell the {@link PatchBacteria} the process is associated with
     */
    public PatchProcessLysis(PatchBacteria cell) {
        this.bacteria = cell;
        this.location = (PatchLocation) cell.getLocation();

        Parameters parameters = cell.getParameters();
        // Get parameters with proper handling of missing values
        String inducer = parameters.filter("bacteria").get("LYSIS_INDUCER");
        this.lysisInducer = (inducer != null ? inducer : "AHL");
        this.lysisThreshold = parameters.getDouble("bacteria/LYSIS_THRESHOLD");
        String qsName = parameters.filter("bacteria").get("QS_MOLECULE");
        this.qsMolecule = (qsName != null ? qsName : "QS");
    }

    @Override
    public void step(MersenneTwisterFast random, Simulation sim) {
        // Check if lysis inducer concentration exceeds threshold
        double lysisInducerConc = bacteria.getIntracellularConcentration(lysisInducer);

        if (lysisInducerConc >= lysisThreshold) {
            // Trigger lysis
            performLysis(sim);
        }
    }

    /**
     * Performs lysis by releasing intracellular chemicals to the environment.
     *
     * <p>Uses the titration equation to transform intracellular concentrations to environmental
     * concentrations. For now, we support a single QS molecule species (specified by qsMolecule).
     * Only the intracellular concentration of the lysis inducer is released as the QS molecule.
     *
     * @param sim the simulation instance
     */
    private void performLysis(Simulation sim) {
        // Get cell volume and location volume
        double cellVolume = bacteria.getVolume();
        double locationVolume = location.getVolume();

        // Calculate release amount of QS molecule using titration equation
        double intracellularQS = bacteria.getIntracellularConcentration(lysisInducer);
        double releasedQS = intracellularQS * (cellVolume / locationVolume);

        // Add QS molecule to the lattice
        PatchLattice qsLattice = (PatchLattice) sim.getLattice(qsMolecule);
        if (qsLattice != null) {
            double currentQS = qsLattice.getAverageValue(location);
            qsLattice.setValue(location, currentQS + releasedQS);
        }

        // Stop the bacterial cell from being stepped
        bacteria.stop();
    }
}
