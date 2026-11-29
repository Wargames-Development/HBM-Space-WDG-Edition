import com.hbm.entity.missile.EntityMissileBaseNT;
import com.hbm.entity.missile.EntityMissileTier3;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.entity.Entity;
import net.minecraft.init.Blocks;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;
import net.minecraft.world.WorldProvider;
import net.minecraft.world.chunk.IChunkProvider;
import sun.misc.Unsafe;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;

/** Exercises the real MOP traversal with an in-memory world and recording protection facade. */
public class MopFuseChecks {
    private static Unsafe unsafe;
    private static int checks;
    private static Block air, stone, unbreakable, water;

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
        checks++;
    }

    private static void field(Object instance, String name, Object value) throws Exception {
        Field field = EntityMissileBaseNT.class.getDeclaredField(name);
        field.setAccessible(true);
        field.set(instance, value);
    }

    private static double health(TestMissile missile) throws Exception {
        Field field = EntityMissileBaseNT.class.getDeclaredField("remainingBunkerHealth");
        field.setAccessible(true);
        return field.getDouble(missile);
    }

    private static class TestBlock extends Block {
        private final boolean empty;
        TestBlock(Material material, boolean empty) { super(material); this.empty = empty; }
        @Override public boolean isAir(net.minecraft.world.IBlockAccess world, int x, int y, int z) { return empty; }
        @Override public float getBlockHardness(World world, int x, int y, int z) { return this == unbreakable ? -1 : 1; }
        @Override public float getExplosionResistance(Entity entity, World world, int x, int y, int z,
                double sourceX, double sourceY, double sourceZ) { return 10; }
    }

    public static class TestWorld extends World {
        Map<String, Block> blocks;
        boolean missing;
        TestWorld() { super(null, "mop_test", (WorldProvider)null, null, null); }
        static String key(int x, int y, int z) { return x + "," + y + "," + z; }
        @Override public Block getBlock(int x, int y, int z) {
            Block block = blocks.get(key(x, y, z));
            return block == null ? (y < 300 ? stone : air) : block;
        }
        @Override public boolean blockExists(int x, int y, int z) { return !missing && y >= 0 && y < 512; }
        @Override public boolean setBlockToAir(int x, int y, int z) {
            blocks.put(key(x, y, z), air);
            return true;
        }
        @Override protected IChunkProvider createChunkProvider() { return null; }
        @Override protected int func_152379_p() { return 0; }
        @Override public Entity getEntityByID(int id) { return null; }
        void gap(int top, int height, Block block) {
            for (int i = 0; i < height; i++) blocks.put(key(0, top - i, 0), block);
        }
    }

    public static class TestMissile extends EntityMissileTier3.EntityMissileDrill {
        TestMissile() { super((World)null); }
        @Override protected void onImpact(MovingObjectPosition impact) { isDead = true; }
        @Override protected double motionMult() { return 1; }
        @Override public void setPosition(double x, double y, double z) { posX = x; posY = y; posZ = z; }
    }

    private static TestWorld world() throws Exception {
        TestWorld world = (TestWorld)unsafe.allocateInstance(TestWorld.class);
        world.blocks = new HashMap<>();
        api.hbm.wgc.Integrations.deniedX = Integer.MIN_VALUE;
        api.hbm.wgc.Integrations.protectedX = Integer.MIN_VALUE;
        return world;
    }

    private static TestMissile missile(TestWorld world, boolean enabled, int depth, int height) throws Exception {
        TestMissile missile = (TestMissile)unsafe.allocateInstance(TestMissile.class);
        missile.worldObj = world;
        missile.posX = missile.posZ = 0.5;
        missile.posY = 301;
        field(missile, "mopTunnelLayer", new ArrayList<>());
        field(missile, "firstBunkerImpactY", Double.NaN);
        field(missile, "lastMopDrillTick", Integer.MIN_VALUE);
        field(missile, "mopAirTopY", Integer.MIN_VALUE);
        missile.configureMopFuse(enabled, depth, height);
        return missile;
    }

    private static void step(TestMissile missile, double dx, double dy, double dz) {
        missile.motionX = dx;
        missile.motionY = dy;
        missile.motionZ = dz;
        missile.ticksExisted++;
        Vec3 start = Vec3.createVectorHelper(missile.posX, missile.posY, missile.posZ);
        missile.airburstCheck(start, start.addVector(dx, dy, dz));
        if (!missile.isDead) missile.setPosition(start.xCoord + dx, start.yCoord + dy, start.zCoord + dz);
    }

    public static void main(String[] arguments) throws Exception {
        Field field = Unsafe.class.getDeclaredField("theUnsafe");
        field.setAccessible(true);
        unsafe = (Unsafe)field.get(null);
        air = new TestBlock(Material.air, true);
        stone = new TestBlock(Material.rock, false);
        unbreakable = new TestBlock(Material.rock, false);
        water = new TestBlock(Material.water, false);

        TestWorld world = world();
        world.gap(289, 2, air);
        world.gap(259, 3, air);
        TestMissile missile = missile(world, true, 35, 3);
        step(missile, 0, -60, 0);
        check(missile.isDead && missile.posY < 260 && missile.posY > 259, "fast strike detonates inside first eligible room");
        check(world.getBlock(0, 256, 0) == stone, "machine floor survives traversal before detonation");
        check(health(missile) == 620, "only central solid blocks consume resistance");
        check(world.getBlock(1, 270, 1) == air, "completed penetration layers are 3x3");

        world = world();
        world.gap(279, 3, air);
        missile = missile(world, true, 22, 3);
        step(missile, 0, -40, 0);
        check(missile.isDead && Math.abs(missile.posY - 278) < 0.1, "threshold inside an existing room can trigger");

        world = world();
        world.gap(279, 5, water);
        missile = missile(world, true, 0, 3);
        step(missile, 0, -40, 0);
        check(!missile.isDead, "liquid is not a cavity");

        world = world();
        missile = missile(world, true, 0, 3);
        step(missile, 0, -10, 0);
        step(missile, 0, -10, 0);
        check(!missile.isDead && health(missile) == 810, "drilling never detects its own fresh tunnel across ticks, dead="
            + missile.isDead + ", health=" + health(missile) + ", y=" + missile.posY);

        world = world();
        missile = missile(world, true, 0, 1);
        step(missile, 0, -1.5, 0);
        step(missile, 0, -0.1, 0);
        check(!missile.isDead && health(missile) == 990, "one-block detector ignores its partially traversed drill cell");

        world = world();
        world.gap(289, 3, air);
        world.gap(259, 3, air);
        missile = missile(world, true, 35, 3);
        step(missile, 0, -60, 0);
        check(missile.isDead && missile.posY > 259 && missile.posY < 260, "qualifying rooms above search depth are ignored");

        world = world();
        missile = missile(world, false, 199, 3);
        missile.posY = 299.5;
        step(missile, 4, -2, 0);
        check(!missile.isDead && health(missile) == 930, "angled path pays for all seven central voxels before widening");
        check(world.getBlock(1, 299, 1) == air, "angled penetration clears the completed layer");

        world = world();
        world.gap(259, 3, air);
        missile = missile(world, true, 35, 4);
        step(missile, 0, -60, 0);
        check(!missile.isDead, "player-selected cavity size rejects shorter rooms");

        world = world();
        world.gap(259, 3, air);
        missile = missile(world, true, 35, 3);
        field(missile, "remainingBunkerHealth", 10D);
        field(missile, "firstBunkerImpactY", 300D);
        step(missile, 0, -60, 0);
        check(missile.isDead && missile.posY == 300, "resistance exhaustion wins before a deeper programmed cavity");

        world = world();
        world.gap(299, 40, air);
        missile = missile(world, true, 5, 3);
        step(missile, 0, -45, 0);
        check(!missile.isDead && health(missile) == 960, "follow-up first impact begins at bottom of old shaft");

        world = world();
        world.gap(259, 3, air);
        missile = missile(world, false, 35, 3);
        step(missile, 0, -120, 0);
        check(missile.isDead && missile.posY == 265 && health(missile) > 0,
            "disabled cavity search detonates at programmed depth before a deeper room");
        check(world.getBlock(0, 264, 0) == stone, "fixed-depth fuse does not drill below its depth plane");

        world = world();
        world.gap(279, 40, air);
        missile = missile(world, false, 35, 3);
        step(missile, 0, -60, 0);
        check(missile.isDead && missile.posY == 265 && health(missile) > 0,
            "fixed-depth fuse detonates inside air without waiting for a floor");

        world = world();
        missile = missile(world, false, 5, 3);
        missile.posY = 299.5;
        step(missile, 3, -10, 0);
        check(missile.isDead && missile.posY == 294.5 && missile.posX == 2,
            "angled fixed-depth fuse measures vertical descent and stops within a tick");

        world = world();
        missile = missile(world, false, 0, 3);
        step(missile, 0, -10, 0);
        check(missile.isDead && missile.posY == 300 && health(missile) == 1000
            && world.getBlock(0, 299, 0) == stone, "zero fixed depth detonates at first impact");

        world = world();
        missile = missile(world, false, 35, 3);
        field(missile, "firstBunkerImpactY", 300D);
        field(missile, "remainingBunkerHealth", 10D);
        step(missile, 0, -60, 0);
        check(missile.isDead && missile.posY == 300 && health(missile) == 0,
            "resistance exhaustion can detonate before fixed depth");

        world = world();
        missile = missile(world, false, 35, 3);
        step(missile, 0, -2, 0);
        NBTTagCompound fixedDepthSave = new NBTTagCompound();
        missile.writeEntityToNBT(fixedDepthSave);
        TestMissile fixedDepthRestored = missile(world, true, 0, 1);
        fixedDepthRestored.readEntityFromNBT(fixedDepthSave);
        step(fixedDepthRestored, 0, -60, 0);
        check(fixedDepthRestored.isDead && fixedDepthRestored.posY == 265,
            "fixed-depth mode and reference survive save/load");

        world = world();
        missile = missile(world, true, 35, 200);
        step(missile, 0, -2, 0);
        world.gap(298, 199, air);
        step(missile, 0, -210, 0);
        check(missile.isDead && missile.posY == 100 && health(missile) > 0, "200-block safety fuse crosses air pockets");

        world = world();
        api.hbm.wgc.Integrations.deniedX = -1;
        api.hbm.wgc.Integrations.protectedX = 1;
        world.blocks.put(TestWorld.key(0, 295, 1), unbreakable);
        missile = missile(world, false, 35, 3);
        step(missile, 0, -10, 0);
        check(world.getBlock(-1, 295, 0) == stone && world.getBlock(1, 295, 0) == stone, "side clearance respects permission and protected-block vetoes");
        check(world.getBlock(0, 295, 1) == unbreakable && world.getBlock(0, 295, -1) == air, "side clearance preserves unbreakable blocks");

        world = world();
        api.hbm.wgc.Integrations.deniedX = 0;
        missile = missile(world, true, 0, 3);
        step(missile, 0, -10, 0);
        check(missile.isDead && world.getBlock(0, 299, 0) == stone, "central protection stops penetration");

        world = world();
        world.missing = true;
        missile = missile(world, true, 0, 3);
        step(missile, 0, -10, 0);
        check(missile.isDead && world.blocks.isEmpty(), "missing chunks never become air cavities or get modified");

        world = world();
        missile = missile(world, true, 0, 3);
        world.isRemote = true;
        step(missile, 0, -10, 0);
        check(!missile.isDead && world.blocks.isEmpty(), "client cannot drill or run the fuse");

        world = world();
        missile = missile(world, true, 35, 3);
        step(missile, 0.1, -1.5, 0);
        NBTTagCompound saved = new NBTTagCompound();
        missile.writeEntityToNBT(saved);
        TestMissile restored = missile(world, false, 0, 1);
        restored.readEntityFromNBT(saved);
        check(health(restored) == health(missile), "remaining penetration budget survives save/load");
        check(saved.getCompoundTag("mopFuse").getTagList("tunnelLayer", 10).tagCount() > 0, "unfinished clearance layer is saved");
        world.gap(259, 3, air);
        step(restored, 0, -60, 0);
        check(restored.isDead && restored.posY > 259 && restored.posY < 260, "configured fuse and first-impact reference survive save/load");

        world = world();
        missile = missile(world, true, 0, 3);
        missile.configureMopFuse(false, 0, 3);
        NBTTagCompound legacy = new NBTTagCompound();
        legacy.setDouble("firstImpactY", 300);
        legacy.setDouble("remainingHealth", 3500);
        legacy.setInteger("version", 1);
        saved.removeTag("mopFuse");
        saved.setTag("bunkerDrill", legacy);
        restored = missile(world, false, 0, 1);
        field(restored, "mopDrilling", false);
        restored.readEntityFromNBT(saved);
        check(health(restored) == 1000, "legacy launch-pad save keeps its old drill pool scale");
        step(restored, 0, -120, 0);
        check(restored.isDead && restored.posY == 200, "launch-pad missile retains its existing 100-block safety fuse");
        System.out.println("PASS " + checks + " MOP fuse assertions");
    }
}
