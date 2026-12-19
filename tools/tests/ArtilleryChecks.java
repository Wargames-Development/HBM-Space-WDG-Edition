import api.hbm.wgc.Integrations;
import com.hbm.blocks.ModBlocks;
import com.hbm.tileentity.bomb.TileEntityLandmine;
import com.wdg.wgcore.faction.model.Faction;
import com.wdg.wgcore.faction.storage.FactionSavedData;
import com.wdg.wgcore.territory.model.ZoneType;
import com.wdg.wgcore.territory.storage.ClaimData;
import com.wdg.wgcore.territory.storage.TerritorySavedData;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.ChunkCoordIntPair;
import java.nio.file.*;
import java.util.*;
import com.hbm.entity.projectile.*;
import com.hbm.entity.missile.EntityMissileTier1.EntityMissileGeneric;
import static com.hbm.items.weapon.ItemAmmoHIMARS.*;
import com.wdg.wgcore.explosion.storage.PartialBlockDamageSavedData;
import com.wdg.wgcore.player.storage.PlayerSavedData;
import com.wdg.wgcore.player.storage.PlayerData;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLServerStartedEvent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.WorldServer;
import net.minecraft.util.*;
import net.minecraft.entity.passive.EntityChicken;
import net.minecraft.init.Blocks;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.world.ExplosionEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;

@Mod(modid="artychecks", name="Artillery tests", version="1", dependencies="required-after:hbm")
public class ArtilleryChecks {
    // Non-negative IDs are the actual rocket metadata.
    private static final int HE_MISSILE = -2, BASIC_SHELL = -1, WP_SHELL = -3;
    private final UUID owner = UUID.randomUUID();
    int checks;
    float observed;
    Map<Integer,Double> damageByType = new HashMap<>();
    WorldServer world;

    static class Target extends EntityChicken {
        List<Float> hits = new ArrayList<>();
        Target(WorldServer w, double distance) {
            super(w);
            setPosition(0.5 + distance + width/2, 180, 0.5);
            w.getChunkFromBlockCoords((int)posX,(int)posZ);
            if(!w.spawnEntityInWorld(this)) throw new AssertionError("spawn failed");
        }
        @Override public boolean attackEntityFrom(DamageSource source, float amount) {
            hits.add(amount);
            return true;
        }
    }
    void check(boolean value, String why) { if(!value) throw new AssertionError(why); checks++; }
    @SubscribeEvent public void detonate(ExplosionEvent.Detonate event) { observed = event.explosion.explosionSize; System.out.println("blast "+observed+" entities "+event.getAffectedEntities().size()); }

    void impact(int type, int y) {
        MovingObjectPosition mop = new MovingObjectPosition(0,y-2,0,1, Vec3.createVectorHelper(.5,y-1,.5));
        observed = -1;
        if (type == HE_MISSILE) {
            EntityMissileGeneric m = new EntityMissileGeneric(world,.5F,y,.5F,0,0,owner);
            m.setPosition(.5,y,.5);
            world.rand.setSeed(8675309);
            m.onMissileImpact(mop);
            m.setDead();
        } else if (type == BASIC_SHELL || type == WP_SHELL) {
            EntityArtilleryShell shell = new EntityArtilleryShell(world).setOwnerParty(owner);
            if(type == WP_SHELL) shell.setType(5);
            shell.setPosition(.5,y,.5);
            shell.motionY = -1;
            shell.getType().onImpact(shell,mop);
        } else {
            EntityArtilleryRocket r = new EntityArtilleryRocket(world).setType(type).setOwnerParty(owner);
            r.setPosition(.5,y,.5);
            r.motionY = -1;
            world.rand.setSeed(8675309);
            r.getType().onImpact(r,mop);
        }
    }

    List<List<Float>> damage(int type,int scale) {
        List<Target> targets = new ArrayList<>();
        for(double x : new double[]{0, 3, 6.4, 10, 12.79, 12.81, 15, 30}) targets.add(new Target(world, x * scale));
        impact(type,180);
        List<List<Float>> results = new ArrayList<>();
        for(Target t: targets){
            System.out.println("impact "+type+" at "+t.boundingBox.minX+" hits "+t.hits);
            check(t.hits.size() == (results.size()<5 ? 2 : 0), "wrong hit count "+type+" at "+t.boundingBox.minX);
            for(int i=0; i<t.hits.size();i++) t.hits.set(i,t.hits.get(i)/scale);
            results.add(new ArrayList<>(t.hits));
            t.setDead();
        }
        return results;
    }

    Set<String> crater(int type, float strength, int y) {
        for(int x=-21;x<=21;x++) for(int z=-21;z<=21;z++) world.setBlock(x,y-2,z,Blocks.dirt,0,2);
        world.setBlock(3,y-2,0,Blocks.obsidian,0,2);
        impact(type,y);
        if(type != SMALL){
            double amount=PartialBlockDamageSavedData.get(world).getEntry(3,y-2,0).getAccumulatedDamage();
            damageByType.put(type,amount);
            System.out.println("partial damage "+type+" = "+amount);
        }
        check(observed == strength, "unexpected strength "+type+": "+observed);
        Set<String> removed = new HashSet<>();
        for(int x=-21;x<=21;x++) for(int z=-21;z<=21;z++) if(world.isAirBlock(x,y-2,z)) removed.add(x+","+z);
        System.out.println("impact "+type+" block count "+removed.size());
        return removed;
    }

    private void checkProtections() {
        TerritorySavedData territory = TerritorySavedData.get(world);
        UUID defender = UUID.randomUUID();
        FactionSavedData.get(world).registerFaction(new Faction(defender, "Defenders", System.currentTimeMillis()));
        territory.setClaim(-1, 0, new ClaimData(defender, ClaimData.ClaimType.CORE));
        check(defender.equals(Integrations.getChunkOwnerWGC(world, new ChunkCoordIntPair(-1, 0))), "claim owner");
        check(!Integrations.canDetonateWGC(null, world, 0, 180, 0), "no anonymous detonation");
        check(!Integrations.canTargetBlockWGC(owner, world, -1, 180, 0), "foreign core target denied");
        check(!Integrations.canExplodeBlockWGC(owner, world, -1, 0), "foreign core block damage denied");
        check(!Integrations.canIrradiateWGC(owner, world, -1, 0), "foreign core radiation denied");
        check(!Integrations.canContaminateBlockWGC(owner, world, -1, 0), "foreign core contamination denied");
        check(Integrations.canTargetBlockWGC(owner, world, 0, 180, 0), "wilderness target allowed");

        // Centre is in the wilderness, one block away from a foreign core.
        for(int type : new int[]{BASIC_SHELL, SMALL_HE, LARGE, HE_MISSILE}) {
            world.setBlock(-1, 178, 0, Blocks.dirt);
            world.setBlock(0, 178, 0, Blocks.dirt);
            impact(type, 180);
            check(world.getBlock(-1, 178, 0) == Blocks.dirt, "protected terrain " + type);
            check(PartialBlockDamageSavedData.get(world).getEntry(-1,178,0) == null, "protected durability " + type);
            check(world.getBlock(0, 178, 0) != Blocks.dirt, "wilderness terrain " + type);
        }

        for(int type : new int[]{SMALL_WP, WP_SHELL}) {
            Target inside = new Target(world, -2);
            Target outside = new Target(world, 3);
            impact(type, 180);
            check(!inside.isBurning() && !inside.isPotionActive(com.hbm.potion.HbmPotion.phosphorus), "protected phosphorus " + type);
            check(outside.isBurning() && outside.isPotionActive(com.hbm.potion.HbmPotion.phosphorus), "allowed phosphorus " + type);
            inside.setDead();
            outside.setDead();
        }
        territory.setZone(0, 0, ZoneType.SAFEZONE);
        check(!Integrations.canTargetBlockWGC(owner, world, 0, 180, 0), "safe zone target denied");
        check(!Integrations.canDetonateWGC(owner, world, 0, 180, 0), "safe zone detonation denied");
        Target protectedTarget = new Target(world, 1);
        for(int type : new int[]{BASIC_SHELL, SMALL_HE, LARGE, SMALL_WP, WP_SHELL, HE_MISSILE}) {
            world.setBlock(0, 178, 0, Blocks.dirt);
            impact(type, 180);
            check(world.getBlock(0, 178, 0) == Blocks.dirt, "safe zone terrain " + type);
            check(protectedTarget.hits.isEmpty(), "safe zone blast " + type);
            check(!protectedTarget.isBurning() && !protectedTarget.isPotionActive(com.hbm.potion.HbmPotion.phosphorus), "safe zone phosphorus " + type);
        }
        protectedTarget.setDead();

        EntityArtilleryRocket original = new EntityArtilleryRocket(world).setType(LARGE).setOwnerParty(owner);
        NBTTagCompound data = new NBTTagCompound();
        original.writeEntityToNBT(data);
        EntityArtilleryRocket restored = new EntityArtilleryRocket(world);
        restored.readEntityFromNBT(data);
        check(owner.equals(restored.getOwnerParty()), "rocket owner after reload");
        original.killAndClear();
        restored.killAndClear();
    }

    @Mod.EventHandler public void started(FMLServerStartedEvent event) {
        try {
            world=MinecraftServer.getServer().worldServerForDimension(0);
            MinecraftForge.EVENT_BUS.register(this);
            check(api.hbm.wgc.Integrations.isWGCoreActive(), "WGCore required for partial damage checks");
            PlayerSavedData.get(world).setPlayerData(owner, new PlayerData(owner));
            check(api.hbm.wgc.Integrations.canDetonateWGC(owner, world, 0,180,0),"test party permission");
            List<List<Float>> baseline = damage(BASIC_SHELL, 1);
            check(baseline.get(0).equals(Arrays.asList(103F,132F)), "basic shell");
            for(int i : new int[]{SMALL, SMALL_HE, SMALL_WP, SMALL_TB, SMALL_LAVA}) check(baseline.equals(damage(i,1)), "227mm variant "+i);
            for(int i : new int[]{LARGE, LARGE_TB}) check(baseline.equals(damage(i,2)), "610mm variant "+i);
            // Separate layers avoid inheriting partial damage from an earlier impact.
            check(crater(SMALL, 4, 230).isEmpty(), "standard does not break blocks");
            Set<String> he = crater(HE_MISSILE, 15, 165);
            Set<String> large = crater(LARGE, 15, 100);
            Set<String> small = crater(SMALL_HE, (float) Math.sqrt(112.5), 35);
            double reference = damageByType.get(HE_MISSILE);
            check(reference > 0 && reference == damageByType.get(LARGE), "610mm HE damage");
            check(Math.abs(damageByType.get(SMALL_HE) / reference - 0.5) < 0.00001, "227mm half HE damage");
            check(!he.isEmpty() && he.equals(large),"identical seeded 610mm and HE terrain");
            check(!small.isEmpty() && small.size()<large.size(),"227mm HE smaller crater");
            // The optional mine integration must also load and detonate without MCHELI.
            world.setBlock(64, 179, 0, Blocks.bedrock);
            world.setBlock(64, 180, 0, ModBlocks.mine_ap);
            TileEntityLandmine mine = (TileEntityLandmine) world.getTileEntity(64, 180, 0);
            mine.setOwner(owner);
            mine.updateEntity();
            check(mine.isArmed(), "standalone mine arms");
            Target infantry = new Target(world, 64);
            mine.updateEntity();
            check(world.isAirBlock(64,180,0) && !infantry.hits.isEmpty(), "standalone AP damage");
            infantry.setDead();
            checkProtections();
            int satelliteChecks = new SatelliteChecks().run(world);
            Files.write(Paths.get("passed"), ("PASS "+checks+" impact checks, "+satelliteChecks+" satellite checks").getBytes("UTF-8"));
        } catch(Throwable e) {e.printStackTrace();}
        finally {MinecraftServer.getServer().initiateShutdown();}
    }
}
