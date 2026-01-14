package arcade.patch.agent.cell;

import java.util.HashMap;
import java.util.Map;
import sim.engine.Schedule;
import sim.engine.Stoppable;
import sim.util.Bag;
import ec.util.MersenneTwisterFast;
import arcade.core.agent.cell.Cell;
import arcade.core.agent.cell.CellContainer;
import arcade.core.agent.cell.CellState;
import arcade.core.agent.module.Module;
import arcade.core.agent.process.Process;
import arcade.core.agent.process.ProcessDomain;
import arcade.core.env.location.Location;
import arcade.core.sim.Simulation;
import arcade.core.util.GrabBag;
import arcade.core.util.MiniBox;
import arcade.core.util.Parameters;
import arcade.patch.agent.module.PatchModuleQuiescence;
import arcade.patch.agent.process.PatchProcessMetabolism;
import arcade.core.agent.genetics.GeneticCircuit;
import arcade.patch.env.grid.PatchGrid;
import arcade.patch.env.location.PatchLocation;
import arcade.patch.util.PatchEnums;
import static arcade.patch.util.PatchEnums.Domain;
import static arcade.patch.util.PatchEnums.Flag;
import static arcade.patch.util.PatchEnums.Ordering;
import static arcade.patch.util.PatchEnums.State;

/**
 * Implementation of {@link Cell} for bacterial cell agents.
 *
 * <p>Bacteria are distinguished by the presence of genetic circuits, encoded as ODE systems, that
 * regulate gene expression and intracellular chemical production. Bacteria can sense environmental
 * quorum-sensing molecules and respond via transcriptional regulation. Lysis is triggered when
 * intracellular lysis inducer concentration exceeds a threshold, releasing intracellular chemical
 * inventory (e.g., chemotherapy agents) to the environment.
 *
 * <p>Bacterial parameters are tracked using a map between the parameter name and value, including
 * genetic circuit parameters and chemical thresholds.
 */
public abstract class PatchBacteria implements Cell {
    /** Stopper used to stop this agent from being stepped in the schedule. */
    Stoppable stopper;

    /** Cell {@link Location} object. */
    final PatchLocation location;

    /** Unique cell ID. */
    final int id;

    /** Cell parent ID. */
    protected final int parent;

    /** Cell population index. */
    protected final int pop;

    /** Maximum number of cells from its population allowed in a {@link Location}. */
    final int maxDensity;

    /** Cell state. */
    CellState state;

    /** Cell age [min]. */
    int age;

    /** Number of divisions. */
    int divisions;

    /** Cell volume [um<sup>3</sup>]. */
    protected double volume;

    /** Cell height [um]. */
    protected double height;

    /** Critical volume for cell [um<sup>3</sup>]. */
    protected final double criticalVolume;

    /** Critical height for cell [um]. */
    protected final double criticalHeight;

    /** Cell state change flag. */
    protected Flag flag;

    /** Cell state module. */
    protected Module module;

    /** Map of process domains and {@link Process} instance. */
    protected final Map<ProcessDomain, Process> processes;

    /** Cell parameters. */
    final Parameters parameters;

    /** Cell population links. */
    final GrabBag links;

    /** If cell is stopped in the simulation. */
    private boolean isStopped;

    /** Genetic circuit instance for this bacterium. */
    protected GeneticCircuit geneticCircuit;

    /** Map of intracellular chemical species concentrations [mM]. */
    protected final Map<String, Double> intracellularChemicals;

    /**
     * Creates a {@code PatchBacteria} agent.
     *
     * <p>Loaded parameters include bacterial-specific parameters from genetic circuit and lysis
     * configuration.
     *
     * @param container the cell container
     * @param location the {@link Location} of the cell
     * @param parameters the cell parameters
     * @param links the map of population links
     */
    public PatchBacteria(
            PatchCellContainer container, Location location, Parameters parameters, GrabBag links) {
        this.id = container.id;
        this.parent = container.parent;
        this.pop = container.pop;
        this.age = container.age;
        this.divisions = container.divisions;
        this.location = (PatchLocation) location;
        this.volume = container.volume;
        this.height = container.height;
        this.criticalVolume = container.criticalVolume;
        this.criticalHeight = container.criticalHeight;
        this.flag = Flag.UNDEFINED;
        this.parameters = parameters;
        this.isStopped = false;
        this.links = links;

        setState(container.state);

        // Initialize intracellular chemicals map.
        intracellularChemicals = new HashMap<>();

        // Set max density (default: unlimited).
        int densityInput = parameters.getInt("MAX_DENSITY");
        maxDensity = (densityInput >= 0 ? densityInput : Integer.MAX_VALUE);

        // Initialize genetic circuit (implementation-specific).
        geneticCircuit = makeGeneticCircuit();

        // Initialize intracellular chemical species from circuit.
        initializeChemicals();

        // Add cell processes (bacterial processes are added later once implementations exist).
        processes = new HashMap<>();
        MiniBox processBox = parameters.filter("(PROCESS)");

        for (String processKey : processBox.getKeys()) {
            ProcessDomain domain = Domain.valueOf(processKey);
            String version = processBox.get(processKey);
            Process process = makeProcess(domain, version);
            processes.put(domain, process);
        }
    }

    @Override
    public int getID() {
        return id;
    }

    @Override
    public int getParent() {
        return parent;
    }

    @Override
    public int getPop() {
        return pop;
    }

    @Override
    public CellState getState() {
        return state;
    }

    @Override
    public int getAge() {
        return age;
    }

    @Override
    public int getDivisions() {
        return divisions;
    }

    @Override
    public Location getLocation() {
        return location;
    }

    @Override
    public Module getModule() {
        return module;
    }

    @Override
    public Process getProcess(ProcessDomain domain) {
        return processes.get(domain);
    }

    @Override
    public Parameters getParameters() {
        return parameters;
    }

    @Override
    public double getVolume() {
        return volume;
    }

    @Override
    public double getHeight() {
        return height;
    }

    @Override
    public double getCriticalVolume() {
        return criticalVolume;
    }

    @Override
    public double getCriticalHeight() {
        return criticalHeight;
    }

    /**
     * Gets the genetic circuit instance.
     *
     * @return the genetic circuit
     */
    public arcade.core.agent.genetics.GeneticCircuit getGeneticCircuit() {
        return geneticCircuit;
    }

    /**
     * Gets the intracellular concentration of a chemical species.
     *
     * @param species the chemical species name
     * @return the concentration [mM]
     */
    public double getIntracellularConcentration(String species) {
        return intracellularChemicals.getOrDefault(species, 0.0);
    }

    /**
     * Sets the intracellular concentration of a chemical species.
     *
     * @param species the chemical species name
     * @param concentration the concentration [mM]
     */
    public void setIntracellularConcentration(String species, double concentration) {
        intracellularChemicals.put(species, Math.max(0.0, concentration));
    }

    /**
     * Gets the map of intracellular chemical concentrations.
     *
     * @return the intracellular chemicals map
     */
    public Map<String, Double> getIntracellularChemicals() {
        return intracellularChemicals;
    }

    /**
     * Sets the cell volume.
     *
     * @param volume the target cell volume
     */
    public void setVolume(double volume) {
        this.volume = volume;
    }

    /**
     * Sets the cell flag.
     *
     * @param flag the target cell flag
     */
    public void setFlag(Flag flag) {
        this.flag = flag;
    }

    @Override
    public void stop() {
        stopper.stop();
        isStopped = true;
    }

    /**
     * Gets stopping status of the cell.
     *
     * @return if the cell has been stopped in the simulation
     */
    public boolean isStopped() {
        return isStopped;
    }

    @Override
    public void setState(CellState state) {
        this.state = state;
        this.flag = Flag.UNDEFINED;

        // For now, no modules are attached to bacteria. Modules will be added when bacteria-specific
        // module classes (e.g., lysis) are implemented.
        this.module = null;
    }

    /**
     * Makes the specified {@link Process} object.
     *
     * @param domain the process domain
     * @param version the process version
     * @return the process instance
     */
    public Process makeProcess(ProcessDomain domain, String version) {
        // Bacterial processes will be implemented as needed. Return null for now to avoid
        // type incompatibilities with existing PatchProcess factory methods that accept
        // PatchCell instances.
        return null;
    }

    /**
     * Creates and initializes the genetic circuit for this bacterium.
     *
     * <p>Subclasses must override this to configure circuit topology and gene parameters.
     *
     * @return the genetic circuit instance
     */
    public abstract arcade.core.agent.genetics.GeneticCircuit makeGeneticCircuit();

    /**
     * Initializes intracellular chemical species from the genetic circuit.
     *
     * <p>Subclasses can override to set initial concentrations of chemicals produced/consumed by
     * the circuit.
     */
    public void initializeChemicals() {
        // Default: no initial chemicals. Subclasses can override.
    }

    /**
     * Sets a flag to indicate lysis should occur.
     *
     * <p>This is called by PatchModuleLysis when lysis inducer concentration exceeds threshold.
     */
    public void triggerLysis() {
        // Lysis handling is done via module state transition.
        // PatchModuleLysis will call cell.stop() and grid.removeObject().
    }

    @Override
    public void schedule(Schedule schedule) {
        stopper = schedule.scheduleRepeating(this, Ordering.CELLS.ordinal(), 1);
    }

    @Override
    public CellContainer convert() {
        return new PatchCellContainer(
                id,
                parent,
                pop,
                age,
                divisions,
                state,
                volume,
                height,
                criticalVolume,
                criticalHeight);
    }

    /**
     * Calculates the total volume of {@code Cell} objects in a {@code Bag}.
     *
     * @param bag the {@code Bag} containing cell objects
     * @return the total volume
     */
    public static double calculateTotalVolume(Bag bag) {
        double totalVolume = 0;
        for (Object obj : bag) {
            totalVolume += ((Cell) obj).getVolume();
        }
        return totalVolume;
    }

    /**
     * Selects best location for a cell to be added or move into.
     *
     * <p>Each free location is scored based on glucose availability and distance from the center of
     * the simulation.
     *
     * @param sim the simulation instance
     * @param random the random number generator
     * @return the best location or null if no valid locations
     */
    public PatchLocation selectBestLocation(Simulation sim, MersenneTwisterFast random) {
        Bag locs = findFreeLocations(sim);
        if (locs.size() == 0) {
            return null;
        }
        // Simple selection: return first free location for bacteria.
        return (PatchLocation) locs.get(0);
    }

    /**
     * Find free locations in the neighborhood of the cell.
     *
     * @param sim the simulation instance
     * @return a {@code Bag} of free locations
     */
    public Bag findFreeLocations(Simulation sim) {
        Bag freeLocations = new Bag();
        PatchLocation currentLocation = this.location;
        double targetVolume = (state == State.PROLIFERATIVE) ? volume * 0.5 : volume;
        int densityAdjustment = (state == State.PROLIFERATIVE) ? 1 : 0;

        if (checkLocation(
                sim, currentLocation, 0, criticalHeight, pop, maxDensity - densityAdjustment)) {
            freeLocations.add(currentLocation.getClone());
        }

        for (Location neighborLocation : currentLocation.getNeighbors()) {
            PatchLocation neighbor = (PatchLocation) neighborLocation;
            if (checkLocation(sim, neighbor, targetVolume, criticalHeight, pop, maxDensity)) {
                freeLocations.add(neighborLocation);
            }
        }
        return freeLocations;
    }

    /**
     * Determine if a patch location is free.
     *
     * <p>A location is free if the proposed cell volume can fit in the location without exceeding
     * the max volume of a location, exceeding constituents' critical heights, and exceeding the
     * population density is below the maximum.
     *
     * @param sim the simulation instance
     * @param loc the location
     * @param addedVolume the volume added to the location
     * @param maxHeight the maximum height tolerance
     * @param population the population index
     * @param maxDensity the maximum density of population in the location
     * @return if the location is available for the cell
     */
    static boolean checkLocation(
            Simulation sim,
            PatchLocation loc,
            double addedVolume,
            double maxHeight,
            int population,
            int maxDensity) {
        double locationVolume = loc.getVolume();
        double locationArea = loc.getArea();
        PatchGrid grid = (PatchGrid) sim.getGrid();

        Bag bag = new Bag(grid.getObjectsAtLocation(loc));

        if (bag.numObjs != 0) {
            double proposedVolume = calculateTotalVolume(bag) + addedVolume;
            double proposedHeight = proposedVolume / locationArea;

            if (proposedVolume > locationVolume || proposedHeight > maxHeight) {
                return false;
            }

            int count = 0;
            for (Object obj : bag) {
                PatchCell cell = (PatchCell) obj;
                if (proposedHeight > cell.getCriticalHeight()) {
                    return false;
                }
                if (cell.getPop() == population) {
                    count++;
                    if (count >= maxDensity) {
                        return false;
                    }
                }
            }
        }
        return true;
    }
}
