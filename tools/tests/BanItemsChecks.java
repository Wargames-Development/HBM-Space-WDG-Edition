import com.hbm.config.BanItemsConfig;
import com.hbm.config.BanItems;
import com.hbm.entity.mob.*;
import com.hbm.entity.mob.botprime.*;
import net.minecraft.entity.Entity;
import net.minecraftforge.common.config.Configuration;
import java.io.File;
import java.nio.file.Files;

public class BanItemsChecks {
    private static int checks;
    private static void check(boolean value, String name) {
        if(!value) throw new AssertionError(name);
        checks++;
    }
    public static void main(String[] args) throws Exception {
        Class<?>[] blocked = { EntityHunterChopper.class, EntityUFO.class,
            EntityBFAngel.class, EntityBOTPrimeHead.class, EntityBOTPrimeBody.class };
        for(Class<?> type : blocked)
            check(BanItemsConfig.isSelectedBossType(type.asSubclass(Entity.class)), "selected boss " + type.getName());
        check(!BanItemsConfig.isSelectedBossType(EntityDuck.class), "ordinary duck remains");
        check(!BanItemsConfig.isSelectedBossType(EntityCreeperNuclear.class), "nuclear creeper and retained ammo drop remain");
        check(!BanItemsConfig.isSelectedBossType(net.minecraft.entity.boss.EntityDragon.class), "vanilla boss remains");
        check(!BanItemsConfig.isSelectedBossType(EntityMaskMan.class), "unselected boss remains");
        check(!BanItemsConfig.blocksSpawn(null), "null entity is not a spawn");
        File directory = Files.createTempDirectory("hbm-banitems-config-").toFile();
        File path = new File(directory, "hbm.cfg");
        java.lang.reflect.Field home = cpw.mods.fml.relauncher.FMLInjectionData.class.getDeclaredField("minecraftHome");
        home.setAccessible(true);
        Object previousHome = home.get(null);
        home.set(null, directory);
        try {
            Configuration config = new Configuration(path);
            BanItemsConfig.loadFromConfig(config);
            check(!BanItems.disabledName("hbm:item.gun_flaregun"), "flare gun remains enabled by default for artillery flares");
            check(BanItems.supportedRegistrationNames().contains("hbm:item.gun_flaregun"), "legacy flare gun config remains supported");
            for(String name : new String[]{"lunge_mine", "wings_limp", "zirconium_legs"})
                check(BanItems.disabledName("hbm:item." + name), "default ban " + name);
            for(String set : new String[]{"hev", "dnt", "ajro", "ncrpa", "t51", "ajr"})
                for(String part : new String[]{"helmet", "plate", "legs", "boots"})
                    check(BanItems.disabledName("hbm:item." + set + "_" + part), "default ban " + set + "_" + part);
            check(!BanItems.disabledName("hbm:item.insert_cmb"), "CMB insert enabled by default");
            check(BanItems.disabledName("hbm:tile.mine_shrap"), "shrapnel mine banned by default");
            check(BanItems.supportedRegistrationNames().contains("hbm:item.insert_cmb"), "CMB insert remains configurable");
            String[] initialNames = config.get("wdg_banitems", "disabledRegistrations", new String[0]).getStringList();
            String[] legacyNames = java.util.Arrays.copyOf(initialNames, initialNames.length + 1);
            legacyNames[initialNames.length] = "hbm:item.gun_flaregun";
            config.get("wdg_banitems", "disabledRegistrations", initialNames).set(legacyNames);
            BanItems.load(config);
            check(BanItems.disabledName("hbm:item.gun_flaregun"), "legacy config still loads with explicit flare gun ban");
            config.get("wdg_banitems", "disabledRegistrations", initialNames).set(initialNames);
            BanItems.load(config);
            check(!BanItems.disabledName("hbm:item.gun_flaregun"), "removing legacy flare gun ban restores availability");
            Configuration legacy = new Configuration(path);
            String[] oldSelection = {"hbm:item.insert_cmb", "hbm:item.gun_flaregun"};
            legacy.get("wdg_banitems", "disabledRegistrations", oldSelection).set(oldSelection);
            BanItems.load(legacy);
            check(BanItems.disabledName("hbm:item.gun_flaregun") && !BanItems.disabledName("hbm:item.ammo_bag"), "keep unrelated custom settings");
            check(!BanItems.disabledName("hbm:item.insert_cmb"), "remove old insert ban");
            check(legacy.get("wdg_banitems", "disabledRegistrations", oldSelection).getStringList().length == 29, "add exactly 28 bans");
            check(BanItems.disabledName("hbm:tile.mine_shrap"), "migrate shrapnel mine ban");
            legacy.get("wdg_banitems", "disabledRegistrations", oldSelection).set(oldSelection);
            legacy.save();
            Configuration edited = new Configuration(path);
            edited.load();
            BanItems.load(edited);
            check(BanItems.disabledName("hbm:item.insert_cmb") && !BanItems.disabledName("hbm:item.wings_limp") && !BanItems.disabledName("hbm:tile.mine_shrap"), "migration runs only once");
            config.get("wdg_banitems", "disabledRegistrations", initialNames).set(new String[]{"hbm:item.unreviewed_example"});
            boolean rejected = false;
            try { BanItems.load(config); }
            catch(IllegalArgumentException expected) { rejected = expected.getMessage().contains("Remove this entry") && expected.getMessage().contains("no audited removal hook"); }
            check(rejected, "unsupported names produce actionable startup error");
            config.get("wdg_banitems", "disabledRegistrations", initialNames).set(initialNames);
            BanItems.load(config);
            check(BanItemsConfig.disableSelectedBosses, "boss suppression default");
            check(BanItemsConfig.disableSelectedBossRewards, "reward suppression default");
            check(BanItemsConfig.disableSmeltingBonusItems, "bonus suppression default");
            config.get("wdg_banitems", "disableSelectedBosses", true).set(false);
            config.get("wdg_banitems", "disableSelectedBossRewards", true).set(false);
            config.get("wdg_banitems", "disableSmeltingBonusItems", true).set(false);
            config.save();
            Configuration restored = new Configuration(path);
            restored.load();
            BanItemsConfig.loadFromConfig(restored);
            check(!BanItemsConfig.disableSelectedBosses, "boss suppression reversible after reload");
            check(!BanItemsConfig.disableSelectedBossRewards, "reward suppression reversible after reload");
            check(!BanItemsConfig.disableSmeltingBonusItems, "bonus suppression reversible after reload");
        } finally {
            home.set(null, previousHome);
            Files.deleteIfExists(path.toPath());
            Files.delete(directory.toPath());
        }
        System.out.println("PASS: " + checks + " BanItems policy assertions");
    }
}
