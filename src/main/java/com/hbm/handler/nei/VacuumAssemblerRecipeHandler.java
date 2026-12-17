package com.hbm.handler.nei;

import com.hbm.blocks.ModBlocks;
import com.hbm.inventory.recipes.VacuumAssemblerRecipes;

public class VacuumAssemblerRecipeHandler extends AssemblyMachineRecipeHandler {
	public VacuumAssemblerRecipeHandler() {
		super(ModBlocks.machine_vacuum_assembler.getLocalizedName(), VacuumAssemblerRecipes.INSTANCE, ModBlocks.machine_vacuum_assembler);
	}

	@Override public String getRecipeID() { return "ntmVacuumAssembler"; }
}
