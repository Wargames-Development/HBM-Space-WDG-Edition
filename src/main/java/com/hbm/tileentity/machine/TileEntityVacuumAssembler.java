package com.hbm.tileentity.machine;

import com.hbm.blocks.BlockDummyable;
import com.hbm.blocks.ModBlocks;
import com.hbm.blocks.machine.MachineVacuumAssembler;
import com.hbm.dim.orbit.WorldProviderOrbit;
import com.hbm.dim.trait.CBT_Atmosphere;
import com.hbm.handler.atmosphere.ChunkAtmosphereHandler;
import com.hbm.handler.atmosphere.ChunkAtmosphereManager;
import com.hbm.inventory.gui.GUIVacuumAssembler;
import com.hbm.inventory.recipes.loader.GenericRecipe;
import com.hbm.items.ModItems;
import com.hbm.main.MainRegistry;
import com.hbm.main.NTMSounds;
import com.hbm.module.machine.ModuleVacuumAssembler;
import com.hbm.tileentity.TilePort.PortDef;

import api.hbm.energymk2.IBatteryItem;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.netty.buffer.ByteBuf;
import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

public class TileEntityVacuumAssembler extends TileEntityMachineAssemblyMachine {

	public enum Environment { WAIT, ORBIT, AIR, READY }
	public Environment environment = Environment.WAIT;
	public final ModuleVacuumAssembler vacuumModule;
	public int animationTick, previousTick, engagement, previousEngagement;

	public TileEntityVacuumAssembler() {
		super(18);
		vacuumModule = new ModuleVacuumAssembler(this, slots);
		assemblerModule = vacuumModule.fluidInput(inputTank).fluidOutput(outputTank);
	}

	@Override public String getName() { return "container.vacuumAssembler"; }
	@Override protected Block getMachineBlock() { return ModBlocks.machine_vacuum_assembler; }

	@Override public PortDef[] getPorts() {
		if(cachedPorts == null) {
			ForgeDirection dir = ForgeDirection.getOrientation(getBlockMetadata() - BlockDummyable.offset);
			cachedPorts = ((MachineVacuumAssembler) getMachineBlock()).getNetworkPorts(xCoord, yCoord, zCoord, dir);
		}
		return cachedPorts;
	}

	@Override protected boolean environmentReady() {
		environment = checkBed();
		return environment == Environment.READY;
	}

	private Environment checkBed() {
		if(!(worldObj.provider instanceof WorldProviderOrbit)) return Environment.ORBIT;
		ChunkAtmosphereHandler handler = ChunkAtmosphereManager.proxy;
		if(!handler.isWorldLoaded(worldObj)) return Environment.WAIT;
		CBT_Atmosphere air = handler.getAtmosphere(worldObj, xCoord, yCoord + 1, zCoord);
		return air == null || air.getPressure() == 0D ? Environment.READY : Environment.AIR;
	}

	@Override protected void onProcessingTick() {
		// Persist partial progress without notifying comparators on every tick.
		if(!vacuumModule.markDirty) markChanged();
	}

	@Override public boolean isItemValidForSlot(int slot, ItemStack stack) {
		if(stack == null) return false;
		if(slot == 0) return stack.getItem() instanceof IBatteryItem || stack.getItem() == ModItems.battery_creative;
		return super.isItemValidForSlot(slot, stack);
	}

	@Override public int[] getAccessibleSlotsFromSide(int side) {
		return new int[] {4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16, 17};
	}

	@Override public boolean canExtractItem(int slot, ItemStack stack, int side) {
		return slot == 16 || slot == 17;
	}

	@Override public void receiveControl(EntityPlayer player, NBTTagCompound data) {
		if(!hasPermission(player) || !data.hasKey("index") || data.getInteger("index") != 0 || !data.hasKey("selection")) return;
		String name = data.getString("selection");
		GenericRecipe recipe = vacuumModule.getRecipeSet().recipeNameMap.get(name);
		if(!"null".equals(name) && (recipe == null || !ModuleVacuumAssembler.unlocked(recipe, slots[1]))) return;
		vacuumModule.setRecipe(name, false);
		markChanged();
	}

	@Override public void serialize(ByteBuf buf) {
		super.serialize(buf);
		buf.writeByte(environment.ordinal());
		buf.writeShort(vacuumModule.retainedMask);
		buf.writeByte(vacuumModule.displayIndex);
	}

	@Override public void deserialize(ByteBuf buf) {
		super.deserialize(buf);
		environment = Environment.values()[buf.readUnsignedByte()];
		vacuumModule.retainedMask = buf.readUnsignedShort();
		vacuumModule.displayIndex = buf.readByte();
	}

	@Override protected void updateAnimation() {
		previousTick = animationTick;
		previousEngagement = engagement;
		engagement = Math.max(0, Math.min(8, engagement + (didProcess ? 1 : -1)));
		if(didProcess) {
			animationTick = (animationTick + 1) % 80;
			if(!muffled && (animationTick == 12 || animationTick == 26 || animationTick == 43 || animationTick == 59))
				MainRegistry.proxy.playSoundClient(xCoord, yCoord, zCoord, NTMSounds.ASSEMBLER_STRIKE, getVolume(0.35F), 1.15F);
		} else if(engagement == 0) {
			previousTick = animationTick = 0;
		}
	}

	@Override @SideOnly(Side.CLIENT)
	public Object provideGUI(int id, EntityPlayer player, World world, int x, int y, int z) {
		return new GUIVacuumAssembler(player.inventory, this);
	}
}
