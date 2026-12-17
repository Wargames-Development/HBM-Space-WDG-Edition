package com.hbm.inventory.gui;

import java.util.Locale;
import java.util.List;

import com.hbm.lib.RefStrings;
import com.hbm.tileentity.machine.TileEntityVacuumAssembler;
import com.hbm.tileentity.machine.TileEntityVacuumAssembler.Environment;

import net.minecraft.client.resources.I18n;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.ResourceLocation;

public class GUIVacuumAssembler extends GUIMachineAssemblyMachine {

	private static final ResourceLocation TEXTURE = new ResourceLocation(RefStrings.MODID, "textures/gui/processing/gui_vacuum_assembler.png");
	private final TileEntityVacuumAssembler machine;

	public GUIVacuumAssembler(InventoryPlayer player, TileEntityVacuumAssembler machine) {
		super(player, machine);
		this.machine = machine;
	}

	@Override public ResourceLocation getTexture() { return TEXTURE; }

	@Override protected void drawMachineIndicators() {
		int width = (int) (machine.vacuumModule.progress * 33);
		if(width > 0) drawTexturedModalRect(guiLeft + 63, guiTop + 28, 176, 96, width, 14);
		if(machine.power > 0) drawTexturedModalRect(guiLeft + 156, guiTop + 4, 212, 96, 9, 12);
		Environment state = machine.environment;
		if(state != Environment.WAIT) {
			int lamp = state == Environment.READY ? 176 : state == Environment.AIR ? 192 : 208;
			drawTexturedModalRect(guiLeft + 114, guiTop + 67, lamp, 112, 15, 2);
		}
	}

	@Override protected void drawGuiContainerForegroundLayer(int mouseX, int mouseY) {
		super.drawGuiContainerForegroundLayer(mouseX, mouseY);
		Environment state = machine.environment;
		String label = state == Environment.READY ? "OK" : state == Environment.AIR ? "AIR" : state == Environment.ORBIT ? "ORB" : "-";
		int color = state == Environment.READY ? 0x99dd61 : state == Environment.AIR ? 0xffb438 : state == Environment.ORBIT ? 0xf14e38 : 0xaaaaaa;
		fontRendererObj.drawString(label, 122 - fontRendererObj.getStringWidth(label) / 2, 74, color);
		for(int i = 0; i < 12; i++) {
			if((machine.vacuumModule.retainedMask & (1 << i)) == 0) continue;
			int x = 8 + i % 3 * 18, y = 18 + i / 3 * 18;
			drawRect(x, y + 15, x + 16, y + 16, 0xff94dec9);
		}
	}

	@Override public void drawScreen(int x, int y, float partial) {
		super.drawScreen(x, y, partial);
		drawCustomInfoStat(x, y, guiLeft + 63, guiTop + 58, 71, 30, x, y,
				I18n.format("gui.vacuumAssembler." + machine.environment.name().toLowerCase(Locale.ROOT)));
	}

	@Override protected void renderToolTip(ItemStack stack, int x, int y) {
		for(int i = 0; i < 12; i++) {
			if((machine.vacuumModule.retainedMask & (1 << i)) != 0 && stack == machine.slots[4 + i]) {
				List<String> lines = stack.getTooltip(mc.thePlayer, mc.gameSettings.advancedItemTooltips);
				lines.add(EnumChatFormatting.AQUA + I18n.format("gui.vacuumAssembler.retained"));
				drawHoveringText(lines, x, y, fontRendererObj);
				return;
			}
		}
		super.renderToolTip(stack, x, y);
	}
}
