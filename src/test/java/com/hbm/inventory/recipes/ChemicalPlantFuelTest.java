package com.hbm.inventory.recipes;

import com.hbm.inventory.FluidStack;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.inventory.recipes.ChemicalPlantRecipes.FuelRefill;
import com.hbm.inventory.recipes.loader.GenericRecipe;
import com.hbm.module.machine.ModuleMachineChemplant;
import com.hbm.tileentity.machine.TileEntityMachineChemicalPlant;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import org.junit.Test;

import static org.junit.Assert.*;

public class ChemicalPlantFuelTest {
	private final Item can = new Item() {{ setMaxDamage(600); setMaxStackSize(1); }};
	private final FuelRefill refill = new FuelRefill(can, 1000);

	@Test
	public void matchesUsedCansOnlyAndRoundsDieselUp() {
		assertFalse(refill.inputItem[0].matchesRecipe(new ItemStack(can), true));
		assertFalse(refill.inputItem[0].matchesRecipe(new ItemStack(can, 1, 601), false));
		assertFalse(refill.inputItem[0].matchesRecipe(new ItemStack(new Item(), 1, 300), false));
		for(int damage = 1; damage <= 600; damage++) {
			ItemStack used = new ItemStack(can, 1, damage);
			assertTrue(refill.inputItem[0].matchesRecipe(used, true));
			assertEquals((int) Math.ceil(1000.0 * damage / 600), refill.dieselRequired(used));
		}
		assertEquals(600, refill.inputItem[0].extractForNEI().get(0).getItemDamage());
	}

	@Test
	public void plantChargesOnlyMissingFuelAndKeepsTheCan() {
		checkRefill(300, 500);
		checkRefill(600, 1000);
	}

	private void checkRefill(int damage, int cost) {
		TileEntityMachineChemicalPlant plant = new TileEntityMachineChemicalPlant();
		ModuleMachineChemplant module = plant.chemplantModule;
		plant.power = 4000;
		ItemStack used = new ItemStack(can, 1, damage).setStackDisplayName("Crew");
		module.slots[4] = used;
		module.setupTanks(refill);
		plant.inputTanks[0].setFill(cost - 1);
		assertFalse(module.canProcess(refill, 1, 1));
		plant.inputTanks[0].setFill(cost + 7);
		module.slots[7] = new ItemStack(can);
		assertFalse(module.canProcess(refill, 1, 1));
		module.slots[7] = null;
		for(int tick = 0; tick < 40; tick++) {
			assertTrue(module.canProcess(refill, 1, 1));
			module.process(refill, 1, 1);
		}
		assertNull(module.slots[4]);
		assertSame(used, module.slots[7]);
		assertEquals(0, used.getItemDamage());
		assertEquals("Crew", used.getDisplayName());
		assertEquals(7, plant.inputTanks[0].getFill());
		assertEquals(0, plant.power);
	}

	@Test
	public void recognizesPackDieselRecipeForThisCanOnly() {
		ChemicalPlantRecipes recipes = new ChemicalPlantRecipes();
		GenericRecipe filling = new GenericRecipe("pack.fuel").setup(40, 100)
				.inputFluids(new FluidStack(Fluids.DIESEL, 8000)).outputItems(new ItemStack(can));
		recipes.recipeOrderedList.add(filling);
		assertNull(recipes.findDieselFilling(new Item()));
		assertSame(filling, recipes.findDieselFilling(can));
	}
}
