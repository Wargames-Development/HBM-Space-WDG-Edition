package com.hbm.inventory.recipes;

import com.hbm.inventory.FluidStack;
import com.hbm.inventory.RecipesCommon.ComparableStack;
import com.hbm.inventory.RecipesCommon.OreDictStack;
import com.hbm.inventory.fluid.FluidType;
import com.hbm.inventory.fluid.tank.FluidTank;
import com.hbm.inventory.recipes.loader.GenericRecipe;
import com.hbm.inventory.recipes.loader.GenericRecipes.ChanceOutput;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import org.junit.Test;

import static org.junit.Assert.*;

public class ChemicalPlantFuelTest {
	private static final FluidType FUEL = new FluidType("TEST_FUEL", 0, 0, 0, 0, null);
	private static final FluidType OTHER = new FluidType("OTHER_FUEL", 0, 0, 0, 0, null);
	private final Item can = new Item() {{ setMaxDamage(600); setMaxStackSize(1); }};
	private final ChemicalPlantRecipes recipes = new ChemicalPlantRecipes();
	private final FluidTank tank = new FluidTank(FUEL, 16_000);

	private GenericRecipe filling(FluidType type, int cost) {
		return new GenericRecipe("pack.fuel." + type.getName()).setup(40, 100)
				.inputItems(new OreDictStack("wdgEmptyFuelContainer"))
				.inputFluids(new FluidStack(type, cost)).outputItems(new ItemStack(can));
	}

	@Test
	public void usesTheTankFluidAndRoundsOnlyTheMissingFractionUp() {
		// Start with the loaded recipes. Resolving ore entries requires a running Forge instance.
		recipes.recipeOrderedList.add(filling(FUEL, 2000));
		recipes.recipeOrderedList.add(filling(OTHER, 251));
		recipes.indexFuelCosts(can);
		for(int damage = 1; damage <= 600; damage++) {
			ItemStack used = new ItemStack(can, 1, damage).setStackDisplayName("Crew");
			tank.setTankType(FUEL);
			assertEquals((int) Math.ceil(2000.0 * damage / 600), recipes.fuelRefillCost(tank, used));
			tank.setTankType(OTHER);
			assertEquals((int) Math.ceil(251.0 * damage / 600), recipes.fuelRefillCost(tank, used));
			assertEquals(damage, used.getItemDamage());
		}
		assertEquals(2, recipes.recipeOrderedList.size());
		assertTrue(recipes.recipeOrderedList.get(0).inputItem[0] instanceof OreDictStack);
	}

	@Test
	public void configReloadReplacesPricesAndRemovesMissingFuels() {
		ItemStack half = new ItemStack(can, 1, 300);
		recipes.recipeOrderedList.add(filling(FUEL, 1000));
		recipes.indexFuelCosts(can);
		assertEquals(500, recipes.fuelRefillCost(tank, half));
		recipes.deleteRecipes();
		assertEquals(0, recipes.fuelRefillCost(tank, half));
		recipes.recipeOrderedList.add(filling(FUEL, 731));
		recipes.indexFuelCosts(can);
		assertEquals(366, recipes.fuelRefillCost(tank, half));
		recipes.deleteRecipes();
		recipes.recipeOrderedList.add(filling(OTHER, 200));
		recipes.indexFuelCosts(can);
		assertEquals(0, recipes.fuelRefillCost(tank, half));
		tank.setTankType(OTHER);
		assertEquals(100, recipes.fuelRefillCost(tank, half));
		recipes.indexFuelCosts(null);
		assertEquals(0, recipes.fuelRefillCost(tank, half));
	}

	@Test
	public void rejectsWrongFullStackedDamagedOrPressurizedInputs() {
		recipes.recipeOrderedList.add(filling(FUEL, 1000));
		recipes.indexFuelCosts(can);
		assertEquals(0, recipes.fuelRefillCost(tank, null));
		assertEquals(0, recipes.fuelRefillCost(tank, new ItemStack(can)));
		assertEquals(0, recipes.fuelRefillCost(tank, new ItemStack(can, 1, 601)));
		assertEquals(0, recipes.fuelRefillCost(tank, new ItemStack(new Item(), 1, 300)));
		assertEquals(0, recipes.fuelRefillCost(tank, new ItemStack(can, 2, 300)));
		assertEquals(0, recipes.fuelRefillCost(tank.withPressure(1), new ItemStack(can, 1, 300)));
	}

	@Test
	public void skipsUnrelatedOrAmbiguousRecipes() {
		recipes.recipeOrderedList.add(filling(FUEL, 1).outputItems(new ItemStack(new Item())));
		recipes.recipeOrderedList.add(filling(FUEL, 1).outputItems(new ItemStack(can, 1, 1)));
		recipes.recipeOrderedList.add(filling(FUEL, 0));
		recipes.recipeOrderedList.add(filling(FUEL, 1).outputItems(new ChanceOutput(new ItemStack(can), 0.5F)));
		recipes.recipeOrderedList.add(filling(FUEL, 1).inputItems(new ComparableStack(new Item()), new ComparableStack(new Item())));
		recipes.recipeOrderedList.add(filling(FUEL, 1).inputFluids(new FluidStack(FUEL, 1), new FluidStack(OTHER, 1)));
		recipes.recipeOrderedList.add(filling(FUEL, 1).inputItems(new ComparableStack(can, 1, 100)));
		recipes.indexFuelCosts(can);
		assertEquals(0, recipes.fuelRefillCost(tank, new ItemStack(can, 1, 600)));
	}
}
