package arcade.patch.agent.process;

import static org.junit.jupiter.api.Assertions.*;

import arcade.core.agent.cell.CellState;
import arcade.core.agent.genetics.SimpleTwoNodeCircuit;
import arcade.core.util.GrabBag;
import arcade.core.util.MiniBox;
import arcade.core.util.Parameters;
import arcade.patch.agent.cell.PatchBacteria;
import arcade.patch.agent.cell.PatchCellContainer;
import ec.util.MersenneTwisterFast;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Unit tests for {@link PatchProcessGeneticCircuit}. */
public class PatchProcessGeneticCircuitTest {

    /** Minimal concrete PatchBacteria for testing. */
    static class TestBacteria extends PatchBacteria {
        public TestBacteria(
                PatchCellContainer container,
                arcade.core.env.location.Location location,
                Parameters parameters,
                GrabBag links) {
            super(container, location, parameters, links);
        }

        @Override
        public arcade.core.agent.genetics.GeneticCircuit makeGeneticCircuit() {
            SimpleTwoNodeCircuit circuit = new SimpleTwoNodeCircuit();
            // Set initial state: X=1.0, Y=0.5
            circuit.setState(new double[] {1.0, 0.5});
            // Configure circuit parameters
            circuit.setAlphaX(0.1); // basal production of X
            circuit.setAlphaY(0.1); // basal production of Y
            circuit.setActivation(1.0, 1.0); // cross-activation
            circuit.setDegradation(0.05, 0.05); // degradation rates
            return circuit;
        }

        @Override
        public void initializeChemicals() {
            // Initialize intracellular concentrations from circuit state
            for (String name : geneticCircuit.getSpeciesNames()) {
                intracellularChemicals.put(name, geneticCircuit.getSpeciesMap().get(name));
            }
        }

        @Override
        public arcade.core.agent.cell.CellContainer make(int id, arcade.core.agent.cell.CellState state, MersenneTwisterFast random) {
            return new PatchCellContainer(id, this.parent, this.pop, 0, 0, state, this.volume, this.height, this.criticalVolume, this.criticalHeight);
        }

        @Override
        public void step(sim.engine.SimState state) {
            // No-op stepping for unit tests
        }
    }

    private TestBacteria bacteria;
    private PatchProcessGeneticCircuit process;
    private MersenneTwisterFast random;

    @BeforeEach
    void setUp() {
        // Create a minimal container
        PatchCellContainer container =
                new PatchCellContainer(1, 0, 0, 0, 0, arcade.patch.util.PatchEnums.State.PROLIFERATIVE, 1.0, 1.0, 1.0, 1.0);

        // Parameters: set TIMESTEP and MAX_DENSITY
        MiniBox popParams = new MiniBox();
        popParams.put("TIMESTEP", 1.0);
        popParams.put("MAX_DENSITY", 3);
        Parameters params = new Parameters(popParams, null, new MersenneTwisterFast());

        // Use a simple rectangular location at (0,0,0)
        arcade.patch.env.location.PatchLocationRect location = new arcade.patch.env.location.PatchLocationRect(0, 0, 0);

        GrabBag links = new GrabBag();

        bacteria = new TestBacteria(container, location, params, links);
        process = new PatchProcessGeneticCircuit(bacteria);
        random = new MersenneTwisterFast();
    }

    @Test
    void testProcessInitialization() {
        assertNotNull(process, "Process should be created");
        assertNotNull(bacteria.getGeneticCircuit(), "Genetic circuit should exist");
    }

    @Test
    void testCircuitStateUpdatesOnStep() {
        // Get initial state
        double[] initialState = bacteria.getGeneticCircuit().getState();
        double initialX = initialState[0];
        double initialY = initialState[1];

        // Verify initial values were set correctly
        assertEquals(1.0, initialX, 1e-6, "Initial X should be 1.0");
        assertEquals(0.5, initialY, 1e-6, "Initial Y should be 0.5");

        // Step the process (no simulation needed for this test)
        process.step(random, null);

        // Get state after stepping
        double[] afterState = bacteria.getGeneticCircuit().getState();
        double afterX = afterState[0];
        double afterY = afterState[1];

        // State should have changed due to ODE integration
        // Since we have basal production and degradation, concentrations should increase or change
        assertNotEquals(initialX, afterX, 1e-6, "X concentration should change after stepping");
        assertNotEquals(initialY, afterY, 1e-6, "Y concentration should change after stepping");
    }

    @Test
    void testIntracellularChemicalsSync() {
        // Initial chemical inventory should match circuit state
        double initialX = bacteria.getIntracellularConcentration("X");
        double initialY = bacteria.getIntracellularConcentration("Y");
        assertEquals(1.0, initialX, 1e-6);
        assertEquals(0.5, initialY, 1e-6);

        // Step the process
        process.step(random, null);

        // Intracellular chemicals should be synced with new circuit state
        double[] circuitState = bacteria.getGeneticCircuit().getState();
        double syncedX = bacteria.getIntracellularConcentration("X");
        double syncedY = bacteria.getIntracellularConcentration("Y");

        assertEquals(circuitState[0], syncedX, 1e-10, "X concentration should be synced");
        assertEquals(circuitState[1], syncedY, 1e-10, "Y concentration should be synced");
    }

    @Test
    void testMultipleSteps() {
        // Record state after first step
        process.step(random, null);
        double[] stateAfterStep1 = bacteria.getGeneticCircuit().getState().clone();

        // Step again
        process.step(random, null);
        double[] stateAfterStep2 = bacteria.getGeneticCircuit().getState().clone();

        // State should continue to change
        assertNotEquals(stateAfterStep1[0], stateAfterStep2[0], 1e-6, "X should continue to change");
        assertNotEquals(stateAfterStep1[1], stateAfterStep2[1], 1e-6, "Y should continue to change");
    }

    @Test
    void testUpdateMethod() {
        // Create another circuit with different state
        SimpleTwoNodeCircuit circuit2 = new SimpleTwoNodeCircuit();
        circuit2.setState(new double[] {2.0, 3.0});

        // Create another bacteria with different circuit state
        PatchCellContainer container2 =
                new PatchCellContainer(2, 0, 0, 0, 0, arcade.patch.util.PatchEnums.State.PROLIFERATIVE, 1.0, 1.0, 1.0, 1.0);
        MiniBox popParams = new MiniBox();
        popParams.put("TIMESTEP", 1.0);
        popParams.put("MAX_DENSITY", 3);
        Parameters params = new Parameters(popParams, null, new MersenneTwisterFast());
        arcade.patch.env.location.PatchLocationRect location2 = new arcade.patch.env.location.PatchLocationRect(1, 0, 0);
        GrabBag links2 = new GrabBag();

        // Create a bacteria subclass with preconfigured circuit
        PatchBacteria bacteria2 = new PatchBacteria(container2, location2, params, links2) {
            @Override
            public arcade.core.agent.genetics.GeneticCircuit makeGeneticCircuit() {
                SimpleTwoNodeCircuit c = new SimpleTwoNodeCircuit();
                c.setState(new double[] {2.0, 3.0});
                return c;
            }

            @Override
            public arcade.core.agent.cell.CellContainer make(int id, arcade.core.agent.cell.CellState state, MersenneTwisterFast random) {
                return new PatchCellContainer(id, this.parent, this.pop, 0, 0, state, this.volume, this.height, this.criticalVolume, this.criticalHeight);
            }

            @Override
            public void step(sim.engine.SimState state) {}
        };
        PatchProcessGeneticCircuit process2 = new PatchProcessGeneticCircuit(bacteria2);

        // Update process from process2
        process.update(process2);

        // After update, process should have the state from process2
        double[] updatedState = bacteria.getGeneticCircuit().getState();
        assertEquals(2.0, updatedState[0], 1e-6, "X should be updated to 2.0");
        assertEquals(3.0, updatedState[1], 1e-6, "Y should be updated to 3.0");
    }

    @Test
    void testNullCircuitHandling() {
        // Create bacteria with null circuit by not initializing it
        PatchCellContainer container =
                new PatchCellContainer(3, 0, 0, 0, 0, arcade.patch.util.PatchEnums.State.PROLIFERATIVE, 1.0, 1.0, 1.0, 1.0);
        MiniBox popParams = new MiniBox();
        popParams.put("TIMESTEP", 1.0);
        popParams.put("MAX_DENSITY", 3);
        Parameters params = new Parameters(popParams, null, new MersenneTwisterFast());
        arcade.patch.env.location.PatchLocationRect location = new arcade.patch.env.location.PatchLocationRect(2, 0, 0);
        GrabBag links = new GrabBag();

        // Create a minimal bacteria class that returns null circuit
        PatchBacteria nullCircuitBacteria = new PatchBacteria(container, location, params, links) {
            @Override
            public arcade.core.agent.genetics.GeneticCircuit makeGeneticCircuit() {
                return null;
            }

            @Override
            public arcade.core.agent.cell.CellContainer make(int id, arcade.core.agent.cell.CellState state, MersenneTwisterFast random) {
                return new PatchCellContainer(id, this.parent, this.pop, 0, 0, state, this.volume, this.height, this.criticalVolume, this.criticalHeight);
            }

            @Override
            public void step(sim.engine.SimState state) {}
        };

        PatchProcessGeneticCircuit nullProcess = new PatchProcessGeneticCircuit(nullCircuitBacteria);

        // Should not throw; should gracefully handle null circuit
        assertDoesNotThrow(() -> nullProcess.step(random, null), "Process should handle null circuit gracefully");
    }
}
