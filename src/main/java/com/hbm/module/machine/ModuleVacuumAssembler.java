package com.hbm.module.machine;

import java.util.Arrays;

import com.hbm.inventory.recipes.VacuumAssemblerRecipes;
import com.hbm.inventory.recipes.loader.GenericRecipe;
import com.hbm.inventory.recipes.loader.GenericRecipes.ChanceOutput;
import com.hbm.inventory.recipes.loader.GenericRecipes.IOutput;
import com.hbm.items.machine.ItemBlueprints;

import api.hbm.energymk2.IEnergyHandlerMK2;
import net.minecraft.item.ItemStack;

public class ModuleVacuumAssembler extends ModuleMachineAssembler {

	// Recomputed from the actual stacks before each work tick. Nothing is removed until completion.
	private final int[] consume = new int[12];
	private final IOutput[] products = new IOutput[2];
	private final int[] returned = new int[2];
	public int retainedMask;
	public int displayIndex;

	public ModuleVacuumAssembler(IEnergyHandlerMK2 battery, ItemStack[] slots) {
		super(0, battery, slots);
		itemInput(4);
		outputSlots = new int[] {16, 17};
	}

	@Override public VacuumAssemblerRecipes getRecipeSet() { return VacuumAssemblerRecipes.INSTANCE; }

	@Override public void setRecipe(String name, boolean restricted) {
		if(!name.equals(recipe)) {
			progress = 0;
			displayIndex = 0;
			retainedMask = 0;
		}
		super.setRecipe(name, restricted);
	}

	public static boolean unlocked(GenericRecipe recipe, ItemStack blueprint) {
		return !recipe.isPooled() || recipe.isPartOfPool(ItemBlueprints.grabPool(blueprint));
	}

	@Override public void update(double speed, double power, boolean vacuum, ItemStack blueprint) {
		didProcess = false;
		markDirty = false;
		retainedMask = 0;
		GenericRecipe job = getRecipe();
		if(job == null || !unlocked(job, blueprint)) {
			if(!"null".equals(recipe)) {
				setRecipe("null", false);
				markDirty = true;
			}
			return;
		}
		setupTanks(job);
		boolean ready = canProcess(job, speed, power);
		if(!job.getInternalName().equals(recipe)) {
			// An automatic recipe switch must never inherit work on another product.
			progress = 0;
			markDirty = true;
		} else if(vacuum && ready) {
			process(job, speed, power);
			didProcess = true;
		}
	}

	private static boolean identical(ItemStack a, ItemStack b) {
		return a != null && b != null && a.isItemEqual(b) && ItemStack.areItemStackTagsEqual(a, b);
	}

	@Override protected boolean canFitOutput(GenericRecipe job) {
		if(job.outputFluid != null && outputTanks[0].getMaxFill() - outputTanks[0].getFill() < job.outputFluid[0].fill) return false;

		int inputs = job.inputItem == null ? 0 : job.inputItem.length;
		for(int i = 0; i < inputs; i++) consume[i] = job.inputItem[i].stacksize;
		Arrays.fill(products, null);
		retainedMask = 0;
		int index = 0;
		if(job.outputItem == null) return true;
		displayIndex = -1;
		for(int j = 0; j < job.outputItem.length; j++) {
			IOutput output = job.outputItem[j];
			ItemStack result = output instanceof ChanceOutput ? ((ChanceOutput) output).stack : output.getSingle();
			int matched = 0;
			if(output instanceof ChanceOutput && ((ChanceOutput) output).chance >= 1F) {
				for(int i = 0; i < inputs && matched < result.stackSize; i++) {
					if(consume[i] == 0 || !identical(slots[inputSlots[i]], result)) continue;
					int keep = Math.min(consume[i], result.stackSize - matched);
					consume[i] -= keep;
					matched += keep;
					retainedMask |= 1 << i;
				}
				if(matched == result.stackSize) continue;
			}
			if(index == 0) displayIndex = j;
			if(index == outputSlots.length) return false;
			ItemStack stored = slots[outputSlots[index]];
			if(stored != null && (!identical(stored, result) ||
					stored.stackSize + result.stackSize - matched > Math.min(64, stored.getMaxStackSize()))) return false;
			products[index] = output;
			returned[index++] = matched;
		}
		return true;
	}

	@Override protected void consumeInput(GenericRecipe job) {
		if(job.inputItem != null) for(int i = 0; i < job.inputItem.length; i++) {
			int slot = inputSlots[i];
			slots[slot].stackSize -= consume[i];
			if(slots[slot].stackSize == 0) slots[slot] = null;
		}
		if(job.inputFluid != null) inputTanks[0].setFill(inputTanks[0].getFill() - job.inputFluid[0].fill);
	}

	@Override protected void produceItem(GenericRecipe job) {
		for(int i = 0; i < products.length && products[i] != null; i++) {
			ItemStack stack = products[i].collapse();
			if(stack == null) continue;
			stack.stackSize -= returned[i];
			int slot = outputSlots[i];
			if(slots[slot] == null) slots[slot] = stack;
			else slots[slot].stackSize += stack.stackSize;
		}
		markDirty = true;
		if(job.outputFluid != null) outputTanks[0].setFill(outputTanks[0].getFill() + job.outputFluid[0].fill);
	}
}
