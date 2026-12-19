import com.hbm.entity.missile.*;
import com.hbm.entity.projectile.EntityArtilleryRocket;
import com.hbm.handler.RocketStruct;
import com.hbm.items.ModItems;
import com.hbm.items.weapon.ItemCustomRocket;
import com.hbm.saveddata.SatelliteSavedData;
import com.hbm.saveddata.satellites.*;
import com.hbm.tileentity.bomb.*;
import com.hbm.tileentity.machine.TileEntityMachineRadarNT;
import com.wdg.wgcore.WGCore;
import com.wdg.wgcore.conflict.model.*;
import com.wdg.wgcore.faction.model.Faction;
import com.wdg.wgcore.faction.storage.FactionSavedData;
import com.wdg.wgcore.player.storage.PlayerData;
import com.wdg.wgcore.player.storage.PlayerSavedData;
import com.wdg.wgcore.territory.model.ZoneType;
import com.wdg.wgcore.territory.storage.*;
import com.wdg.wgcore.war.model.*;
import com.wdg.wgcore.war.service.WarManager;
import net.minecraft.entity.Entity;
import net.minecraft.item.ItemStack;
import net.minecraft.init.Blocks;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.WorldServer;

import java.util.*;

// Only used by test-artillery.py in its disposable Forge world.
public class SatelliteChecks {
    private final UUID red = UUID.randomUUID(), blue = UUID.randomUUID(), other = UUID.randomUUID();
    private final UUID pilot = UUID.randomUUID(), operator = UUID.randomUUID();
    private final WarManager wars = WGCore.instance.getWarManager();
    private int checks;

    private void check(boolean ok, String message) {
        if(!ok) throw new AssertionError(message);
        checks++;
    }

    private void phase(WarState state) {
        long now = System.currentTimeMillis();
        ActiveWar war = new ActiveWar(red, blue, state, now, now, 60000, 60000, 60000, 60000);
        wars.replaceAll(Collections.singleton(war), Collections.emptyMap());
    }

    private static class Interceptor extends EntityMissileAntiBallistic {
        Interceptor(WorldServer world) { super(world); }
        void acquire() { targetMissile(); }
        void impact() { activationTimer = 40; onImpact(null); }
    }

    private static class Laser extends SatellitePrecisionLaser {
        int shots;
        Laser(UUID owner) { ownerFaction = owner; }
        @Override public void deathBlast(net.minecraft.world.World w, double x, double y, double z) { shots++; }
    }

    public int run(WorldServer world) {
        FactionSavedData factions = FactionSavedData.get(world);
        factions.registerFaction(new Faction(red, "Reds", System.currentTimeMillis()));
        factions.registerFaction(new Faction(blue, "Blues", System.currentTimeMillis()));
        factions.registerFaction(new Faction(other, "Others", System.currentTimeMillis()));
        PlayerSavedData.get(world).setPlayerData(pilot, new PlayerData(pilot, blue));
        PlayerSavedData.get(world).setPlayerData(operator, new PlayerData(operator, red));
        TerritorySavedData territory = TerritorySavedData.get(world);
        territory.setClaim(5, 0, new ClaimData(blue, ClaimData.ClaimType.CORE));
        TileEntityLaunchPad pad = new TileEntityLaunchPad() {
            @Override public UUID getOwner() { return operator; }
            @Override public boolean canLaunch() { return true; }
            @Override public Entity instantiateMissile(int x, int z) { return new Interceptor(world); }
            @Override public void finalizeLaunch(Entity missile) { missile.setDead(); }
        };
        pad.setWorldObj(world);
        pad.xCoord = 80;
        ItemStack satellite = new ItemStack(ModItems.sat_mapper);
        SatelliteBase.setOwner(satellite, red.toString());
        EntityRocketLambda carrier = new EntityRocketLambda(world);
        carrier.setSat(satellite);
        SatelliteProtection.bindLauncher(carrier, pad);
        carrier.setPosition(32.5, 180, .5);
        check(blue.equals(SatelliteProtection.factionOf(carrier)), "owner comes from pad, not display name");
        NBTTagCompound saved = new NBTTagCompound();
        carrier.writeToNBT(saved);
        EntityRocketLambda restored = new EntityRocketLambda(world);
        restored.readFromNBT(saved);
        check(blue.equals(SatelliteProtection.factionOf(restored)), "persistent carrier faction");
        check(!SatelliteProtection.canTarget(operator, restored), "neutral after reload");
        check(!pad.sendCommandEntity(carrier), "neutral interception");
        EntityRocketSoyuz cargo = new EntityRocketSoyuz(world);
        cargo.mode = 1;
        cargo.setPayload(Arrays.asList(satellite));
        check(SatelliteProtection.canTarget(operator, cargo), "ordinary Soyuz cargo unaffected");
        cargo.mode = 0;
        check(!SatelliteProtection.canTarget(operator, cargo), "unattributed satellite protected");

        TileEntityLaunchTable table = new TileEntityLaunchTable() {
            @Override public UUID getOwnerParty() { return operator; }
            @Override public boolean canLaunch() { return true; }
            @Override public void launchTo(int x, int z) {}
        };
        TileEntityCompactLauncher compact = new TileEntityCompactLauncher() {
            @Override public UUID getOwnerParty() { return operator; }
            @Override public boolean canLaunch() { return true; }
            @Override public void launchTo(int x, int z) {}
        };
        table.setWorldObj(world);
        compact.setWorldObj(world);
        check(!table.sendCommandEntity(carrier) && !compact.sendCommandEntity(carrier), "neutral launcher commands");
        ItemStack stack = ItemCustomRocket.build(new RocketStruct(satellite));
        EntityRideableRocket rocket = new EntityRideableRocket(world, 32.5F, 180F, .5F, stack, pilot);
        check(blue.equals(SatelliteProtection.factionOf(rocket)), "player launch faction");
        EntityRideableRocket.EntityRideableRocketDummy proxy = new EntityRideableRocket.EntityRideableRocketDummy(world);
        proxy.parent = rocket;
        check(!SatelliteProtection.canTarget(red, proxy), "proxy uses parent permissions");
        Interceptor interceptor = new Interceptor(world);
        interceptor.setPosition(32, 170, 0);
        interceptor.setOwnerParty(operator);
        TileEntityMachineRadarNT.matchingEntities.add(rocket);
        interceptor.acquire();
        check(interceptor.tracking == null, "no automatic neutral lock");

        for(WarState state : new WarState[]{WarState.SKIRMISH, WarState.PREPARATION, WarState.COOLDOWN}) {
            phase(state);
            check(!pad.sendCommandEntity(rocket), "no lock during " + state);
        }
        phase(WarState.ASSAULT);
        ActiveWar war = wars.getActiveWarBetween(red, blue);
        ActiveWar raid = war.withConflictProgress(ConflictType.RAID, ConflictOffensiveMode.RAID,
                ConflictOffensiveMode.RAID, false, 0, 0, 0, 0);
        wars.replaceAll(Collections.singleton(raid), Collections.emptyMap());
        check(!pad.sendCommandEntity(rocket), "raid is not a war");
        world.getChunkFromBlockCoords(32, 0);
        check(world.spawnEntityInWorld(carrier), "spawn satellite carrier");
        Laser laser = new Laser(red);
        String id = Integer.toString(carrier.getEntityId());
        laser.onCommand(world, "setentitytarget", id);
        laser.onCommand(world, "fire");
        check(laser.shots == 0, "no fallback shot on denied lock");
        phase(WarState.ASSAULT);
        laser.onCommand(world, "setentitytarget", id);
        laser.onCommand(world, "fire");
        check(laser.shots == 1, "laser can lock during active war");
        check(!SatelliteProtection.canTarget(null, rocket), "anonymous attacker");
        check(!SatelliteProtection.canTarget(blue, rocket), "own faction");
        check(!SatelliteProtection.canTarget(other, rocket), "unrelated war");
        check(!SatelliteProtection.canTarget(operator, cargo), "ownerless target during war");
        check(SatelliteProtection.canTarget(red, restored), "opposing faction during war");
        check(SatelliteProtection.canTarget(operator, proxy), "authorized player against proxy");
        check(pad.sendCommandEntity(rocket), "authorized interceptor");
        check(table.sendCommandEntity(carrier) && compact.sendCommandEntity(carrier), "authorized launcher commands");
        territory.setZone(2, 0, ZoneType.SAFEZONE);
        check(!pad.sendCommandEntity(rocket) && !compact.sendCommandEntity(carrier), "war does not override safe zones");
        territory.removeZone(2, 0);
        phase(WarState.CAPTURE);
        interceptor.acquire();
        check(interceptor.tracking == rocket, "authorized automatic lock");
        EntityArtilleryRocket guided = new EntityArtilleryRocket(world).setOwnerParty(operator).setTarget(rocket);
        laser.onCommand(world, "setentitytarget", id);
        wars.replaceAll(Collections.emptyList(), Collections.emptyMap());
        laser.onCommand(world, "fire");
        check(laser.shots == 1, "war ends between targeting and firing");
        guided.onUpdate();
        check(guided.isDead, "war ending disarms guided rocket");
        interceptor.onUpdate();
        check(interceptor.tracking == null && interceptor.isDead, "war ending in flight disarms interceptor");
        TileEntityMachineRadarNT.matchingEntities.remove(rocket);
        rocket.setDead();
        carrier.setDead();

        // Defensive interception still works in a protected area without an anonymous area blast.
        EntityMissileTier1.EntityMissileGeneric incoming = new EntityMissileTier1.EntityMissileGeneric(world);
        incoming.setPosition(.5, 180, .5);
        incoming.health = 1000;
        Interceptor defence = new Interceptor(world);
        defence.setPosition(.5, 181, .5);
        check(defence.canTrack(incoming), "ordinary missile defence");
        defence.tracking = incoming;
        world.setBlock(0, 180, 1, Blocks.dirt);
        defence.impact();
        check(incoming.health < 1000, "defensive interception hits missile");
        check(world.getBlock(0, 180, 1) == Blocks.dirt, "interception preserves protected terrain");
        incoming.setDead();

        XSatelliteRegistry.orbit(world, satellite, 6143, 32, 180, 0, SatelliteProtection.factionOf(restored));
        XSatelliteRegistry.orbit(world, satellite, 6143, 32, 180, 0, red);
        SatelliteBase sat = SatelliteSavedData.getData(world, 32, 0).getSatFromFreq(6143);
        NBTTagCompound tag = new NBTTagCompound();
        sat.writeToNBT(tag);
        check(blue.equals(new UUID(tag.getLong("satFactionMost"), tag.getLong("satFactionLeast"))), "occupied orbit retains faction");
        tag.removeTag("satFactionMost");
        tag.removeTag("satFactionLeast");
        sat.readFromNBT(tag);
        NBTTagCompound legacy = new NBTTagCompound();
        sat.writeToNBT(legacy);
        check(!legacy.hasKey("satFactionMost"), "legacy name does not grant ownership");
        return checks;
    }
}
