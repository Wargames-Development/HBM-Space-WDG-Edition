import api.hbm.redstoneoverradio.IRORInteractive;
import api.hbm.wgc.Integrations;
import com.hbm.items.tool.ItemDesingator;
import com.hbm.tileentity.bomb.TileEntityCompactLauncher;
import com.hbm.tileentity.bomb.TileEntityLaunchPad;
import com.hbm.tileentity.bomb.TileEntityLaunchTable;
import com.hbm.tileentity.machine.TileEntityLaunchpadSoyuz;
import com.hbm.tileentity.machine.TileEntityLaunchpadSoyuz.SoyuzStatus;
import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import java.util.UUID;

/** Exercise actual radio handlers without spawning missiles or requiring a world. */
public class RadioLaunchChecks {
    private static int launches, checks;

    private static void check(boolean condition, String message) {
        if(!condition) throw new AssertionError(message);
        checks++;
    }

    static class Compact extends TileEntityCompactLauncher {
        @Override public boolean canLaunch() { return true; }
        @Override public void launchTo(int x, int z) { launches++; }
    }

    static class Table extends TileEntityLaunchTable {
        @Override public boolean canLaunch() { return true; }
        @Override public void launchTo(int x, int z) { launches++; }
    }

    static class Pad extends TileEntityLaunchPad {
        @Override public boolean canLaunch() { return true; }
        @Override public Entity instantiateMissile(int x, int z) { return new EntityItem(null); }
        @Override public void finalizeLaunch(Entity missile) { launches++; }
    }

    static class Soyuz extends TileEntityLaunchpadSoyuz {
        @Override public void markChanged() {}
        @Override public boolean hasAllFuel() { return true; }
    }

    private static void checkLauncher(IRORInteractive radio) {
        UUID party = UUID.randomUUID();
        IInventory inventory = (IInventory) radio;
        ItemStack designator = new ItemStack(new ItemDesingator());
        inventory.setInventorySlotContents(1, designator);
        String[] coords = {"-15", "199"};
        launches = Integrations.calls = 0;
        Integrations.allow = false;
        radio.runRORFunction("FUN:launch", coords);
        check(launches == 0 && Integrations.owner == null && Integrations.calls == 1, "blank designator");

        designator.stackTagCompound = new NBTTagCompound();
        designator.stackTagCompound.setLong("ownerMost", party.getMostSignificantBits());
        designator.stackTagCompound.setLong("ownerLeast", party.getLeastSignificantBits());
        radio.runRORFunction("FUN:launch", coords);
        check(launches == 0 && party.equals(Integrations.owner) && Integrations.x == -15 && Integrations.z == 199,
                "denied radio target checked against current party");
        Integrations.allow = true;
        radio.runRORFunction("FUN:launch", coords);
        check(launches == 1 && party.equals(Integrations.owner), "authorized launch");
        inventory.setInventorySlotContents(1, null);
        radio.runRORFunction("FUN:launch", coords);
        check(launches == 2 && Integrations.owner == null, "removed designator clears attribution");
    }

    public static void main(String[] args) throws Exception {
        checkLauncher(new Compact());
        checkLauncher(new Table());
        Pad pad = new Pad();
        checkLauncher(pad);
        Entity target = new EntityItem(null);
        target.posX = -3.2;
        target.posZ = 8.5;
        Integrations.allow = false;
        check(!pad.sendCommandEntity(target) && Integrations.x == -4 && Integrations.z == 8 && launches == 2,
                "entity target uses floored coordinates and honors denial");

        Soyuz padCargo = new Soyuz();
        padCargo.cargoMode = true;
        padCargo.loadedType = 1;
        padCargo.power = 100000;
        padCargo.soyuzStatus = SoyuzStatus.READY;
        padCargo.slots[1] = new ItemStack(new ItemDesingator());
        ItemStack payload = new ItemStack(net.minecraft.init.Items.apple);
        padCargo.slots[9] = payload;
        check(!padCargo.canLaunch(), "blank cargo designator cannot supply a destination");
        padCargo.slots[1] = padCargo.slots[9] = null;
        padCargo.runRORFunction("FUN:launch", new String[]{"12", "1"});
        padCargo.slots[9] = payload;
        check(!padCargo.canLaunch(), "failed cargo command clears its target");
        padCargo.runRORFunction("FUN:launch", new String[]{"-27", "9"});
        check(padCargo.soyuzStatus == SoyuzStatus.LAUNCHING && padCargo.canLaunch(), "radio cargo countdown");
        padCargo.runRORFunction("FUN:launch", new String[]{"22", "66"});
        java.lang.reflect.Field x = TileEntityLaunchpadSoyuz.class.getDeclaredField("targetX");
        x.setAccessible(true);
        check((Integer) x.get(padCargo) == -27, "second radio launch cannot redirect a countdown");
        System.out.println("PASS: " + checks + " radio launch assertions");
    }
}
