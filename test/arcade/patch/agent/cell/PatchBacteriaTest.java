package arcade.patch.agent.cell;

import static org.junit.jupiter.api.Assertions.*;

import arcade.core.agent.cell.CellState;
import arcade.core.util.MiniBox;
import arcade.core.util.Parameters;
import arcade.core.util.GrabBag;
import arcade.core.agent.genetics.SimpleTwoNodeCircuit;
import ec.util.MersenneTwisterFast;
import org.junit.jupiter.api.Test;

/** Unit tests for {@link PatchBacteria}. */
public class PatchBacteriaTest {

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
            return new SimpleTwoNodeCircuit();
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

    @Test
    void testBasicInitializationAndChemicals() {
        // Create a minimal container
        PatchCellContainer container =
                new PatchCellContainer(1, 0, 0, 0, 0, arcade.patch.util.PatchEnums.State.PROLIFERATIVE, 1.0, 1.0, 1.0, 1.0);

        // Parameters: set MAX_DENSITY so constructor does not throw
        MiniBox popParams = new MiniBox();
        popParams.put("MAX_DENSITY", 3);
        Parameters params = new Parameters(popParams, null, new MersenneTwisterFast());

        // Use a simple rectangular location at (0,0,0)
        arcade.patch.env.location.PatchLocationRect location = new arcade.patch.env.location.PatchLocationRect(0, 0, 0);

        GrabBag links = new GrabBag();

        TestBacteria b = new TestBacteria(container, location, params, links);

        // Genetic circuit should be created
        assertNotNull(b.getGeneticCircuit(), "Genetic circuit should be initialized");

        // Intracellular chemicals should contain species X and Y (initialized to circuit state)
        assertTrue(b.getIntracellularChemicals().containsKey("X"));
        assertTrue(b.getIntracellularChemicals().containsKey("Y"));
        assertEquals(0.0, b.getIntracellularConcentration("X"));

        // Setting concentration works and negative values clamp to zero
        b.setIntracellularConcentration("X", 2.5);
        assertEquals(2.5, b.getIntracellularConcentration("X"));
        b.setIntracellularConcentration("X", -1.0);
        assertEquals(0.0, b.getIntracellularConcentration("X"));

        // convert() should produce a container with same ID
        assertEquals(container.getID(), b.convert().getID());
    }
}
