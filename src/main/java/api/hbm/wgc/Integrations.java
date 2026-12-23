package api.hbm.wgc;

import com.hbm.explosion.vanillant.ExplosionVNT;
import com.wdg.wgcore.WGCore;
import com.wdg.wgcore.faction.service.FactionManager;
import com.wdg.wgcore.faction.storage.FactionSavedData;
import com.wdg.wgcore.territory.storage.ClaimData;
import com.wdg.wgcore.war.service.WarManager;
import net.minecraft.server.MinecraftServer;
import com.wdg.wgcore.integration.api.WGCoreIntegrationAccess;
import com.wdg.wgcore.integration.model.ActionAttribution;
import com.wdg.wgcore.integration.model.ActionSourceType;
import com.wdg.wgcore.integration.model.ExplosionActionContext;
import com.wdg.wgcore.integration.model.ExplosionDecision;
import cpw.mods.fml.common.Loader;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.util.MathHelper;
import net.minecraft.world.ChunkCoordIntPair;
import net.minecraft.world.ChunkPosition;
import net.minecraft.world.Explosion;
import net.minecraft.world.World;
import net.minecraftforge.common.MinecraftForge;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static com.wdg.wgcore.integration.api.WGCoreIntegrationAccess.*;

/**
 * Stable HBM-facing facade for the optional WGCore integration.
 *
 * <p>The facade and no-op backend contain no WGCore bytecode references. The
 * WGCore-backed implementation is isolated in a separate package-private class
 * in this source file and is loaded by name only when WGCore is available.</p>
 */
public final class Integrations {
    private static final Logger LOGGER = LogManager.getLogger("HBM/WGCore");
    private static final String WGCORE_MOD_ID = "wgcore";
    private static final String WGCORE_API_CLASS = "com.wdg.wgcore.integration.api.WGCoreIntegrationAccess";
    private static final String WGCORE_BACKEND_CLASS = "api.hbm.wgc.WGCoreIntegrationBackend";
    private static boolean breachInteractionHandlerRegistered;

    private Integrations() { }

    private static IntegrationBackend backend() {
        ensureBreachInteractionHandlerRegistered();
        return BackendHolder.INSTANCE;
    }

    private static synchronized void ensureBreachInteractionHandlerRegistered() {
        if (breachInteractionHandlerRegistered) return;
        MinecraftForge.EVENT_BUS.register(BreachStationComputerInteractionHandler.INSTANCE);
        breachInteractionHandlerRegistered = true;
    }

    private static final class BackendHolder {
        private static final IntegrationBackend INSTANCE = createBackend();
    }

    private static IntegrationBackend createBackend() {
        boolean modLoaded = false;
        try {
            modLoaded = Loader.isModLoaded(WGCORE_MOD_ID);
        } catch (RuntimeException ignored) {
            // The API-presence check below remains authoritative.
        }

        boolean apiPresent = isClassPresent(WGCORE_API_CLASS);
        if (!modLoaded && !apiPresent) {
            LOGGER.info("WGCore is not installed; HBM will run without WDG ownership and protection checks.");
            return new NoOpIntegrationBackend();
        }

        if (!apiPresent) {
            throw incompatibleWGCore(null);
        }

        try {
            Class<?> backendClass = Class.forName(WGCORE_BACKEND_CLASS, true, Integrations.class.getClassLoader());
            IntegrationBackend backend = (IntegrationBackend) backendClass.newInstance();
            LOGGER.info("WGCore integration active; HBM ownership and protection checks are enabled.");
            return backend;
        } catch (ClassNotFoundException e) {
            throw incompatibleWGCore(e);
        } catch (InstantiationException e) {
            throw incompatibleWGCore(e);
        } catch (IllegalAccessException e) {
            throw incompatibleWGCore(e);
        } catch (ClassCastException e) {
            throw incompatibleWGCore(e);
        } catch (RuntimeException e) {
            throw incompatibleWGCore(e);
        } catch (LinkageError e) {
            throw incompatibleWGCore(e);
        }
    }

    private static boolean isClassPresent(String className) {
        try {
            Class.forName(className, false, Integrations.class.getClassLoader());
            return true;
        } catch (ClassNotFoundException ignored) {
            return false;
        } catch (LinkageError error) {
            throw incompatibleWGCore(error);
        }
    }

    static IllegalStateException incompatibleWGCore(Throwable cause) {
        String message = "HBM Space WDG detected WGCore, but its integration API is incompatible. "
            + "Install the WGCore build required by this HBM release, or remove WGCore to run "
            + "HBM without WDG claim protection.";
        return cause != null ? new IllegalStateException(message, cause) : new IllegalStateException(message);
    }

    public static boolean isCombatTagged(World world, UUID player) {
        return backend().isCombatTagged(world, player);
    }

    public static boolean canTargetPlayerWGC(UUID party, UUID targetedPlayer, World world) {
        return backend().canTargetPlayer(party, targetedPlayer, world);
    }

    public static boolean canHarmPlayerWGC(UUID party, UUID targetedPlayer, World world) {
        return backend().canHarmPlayer(party, targetedPlayer, world);
    }

    public static boolean canTargetChunkWGC(UUID party, World world, ChunkCoordIntPair chunkCoords) {
        return backend().canTargetChunk(party, world, chunkCoords);
    }

    public static boolean canTargetBlockWGC(UUID party, World world, int x, int y, int z) {
        return backend().canTargetBlock(party, world, x, y, z);
    }

    public static boolean canDetonateWGC(UUID party, World world, int x, int y, int z) {
        return backend().canDetonate(party, world, x, y, z);
    }

    public static boolean canExplodeChunkWGC(UUID party, World world, int chunkX, int chunkZ) {
        return backend().canExplodeChunk(party, world, chunkX, chunkZ);
    }

    public static boolean canExplodeBlockWGC(UUID party, World world, int x, int z) {
        return canExplodeChunkWGC(party, world, x >> 4, z >> 4);
    }

    public static boolean canExplodeBlockWGC(UUID party, World world, double x, double z) {
        return canExplodeChunkWGC(party, world, ((int) Math.floor(x)) >> 4, ((int) Math.floor(z)) >> 4);
    }

    public static Set<ChunkCoordIntPair> getExplosionProtectedChunksWGC(UUID party, World world, int x, int z, int r) {
        return backend().getExplosionProtectedChunks(party, world, x, z, r);
    }

    public static List<ChunkPosition> filterExplosionAffectedBlocksWGC(UUID party,
                                                                       World world,
                                                                       Explosion explosion,
                                                                       List affectedBlocks,
                                                                       String explosionTypeId) {
        return backend().filterExplosionAffectedBlocks(party, world, explosion, affectedBlocks, explosionTypeId);
    }

    public static HashSet<ChunkPosition> filterExplosionVNTAffectedBlocksWGC(UUID party,
                                                                             World world,
                                                                             ExplosionVNT explosion,
                                                                             HashSet<ChunkPosition> affectedBlocks) {
        return backend().filterExplosionVNTAffectedBlocks(party, world, explosion, affectedBlocks);
    }

    public static boolean supportsBunkerBusterTerrain() {
        return backend().supportsBunkerBusterTerrain();
    }

    public static double bunkerBusterResistance(World world, int x, int y, int z, double nativeResistance) {
        return backend().bunkerBusterResistance(world, x, y, z, nativeResistance);
    }

    public static boolean isBunkerBusterProtected(World world, int x, int y, int z) {
        return backend().isBunkerBusterProtected(world, x, y, z);
    }

    public static List<ChunkPosition> filterBunkerBusterTerrain(UUID party, World world, Explosion explosion,
            Map<ChunkPosition, Double> damage) {
        return backend().filterBunkerBusterTerrain(party, world, explosion, damage);
    }

    public static boolean canIrradiateWGC(UUID party, World world, int chunkX, int chunkZ) {
        return backend().canIrradiate(party, world, chunkX, chunkZ);
    }

    public static Set<ChunkCoordIntPair> getRadProtectedChunksWGC(UUID party, World world, int chunkX, int chunkZ, int radius) {
        return backend().getRadProtectedChunks(party, world, chunkX, chunkZ, radius);
    }

    public static boolean canContaminateChunkWGC(UUID party, World world, int chunkX, int chunkZ) {
        return backend().canContaminateChunk(party, world, chunkX, chunkZ);
    }

    public static boolean canContaminateBlockWGC(UUID party, World world, int blockX, int blockZ) {
        return canContaminateChunkWGC(party, world, blockX >> 4, blockZ >> 4);
    }

    public static boolean canContaminateBlockWGC(UUID party, World world, double blockX, double blockZ) {
        return canContaminateChunkWGC(party, world, ((int) Math.floor(blockX)) >> 4, ((int) Math.floor(blockZ)) >> 4);
    }

    public static Set<ChunkCoordIntPair> getContamProtectedChunksWGC(UUID party, World world, int chunkX, int chunkZ, int radius) {
        return backend().getContamProtectedChunks(party, world, chunkX, chunkZ, radius);
    }

    public static boolean canCrossContaminateWGC(World world, ChunkCoordIntPair chunk1, ChunkCoordIntPair chunk2) {
        return backend().canCrossContaminate(world, chunk1, chunk2);
    }

    public static boolean canPlaceClaimLockedBlockWGC(UUID party, World world, int x, int y, int z) {
        return backend().canPlaceClaimLockedBlock(party, world, x, y, z);
    }

    public static UUID getChunkOwnerWGC(World world, ChunkCoordIntPair chunkCoords) {
        return backend().getChunkOwner(world, chunkCoords);
    }

    public static UUID getPlayerFaction(World world, UUID player) {
        return backend().getPlayerFaction(world, player);
    }

    public static boolean canAttackSatellite(World world, UUID party, UUID satelliteFaction) {
        if (!isWGCoreActive()) return true;
        if (world == null || world.isRemote || party == null || satelliteFaction == null) return false;
        return WGCoreIntegrationBackend.canAttackSatellite(world, party, satelliteFaction);
    }

    public static boolean canNaturalHazardAffectWGC(World world, int sourceX, int sourceZ,
            int targetX, int targetZ, String effect) {
        if(world == null || world.isRemote) return false;
        if(!isWGCoreActive()) return true;
        try {
            Class<?> access = Class.forName(WGCORE_API_CLASS, true, Integrations.class.getClassLoader());
            return Boolean.TRUE.equals(access.getMethod("canNaturalHazardAffect", World.class,
                    Integer.TYPE,Integer.TYPE,Integer.TYPE,Integer.TYPE,String.class)
                    .invoke(null,world,sourceX,sourceZ,targetX,targetZ,effect));
        } catch(ReflectiveOperationException | LinkageError error) { return false; }
    }

    public static boolean isWGCoreActive() {
        return backend() instanceof WGCoreIntegrationBackend;
    }

    /** Optional station-terminal helpers are invoked reflectively so HBM remains compile-compatible with its API shim. */
    public static String getFactionNameWGC(World world, UUID factionId) {
        Object value = invokeWGCoreOptional("getFactionName", new Class<?>[] { World.class, UUID.class }, new Object[] { world, factionId });
        return value instanceof String ? (String)value : null;
    }

    public static String getReadyBreachTargetStationKeyWGC(World world, UUID playerId) {
        Object value = invokeWGCoreOptional("getReadyBreachTargetStationKey", new Class<?>[] { World.class, UUID.class }, new Object[] { world, playerId });
        return value instanceof String ? (String)value : null;
    }

    public static int getReadyBreachTargetStationGenerationWGC(World world, UUID playerId) {
        Object value = invokeWGCoreOptional("getReadyBreachTargetStationGeneration", new Class<?>[] { World.class, UUID.class }, new Object[] { world, playerId });
        return value instanceof Integer ? ((Integer)value).intValue() : -1;
    }

    public static String getBreachDriveTargetStationKeyWGC(World world, UUID playerId) {
        Object value = invokeWGCoreOptional("getBreachDriveTargetStationKey",
            new Class<?>[] { World.class, UUID.class }, new Object[] { world, playerId });
        return value instanceof String ? (String)value : null;
    }

    public static int getBreachDriveTargetStationGenerationWGC(World world, UUID playerId) {
        Object value = invokeWGCoreOptional("getBreachDriveTargetStationGeneration",
            new Class<?>[] { World.class, UUID.class }, new Object[] { world, playerId });
        return value instanceof Integer ? ((Integer)value).intValue() : -1;
    }

    public static long getBreachDriveAccessRemainingMillisWGC(World world, UUID attackerFactionId,
                                                               String stationKey, int stationGeneration) {
        Object value = invokeWGCoreOptional("getBreachDriveAccessRemainingMillis",
            new Class<?>[] { World.class, UUID.class, String.class, Integer.TYPE },
            new Object[] { world, attackerFactionId, stationKey, Integer.valueOf(stationGeneration) });
        return value instanceof Number ? Math.max(0L, ((Number)value).longValue()) : 0L;
    }

    public static UUID getOrbitalStationOwnerWGC(World world, String stationKey, int stationGeneration) {
        Object value = invokeWGCoreOptional("getOrbitalStationOwner",
            new Class<?>[] { World.class, String.class, Integer.TYPE },
            new Object[] { world, stationKey, Integer.valueOf(stationGeneration) });
        return value instanceof UUID ? (UUID)value : null;
    }

    public static UUID getBreachAttackerFactionWGC(World world, String stationKey, int stationGeneration) {
        Object value = invokeWGCoreOptional("getBreachAttackerFaction",
            new Class<?>[] { World.class, String.class, Integer.TYPE },
            new Object[] { world, stationKey, Integer.valueOf(stationGeneration) });
        return value instanceof UUID ? (UUID)value : null;
    }

    public static UUID getBreachDefenderFactionWGC(World world, String stationKey, int stationGeneration) {
        Object value = invokeWGCoreOptional("getBreachDefenderFaction",
            new Class<?>[] { World.class, String.class, Integer.TYPE },
            new Object[] { world, stationKey, Integer.valueOf(stationGeneration) });
        return value instanceof UUID ? (UUID)value : null;
    }

    public static boolean isInsideOrbitalStationTerritoryWGC(World world, String stationKey, int stationGeneration,
                                                              int blockX, int blockZ) {
        Object value = invokeWGCoreOptional("isInsideOrbitalStationTerritory",
            new Class<?>[] { World.class, String.class, Integer.TYPE, Integer.TYPE, Integer.TYPE },
            new Object[] { world, stationKey, Integer.valueOf(stationGeneration),
                Integer.valueOf(blockX), Integer.valueOf(blockZ) });
        return value instanceof Boolean && ((Boolean)value).booleanValue();
    }

    public static long getOrbitalStationCrashDurationMillisWGC(World world) {
        Object value = invokeWGCoreOptional("getOrbitalStationCrashDurationMillis",
            new Class<?>[] { World.class }, new Object[] { world });
        return value instanceof Number ? Math.max(0L, ((Number)value).longValue()) : -1L;
    }

    public static int getOrbitalReturnRadiusBlocksWGC(World world) {
        Object value = invokeWGCoreOptional("getOrbitalReturnRadiusBlocks",
            new Class<?>[] { World.class }, new Object[] { world });
        return value instanceof Number ? Math.max(16, ((Number)value).intValue()) : -1;
    }

    public static boolean isSafeOrbitalReturnLocationWGC(World world, UUID playerId, int blockX, int blockZ) {
        Object value = invokeWGCoreOptional("isSafeOrbitalReturnLocation",
            new Class<?>[] { World.class, UUID.class, Integer.TYPE, Integer.TYPE },
            new Object[] { world, playerId, Integer.valueOf(blockX), Integer.valueOf(blockZ) });
        return value instanceof Boolean && ((Boolean)value).booleanValue();
    }

    public static boolean notifyPlayerWGC(World world, UUID playerId, String message) {
        Object value = invokeWGCoreOptional("notifyIntegrationPlayer",
            new Class<?>[] { World.class, UUID.class, String.class },
            new Object[] { world, playerId, message });
        return value instanceof Boolean && ((Boolean)value).booleanValue();
    }

    private static Object invokeWGCoreOptional(String methodName, Class<?>[] parameterTypes, Object[] args) {
        if(!isWGCoreActive()) return null;
        try {
            Class<?> access = Class.forName(WGCORE_API_CLASS, true, Integrations.class.getClassLoader());
            Method method = access.getMethod(methodName, parameterTypes);
            return method.invoke(null, args);
        } catch(Exception error) {
            throw incompatibleWGCore(error);
        } catch(LinkageError error) {
            throw incompatibleWGCore(error);
        }
    }

    public static boolean registerOrbitalStationWGC(World world,
                                                     String stationKey,
                                                     int stationGeneration,
                                                     UUID ownerFactionId,
                                                     int orbitDimensionId,
                                                     int cellX,
                                                     int cellZ) {
        return backend().registerOrbitalStation(
            world, stationKey, stationGeneration, ownerFactionId, orbitDimensionId, cellX, cellZ);
    }

    public static boolean unregisterOrbitalStationWGC(World world, String stationKey, int stationGeneration) {
        return backend().unregisterOrbitalStation(world, stationKey, stationGeneration);
    }

    public static boolean registerBreachOutpostWGC(World world,
                                                   String outpostKey,
                                                   String targetStationKey,
                                                   int targetStationGeneration,
                                                   UUID attackerFactionId,
                                                   int orbitDimensionId,
                                                   int coreChunkX,
                                                   int coreChunkZ) {
        return backend().registerBreachOutpost(
            world, outpostKey, targetStationKey, targetStationGeneration,
            attackerFactionId, orbitDimensionId, coreChunkX, coreChunkZ);
    }

    public static boolean unregisterBreachOutpostWGC(World world, String outpostKey) {
        return backend().unregisterBreachOutpost(world, outpostKey);
    }

    public static boolean beginBreachHackWGC(World world, UUID playerId, String stationKey, int stationGeneration,
                                              int blockX, int blockY, int blockZ) {
        return backend().beginBreachHack(world, playerId, stationKey, stationGeneration, blockX, blockY, blockZ);
    }

    public static String getBreachPhaseWGC(World world, String stationKey, int stationGeneration) {
        return backend().getBreachPhase(world, stationKey, stationGeneration);
    }

    public static long getBreachHackRemainingMillisWGC(World world, String stationKey, int stationGeneration) {
        return backend().getBreachHackRemainingMillis(world, stationKey, stationGeneration);
    }

    /**
     * The tracked Orbital Station Computer is an authoritative Breach objective.
     * Keep it fixed in place from preparation through successful settlement so a
     * defender cannot remove or relocate the objective after committing to the Breach.
     */
    public static boolean isBreachStationComputerLockedWGC(World world, String stationKey, int stationGeneration) {
        String phase = getBreachPhaseWGC(world, stationKey, stationGeneration);
        return "PREPARATION".equals(phase)
            || "ACTIVE".equals(phase)
            || "VICTORY_LOCKED".equals(phase)
            || "VICTORY_EVACUATION".equals(phase)
            || "VICTORY_SETTLEMENT_READY".equals(phase);
    }

    public static boolean isBreachSettlementReadyWGC(World world, String stationKey, int stationGeneration) {
        return backend().isBreachSettlementReady(world, stationKey, stationGeneration);
    }

    public static boolean completeBreachSettlementWGC(World world, String stationKey, int stationGeneration) {
        return backend().completeBreachSettlement(world, stationKey, stationGeneration);
    }

    public static boolean isBreachSettlementCompleteWGC(World world, String stationKey, int stationGeneration) {
        return backend().isBreachSettlementComplete(world, stationKey, stationGeneration);
    }

    public static boolean isProtected(int blockX, int blockZ, Set<ChunkCoordIntPair> protectedChunks) {
        if (protectedChunks == null || protectedChunks.isEmpty()) {
            return false;
        }
        return protectedChunks.contains(getChunkCoordIntPair(blockX, blockZ));
    }

    public static ChunkCoordIntPair getChunkCoordIntPair(int blockX, int blockZ) {
        return new ChunkCoordIntPair(blockX >> 4, blockZ >> 4);
    }
}

interface IntegrationBackend {
    boolean isCombatTagged(World world, UUID player);
    boolean canTargetPlayer(UUID party, UUID targetedPlayer, World world);
    boolean canHarmPlayer(UUID party, UUID targetedPlayer, World world);
    boolean canTargetChunk(UUID party, World world, ChunkCoordIntPair chunkCoords);
    boolean canTargetBlock(UUID party, World world, int x, int y, int z);
    boolean canDetonate(UUID party, World world, int x, int y, int z);
    boolean canExplodeChunk(UUID party, World world, int chunkX, int chunkZ);
    Set<ChunkCoordIntPair> getExplosionProtectedChunks(UUID party, World world, int x, int z, int radius);
    List<ChunkPosition> filterExplosionAffectedBlocks(UUID party, World world, Explosion explosion, List affectedBlocks, String explosionTypeId);
    HashSet<ChunkPosition> filterExplosionVNTAffectedBlocks(UUID party, World world, ExplosionVNT explosion, HashSet<ChunkPosition> affectedBlocks);
    boolean supportsBunkerBusterTerrain();
    double bunkerBusterResistance(World world, int x, int y, int z, double nativeResistance);
    boolean isBunkerBusterProtected(World world, int x, int y, int z);
    List<ChunkPosition> filterBunkerBusterTerrain(UUID party, World world, Explosion explosion,
            Map<ChunkPosition, Double> damage);
    boolean canIrradiate(UUID party, World world, int chunkX, int chunkZ);
    Set<ChunkCoordIntPair> getRadProtectedChunks(UUID party, World world, int chunkX, int chunkZ, int radius);
    boolean canContaminateChunk(UUID party, World world, int chunkX, int chunkZ);
    Set<ChunkCoordIntPair> getContamProtectedChunks(UUID party, World world, int chunkX, int chunkZ, int radius);
    boolean canCrossContaminate(World world, ChunkCoordIntPair chunk1, ChunkCoordIntPair chunk2);
    boolean canPlaceClaimLockedBlock(UUID party, World world, int x, int y, int z);
    UUID getChunkOwner(World world, ChunkCoordIntPair chunkCoords);
    UUID getPlayerFaction(World world, UUID player);
    boolean registerOrbitalStation(World world, String stationKey, int stationGeneration, UUID ownerFactionId,
                                   int orbitDimensionId, int cellX, int cellZ);
    boolean unregisterOrbitalStation(World world, String stationKey, int stationGeneration);
    boolean registerBreachOutpost(World world, String outpostKey, String targetStationKey, int targetStationGeneration,
                                  UUID attackerFactionId, int orbitDimensionId, int coreChunkX, int coreChunkZ);
    boolean unregisterBreachOutpost(World world, String outpostKey);
    boolean beginBreachHack(World world, UUID playerId, String stationKey, int stationGeneration,
                            int blockX, int blockY, int blockZ);
    String getBreachPhase(World world, String stationKey, int stationGeneration);
    long getBreachHackRemainingMillis(World world, String stationKey, int stationGeneration);
    boolean isBreachSettlementReady(World world, String stationKey, int stationGeneration);
    boolean completeBreachSettlement(World world, String stationKey, int stationGeneration);
    boolean isBreachSettlementComplete(World world, String stationKey, int stationGeneration);
}

final class NoOpIntegrationBackend implements IntegrationBackend {

    public boolean isCombatTagged(World world, UUID player) {
        return false;
    }

    public boolean supportsBunkerBusterTerrain() {
        return false;
    }

    public double bunkerBusterResistance(World world, int x, int y, int z, double nativeResistance) {
        return nativeResistance;
    }

    public boolean isBunkerBusterProtected(World world, int x, int y, int z) {
        return false;
    }

    public List<ChunkPosition> filterBunkerBusterTerrain(UUID party, World world, Explosion explosion,
            Map<ChunkPosition, Double> damage) {
        return Collections.emptyList();
    }

    public boolean canTargetPlayer(UUID party, UUID targetedPlayer, World world) {
        return true;
    }

    public boolean canHarmPlayer(UUID party, UUID targetedPlayer, World world) {
        return true;
    }

    public boolean canTargetChunk(UUID party, World world, ChunkCoordIntPair chunkCoords) {
        return true;
    }

    public boolean canTargetBlock(UUID party, World world, int x, int y, int z) {
        return true;
    }

    public boolean canDetonate(UUID party, World world, int x, int y, int z) {
        return true;
    }

    public boolean canExplodeChunk(UUID party, World world, int chunkX, int chunkZ) {
        return true;
    }

    public Set<ChunkCoordIntPair> getExplosionProtectedChunks(UUID party, World world, int x, int z, int radius) {
        return new HashSet<ChunkCoordIntPair>();
    }

    public List<ChunkPosition> filterExplosionAffectedBlocks(UUID party,
                                                              World world,
                                                              Explosion explosion,
                                                              List affectedBlocks,
                                                              String explosionTypeId) {
        ArrayList<ChunkPosition> result = new ArrayList<ChunkPosition>();
        if (affectedBlocks != null) {
            for (Object object : affectedBlocks) {
                if (object instanceof ChunkPosition) {
                    result.add((ChunkPosition) object);
                }
            }
        }
        return result;
    }

    public HashSet<ChunkPosition> filterExplosionVNTAffectedBlocks(UUID party,
                                                                   World world,
                                                                   ExplosionVNT explosion,
                                                                   HashSet<ChunkPosition> affectedBlocks) {
        HashSet<ChunkPosition> result = new HashSet<ChunkPosition>();
        if (affectedBlocks != null) {
            result.addAll(affectedBlocks);
        }
        return result;
    }

    public boolean canIrradiate(UUID party, World world, int chunkX, int chunkZ) {
        return true;
    }

    public Set<ChunkCoordIntPair> getRadProtectedChunks(UUID party, World world, int chunkX, int chunkZ, int radius) {
        return new HashSet<ChunkCoordIntPair>();
    }

    public boolean canContaminateChunk(UUID party, World world, int chunkX, int chunkZ) {
        return true;
    }

    public Set<ChunkCoordIntPair> getContamProtectedChunks(UUID party, World world, int chunkX, int chunkZ, int radius) {
        return new HashSet<ChunkCoordIntPair>();
    }

    public boolean canCrossContaminate(World world, ChunkCoordIntPair chunk1, ChunkCoordIntPair chunk2) {
        return true;
    }

    public boolean canPlaceClaimLockedBlock(UUID party, World world, int x, int y, int z) {
        return true;
    }

    public UUID getChunkOwner(World world, ChunkCoordIntPair chunkCoords) {
        return null;
    }

    public UUID getPlayerFaction(World world, UUID player) {
        return null;
    }

    public boolean registerOrbitalStation(World world, String stationKey, int stationGeneration, UUID ownerFactionId,
                                          int orbitDimensionId, int cellX, int cellZ) {
        return true;
    }

    public boolean unregisterOrbitalStation(World world, String stationKey, int stationGeneration) {
        return true;
    }

    public boolean registerBreachOutpost(World world, String outpostKey, String targetStationKey,
                                         int targetStationGeneration, UUID attackerFactionId,
                                         int orbitDimensionId, int coreChunkX, int coreChunkZ) {
        return true;
    }

    public boolean unregisterBreachOutpost(World world, String outpostKey) {
        return true;
    }

    public boolean beginBreachHack(World world, UUID playerId, String stationKey, int stationGeneration,
                                   int blockX, int blockY, int blockZ) {
        return false;
    }

    public String getBreachPhase(World world, String stationKey, int stationGeneration) {
        return "";
    }

    public long getBreachHackRemainingMillis(World world, String stationKey, int stationGeneration) {
        return -1L;
    }

    public boolean isBreachSettlementReady(World world, String stationKey, int stationGeneration) {
        return false;
    }

    public boolean completeBreachSettlement(World world, String stationKey, int stationGeneration) {
        return false;
    }

    public boolean isBreachSettlementComplete(World world, String stationKey, int stationGeneration) {
        return false;
    }
}

/**
 * Direct, type-safe WGCore implementation. This class must never be referenced
 * directly by Integrations; it is loaded by name only when the WGCore API is
 * present, keeping the public facade loadable without WGCore at runtime.
 */
final class WGCoreIntegrationBackend implements IntegrationBackend {
    private final com.wdg.wgcore.player.service.CombatTagService combatTags =
            new com.wdg.wgcore.player.service.CombatTagService();

    public boolean isCombatTagged(World world, UUID player) {
        return combatTags.isCombatTagged(world, player);
    }

    static boolean canAttackSatellite(World world, UUID party, UUID satelliteFaction) {
        MinecraftServer server = MinecraftServer.getServer();
        if (server == null || WGCore.instance == null) return false;
        World storage = server.worldServerForDimension(0);
        if (storage == null) return false;
        FactionManager factions = FactionSavedData.get(storage).getFactionManager();
        WarManager wars = WGCore.instance.getWarManager();
        if (factions == null || wars == null || !factions.hasFaction(satelliteFaction)) return false;
        UUID attacker = factions.hasFaction(party) ? party : WGCoreIntegrationAccess.getPlayerFaction(world, party);
        if (attacker == null || attacker.equals(satelliteFaction) || !factions.hasFaction(attacker)) return false;
        // CORE requires a full war in a combat phase. Also exclude post-war vulnerability.
        return wars.getActiveWarBetween(attacker, satelliteFaction) != null
            && wars.canFactionUseHostileDamageAgainstClaim(attacker, satelliteFaction, ClaimData.ClaimType.CORE);
    }

    private final Method terrainImpact = optionalMethod("evaluateTerrainImpact", ExplosionActionContext.class, Map.class);
    private final Method resistanceOverride = optionalMethod("getBlockResistanceOverride",
            World.class, int.class, int.class, int.class, double.class);
    private final Method absoluteProtection = optionalMethod("isExplosionProtectedBlock",
            World.class, int.class, int.class, int.class);

    private static Method optionalMethod(String name, Class<?>... parameters) {
        try {
            return requireMethod(name, parameters);
        } catch (NoSuchMethodException unavailable) {
            return null;
        }
    }

    private static Object invokeTerrainMethod(Method method, Object... args) {
        try {
            return method.invoke(null, args);
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException("WGCore bunker-buster integration failed: " + method.getName(), failure);
        }
    }

    public boolean supportsBunkerBusterTerrain() {
        return terrainImpact != null && resistanceOverride != null && absoluteProtection != null;
    }

    public double bunkerBusterResistance(World world, int x, int y, int z, double nativeResistance) {
        return resistanceOverride == null ? nativeResistance
                : (Double) invokeTerrainMethod(resistanceOverride, world, x, y, z, nativeResistance);
    }

    public boolean isBunkerBusterProtected(World world, int x, int y, int z) {
        return BreachStationComputerInteractionHandler.isLockedTrackedStationComputer(world, x, y, z)
                || (absoluteProtection != null && (Boolean) invokeTerrainMethod(absoluteProtection, world, x, y, z));
    }

    public List<ChunkPosition> filterBunkerBusterTerrain(UUID party, World world, Explosion explosion,
            Map<ChunkPosition, Double> damage) {
        if (!supportsBunkerBusterTerrain()) return Collections.emptyList();
        Map<ChunkPosition, Double> permitted = new LinkedHashMap<>();
        for (Map.Entry<ChunkPosition, Double> entry : damage.entrySet()) {
            ChunkPosition position = entry.getKey();
            if (!BreachStationComputerInteractionHandler.isLockedTrackedStationComputer(
                    world, position.chunkPosX, position.chunkPosY, position.chunkPosZ)) {
                permitted.put(position, entry.getValue());
            }
        }
        if (permitted.isEmpty()) return Collections.emptyList();

        List<ChunkPosition> candidates = new ArrayList<>(permitted.keySet());
        ExplosionActionContext context = new ExplosionActionContext(world,
                MathHelper.floor_double(explosion.explosionX), MathHelper.floor_double(explosion.explosionY),
                MathHelper.floor_double(explosion.explosionZ), explosion, buildExplosionAttribution(party, world),
                "hbm:explosion_vnt", candidates);
        ExplosionDecision decision = (ExplosionDecision) invokeTerrainMethod(terrainImpact, context, permitted);
        if (decision == null || !decision.isExplosionAllowed() || !decision.isBlockDamageAllowed()) {
            return Collections.emptyList();
        }
        return decision.isFiltered() ? decision.getFilteredAffectedBlocks() : candidates;
    }

    WGCoreIntegrationBackend() {
        verifyCompatibility();
    }

    private static void verifyCompatibility() {
        try {
            requireMethod("canTargetPlayer", UUID.class, UUID.class, World.class);
            requireMethod("canHarmPlayer", UUID.class, UUID.class, World.class);
            requireMethod("canTargetChunk", UUID.class, World.class, Integer.TYPE, Integer.TYPE);
            requireMethod("canTargetBlock", UUID.class, World.class, Integer.TYPE, Integer.TYPE, Integer.TYPE);
            requireMethod("canDetonate", UUID.class, World.class, Integer.TYPE, Integer.TYPE, Integer.TYPE);
            requireMethod("canExplodeChunk", UUID.class, World.class, Integer.TYPE, Integer.TYPE);
            requireMethod("getExplosionProtectedChunks", UUID.class, World.class, Integer.TYPE, Integer.TYPE, Integer.TYPE);
            requireMethod("evaluateExplosion", ExplosionActionContext.class);
            requireMethod("canIrradiateChunk", UUID.class, World.class, Integer.TYPE, Integer.TYPE);
            requireMethod("getRadProtectedChunks", UUID.class, World.class, Integer.TYPE, Integer.TYPE, Integer.TYPE);
            requireMethod("canContaminateChunk", UUID.class, World.class, Integer.TYPE, Integer.TYPE);
            requireMethod("getContamProtectedChunks", UUID.class, World.class, Integer.TYPE, Integer.TYPE, Integer.TYPE);
            requireMethod("canCrossContaminate", World.class, ChunkCoordIntPair.class, ChunkCoordIntPair.class);
            requireMethod("canPlaceClaimLockedBlock", UUID.class, World.class, Integer.TYPE, Integer.TYPE);
            requireMethod("getChunkOwner", World.class, Integer.TYPE, Integer.TYPE);
            requireMethod("getPlayerFaction", World.class, UUID.class);
            requireMethod("getFactionName", World.class, UUID.class);
            requireMethod("getReadyBreachTargetStationKey", World.class, UUID.class);
            requireMethod("getReadyBreachTargetStationGeneration", World.class, UUID.class);
            requireMethod("getBreachDriveTargetStationKey", World.class, UUID.class);
            requireMethod("getBreachDriveTargetStationGeneration", World.class, UUID.class);
            requireMethod("getBreachDriveAccessRemainingMillis", World.class, UUID.class, String.class, Integer.TYPE);
            requireMethod("getOrbitalStationOwner", World.class, String.class, Integer.TYPE);
            requireMethod("registerOrbitalStation", World.class, String.class, Integer.TYPE, UUID.class,
                Integer.TYPE, Integer.TYPE, Integer.TYPE);
            requireMethod("unregisterOrbitalStation", World.class, String.class, Integer.TYPE);
            requireMethod("registerBreachOutpost", World.class, String.class, String.class, Integer.TYPE,
                UUID.class, Integer.TYPE, Integer.TYPE, Integer.TYPE);
            requireMethod("unregisterBreachOutpost", World.class, String.class);
            requireMethod("beginBreachHack", World.class, UUID.class, String.class, Integer.TYPE,
                Integer.TYPE, Integer.TYPE, Integer.TYPE);
            requireMethod("getBreachPhase", World.class, String.class, Integer.TYPE);
            requireMethod("getBreachHackRemainingMillis", World.class, String.class, Integer.TYPE);
            requireMethod("isBreachSettlementReady", World.class, String.class, Integer.TYPE);
            requireMethod("completeBreachSettlement", World.class, String.class, Integer.TYPE);
            requireMethod("isBreachSettlementComplete", World.class, String.class, Integer.TYPE);
        } catch (NoSuchMethodException error) {
            throw new IllegalStateException("WGCore integration API is missing a required method.", error);
        }
    }

    private static Method requireMethod(String name, Class<?>... parameterTypes) throws NoSuchMethodException {
        return WGCoreIntegrationAccess.class.getMethod(name, parameterTypes);
    }

    public boolean canTargetPlayer(UUID party, UUID targetedPlayer, World world) {
        return WGCoreIntegrationAccess.canTargetPlayer(party, targetedPlayer, world);
    }

    public boolean canHarmPlayer(UUID party, UUID targetedPlayer, World world) {
        return WGCoreIntegrationAccess.canHarmPlayer(party, targetedPlayer, world);
    }

    public boolean canTargetChunk(UUID party, World world, ChunkCoordIntPair chunkCoords) {
        return WGCoreIntegrationAccess.canTargetChunk(party, world, chunkCoords.chunkXPos, chunkCoords.chunkZPos);
    }

    public boolean canTargetBlock(UUID party, World world, int x, int y, int z) {
        return WGCoreIntegrationAccess.canTargetBlock(party, world, x, y, z);
    }

    public boolean canDetonate(UUID party, World world, int x, int y, int z) {
        return WGCoreIntegrationAccess.canDetonate(party, world, x, y, z);
    }

    public boolean canExplodeChunk(UUID party, World world, int chunkX, int chunkZ) {
        return WGCoreIntegrationAccess.canExplodeChunk(party, world, chunkX, chunkZ);
    }

    public Set<ChunkCoordIntPair> getExplosionProtectedChunks(UUID party, World world, int x, int z, int radius) {
        return WGCoreIntegrationAccess.getExplosionProtectedChunks(party, world, x, z, radius);
    }

    public List<ChunkPosition> filterExplosionAffectedBlocks(UUID party,
                                                              World world,
                                                              Explosion explosion,
                                                              List affectedBlocks,
                                                              String explosionTypeId) {
        if (world == null) {
            return Collections.emptyList();
        }

        List<ChunkPosition> safeAffectedBlocks = new ArrayList<ChunkPosition>();
        if (affectedBlocks != null) {
            for (Object object : affectedBlocks) {
                if (object instanceof ChunkPosition) {
                    ChunkPosition position = (ChunkPosition) object;
                    if (!BreachStationComputerInteractionHandler.isLockedTrackedStationComputer(
                            world, position.chunkPosX, position.chunkPosY, position.chunkPosZ)) {
                        safeAffectedBlocks.add(position);
                    }
                }
            }
        }

        if (safeAffectedBlocks.isEmpty()) {
            return Collections.emptyList();
        }

        ActionAttribution attribution = buildExplosionAttribution(party, world);
        ExplosionActionContext context = new ExplosionActionContext(
            world,
            (int) Math.floor(explosion != null ? explosion.explosionX : 0.0D),
            (int) Math.floor(explosion != null ? explosion.explosionY : 0.0D),
            (int) Math.floor(explosion != null ? explosion.explosionZ : 0.0D),
            explosion,
            attribution,
            explosionTypeId != null && !explosionTypeId.trim().isEmpty()
                ? explosionTypeId
                : "hbm:explosion_nt",
            safeAffectedBlocks
        );

        ExplosionDecision decision = WGCoreIntegrationAccess.evaluateExplosion(context);
        if (decision == null || !decision.isExplosionAllowed() || !decision.isBlockDamageAllowed()) {
            return Collections.emptyList();
        }

        if (decision.isFiltered()) {
            return decision.getFilteredAffectedBlocks();
        }

        return safeAffectedBlocks;
    }

    public HashSet<ChunkPosition> filterExplosionVNTAffectedBlocks(UUID party,
                                                                   World world,
                                                                   ExplosionVNT explosion,
                                                                   HashSet<ChunkPosition> affectedBlocks) {
        HashSet<ChunkPosition> result = new HashSet<ChunkPosition>();
        if (world == null || explosion == null) {
            if (affectedBlocks != null) {
                result.addAll(affectedBlocks);
            }
            return result;
        }

        ArrayList<ChunkPosition> wgcoreInputBlocks = new ArrayList<ChunkPosition>();
        if (affectedBlocks != null && !affectedBlocks.isEmpty()) {
            wgcoreInputBlocks.addAll(affectedBlocks);
        }

        HashSet<ChunkPosition> partialCandidates = collectExplosionVNTPartialCandidates(
            party,
            world,
            explosion,
            explosion.posX,
            explosion.posY,
            explosion.posZ,
            explosion.size
        );

        if (!partialCandidates.isEmpty()) {
            wgcoreInputBlocks.addAll(partialCandidates);
        }

        if (wgcoreInputBlocks.isEmpty()) {
            return result;
        }

        List<ChunkPosition> filteredBlocks = filterExplosionAffectedBlocks(
            party,
            world,
            explosion.compat,
            wgcoreInputBlocks,
            "hbm:explosion_vnt"
        );

        if (filteredBlocks != null) {
            result.addAll(filteredBlocks);
        }

        return result;
    }

    private HashSet<ChunkPosition> collectExplosionVNTPartialCandidates(UUID party,
                                                                        World world,
                                                                        ExplosionVNT explosion,
                                                                        double x,
                                                                        double y,
                                                                        double z,
                                                                        float size) {
        HashSet<ChunkPosition> candidates = new HashSet<ChunkPosition>();
        if (world == null || explosion == null || size <= 0.0F) {
            return candidates;
        }

        int resolution = 16;
        float stepSize = 0.3F;
        Set<ChunkCoordIntPair> protectedChunks = getExplosionProtectedChunks(
            party,
            world,
            (int) x,
            (int) z,
            (int) Math.ceil(size) + 16
        );

        for (int i = 0; i < resolution; ++i) {
            for (int j = 0; j < resolution; ++j) {
                for (int k = 0; k < resolution; ++k) {
                    if (i != 0 && i != resolution - 1
                        && j != 0 && j != resolution - 1
                        && k != 0 && k != resolution - 1) {
                        continue;
                    }

                    double d0 = (double) ((float) i / ((float) resolution - 1.0F) * 2.0F - 1.0F);
                    double d1 = (double) ((float) j / ((float) resolution - 1.0F) * 2.0F - 1.0F);
                    double d2 = (double) ((float) k / ((float) resolution - 1.0F) * 2.0F - 1.0F);
                    double d3 = Math.sqrt(d0 * d0 + d1 * d1 + d2 * d2);
                    if (d3 <= 0.0D) {
                        continue;
                    }

                    d0 /= d3;
                    d1 /= d3;
                    d2 /= d3;

                    float powerRemaining = size;
                    double currentX = x;
                    double currentY = y;
                    double currentZ = z;

                    while (powerRemaining > 0.0F) {
                        int blockX = MathHelper.floor_double(currentX);
                        int blockY = MathHelper.floor_double(currentY);
                        int blockZ = MathHelper.floor_double(currentZ);

                        if (Integrations.isProtected(blockX, blockZ, protectedChunks)) {
                            break;
                        }

                        Block block = world.getBlock(blockX, blockY, blockZ);
                        if (block != null && block.getMaterial() != Material.air) {
                            candidates.add(new ChunkPosition(blockX, blockY, blockZ));
                            float blockResistance = explosion.exploder != null
                                ? explosion.exploder.func_145772_a(explosion.compat, world, blockX, blockY, blockZ, block)
                                : block.getExplosionResistance(explosion.exploder, world, blockX, blockY, blockZ, x, y, z);
                            powerRemaining -= (blockResistance + 0.3F) * stepSize;
                        }

                        currentX += d0 * (double) stepSize;
                        currentY += d1 * (double) stepSize;
                        currentZ += d2 * (double) stepSize;
                        powerRemaining -= stepSize * 0.75F;
                    }
                }
            }
        }

        return candidates;
    }

    private static ActionAttribution buildExplosionAttribution(UUID party, World world) {
        if (party == null) {
            return new ActionAttribution(
                null,
                null,
                null,
                null,
                "hbm",
                ActionSourceType.EXPLOSIVE,
                true,
                null
            );
        }

        UUID factionId = WGCoreIntegrationAccess.getPlayerFaction(world, party);
        if (factionId != null) {
            return ActionAttribution.directPlayer(party, factionId, "hbm", ActionSourceType.EXPLOSIVE);
        }

        return new ActionAttribution(
            null,
            party,
            null,
            party,
            "hbm",
            ActionSourceType.EXPLOSIVE,
            true,
            null
        );
    }

    public boolean canIrradiate(UUID party, World world, int chunkX, int chunkZ) {
        return WGCoreIntegrationAccess.canIrradiateChunk(party, world, chunkX, chunkZ);
    }

    public Set<ChunkCoordIntPair> getRadProtectedChunks(UUID party, World world, int chunkX, int chunkZ, int radius) {
        return WGCoreIntegrationAccess.getRadProtectedChunks(party, world, chunkX, chunkZ, radius);
    }

    public boolean canContaminateChunk(UUID party, World world, int chunkX, int chunkZ) {
        return WGCoreIntegrationAccess.canContaminateChunk(party, world, chunkX, chunkZ);
    }

    public Set<ChunkCoordIntPair> getContamProtectedChunks(UUID party, World world, int chunkX, int chunkZ, int radius) {
        return WGCoreIntegrationAccess.getContamProtectedChunks(party, world, chunkX, chunkZ, radius);
    }

    public boolean canCrossContaminate(World world, ChunkCoordIntPair chunk1, ChunkCoordIntPair chunk2) {
        return WGCoreIntegrationAccess.canCrossContaminate(world, chunk1, chunk2);
    }

    public boolean canPlaceClaimLockedBlock(UUID party, World world, int x, int y, int z) {
        return WGCoreIntegrationAccess.canPlaceClaimLockedBlock(party, world, x, z);
    }

    public UUID getChunkOwner(World world, ChunkCoordIntPair chunkCoords) {
        return WGCoreIntegrationAccess.getChunkOwner(world, chunkCoords.chunkXPos, chunkCoords.chunkZPos);
    }

    public UUID getPlayerFaction(World world, UUID player) {
        return WGCoreIntegrationAccess.getPlayerFaction(world, player);
    }

    public boolean registerOrbitalStation(World world, String stationKey, int stationGeneration, UUID ownerFactionId,
                                          int orbitDimensionId, int cellX, int cellZ) {
        return invokeBoolean(
            "registerOrbitalStation",
            new Class<?>[] { World.class, String.class, Integer.TYPE, UUID.class, Integer.TYPE, Integer.TYPE, Integer.TYPE },
            new Object[] { world, stationKey, stationGeneration, ownerFactionId, orbitDimensionId, cellX, cellZ }
        );
    }

    public boolean unregisterOrbitalStation(World world, String stationKey, int stationGeneration) {
        return invokeBoolean(
            "unregisterOrbitalStation",
            new Class<?>[] { World.class, String.class, Integer.TYPE },
            new Object[] { world, stationKey, stationGeneration }
        );
    }

    public boolean registerBreachOutpost(World world, String outpostKey, String targetStationKey,
                                         int targetStationGeneration, UUID attackerFactionId,
                                         int orbitDimensionId, int coreChunkX, int coreChunkZ) {
        return invokeBoolean(
            "registerBreachOutpost",
            new Class<?>[] { World.class, String.class, String.class, Integer.TYPE, UUID.class, Integer.TYPE, Integer.TYPE, Integer.TYPE },
            new Object[] { world, outpostKey, targetStationKey, targetStationGeneration, attackerFactionId,
                orbitDimensionId, coreChunkX, coreChunkZ }
        );
    }

    public boolean unregisterBreachOutpost(World world, String outpostKey) {
        return invokeBoolean(
            "unregisterBreachOutpost",
            new Class<?>[] { World.class, String.class },
            new Object[] { world, outpostKey }
        );
    }

    public boolean beginBreachHack(World world, UUID playerId, String stationKey, int stationGeneration,
                                   int blockX, int blockY, int blockZ) {
        return invokeBoolean(
            "beginBreachHack",
            new Class<?>[] { World.class, UUID.class, String.class, Integer.TYPE, Integer.TYPE, Integer.TYPE, Integer.TYPE },
            new Object[] { world, playerId, stationKey, stationGeneration, blockX, blockY, blockZ }
        );
    }

    public String getBreachPhase(World world, String stationKey, int stationGeneration) {
        Object result = invoke(
            "getBreachPhase",
            new Class<?>[] { World.class, String.class, Integer.TYPE },
            new Object[] { world, stationKey, stationGeneration }
        );
        return result instanceof String ? (String)result : "";
    }

    public long getBreachHackRemainingMillis(World world, String stationKey, int stationGeneration) {
        Object result = invoke(
            "getBreachHackRemainingMillis",
            new Class<?>[] { World.class, String.class, Integer.TYPE },
            new Object[] { world, stationKey, stationGeneration }
        );
        return result instanceof Number ? ((Number)result).longValue() : -1L;
    }

    public boolean isBreachSettlementReady(World world, String stationKey, int stationGeneration) {
        return invokeBoolean(
            "isBreachSettlementReady",
            new Class<?>[] { World.class, String.class, Integer.TYPE },
            new Object[] { world, stationKey, stationGeneration }
        );
    }

    public boolean completeBreachSettlement(World world, String stationKey, int stationGeneration) {
        return invokeBoolean(
            "completeBreachSettlement",
            new Class<?>[] { World.class, String.class, Integer.TYPE },
            new Object[] { world, stationKey, stationGeneration }
        );
    }

    public boolean isBreachSettlementComplete(World world, String stationKey, int stationGeneration) {
        return invokeBoolean(
            "isBreachSettlementComplete",
            new Class<?>[] { World.class, String.class, Integer.TYPE },
            new Object[] { world, stationKey, stationGeneration }
        );
    }

    private Object invoke(String name, Class<?>[] parameterTypes, Object[] arguments) {
        try {
            return requireMethod(name, parameterTypes).invoke(null, arguments);
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("WGCore integration call failed: " + name, error);
        } catch (RuntimeException error) {
            throw error;
        } catch (LinkageError error) {
            throw Integrations.incompatibleWGCore(error);
        }
    }

    private boolean invokeBoolean(String name, Class<?>[] parameterTypes, Object[] arguments) {
        try {
            Object result = requireMethod(name, parameterTypes).invoke(null, arguments);
            return result instanceof Boolean && ((Boolean)result).booleanValue();
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("WGCore integration call failed: " + name, error);
        } catch (RuntimeException error) {
            throw error;
        } catch (LinkageError error) {
            throw Integrations.incompatibleWGCore(error);
        }
    }
}
