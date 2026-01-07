# ARCADE Copilot Instructions

## Project Overview

ARCADE is a multi-agent based modeling framework for simulating heterogeneous cell populations in dynamic microenvironments. It provides two implementations:
- **Patch model**: Agents occupy continuous 2D/3D space with lattice-based environment
- **Potts model**: Agents occupy grid cells using Cellular Potts Model physics

Built in Java using MASON simulation library for scheduling and stepping.

## Architecture Overview

### Core Abstraction: Simulation Lifecycle

All simulations inherit from `Simulation` interface and `SimState` (MASON). The execution flow is:

```
Series (manager for all random seeds)
  ├─ parse XML setup → Series.populations, .actions, .layers, .components, .layers
  ├─ instantiate Simulation objects (PatchSimulation or PottsSimulation)
  └─ for each Simulation:
      ├─ start() → setupAgents() → setupEnvironment() → scheduleActions() → scheduleComponents()
      ├─ step() for each tick (MASON scheduler)
      └─ finish() → doOutput()
```

Key classes:
- `arcade.core.sim.Series` (abstract): XML parsing, simulation creation, run orchestration
- `arcade.core.sim.Simulation` (interface): Getters for agents, environment, factories
- `arcade.patch.sim.PatchSimulation` / `arcade.potts.sim.PottsSimulation`: Implementation-specific setup

### Four Core Components

1. **Agents**: `arcade.core.agent.cell.Cell` / `arcade.core.agent.location.Location`
   - Built from XML population definitions via factories
   - Contain modules (state) and processes (behavior)
   - Scheduled by Series using MASON schedule

2. **Environment**: `arcade.core.env.lattice.Lattice` + `arcade.core.env.component.Component`
   - Lattices: spatial grids (VEGF concentration, etc.) that step each tick
   - Components: environment modifiers (not spatially explicit)
   - Both implement MASON's `Steppable`

3. **Actions**: `arcade.core.agent.action.Action`
   - Interventions that modify cell state/populations
   - Also implement `Steppable` for scheduling

4. **Configuration**: `arcade.core.util.Box` / `arcade.core.util.MiniBox`
   - Nested key-value maps for XML attributes
   - `Box`: id→tag/value with `KEY_SEPARATOR` ("~") for compound keys
   - `MiniBox`: flat key-value map

### Two Implementation Variants

**Patch Implementation** (`arcade/patch/`):
- Agents in continuous 2D/3D space with Euclidean geometry
- Environment: rectangular lattices, rectangular locations
- Key factory: `PatchLocationFactory` (creates rectangular/polar coordinates)

**Potts Implementation** (`arcade/potts/`):
- Agents occupy grid cells; competition via Potts energy minimization
- Environment: grid lattices only
- Unique: `Potts` object manages cell-grid interactions, energy calculations
- Key factory: `PottsLocationFactory` (grid-based)

Both share core simulation/agent/environment interfaces but diverge in:
- `makePotts()` (Potts only), `makeLocationFactory()`, `makeCellFactory()`
- Grid geometry and collision detection

## Developer Workflows

### Build and Run

```bash
./gradlew build              # Compile + run tests + create jar
./gradlew test               # Run tests only
./gradlew javadoc            # Generate docs → docs/javadoc/
./gradlew spotlessApply      # Format code (Google Java Format + import order)

# Run simulation from jar
java -jar arcade-X.X.X.jar [patch|potts] /path/to/setup.xml /path/to/output/ [--vis]
```

### Add a New Agent Property/Process

1. Create concrete `Module` or `Process` class in `arcade/[patch|potts]/agent/[module|process]/`
2. Extend `ModuleContainer` or `ProcessContainer` in corresponding factory
3. Register in XML: `<population><module name="..."/></population>` or `<action name="..."/>`
4. Access via `cell.getModule("name")` or `cell.getProcess("name")`
5. Test with mocks in `test/` (see ARCADETestUtilities for helpers)

### Add Environment Variable (Lattice)

1. Extend `Lattice` interface (e.g., `PatchLattice` for patch model)
2. Implement `step()` for update logic, getters for spatial queries
3. Create factory class extending `LatticeFactory`
4. Register in XML: `<layers><layer name="VEGF" class="..."></layer></layers>`
5. Access via `sim.getLattice("VEGF")`

### Extend Series/Simulation

Series subclasses must override:
- `initialize()`: Parse implementation-specific XML
- `updatePopulations()`, `updateLayers()`, `updateActions()`, `updateComponents()`: Build object maps
- `getSimClass()`, `getVisClass()`: Return fully qualified class names (reflection-instantiated)

See `arcade/patch/sim/PatchSeries` and `arcade/potts/sim/PottsSeries` as reference.

## Key Patterns and Conventions

### Factory Pattern (Mandatory)
- Agents/environments created via factories, not direct constructors
- Allows swappable implementations and dependency injection in tests
- Example: `CellFactory.cells` map, `LocationFactory.locations` map

### Container Pattern for Serialization
- `CellContainer`, `LocationContainer`: Hold serializable state from JSON
- Converted to runtime `Cell`, `Location` via `convert()` method
- Enables save/load without tight coupling to agent implementation

### XML Configuration Everything
- No hardcoded defaults; parameters loaded from `command.xml` + `parameter.xml`
- `Box` nesting: `<action><module name="..."><parameter key="value"/></module></action>`
- Access pattern: `actionMiniBox.getDouble("MODULE|PARAMETER")`

### Reflection-Based Instantiation
- `Series` loads class names from XML and instantiates via reflection
- All custom `Cell`, `Action`, `Lattice` implementations must be discoverable on classpath
- Constructor signature: `(Simulation sim)` or `(MiniBox parameters, Simulation sim)`

### Steppable Scheduling (MASON)
- Actions, Components, Cells, Lattices all implement MASON's `Steppable` interface
- `step(SimState state)` called each tick in order scheduled
- Must implement `Comparable.compareTo()` for deterministic ordering

### Separation of Implementations
- Core (`arcade/core/`): Interfaces, abstract classes, shared utilities
- Patch/Potts (`arcade/patch/`, `arcade/potts/`): Concrete implementations
- Do NOT put implementation-specific code in `core`; use abstract classes

## Testing Conventions

### Test Structure
- Mirror source structure: `test/arcade/[patch|potts]/...Test.java`
- Use `ARCADETestUtilities` for random test data
- Mock MASON objects: `SimState`, `Schedule`, `MersenneTwisterFast`
- Mock core objects: `Cell`, `Simulation`, `Lattice`, `Parameters`

### Common Test Pattern
```java
@BeforeAll static void setupMocks() {
    cellMock = mock(Cell.class);
    simMock = mock(Simulation.class);
    doReturn(gridMock).when(simMock).getGrid();
}

@Test void stepIncreasesCount() {
    MyAction action = new MyAction(paramsMock);
    action.step(simMock);
    assertEquals(1, action.getCellCount());
}
```

### Coverage Exclusions
- `arcade/*/gui/`: UI classes excluded from coverage (see build.gradle)
- `arcade/*/vis/`: Visualization classes excluded

## Code Quality Standards

### Formatting
- **Enforced via `spotlessApply`**: Google Java Format (AOSP variant)
- Import order: `java|javax|org|com||sim|ec|arcade.core|arcade|#java|#org|#|#arcade.core|#arcade`
- **Before committing**, run `./gradlew spotlessApply`

### Documentation
- Javadoc required for all public classes/methods
- Method `@param` and `@return` tags mandatory
- Short description (< 80 chars) before detailed explanation
- See `Simulation.java`, `Series.java` for exemplars

### Versioning
- Semantic versioning: `major.minor.patch` in `version.properties`
- Bump tasks: `./gradlew bumpMajor|Minor|Patch`
- Git tag = jar version: `arcade-3.3.0.jar` from tag `v3.3.0`

## Integration Points

### MASON Library
- `SimState`: Base class for simulations
- `Schedule`: Discrete event scheduling with ordering
- `Steppable`: Interface for objects that step each tick
- `Grid2D`, `Int2D`, `Double2D`: Grid/coordinate utilities
- Custom grids (e.g., `PottsGrid`) extend or wrap MASON grids

### Gson Serialization
- JSON snapshots via custom serializers in `arcade.core.sim.output`
- `OutputSerializer` + `OutputDeserializer` handle Cell/Location containers
- `MiniBox` serialization preserves nested structure
- Use `Gson.toJson()/fromJson()` with registered type adapters

### External Dependencies
- `com.google.code.gson:gson:2.8.6`: JSON I/O
- `org.mockito`: Mocking framework for tests
- `junit.jupiter`: JUnit5 test execution
- Intentionally minimal; ARCADE is self-contained

## Debugging Tips

### Common Issues

1. **"Class not found" during simulation load**: Verify fully qualified class name in XML matches actual package structure and is on classpath.
2. **"NullPointerException in step()"**: Check that `Steppable` objects are scheduled before they're stepped; see `scheduleActions()` order.
3. **Test failures with mock stubs**: Use `doReturn()` + `when()` to stub getter chains; `MiniBox` mocks need `get*()` stubs.
4. **Serialization mismatch**: Ensure `CellContainer`/`LocationContainer` state matches runtime `Cell`/`Location` getters.

### Logging
- Set `java.util.logging` level in `core/ARCADE.java:updateLogger()` or via `-D` flag:
  ```bash
  java -Djava.util.logging.level=FINE -jar arcade.jar ...
  ```

## File Organization Quick Reference

- **Core interfaces**: `src/arcade/core/sim/`, `agent/`, `env/`, `util/`
- **Patch model**: `src/arcade/patch/sim/`, `agent/`, `env/`
- **Potts model**: `src/arcade/potts/sim/`, `agent/`, `env/`
- **Tests**: `test/arcade/` (mirror structure)
- **Docs**: `docs/setup/` (XML configuration reference), `docs/javadoc/` (generated)
- **Configuration**: `src/arcade/[core|patch|potts]/parameter.xml` (defaults), `command.xml` (CLI)
