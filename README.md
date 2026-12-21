# Reactive Pathfinding Sandbox (Java Swing)

Interactive Dynamic Graph Pathfinding Sandbox.

## Project Structure

```text
map-scan/
├── assets/                          # Game sprites (grass, water, stone, start, goal)
├── run.sh / run.bat                 # One-click compile & launch scripts (Linux/macOS/Windows)
└── src/
    ├── model/
    │   ├── Terrain.java             # Terrain types & integer weights (Grass=1, Water=4, Stone=Blocked)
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
        ├── MapPanel.java            # Auto-scaling & zoomable 2D game canvas with sprite caching & HUD
        ├── ControlPanel.java        # Unified controls for Single-NPC, 20-100 Swarm, & step-by-step search
        ├── EvidencePanel.java       # Live telemetry cards, frame-budget sparkline, & replan trace console
        ├── BenchmarkDialog.java     # Visual verification & 500x500 Oracle benchmark window
        └── MainFrame.java           # Main studio window, presets, keyboard shortcuts, & ASCII/CSV modal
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
  javac -d bin $(find src -name "*.java")
  java -cp bin ui.MainFrame
  ```

## Controls & Shortcuts

- **Left-Click / Drag**: Paint active terrain (`Stone`, `Water`, `Grass`) or drag `Start (S)` / `Goal (G)` directly on the canvas
- **Right-Click / Drag**: Quick-unblock / erase obstacles back to `Grass (Cost 1)`
- **Mouse Wheel**: Smooth zoom centered on cursor (`Shift + Drag` or Middle-Mouse to pan; `F` to Fit View)
- **Ctrl + Click NPC (Swarm Mode)**: Inspect any individual NPC's path, cost, and explored cells
- **Keyboard**: `Space` Play/Pause • `N` Step Tick • `R` Reset NPC • `1` Grass • `2` Water • `3` Stone • `S` Start • `G` Goal
