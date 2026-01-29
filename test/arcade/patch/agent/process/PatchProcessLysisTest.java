package arcade.patch.agent.process;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import arcade.core.agent.cell.CellState;
import arcade.core.agent.genetics.SimpleTwoNodeCircuit;
import arcade.core.env.lattice.Lattice;
import arcade.core.util.GrabBag;
import arcade.core.util.MiniBox;
import arcade.core.util.Parameters;
import arcade.patch.agent.cell.PatchBacteria;
import arcade.patch.agent.cell.PatchCellContainer;
import arcade.patch.env.location.PatchLocation;
import arcade.patch.env.location.PatchLocationRect;
import arcade.patch.sim.PatchSimulation;
import arcade.patch.util.PatchEnums;
import ec.util.MersenneTwisterFast;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Unit tests for {@link PatchProcessLysis}. */
public class PatchProcessLysisTest {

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
        public arcade.core.agent.cell.CellContainer make(
                int id,
                arcade.core.agent.cell.CellState state,
                MersenneTwisterFast random) {
            return new PatchCellContainer(
                    id,
                    this.parent,
                    this.pop,
                    0,
                    0,
                    state,
                    this.volume,
                    this.height,
                    this.criticalVolume,
                    this.criticalHeight);
        }

        @Override
        public void step(sim.engine.SimState state) {
            // No-op stepping for unit tests
        }
    }

    private TestBacteria bacteria;
    private PatchLocationRect location;
    private Parameters parameters;
    private GrabBag links;
    private PatchCellContainer container;
    private PatchSimulation simMock;
    private Lattice latticeMock;
    private MersenneTwisterFast randomMock;

    @BeforeEach
    public void setUp() {
        // Create parameters mock with proper stubs
        parameters = mock(Parameters.class);
        doReturn(50).when(parameters).getInt(anyString());
        doReturn(5.0).when(parameters).getDouble("bacteria/LYSIS_THRESHOLD");
        
        // Mock filter() to return a MiniBox with get() values
        MiniBox bacteriaParams = new MiniBox();
        bacteriaParams.put("LYSIS_INDUCER", "AHL");
        bacteriaParams.put("QS_MOLECULE", "QS");
        doReturn(bacteriaParams).when(parameters).filter("bacteria");

        // Create location
        location = new PatchLocationRect(0, 0, 0);

        // Create cell container
        container =
                new PatchCellContainer(
                        1,
                        0,
                        0,
                        0,
                        0,
                        PatchEnums.State.PROLIFERATIVE,
                        100.0,
                        10.0,
                        100.0,
                        10.0);

        // Create links mock
        links = new GrabBag();

        // Create bacteria - use a spy to ensure step/make are properly mocked
        bacteria = spy(new TestBacteria(container, location, parameters, links));

        // Create simulation mock with lattice
        simMock = mock(PatchSimulation.class);
        latticeMock = mock(Lattice.class);
        doReturn(latticeMock).when(simMock).getLattice("QS");
        doReturn(0.0).when(latticeMock).getAverageValue(location);

        // Create random mock
        randomMock = mock(MersenneTwisterFast.class);
    }

    @Test
    public void constructor_withValidParameters_initializesProcess() {
        PatchProcessLysis process = new PatchProcessLysis(bacteria);

        assertNotNull(process);
        assertEquals(bacteria, process.bacteria);
        assertEquals(location, process.location);
    }

    @Test
    public void constructor_loadsParametersFromCell() {
        PatchProcessLysis process = new PatchProcessLysis(bacteria);

        // Process should have loaded parameters without errors
        assertNotNull(process);
    }

    @Test
    public void step_belowLysisThreshold_doesNotTriggerLysis() {
        bacteria.setIntracellularConcentration("AHL", 3.0); // Below threshold of 5.0

        PatchProcessLysis process = new PatchProcessLysis(bacteria);
        process.step(randomMock, simMock);

        verify(latticeMock, never()).setValue(any(), anyDouble());
    }

    @Test
    public void step_atLysisThreshold_triggersLysis() {
        bacteria.setIntracellularConcentration("AHL", 5.0); // At threshold

        PatchProcessLysis process = new PatchProcessLysis(bacteria);
        process.step(randomMock, simMock);

        // Should call setValue
        verify(latticeMock).setValue(any(), anyDouble());
    }

    @Test
    public void step_aboveLysisThreshold_triggersLysis() {
        bacteria.setIntracellularConcentration("AHL", 7.5); // Above threshold of 5.0

        PatchProcessLysis process = new PatchProcessLysis(bacteria);
        process.step(randomMock, simMock);

        verify(latticeMock).setValue(any(), anyDouble());
    }

    @Test
    public void step_onLysis_releasesQSToLattice() {
        bacteria.setIntracellularConcentration("AHL", 5.0);

        PatchProcessLysis process = new PatchProcessLysis(bacteria);
        process.step(randomMock, simMock);

        // Calculate expected released QS amount using titration equation
        // Expected = 5.0 * (100.0 / 1000.0) = 0.5
        double expectedReleased = 5.0 * (100.0 / 1000.0);

        verify(latticeMock).getAverageValue(location);
        verify(latticeMock).setValue(location, expectedReleased);
    }

    @Test
    public void step_onLysis_respectsTitrationEquation() {
        // Higher intracellular concentration
        bacteria.setIntracellularConcentration("AHL", 10.0);

        PatchProcessLysis process = new PatchProcessLysis(bacteria);
        process.step(randomMock, simMock);

        // Expected = 10.0 * (100.0 / 1000.0) = 1.0
        double expectedReleased = 10.0 * (100.0 / 1000.0);

        verify(latticeMock).setValue(location, expectedReleased);
    }

    @Test
    public void step_onLysis_addsToExistingLatticeValue() {
        bacteria.setIntracellularConcentration("AHL", 5.0);
        doReturn(2.0).when(latticeMock).getAverageValue(location); // Existing QS = 2.0

        PatchProcessLysis process = new PatchProcessLysis(bacteria);
        process.step(randomMock, simMock);

        // Expected = 2.0 + (5.0 * 100.0 / 1000.0) = 2.0 + 0.5 = 2.5
        double expectedTotal = 2.0 + (5.0 * 100.0 / 1000.0);

        verify(latticeMock).setValue(location, expectedTotal);
    }

    @Test
    public void step_withZeroIntracellularConcentration_doesNotLyse() {
        bacteria.setIntracellularConcentration("AHL", 0.0);

        PatchProcessLysis process = new PatchProcessLysis(bacteria);
        process.step(randomMock, simMock);

        verify(latticeMock, never()).setValue(any(), anyDouble());
    }
}
