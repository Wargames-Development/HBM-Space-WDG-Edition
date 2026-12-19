import api.hbm.wgc.Integrations;
import com.hbm.blocks.ModBlocks;
import com.hbm.explosion.vanillant.ExplosionVNT;
import com.hbm.config.ServerConfig;
import com.hbm.tileentity.bomb.TileEntityLandmine;
import com.mojang.authlib.GameProfile;
import com.wdg.wgcore.player.storage.PlayerData;
import com.wdg.wgcore.player.storage.PlayerSavedData;
import com.wdg.wgcore.territory.model.ZoneType;
import com.wdg.wgcore.territory.storage.TerritorySavedData;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLServerStartedEvent;
import mcheli.*;
import mcheli.aircraft.MCH_BoundingBox;
import mcheli.ship.MCH_EntityShip;
import mcheli.tank.MCH_EntityTank;
import mcheli.weapon.MCH_EntityBomb;
import mcheli.weapon.MCH_WeaponInfo;
import mcheli.weapon.MCH_WeaponInfoManager;
import net.minecraft.block.Block;
import net.minecraft.entity.passive.EntityChicken;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.event.world.ExplosionEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import java.nio.file.*;
import java.util.UUID;

@Mod(modid="minechecks", name="Mine Checks", version="1", dependencies="required-after:hbm;required-after:mcheli;required-after:wgcore")
public class MineChecks {
    private final UUID owner = UUID.randomUUID();
    private WorldServer world;
    private EntityPlayer shooter;
    private int checks;
    private static final int Y = 180;

    private void check(boolean ok, String msg) {
        if(!ok) throw new AssertionError(msg);
        checks++;
    }

    private TileEntityLandmine arm(Block block, int x, int z) {
        world.setBlock(x, Y - 1, z, Blocks.bedrock);
        world.setBlock(x, Y, z, block);
        world.setBlock(x, Y + 1, z, block == ModBlocks.mine_naval ? Blocks.water : Blocks.air);
        TileEntityLandmine mine = (TileEntityLandmine) world.getTileEntity(x, Y, z);
        mine.setOwner(owner);
        mine.updateEntity();
        check(mine.isArmed(), "arming " + block.getUnlocalizedName());
        return mine;
    }

    private MCH_EntityTank tank(double x, double z, float yaw) {
        return tank(x, z, yaw, "m1150");
    }

    private MCH_EntityTank tank(double x, double z, float yaw, String name) {
        MCH_EntityTank tank = new MCH_EntityTank(world);
        tank.setTypeName(name);
        tank.changeType(name);
        check(tank.getAcInfo() != null && tank.extraBoundingBox.length >= 5, "actual " + name + " component definitions");
        tank.setLocationAndAngles(x, Y, z, yaw, 0F);
        tank.updateExtraBoundingBox();
        tank.updateExtraBoundingBox();
        world.getChunkFromBlockCoords((int)x, (int)z);
        check(world.spawnEntityInWorld(tank), "tank spawn");
        return tank;
    }

    private void hit(int x, int z, int part, float yaw, int expected) {
        TileEntityLandmine mine = arm(ModBlocks.mine_he, x, z);
        MCH_EntityTank tank = tank(x + .5, z + .5, yaw);
        MCH_BoundingBox box = tank.extraBoundingBox[part];
        tank.setPosition(x + .5 - box.rotatedOffset.xCoord, Y + .35, z + .5 - box.rotatedOffset.zCoord);
        tank.updateExtraBoundingBox();
        tank.updateExtraBoundingBox();
        world.updateEntityWithOptionalForce(tank, false);
        if(expected == 0) tank.riddenByEntity = shooter;
        int hp = tank.getHP();
        mine.updateEntity();
        check(world.isAirBlock(x, Y, z), "consumed on " + box.name);
        int lost = hp - tank.getHP();
        System.out.println("MINE TEST " + box.name + " factor " + box.damageFactor + " lost " + lost);
        check(lost == expected, box.name + " damage " + lost + " expected " + expected);
        tank.riddenByEntity = null;
        tank.setDead();
    }

    private void armor(float factor, float vehicleMultiplier, float base, int expected) {
        ServerConfig.MINE_HE_VEHICLE_DAMAGE.set(base);
        TileEntityLandmine mine = arm(ModBlocks.mine_he, 0, 64);
        MCH_EntityTank tank = tank(.5, 64.5, 0);
        float original = tank.getAcInfo().armorExplosionDamageMultiplier;
        tank.getAcInfo().armorExplosionDamageMultiplier = vehicleMultiplier;
        tank.extraBoundingBox[2].damageFactor = factor;
        tank.lastBBDamageFactor = 9F;
        int hp = tank.getHP();
        mine.updateEntity();
        int lost = hp - tank.getHP();
        System.out.println("MINE TEST AT " + base + " x " + factor + " x " + vehicleMultiplier + " lost " + lost);
        check(lost == expected, "AT armor scaling " + lost);
        tank.getAcInfo().armorExplosionDamageMultiplier = original;
        ServerConfig.MINE_HE_VEHICLE_DAMAGE.set(400F);
        tank.setDead();
    }

    private void naval(float factor, float base, int expected) {
        ServerConfig.MINE_NAVAL_VEHICLE_DAMAGE.set(base);
        TileEntityLandmine mine = arm(ModBlocks.mine_naval, 64, 64);
        MCH_EntityShip ship = new MCH_EntityShip(world);
        ship.setTypeName("rhib");
        ship.changeType("rhib");
        check(ship.getAcInfo() != null && ship.extraBoundingBox.length >= 3, "actual RHIB definitions");
        int original = ship.getAcInfo().maxHp;
        ship.getAcInfo().maxHp = 5000;
        // Hull at the surface of the water block, one block above the mine.
        ship.setPosition(64.5, Y + 1.85, 64.5);
        ship.updateExtraBoundingBox();
        ship.updateExtraBoundingBox();
        ship.extraBoundingBox[1].damageFactor = factor;
        check(world.spawnEntityInWorld(ship), "ship spawn");
        int hp = ship.getHP();
        mine.updateEntity();
        int lost = hp - ship.getHP();
        System.out.println("MINE TEST naval " + base + " x " + factor + " lost " + lost);
        check(lost == expected && world.getBlock(64, Y, 64) != ModBlocks.mine_naval, "naval contact damage " + lost);
        ship.getAcInfo().maxHp = original;
        ServerConfig.MINE_NAVAL_VEHICLE_DAMAGE.set(2000F);
        ship.setDead();
    }

    private void personnel() {
        TileEntityLandmine mine = arm(ModBlocks.mine_ap, 112, 64);
        MCH_EntityTank tank = tank(112.5, 64.5, 0);
        int hp = tank.getHP();
        mine.updateEntity();
        check(world.getBlock(112, Y, 64) == ModBlocks.mine_ap, "vehicle cannot trip AP");
        EntityChicken chicken = new EntityChicken(world);
        chicken.setPosition(113, Y, 64.5);
        check(world.spawnEntityInWorld(chicken), "living trigger spawn");
        mine.updateEntity();
        check(world.isAirBlock(112, Y, 64) && chicken.getHealth() < chicken.getMaxHealth(), "AP still hits infantry");
        check(hp == tank.getHP(), "no AP splash on vehicles");
        chicken.setDead();
        tank.setDead();
    }

    private void lineCharge() {
        MCH_WeaponInfo weapon = MCH_WeaponInfoManager.get("m1150_ldcs_line");
        check(weapon != null && weapon.disableDestroyBlock && weapon.explosion == 15, "actual line charge settings");
        arm(ModBlocks.mine_ap, 1, 112);
        arm(ModBlocks.mine_he, 10, 112);
        arm(ModBlocks.mine_he, 19, 112);
        arm(ModBlocks.mine_ap, -4, 112);
        TerritorySavedData.get(world).setZone(-1, 7, ZoneType.SAFEZONE);
        MCH_EntityBomb charge = new MCH_EntityBomb(world);
        charge.setInfo("m1150_ldcs_line", weapon);
        charge.shootingEntity = shooter;
        charge.newExplosion(.5, Y + .5, 112.5, weapon.explosion, weapon.explosionBlock, false);
        check(world.isAirBlock(1, Y, 112) && world.isAirBlock(10, Y, 112), "line charge detonates landmines");
        check(world.getBlock(19, Y, 112) == ModBlocks.mine_he, "outside charge radius");
        check(world.getBlock(-4, Y, 112) == ModBlocks.mine_ap, "safe zone protected");
        new ExplosionVNT(world, 20.5, Y + .5, 112.5, 3, owner, charge).explode();
        check(world.isAirBlock(19, Y, 112), "MCHELI weapon using HBM VNT");
        charge.setDead();
    }

    private void approach(String type, double start, double step, int expected) {
        // Move across a chunk boundary, with the driver and the mine in different chunks.
        int x = 8, z = 160;
        TileEntityLandmine mine = arm(ModBlocks.mine_he, x, z);
        MCH_EntityTank tank = tank(x + .5, z + start, 0, type);
        int hp = tank.getHP();
        EntityPlayer driver = FakePlayerFactory.get(world, new GameProfile(UUID.randomUUID(), "testdriver"));
        PlayerSavedData.get(world).setPlayerData(driver.getUniqueID(), new PlayerData(driver.getUniqueID()));
        world.playerEntities.add(driver);
        tank.riddenByEntity = driver;
        try {
            for(int t = 0; t < 80 && !mine.isInvalid(); t++) {
                tank.setPosition(x + .5, Y + .35, z + start + step * t);
                driver.setPosition(tank.posX, tank.posY + 1, tank.posZ);
                tank.updateExtraBoundingBox();
                world.updateEntityWithOptionalForce(tank, false);
                mine.updateEntity();
                if(t == 0) check(!mine.isInvalid(), "no early proximity hit");
            }
            int lost = hp - tank.getHP();
            System.out.println("MINE TEST driving " + type + " step " + step + " lost " + lost);
            check(world.isAirBlock(x, Y, z) && lost == expected, type + " approach damage " + lost);
        } finally {
            tank.riddenByEntity = null;
            world.playerEntities.remove(driver);
            tank.setDead();
        }
    }

    private void protection() {
        TileEntityLandmine mine = arm(ModBlocks.mine_he, 48, 160);
        MCH_EntityTank tank = tank(48.5, 160.5, 0);
        int hp = tank.getHP();
        TerritorySavedData.get(world).setZone(3, 10, ZoneType.SAFEZONE);
        mine.updateEntity();
        check(hp == tank.getHP(), "safe zone blocks AT damage");
        tank.setDead();
    }

    private void plowPermission() {
        TileEntityLandmine mine = arm(ModBlocks.mine_ap, 80, 160);
        MCH_EntityTank tank = tank(80.5, 153.2, 0);
        int hp = tank.getHP();
        tank.riddenByEntity = shooter;
        TerritorySavedData territory = TerritorySavedData.get(world);
        territory.setZone(5, 10, ZoneType.SAFEZONE);
        mine.updateEntity();
        check(world.getBlock(80, Y, 160) == ModBlocks.mine_ap, "no clearing an AP mine in a safe zone");
        territory.setZone(5, 10, ZoneType.WILDERNESS);
        mine.updateEntity();
        check(world.isAirBlock(80, Y, 160) && tank.getHP() == hp, "authorized plow clears AP without damage");
        tank.riddenByEntity = null;
        tank.setDead();
    }

    public static class Filter {
        final MCH_EntityTank vehicle;
        boolean removed;
        Filter(MCH_EntityTank vehicle) { this.vehicle = vehicle; }
        @SubscribeEvent public void filter(ExplosionEvent.Detonate event) {
            removed |= event.getAffectedEntities().remove(vehicle);
        }
    }

    private void forgeProtection() {
        TileEntityLandmine mine = arm(ModBlocks.mine_he, 112, 160);
        MCH_EntityTank tank = tank(112.5, 160.5, 0);
        int hp = tank.getHP();
        Filter filter = new Filter(tank);
        MinecraftForge.EVENT_BUS.register(filter);
        try {
            mine.updateEntity();
            check(filter.removed && world.isAirBlock(112, Y, 160), "Forge receives direct vehicle contact");
            check(tank.getHP() == hp, "Forge-filtered contact cannot deal direct or splash damage");
        } finally {
            MinecraftForge.EVENT_BUS.unregister(filter);
            tank.setDead();
        }
    }

    private void runChecks() {
        check(Integrations.isWGCoreActive(), "WGCore active");
        check(ServerConfig.MINE_HE_VEHICLE_DAMAGE.get() == 400F && ServerConfig.MINE_NAVAL_VEHICLE_DAMAGE.get() == 2000F,
                "vehicle config defaults");
        check(ServerConfig.configMap.get("MINE_HE_VEHICLE_DAMAGE") == ServerConfig.MINE_HE_VEHICLE_DAMAGE
                && ServerConfig.configMap.get("MINE_NAVAL_VEHICLE_DAMAGE") == ServerConfig.MINE_NAVAL_VEHICLE_DAMAGE,
                "server configuration bindings");
        check(MCH_Config.NTMExplosionDamageMultiplier.prmDouble == 2.5D, "generic NTM multiplier active");
        check(Integrations.canDetonateWGC(owner, world, 0, Y, 0), "test owner allowed");
        hit(0, 0, 0, 0, 0);
        hit(32, 0, 1, 90, 0);
        hit(64, 0, 2, 0, 320);
        hit(96, 0, 3, 0, 520);
        hit(128, 0, 4, 0, 240);
        armor(1, 1, 400, 400);
        armor(.5F, 1, 400, 200);
        armor(.5F, .5F, 400, 100);
        armor(1, 1, 600, 600);
        naval(1, 2000, 2000);
        naval(.5F, 2000, 1000);
        naval(.5F, 1400, 700);
        approach("m1150", -12, .35, 0);
        approach("m1150", 12, -.35, 520);
        approach("m1a2", -12, .35, 200);
        protection();
        plowPermission();
        forgeProtection();
        personnel();
        lineCharge();
    }

    @Mod.EventHandler public void started(FMLServerStartedEvent event) {
        try {
            world = MinecraftServer.getServer().worldServerForDimension(0);
            PlayerSavedData.get(world).setPlayerData(owner, new PlayerData(owner));
            shooter = FakePlayerFactory.get(world, new GameProfile(owner, "mineoperator"));
            runChecks();
            Files.write(Paths.get("passed"), ("PASS " + checks + " mine checks").getBytes("UTF-8"));
        } catch(Throwable t) { t.printStackTrace(); }
        finally { MinecraftServer.getServer().initiateShutdown(); }
    }
}
