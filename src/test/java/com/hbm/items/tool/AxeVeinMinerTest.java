package com.hbm.items.tool;

import com.hbm.handler.ability.IToolAreaAbility;
import com.hbm.items.tool.ItemToolAbility.EnumToolType;
import net.minecraft.block.Block;
import net.minecraft.block.BlockNewLeaf;
import net.minecraft.block.BlockOldLeaf;
import net.minecraft.block.BlockOldLog;
import net.minecraft.block.BlockStone;
import net.minecraft.item.Item.ToolMaterial;
import net.minecraft.item.ItemStack;
import org.junit.Test;

import static org.junit.Assert.*;

public class AxeVeinMinerTest {
	private final BlockOldLeaf leaves = new BlockOldLeaf();
	private final BlockNewLeaf leaves2 = new BlockNewLeaf();
	private final BlockOldLog log = new BlockOldLog();

	private ItemToolAbility tool(EnumToolType type) {
		// Forge's fallback dig speed requires a running game with registered blocks.
		return new ItemToolAbility(1, 0, ToolMaterial.IRON, type) {
			@Override
			public float getDigSpeed(ItemStack stack, Block block, int meta) {
				return 1F;
			}
		}.addAbility(IToolAreaAbility.RECURSION, 0);
	}

	private ItemStack enableVeinMiner(ItemToolAbility tool) {
		ItemStack stack = new ItemStack(tool);
		ItemToolAbility.Configuration config = tool.getConfiguration(stack);
		config.getActivePreset().areaAbility = IToolAreaAbility.RECURSION;
		tool.setConfiguration(stack, config);
		return stack;
	}

	@Test
	public void onlyAxesWithVeinMinerActiveGainLeafHarvesting() {
		ItemToolAbility axe = tool(EnumToolType.AXE);
		assertFalse(axe.canHarvestBlock(leaves, new ItemStack(axe)));
		ItemStack active = enableVeinMiner(axe);
		assertTrue(axe.canHarvestBlock(leaves, active));
		assertTrue(axe.canHarvestBlock(leaves2, active));
		assertFalse(axe.canHarvestBlock(new BlockStone(), active));
		ItemToolAbility pick = tool(EnumToolType.PICKAXE);
		assertFalse(pick.canHarvestBlock(leaves, enableVeinMiner(pick)));
	}

	@Test
	public void onlyLeafDecayMayDiffer() {
		ItemToolAbility axe = tool(EnumToolType.AXE);
		assertTrue(axe.matchesVeinMetadata(leaves, 8, 0));
		assertTrue(axe.matchesVeinMetadata(leaves2, 1, 9));
		assertFalse(axe.matchesVeinMetadata(leaves, 9, 0));
		assertFalse(axe.matchesVeinMetadata(leaves, 4, 0));
		assertFalse(axe.matchesVeinMetadata(log, 8, 0));
		assertFalse(tool(EnumToolType.PICKAXE).matchesVeinMetadata(leaves, 8, 0));
	}
}
