# Reactive Pathfinding Sandbox (Java Swing)

Interactive Dynamic Graph Pathfinding Sandbox.

## Project Structure

```text
map-scan/
├── assets/                          # Terrain sprites & university campus logos (iu, uit, us, ut, ussh, uel)
│   └── maps/                        # 500x500 campus CSV maps & universities.csv landmark coordinates
├── run.sh / run.bat                 # One-click compile & launch scripts (Linux/macOS/Windows)
└── src/
    ├── model/
    │   ├── Terrain.java             # Terrain types & integer weights (Grass=1, Water=4, Stone=Blocked)
    │   ├── Landmark.java            # Campus landmark metadata, logo caching, & road coordinate snapping
    │   ├── GridMap.java             # Dynamic grid (resize up to 500x500, block/unblock, ASCII & CSV I/O)
    │   ├── Agent.java               # Reactive NPC agent (smooth position, goal, active route, replan state)
    │   └── SearchResult.java        # Search output (path, visited order, frontier/considered, g/h/f scores)
    ├── algorithm/
    │   ├── BinaryMinHeap.java       # Custom generic binary min-heap (replaces java.util.PriorityQueue)
    │   ├── PathfindingStrategy.java # Strategy interface with findPath(map) & route(start, goal)
    │   ├── AStarSearch.java         # Optimal A* solver (4-Dir Manhattan & optional 8-Dir Chebyshev)
    │   ├── DijkstraSearch.java      # Zero-heuristic reference Oracle for cost verification
    │   └── Pathfinder.java          # Backward-compatible static facade
    ├── simulation/
    │   ├── SimulationEngine.java    # Single-NPC & 20-100 Swarm loop, moving obstacles, 16ms frame budget
    │   └── BenchmarkRunner.java     # Automated correctness checks + 50x50 to 500x500 stress benchmarks
    └── ui/
        ├── UiTheme.java             # Dark Game-Studio Swing theme & custom rounded components
        ├── MapPanel.java            # Auto-scaling & zoomable 2D canvas with 500x500 raster cache & logo pins
        ├── ControlPanel.java        # Unified controls for Single-NPC, 20-100 Swarm, & step-by-step search
        ├── EvidencePanel.java       # Live telemetry cards, frame-budget sparkline, & replan trace console
        ├── BenchmarkDialog.java     # Visual verification & 500x500 Oracle benchmark window
        └── MainFrame.java           # Main studio window, campus route bar, presets, & ASCII/CSV modal
```

## Quick Start

- **Windows**: Double-click `run.bat` (or run `run.bat` in Command Prompt / PowerShell)
- **Linux / macOS**:
  ```bash
  chmod +x run.sh
  ./run.sh
  ```
- **Manual CLI**:
  ```bash
  mkdir -p bin
  javac -encoding UTF-8 -d bin $(find src -name "*.java")
  java -cp bin ui.MainFrame
  ```

## Adding More Maps

- **Drop-in CSV Scenarios**: Place any `.csv` terrain grid (`-1` = Stone/Blocked, `1` = Grass/Road, `4` = Water, optional `S` / `G`) inside `assets/maps/` and relaunch — it automatically appears in the **Scenario** dropdown.
- **Live Import / Export**: Click **ASCII / CSV Map** in the top bar to open, edit, or save `.csv` and ASCII maps at runtime.

## Controls & Shortcuts

- **Campus Scenarios (`500x500`)**: Pick **From (Start)** and **To (Goal)** universities in the **Campus Route** bar, or **Alt+Click** a campus logo pin to set Start and **Double-Click** a pin to set Goal
- **Left-Click / Drag**: Paint active terrain (`Stone`, `Water`, `Grass`) or drag `Start (S)` / `Goal (G)` directly on the canvas
- **Right-Click / Drag**: Quick-unblock / erase obstacles back to `Grass (Cost 1)`
- **Mouse Wheel**: Smooth zoom centered on cursor (`Shift + Drag` or Middle-Mouse to pan; `F` to Fit View)
- **Ctrl + Click NPC (Swarm Mode)**: Inspect any individual NPC's path, cost, and explored cells
- **Keyboard**: `Space` Play/Pause • `N` Step Tick • `R` Reset NPC • `1` Grass • `2` Water • `3` Stone • `S` Start • `G` Goal
