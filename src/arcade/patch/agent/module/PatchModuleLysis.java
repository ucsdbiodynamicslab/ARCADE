package arcade.patch.agent.module;

import ec.util.MersenneTwisterFast;
import arcade.core.sim.Simulation;
import arcade.core.util.Parameters;
import arcade.patch.agent.cell.PatchBacteria;
import arcade.patch.agent.cell.PatchCell;
import arcade.patch.env.grid.PatchGrid;
import arcade.patch.env.location.PatchLocation;

/**
 * Extension of {@link PatchModule} for bacterial cell lysis.
 *
 * <p>During lysis, the module monitors intracellular lysis inducer concentration and triggers cell
 * death when the concentration exceeds a threshold. Upon lysis:
 *
 * <ul>
 *   <li>The cell's intracellular chemical inventory is transferred to environment lattices
 *   <li>The concentration is converted to molar units based on cell volume
 *   <li>The cell is removed from the simulation
 * </ul>
 */
public class PatchModuleLysis implements arcade.core.agent.module.Module {
    /** Lysis inducer species name (e.g., "LYSIS_INDUCER"). */
    private final String lysisinducerSpecies;

    /** Threshold concentration for lysis inducer [mM]. */
    private final double lysisinducerThreshold;

    /** Name of the environment lattice for chemical release (e.g., "CHEMOTHERAPY"). */
    private final String releaseLatticeName;

    /** Reference to the bacterial cell (for accessing intracellular chemicals). */
    private final PatchBacteria bacterium;

    /** The location associated with the bacterium. */
    private final PatchLocation location;

    /**
     * Creates a lysis {@link PatchModule} for the given bacterial cell.
     *
     * <p>Loaded parameters include:
     *
     * <ul>
     *   <li>{@code LYSIS_INDUCER_SPECIES} = name of lysis inducer species (default: "LYSIS_INDUCER")
     *   <li>{@code LYSIS_INDUCER_THRESHOLD} = threshold concentration for lysis [mM]
     *   <li>{@code RELEASE_LATTICE_NAME} = name of target lattice for chemical release
     *       (default: "CHEMOTHERAPY")
     * </ul>
     *
     * @param cell the {@link PatchBacteria} the module is associated with
     */
    public PatchModuleLysis(PatchBacteria cell) {
        this.bacterium = cell;
        this.location = (PatchLocation) cell.getLocation();

        // Set loaded parameters.
        Parameters parameters = cell.getParameters();
        this.lysisinducerSpecies =
                parameters.getString("lysis/LYSIS_INDUCER_SPECIES");
        this.lysisinducerThreshold =
                parameters.getDouble("lysis/LYSIS_INDUCER_THRESHOLD");
        this.releaseLatticeName =
                parameters.getString("lysis/RELEASE_LATTICE_NAME");
    }

    @Override
    public void step(MersenneTwisterFast random, Simulation sim) {
        // Check if lysis inducer concentration exceeds threshold
        double inducer = bacterium.getIntracellularConcentration(lysisinducerSpecies);

        if (inducer >= lysisinducerThreshold) {
            // Transfer intracellular chemicals to environment lattice before lysis
            transferChemicalsToEnvironment(sim);

            // Remove cell from simulation
            PatchGrid grid = (PatchGrid) sim.getGrid();
            if (grid != null) {
                grid.removeObject(bacterium, location);
            }
            bacterium.stop();
        }
    }

    /**
     * Transfers intracellular chemical inventory to the environment lattice.
     *
     * <p>The total concentration of each chemical species is converted to amount per unit volume in
     * the lattice based on the cell's volume.
     *
     * @param sim the simulation instance
     */
    private void transferChemicalsToEnvironment(Simulation sim) {
        // Get the target lattice
        arcade.core.env.lattice.Lattice lattice = sim.getLattice(releaseLatticeName);
        if (lattice == null) {
            return;
        }

        // For each chemical species in the cell's inventory
        for (String species : bacterium.getIntracellularChemicals().keySet()) {
            double concentration = bacterium.getIntracellularConcentration(species);

            // Calculate amount released based on cell volume
            // Assume concentration is in mM, convert to appropriate lattice units
            double amount = concentration * bacterium.getVolume();

            // Increment the lattice value at the cell's location
            lattice.incrementValue(location, amount);
        }
    }
}
