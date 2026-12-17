import java.io.File;
import java.io.FileReader;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.HashSet;
import java.util.Set;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.hbm.blocks.ModBlocks;
import com.hbm.blocks.BlockDummyable;
import com.hbm.config.GeneralConfig;
import com.hbm.dim.orbit.WorldProviderOrbit;
import com.hbm.handler.ThreeInts;
import com.hbm.handler.atmosphere.AtmosphereBlob;
import com.hbm.handler.atmosphere.ChunkAtmosphereManager;
import com.hbm.handler.atmosphere.IAtmosphereProvider;
import com.hbm.inventory.fluid.FluidType;
import net.minecraft.world.WorldServer;
import net.minecraft.init.Blocks;
import net.minecraft.inventory.ISidedInventory;
import net.minecraftforge.common.DimensionManager;
import com.hbm.blocks.machine.MachineVacuumAssembler;
import com.hbm.handler.MultiblockHandlerXR;
import com.hbm.inventory.FluidStack;
import com.hbm.inventory.RecipesCommon.ComparableStack;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.inventory.material.Mats;
import com.hbm.items.ModItems;
import com.hbm.items.machine.ItemCircuit.EnumCircuitType;
import com.hbm.inventory.recipes.AssemblyMachineRecipes;
import com.hbm.inventory.recipes.VacuumAssemblerRecipes;
import com.hbm.inventory.recipes.loader.GenericRecipe;
import com.hbm.inventory.recipes.loader.GenericRecipes.ChanceOutput;
import com.hbm.main.MainRegistry;
import com.hbm.module.machine.ModuleVacuumAssembler;
import com.hbm.tileentity.machine.TileEntityVacuumAssembler;
import com.hbm.tileentity.machine.TileEntityMachineAssemblyMachine;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLServerStartedEvent;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.server.MinecraftServer;
import net.minecraftforge.common.util.ForgeDirection;

@Mod(modid="vacuumchecks", name="Vacuum Assembler tests", version="1", dependencies="required-after:hbm")
public class VacuumAssemblerChecks {
	private int checks;
	private void check(boolean ok, String label) {
		if(!ok) throw new AssertionError(label);
		checks++;
	}

	@Mod.EventHandler public void started(FMLServerStartedEvent event) {
		try {
			checkConfiguration();
			checkPorts();
			checkBatches();
			checkWorld();
			Files.write(Paths.get("passed"), ("PASS " + checks + " Vacuum Assembler assertions").getBytes("UTF-8"));
		} catch(Throwable e) {
			e.printStackTrace();
		} finally {
			MinecraftServer.getServer().initiateShutdown();
		}
	}

	private void checkConfiguration() throws Exception {
		File config = new File(MainRegistry.configDir, "hbmRecipes");
		AssemblyMachineRecipes standard = AssemblyMachineRecipes.INSTANCE;
		GenericRecipe construction = standard.recipeNameMap.get("ass.vacuumassembler");
		check(construction != null && construction.inputItem.length == 5, "default construction recipe");
		check(VacuumAssemblerRecipes.INSTANCE.recipeOrderedList.isEmpty(), "empty by default");
		JsonParser parser = new JsonParser();
		try(FileReader in = new FileReader(new File(config, "_hbmVacuumAssembler.json"))) {
			check(parser.parse(in).getAsJsonObject().getAsJsonArray("recipes").size() == 0, "empty template");
		}
		JsonObject entry = null;
		try(FileReader in = new FileReader(new File(config, "_hbmAssemblyMachine.json"))) {
			for(JsonElement node : parser.parse(in).getAsJsonObject().getAsJsonArray("recipes")) {
				if(node.getAsJsonObject().get("name").getAsString().equals("ass.vacuumassembler")) entry = node.getAsJsonObject();
			}
		}
		System.out.println("Vacuum construction " + entry);
		try(FileReader in = new FileReader("construction.json")) {
			check(entry != null && entry.equals(parser.parse(in)), "documented recipe matches generated default");
		}
		check(construction.outputItem[0].getSingle().getItem() == Item.getItemFromBlock(ModBlocks.machine_vacuum_assembler), "registered output");
		TileEntityMachineAssemblyMachine builder = new TileEntityMachineAssemblyMachine();
		builder.assemblerModule.setRecipe("ass.vacuumassembler", false);
		ItemStack[] inputs = {
			new ItemStack(ModItems.plate_welded, 8, Mats.MAT_STEEL.id),
			new ItemStack(ModItems.plate_stainless, 6),
			new ItemStack(ModItems.motor_desh, 2),
			new ItemStack(ModItems.circuit, 4, EnumCircuitType.ADVANCED.ordinal()),
			new ItemStack(ModItems.wire_fine, 8, Mats.MAT_COPPER.id)
		};
		for(int i = 0; i < inputs.length; i++) {
			check(builder.isItemValidForSlot(4 + i, inputs[i]), "expected ingredient in slot " + i);
			builder.slots[4 + i] = inputs[i];
		}
		builder.power = construction.power * construction.duration;
		for(ItemStack input : inputs) {
			input.stackSize--;
			check(!builder.assemblerModule.canProcess(construction, 1, 1), "short stack must block construction");
			input.stackSize++;
		}
		for(int tick = 0; tick <= construction.duration; tick++) builder.assemblerModule.update(1, 1, true, null);
		for(int i = 0; i < inputs.length; i++) check(builder.slots[4 + i] == null, "exact ingredient count consumed");
		check(builder.slots[16] != null && builder.slots[16].stackSize == 1 &&
				builder.slots[16].getItem() == Item.getItemFromBlock(ModBlocks.machine_vacuum_assembler), "standard assembler crafts one machine");

		AssemblyMachineRecipes edited = new AssemblyMachineRecipes();
		entry.add("inputItem", parser.parse("[]"));
		edited.readRecipe(entry);
		check(!edited.recipeNameMap.containsKey("ass.vacuumassembler"), "legacy blank entry cannot craft");
		entry.add("inputItem", parser.parse("[[\"item\",\"minecraft:stick\",2]]"));
		edited.readRecipe(entry);
		check(edited.recipeNameMap.get("ass.vacuumassembler").inputItem[0].matchesRecipe(new ItemStack(Items.stick, 2), false), "editable cost");
		VacuumAssemblerRecipes.INSTANCE.readRecipeFile(new File("example.json"));
		GenericRecipe example = VacuumAssemblerRecipes.INSTANCE.recipeNameMap.get("vacuum.example");
		check(example != null && example.inputFluid[0].type == Fluids.WATER && example.outputFluid[0].type == Fluids.STEAM &&
				example.outputItem[0].getSingle().getItem() == Item.getItemFromBlock(Blocks.iron_bars), "documented JSON example");
	}

	private void checkPorts() {
		MachineVacuumAssembler block = (MachineVacuumAssembler) ModBlocks.machine_vacuum_assembler;
		for(ForgeDirection d : ForgeDirection.VALID_DIRECTIONS) {
			if(d.offsetY != 0) continue;
			int[] dim = MultiblockHandlerXR.rotate(block.getDimensions(), d);
			int[][] ports = block.getAllPorts(d);
			Set<String> faces = new HashSet<>(), positions = new HashSet<>();
			for(int[] p : ports) {
				ForgeDirection face = ForgeDirection.getOrientation(p[3]);
				int x = p[0], z = p[2];
				check(x >= -dim[4] && x <= dim[5] && z >= -dim[2] && z <= dim[3] && p[1] == 0, "base port");
				positions.add(x + "," + z);
				faces.add(x + "," + z + "," + face);
				x += face.offsetX;
				z += face.offsetZ;
				check(x < -dim[4] || x > dim[5] || z < -dim[2] || z > dim[3], "external face");
			}
			check(positions.size() == 6 && faces.size() == 10, "universal perimeter");
			check(block.getNetworkPorts(1, 12, 3, d).length == 6, "network positions");
		}
	}

	private void checkWorld() {
		WorldServer orbit = null;
		for(WorldServer world : DimensionManager.getWorlds()) if(world.provider instanceof WorldProviderOrbit) orbit = world;
		check(orbit != null, "orbit dimension loaded");
		final WorldServer station = orbit;
		MachineVacuumAssembler block = (MachineVacuumAssembler) ModBlocks.machine_vacuum_assembler;
		ForgeDirection dir = ForgeDirection.SOUTH;
		for(WorldServer world : new WorldServer[] {DimensionManager.getWorld(0), station}) {
			world.setBlock(8, 160, 8, block, BlockDummyable.offset + dir.ordinal(), 3);
			block.fillSpace(world, 8, 160, 8, dir, 0);
			TileEntityVacuumAssembler machine = (TileEntityVacuumAssembler) world.getTileEntity(8, 160, 8);
			for(int[] p : block.getAllPorts(dir)) {
				ISidedInventory port = (ISidedInventory) world.getTileEntity(8 + p[0], 160, 8 + p[2]);
				check(port.getAccessibleSlotsFromSide(p[3]).length == 14, "shared inventory access");
			}
			machine.vacuumModule.setRecipe("test.mixed", false);
			machine.slots[4] = new ItemStack(Items.stick);
			machine.slots[5] = new ItemStack(Items.iron_ingot, 2);
			machine.vacuumModule.setupTanks(machine.vacuumModule.getRecipe());
			machine.inputTank.setFill(250);
			machine.power = 100;
			machine.updateEntity();
			if(world != station) {
				check(!machine.didProcess && machine.power == 100, "planet interlock");
				continue;
			}
			check(machine.didProcess && machine.power == 90, "orbital vacuum enabled");
			for(int x = 5; x <= 11; x++) for(int y = 159; y <= 163; y++) for(int z = 5; z <= 10; z++)
				if(x == 5 || x == 11 || y == 159 || y == 163 || z == 5 || z == 10) world.setBlock(x, y, z, Blocks.stone);
			IAtmosphereProvider air = new IAtmosphereProvider() {
				public WorldServer getWorld() { return station; }
				public int getMaxBlobRadius() { return 10; }
				public ThreeInts getRootPosition() { return new ThreeInts(8, 161, 9); }
				public FluidType getFluidType() { return Fluids.OXYGEN; }
				public double getFluidPressure() { return 0.0005; }
				public void consume(int amount) { }
				public void produce(int amount) { }
				public void onBlobCreated(AtmosphereBlob blob) { }
			};
			boolean threaded = GeneralConfig.enableThreadedAtmospheres;
			try {
				GeneralConfig.enableThreadedAtmospheres = false;
				ChunkAtmosphereManager.proxy.registerAtmosphere(air);
				machine.updateEntity();
				check(!machine.didProcess && machine.environment == TileEntityVacuumAssembler.Environment.AIR &&
						machine.power == 90 && machine.vacuumModule.progress == .5, "trace atmosphere pauses assembly");
			} finally {
				ChunkAtmosphereManager.proxy.unregisterAtmosphere(air);
				GeneralConfig.enableThreadedAtmospheres = threaded;
			}
			machine.updateEntity();
			check(machine.didProcess && machine.power == 80 && machine.slots[16] != null, "resume in vacuum");
		}
	}

	private void checkBatches() {
		VacuumAssemblerRecipes recipes = VacuumAssemblerRecipes.INSTANCE;
		TileEntityVacuumAssembler tile = new TileEntityVacuumAssembler();
		ModuleVacuumAssembler module = tile.vacuumModule;
		tile.power = 100;
		GenericRecipe mixed = new GenericRecipe("test.mixed").setup(2, 10)
				.inputItems(new ComparableStack(Items.stick, 1), new ComparableStack(Items.iron_ingot, 2))
				.inputFluids(new FluidStack(Fluids.WATER, 250))
				.outputItems(new ItemStack(Items.stick), new ItemStack(Items.apple), new ItemStack(Items.coal))
				.outputFluids(new FluidStack(Fluids.STEAM, 500));
		recipes.register(mixed);
		module.setRecipe("test.mixed", false);
		module.setupTanks(mixed);
		tile.inputTank.setFill(250);
		ItemStack tool = tile.slots[4] = new ItemStack(Items.stick);
		tile.slots[5] = new ItemStack(Items.iron_ingot, 2);
		module.update(1, 1, true, null);
		check(module.progress == .5 && tile.power == 90, "progress");
		module.update(1, 1, false, null);
		check(!module.didProcess && module.progress == .5 && tile.power == 90, "vacuum pause");
		NBTTagCompound saved = new NBTTagCompound();
		tile.writeToNBT(saved);
		TileEntityVacuumAssembler copy = new TileEntityVacuumAssembler();
		copy.readFromNBT(saved);
		check(copy.vacuumModule.getRecipe() == mixed && copy.vacuumModule.progress == .5 && copy.inputTank.getFill() == 250, "save and load");
		tile.slots[17] = new ItemStack(Items.apple);
		module.update(1, 1, true, null);
		check(module.progress == .5 && tile.inputTank.getFill() == 250 && tile.slots[5].stackSize == 2 && tile.power == 90, "blocked second product");
		tile.slots[17] = null;
		tile.outputTank.setFill(tile.outputTank.getMaxFill());
		module.update(1, 1, true, null);
		check(module.progress == .5 && tile.power == 90, "full return tank");
		tile.outputTank.setFill(0);
		module.update(1, 1, true, null);
		check(tile.slots[4] == tool && tool.stackSize == 1 && tile.slots[5] == null, "one-for-one tool retained");
		check(tile.inputTank.getFill() == 0 && tile.outputTank.getFill() == 500, "fluid transaction");
		check(tile.slots[16].getItem() == Items.apple && tile.slots[17].getItem() == Items.coal && module.displayIndex == 1, "two net products");
		recipes.register(new GenericRecipe("test.return").setup(1, 1).inputItems(new ComparableStack(Items.stick, 1)).outputItems(new ItemStack(Items.stick)));
		module.setRecipe("test.return", false);
		tile.slots[16].stackSize = tile.slots[17].stackSize = 64;
		module.update(1, 1, true, null);
		check(module.didProcess && tile.slots[4] == tool && tool.stackSize == 1, "tool requires no output space");
		tool.setTagCompound(new NBTTagCompound());
		tool.stackTagCompound.setString("test", "different");
		module.update(1, 1, true, null);
		check(!module.didProcess, "different NBT requires output space");
		tool.setTagCompound(null);
		recipes.register(new GenericRecipe("test.random").setup(1, 1).inputItems(new ComparableStack(Items.stick, 1))
				.outputItems(new ChanceOutput(new ItemStack(Items.stick), .5F)));
		module.setRecipe("test.random", false);
		module.update(1, 1, true, null);
		check(!module.didProcess, "chance return requires output space");
		recipes.register(new GenericRecipe("test.fluid").setup(1, 1).inputFluids(new FluidStack(Fluids.WATER, 100))
				.outputFluids(new FluidStack(Fluids.STEAM, 200)));
		module.setRecipe("test.fluid", false);
		module.setupTanks(module.getRecipe());
		tile.inputTank.setFill(100);
		module.update(1, 1, true, null);
		check(module.didProcess && tile.outputTank.getFill() == 200, "fluid only");
		recipes.register(new GenericRecipe("test.partial").setup(1, 1)
				.inputItems(new ComparableStack(Items.stick, 2), new ComparableStack(Items.stick, 2))
				.outputItems(new ItemStack(Items.stick, 3)));
		module.setRecipe("test.partial", false);
		tile.slots[4] = new ItemStack(Items.stick, 2);
		tile.slots[5] = new ItemStack(Items.stick, 2);
		tile.power = 0;
		module.update(1, 1, true, null);
		check(!module.didProcess && tile.slots[5].stackSize == 2, "insufficient power");
		tile.power = 100;
		module.update(1, 1, true, null);
		check(module.didProcess && tile.slots[4].stackSize == 2 && tile.slots[5].stackSize == 1, "partial returns allocated once");
		recipes.register(new GenericRecipe("test.excess").setup(1, 1)
				.inputItems(new ComparableStack(Items.stick, 1)).outputItems(new ItemStack(Items.stick, 3)));
		module.setRecipe("test.excess", false);
		tile.slots[16] = new ItemStack(Items.stick, 62);
		module.update(1, 1, true, null);
		check(tile.slots[4].stackSize == 2 && tile.slots[16].stackSize == 64, "only excess enters output");
	}
}
