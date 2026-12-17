package com.hbm.inventory.recipes;

import com.hbm.inventory.FluidStack;
import com.hbm.inventory.RecipesCommon.AStack;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.inventory.recipes.loader.GenericRecipe;
import com.hbm.inventory.recipes.loader.GenericRecipes;
import com.hbm.main.MainRegistry;

public class VacuumAssemblerRecipes extends GenericRecipes<GenericRecipe> {

	public static final VacuumAssemblerRecipes INSTANCE = new VacuumAssemblerRecipes();

	@Override public String getFileName() { return "hbmVacuumAssembler.json"; }
	@Override public String getComment() {
		return "Orbital vacuum only. Up to 12 item inputs, 2 net item products and one fluid each way. Guaranteed identical returns stay in the input grid.";
	}
	@Override public int inputItemLimit() { return 12; }
	@Override public int inputFluidLimit() { return 1; }
	// Allow extra declarations for returned tools. The machine checks the two net products against actual inputs.
	@Override public int outputItemLimit() { return 4; }
	@Override public int outputFluidLimit() { return 1; }
	@Override public GenericRecipe instantiateRecipe(String name) { return new GenericRecipe(name); }
	@Override public boolean allowEmptyRecipeList() { return true; }
	@Override public void registerDefaults() { }

	@Override public void register(GenericRecipe recipe) {
		if(recipe.inputItem != null && recipe.inputItem.length == 0) recipe.inputItem = null;
		if(recipe.outputItem != null && recipe.outputItem.length == 0) recipe.outputItem = null;
		if(recipe.inputFluid != null && recipe.inputFluid.length == 0) recipe.inputFluid = null;
		if(recipe.outputFluid != null && recipe.outputFluid.length == 0) recipe.outputFluid = null;
		if(!valid(recipe)) {
			MainRegistry.logger.error("Skipping invalid Vacuum Assembler recipe " + recipe.getInternalName());
			return;
		}
		super.register(recipe);
	}

	private boolean valid(GenericRecipe recipe) {
		if(recipe.getInternalName().isEmpty() || "null".equals(recipe.getInternalName()) ||
				recipe.duration <= 0 || recipe.power < 0 || recipe.power > Long.MAX_VALUE / 100) return false;
		if(recipe.inputItem == null && recipe.inputFluid == null) return false;
		if(recipe.outputItem == null && recipe.outputFluid == null) return false;
		if(recipe.inputItem != null) {
			if(recipe.inputItem.length > inputItemLimit()) return false;
			for(AStack input : recipe.inputItem) if(input == null || input.stacksize <= 0) return false;
		}
		if(recipe.outputItem != null) {
			if(recipe.outputItem.length > outputItemLimit()) return false;
			for(IOutput output : recipe.outputItem) {
				if(output instanceof ChanceOutput) {
					if(!validStack((ChanceOutput) output)) return false;
				} else if(output instanceof ChanceOutputMulti) {
					ChanceOutputMulti multi = (ChanceOutputMulti) output;
					if(multi.pool.isEmpty()) return false;
					for(ChanceOutput result : multi.pool) if(!validStack(result) || result.itemWeight <= 0) return false;
				} else return false;
			}
		}
		return validFluid(recipe.inputFluid) && validFluid(recipe.outputFluid);
	}

	private static boolean validStack(ChanceOutput result) {
		return result.stack != null && result.stack.getItem() != null && result.stack.stackSize > 0 &&
				result.stack.stackSize <= Math.min(64, result.stack.getMaxStackSize());
	}

	private static boolean validFluid(FluidStack[] stacks) {
		return stacks == null || (stacks.length == 1 && stacks[0] != null && stacks[0].type != null && stacks[0].type != Fluids.NONE &&
				stacks[0].fill > 0 && stacks[0].fill <= Integer.MAX_VALUE / 2);
	}
}
