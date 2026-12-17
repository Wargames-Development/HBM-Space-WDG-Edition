# Vacuum Assembler

The Vacuum Assembler occupies a 3 × 2 base with three blocks of clearance. It requires orbit and zero local pressure at the bed. A pressurised station and an airless planet both stop assembly. Interrupted batches keep their progress. Each connection accepts HE and supports item and fluid input and output.

## Building the machine

The normal Assembly Machine builds one Vacuum Assembler from 8 welded steel plates, 6 stainless steel plates, 2 Desh motors, 4 military grade circuit boards and 8 copper wires. This recipe is enabled by default.

If your pack has `config/hbmRecipes/hbmAssemblyMachine.json`, add the object below to its `recipes` array or replace the existing `ass.vacuumassembler` entry. Keep the other recipes and restart the server or single-player game. An older entry with an empty ingredient list stays inactive. To customise the defaults for the first time, copy the full generated `_hbmAssemblyMachine.json` template to `hbmAssemblyMachine.json` before editing.

```json
{
  "name": "ass.vacuumassembler",
  "inputItem": [
    ["dict", "plateSextupleSteel", 8],
    ["dict", "plateStainlessSteel", 6],
    ["item", "hbm:item.motor_desh", 2],
    ["item", "hbm:item.circuit", 4, 10],
    ["dict", "wireFineCopper", 8]
  ],
  "outputItem": [["single", ["hbm:tile.machine_vacuum_assembler"]]],
  "duration": 1200,
  "power": 100
}
```

Duration is in ticks and power is in HE per tick. Both are editable. The starting values match the Precision Assembly Machine construction recipe. For an item requirement use `["item", "namespace:registry_name", count, metadata]`. For an ore dictionary requirement use `["dict", "oreKey", count]`.

## Recipes that run in the Vacuum Assembler

The separate `config/hbmRecipes/_hbmVacuumAssembler.json` template starts empty. Copy it to `hbmVacuumAssembler.json` in the same directory to define recipes. As with other NTM recipes, files beginning with an underscore are generated templates and may be overwritten.

The machine accepts up to twelve item requirements, one input fluid, one output fluid and two net item products. Omit unused arrays. The four item output entries available in the file allow extra declarations for returned tools. A guaranteed return matching an actual ingredient by item, metadata and NBT stays in its slot. Only the difference is consumed or produced. Chance results need space in the output slots. Fluids are measured in mB.

This example illustrates the format only. A stick stays in the grid while the iron and water are consumed.

```json
{
  "recipes": [
    {
      "name": "vacuum.example",
      "inputItem": [["item", "minecraft:iron_ingot", 2], ["item", "minecraft:stick"]],
      "inputFluid": [["WATER", 250]],
      "outputItem": [["single", ["minecraft:iron_bars"]], ["single", ["minecraft:stick"]]],
      "outputFluid": [["STEAM", 500]],
      "duration": 80,
      "power": 100
    }
  ]
}
```

## Verification

With Java 8 and the ForgeGradle development dependencies cached, run `python3 tools/test-vacuum-assembler.py`. It creates a disposable local server and tests construction, inventory, recipe processing, persistence, orientation and the orbital atmosphere check.
