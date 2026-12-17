package emu.lunarcore.game.gacha;

import java.io.FileReader;
import java.nio.file.*;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

import emu.lunarcore.GameConstants;
import emu.lunarcore.LunarCore;
import emu.lunarcore.data.GameData;
import emu.lunarcore.data.excel.ItemExcel;
import emu.lunarcore.game.avatar.GameAvatar;
import emu.lunarcore.game.enums.ItemMainType;
import emu.lunarcore.game.enums.ItemRarity;
import emu.lunarcore.game.inventory.GameItem;
import emu.lunarcore.game.player.Player;
import emu.lunarcore.proto.GachaItemOuterClass.GachaItem;
import emu.lunarcore.proto.GetGachaInfoScRspOuterClass.GetGachaInfoScRsp;
import emu.lunarcore.proto.ItemListOuterClass.ItemList;
import emu.lunarcore.proto.ItemOuterClass.Item;
import emu.lunarcore.server.game.BaseGameService;
import emu.lunarcore.server.game.GameServer;
import emu.lunarcore.server.packet.GachaAssetAvailability4752;
import emu.lunarcore.server.packet.NativeGachaCatalog4752;
import emu.lunarcore.server.packet.Retcode;
import emu.lunarcore.server.packet.send.PacketDoGachaScRsp;
import emu.lunarcore.util.JsonUtils;
import emu.lunarcore.util.Utils;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.ints.IntList;
import lombok.Getter;

@Getter
public class GachaService extends BaseGameService {
    private final Int2ObjectMap<GachaBanner> gachaBanners;
    private WatchService watchService;
    private Thread watchThread;

    private int[] yellowAvatars = new int[] {1003, 1004, 1101, 1107, 1104, 1209, 1211};
    private int[] yellowWeapons = new int[] {23000, 23002, 23003, 23004, 23005, 23012, 23013};
    private int[] purpleAvatars = new int[] {1001, 1002, 1008, 1009, 1013, 1103, 1105, 1106, 1108, 1109, 1110, 1111, 1201, 1202, 1206, 1207, 1210, 1214, 1215, 1223, 1301, 1312};
    private int[] purpleWeapons = new int[] {21000, 21001, 21002, 21003, 21004, 21005, 21006, 21007, 21008, 21009, 21010, 21011, 21012, 21013, 21014, 21015, 21016, 21017, 21018, 21019, 21020};
    private int[] blueWeapons = new int[] {20000, 20001, 20002, 20003, 20004, 20005, 20006, 20007, 20008, 20009, 20010, 20011, 20012, 20013, 20014, 20015, 20016, 20017, 20018, 20019, 20020};
    private int[] defaultFeaturedIds = new int[] {23002, 1003, 1101, 1104, 23000, 23003};
    
    private static int starglightId = 252;
    private static int embersId = 251;
    /** Silver Companion Spirit (旅伴の銀霊 / 銀の伴星), granted on 8th+ copy of a 5-star character. */
    private static final int SILVER_COMPANION_SPIRIT_ID = 281;
    /** Eligible 5-star characters for Celestial Invitation (星縁の誘い) 7-slot custom loss pool. */
    public static final int[] CELESTIAL_INVITATION_POOL = new int[] {
            1003, 1004, 1101, 1104, 1107, 1209, 1211, // Standard 7
            1102, 1205, 1208,                         // Ver.3.2: Seele, Blade, Fu Xuan
            1221, 1302, 1006                          // Ver.4.2: Yunli, Argenti, Silver Wolf
    };

    public GachaService(GameServer server) {
        super(server);
        this.gachaBanners = new Int2ObjectOpenHashMap<>();
        GachaAssetAvailability4752.initialize();
        
        try {
            this.watch();
        } catch (Exception e) {
            LunarCore.getLogger().error("Watch service error: ", e);
        }
    }

    public int randomRange(int min, int max) {
        return ThreadLocalRandom.current().nextInt(max - min + 1) + min;
    }

    public int getRandom(int[] array) {
        return array[randomRange(0, array.length - 1)];
    }

    private int[] getAllFiveStarAvatars() {
        IntList pool = new IntArrayList();
        for (var entry : GameData.getAvatarExcelMap().values()) {
            int id = entry.getAvatarID();
            if (id < 1000 || id >= 2000) continue;
            ItemExcel item = GameData.getItemExcelMap().get(id);
            if (item != null && item.getItemMainType() == ItemMainType.AvatarCard && item.getRarity() == ItemRarity.SuperRare) {
                pool.add(id);
            }
        }
        return pool.isEmpty() ? this.yellowAvatars : pool.toIntArray();
    }

    private int[] getAllFiveStarWeapons() {
        IntList pool = new IntArrayList();
        for (var entry : GameData.getEquipExcelMap().values()) {
            int id = entry.getEquipmentID();
            ItemExcel item = GameData.getItemExcelMap().get(id);
            if (item != null && item.getItemMainType() == ItemMainType.Equipment && item.getRarity() == ItemRarity.SuperRare) {
                pool.add(id);
            }
        }
        return pool.isEmpty() ? this.yellowWeapons : pool.toIntArray();
    }

    private int[] filterFiveStar(int[] ids) {
        if (ids == null || ids.length == 0) return new int[0];
        IntList filtered = new IntArrayList();
        for (int id : ids) {
            ItemExcel item = GameData.getItemExcelMap().get(id);
            if (item == null || (item.getRarity() == ItemRarity.SuperRare
                    && (item.getItemMainType() == ItemMainType.AvatarCard || item.getItemMainType() == ItemMainType.Equipment))) {
                filtered.add(id);
            }
        }
        return filtered.toIntArray();
    }
    
    private String getBannerFileName() {
        return LunarCore.getConfig().getDataDir() + "/Banners.json";
    }
    
    public void watch() throws Exception {
        // Load banners first
        this.loadBanners();
        
        // Create watch service
        this.watchService = FileSystems.getDefault().newWatchService();
        Path watchPath = Paths.get(LunarCore.getConfig().getDataDir());
        watchPath.register(watchService, StandardWatchEventKinds.ENTRY_CREATE, StandardWatchEventKinds.ENTRY_MODIFY, StandardWatchEventKinds.ENTRY_DELETE);

        // Start watch thread
        this.watchThread = new Thread(() -> {
            WatchKey key = null;
            try {
                while ((key = watchService.take()) != null) {
                    for (var event : key.pollEvents()) {
                        if (event.context() == null) {
                            continue;
                        }
                        
                        if (event.context() instanceof Path path && path.toString().equals("Banners.json")) {
                            loadBanners();
                        }
                    }
                    
                    key.reset();
                }
            } catch (Exception e) {
                LunarCore.getLogger().error("Watch service thread error: ", e);
            }
        });
        this.watchThread.start();
    }

    public synchronized void loadBanners() {
        this.getGachaBanners().clear();
        
        try (FileReader fileReader = new FileReader(getBannerFileName())) {
            List<GachaBanner> banners = JsonUtils.loadToList(fileReader, GachaBanner.class);
            for (GachaBanner banner : banners) {
                getGachaBanners().put(banner.getId(), banner);
            }
        } catch (Exception e) {
            LunarCore.getLogger().warn("Error loading gacha banners: ", e);
        }

        // Provide the verified native novice banner (4001) in memory when absent from Banners.json
        // without mutating existing runtime data files.
        if (!getGachaBanners().containsKey(4001) && isNativeAvailableSafe(4001)) {
            GachaBanner novice = new GachaBanner().createBanner(
                    4001, GachaType.Newbie, 0, 1924992000, this.yellowAvatars, this.purpleAvatars, 50);
            getGachaBanners().put(4001, novice);
        }
    }

    private boolean isNativeAvailableSafe(int gachaId) {
        try {
            return NativeGachaCatalog4752.isAvailable(gachaId);
        } catch (IllegalStateException ignored) {
            // Standalone unit tests that do not load GachaBasicInfo fall back to configured banners.
            return true;
        }
    }

    public synchronized void doPulls(Player player, int gachaId, int times) {
        // Sanity checks
        if (times != 10 && times != 1) return;
        
        // Prevent player from using gacha if they are at max light cones
        if (player.getInventory().getTabByItemType(ItemMainType.Equipment).getSize() >= player.getInventory().getTabByItemType(ItemMainType.Equipment).getMaxCapacity()) {
            player.sendPacket(new PacketDoGachaScRsp(Retcode.EQUIPMENT_EXCEED_LIMIT));
            return;
        }

        // Get banner and verify native client availability
        GachaBanner banner = this.getGachaBanners().get(gachaId);
        if (banner == null || !isNativeAvailableSafe(gachaId)) {
            player.sendPacket(new PacketDoGachaScRsp(Retcode.GACHA_ID_NOT_EXIST));
            return;
        }

        boolean isNewbie = banner.getGachaType() == GachaType.Newbie;
        if (isNewbie) {
            if ((times != 10 && times != 1) || player.getGachaInfo().getNewbiePulls() + times > 50) {
                player.sendPacket(new PacketDoGachaScRsp(Retcode.FAIL));
                return;
            }
        }

        int ticketCost = (isNewbie && times == 10) ? 8 : times;

        // Spend currency
        if (banner.getGachaType().getCostItem() > 0) {
            GameItem costItem = player.getInventory().getMaterialByItemId(banner.getGachaType().getCostItem());
            if (costItem == null || costItem.getCount() < ticketCost) {
                player.sendPacket(new PacketDoGachaScRsp(Retcode.FAIL));
                return;
            }

            player.getInventory().removeItem(costItem, ticketCost);
        }
        
        // Add gacha ceiling / newbie pull counter
        if (banner.getGachaType() == GachaType.Normal) {
            player.getGachaInfo().addCeilingNum(times);
        } else if (isNewbie) {
            player.getGachaInfo().addNewbiePulls(times);
        }

        // Roll (100% 5-star Character or 5-star Light Cone only; zero 3-star/4-star drops)
        PlayerGachaBannerInfo gachaInfo = player.getGachaInfo().getBannerInfo(banner.getGachaType());
        IntList wonItems = new IntArrayList(times);

        boolean isWeaponBanner = banner.getGachaType().isWeaponBanner();
        boolean isNormalBanner = banner.getGachaType() == GachaType.Normal;
        int[] allFiveStarAvatars = this.getAllFiveStarAvatars();
        int[] allFiveStarWeapons = this.getAllFiveStarWeapons();
        int[] validRateUp5 = isNormalBanner ? new int[0] : this.filterFiveStar(banner.getRateUpItems5());

        for (int i = 0; i < times; i++) {
            int itemId = 0;

            if (isNewbie) {
                itemId = getRandom(allFiveStarAvatars);
                player.getGachaInfo().setNewbieFiveStarClaimed(true);
            } else if (validRateUp5.length > 0) {
                int eventChance = this.randomRange(1, 100);
                int featuredRate = banner.getEventChance() > 0 ? banner.getEventChance() : (isWeaponBanner ? 75 : 50);

                if (eventChance <= featuredRate || gachaInfo.getFailedFeaturedItemPulls() >= 1) {
                    itemId = getRandom(validRateUp5);
                    gachaInfo.setFailedFeaturedItemPulls(0);
                } else {
                    // Lost the 50/50 or 75/25: next 5-star is guaranteed featured
                    gachaInfo.addFailedFeaturedItemPulls(1);
                }
            }

            if (itemId == 0) {
                int typeChance = this.randomRange(banner.getGachaType().getMinItemType(), banner.getGachaType().getMaxItemType());
                if (typeChance == 1) {
                    // Use customized 7-character Celestial Invitation loss pool on Event Character Warp if configured
                    var customPool = player.getGachaInfo().getCustomLossPool();
                    if (banner.getGachaType() == GachaType.AvatarUp && customPool.size() == 7) {
                        itemId = customPool.get(randomRange(0, customPool.size() - 1));
                    } else {
                        itemId = getRandom(allFiveStarAvatars);
                    }
                } else {
                    itemId = getRandom(allFiveStarWeapons);
                }
            }

            // Guarantee strictly 5-star (SuperRare) character or light cone
            ItemExcel rolledExcel = GameData.getItemExcelMap().get(itemId);
            if (rolledExcel != null && (rolledExcel.getRarity() != ItemRarity.SuperRare
                    || (rolledExcel.getItemMainType() != ItemMainType.AvatarCard
                        && rolledExcel.getItemMainType() != ItemMainType.Equipment))) {
                itemId = isWeaponBanner ? getRandom(allFiveStarWeapons) : getRandom(allFiveStarAvatars);
            }

            // Pity
            gachaInfo.addPity4(1);
            gachaInfo.setPity5(0);

            // Add winning item
            wonItems.add(itemId);
        }

        // Add to character
        List<GachaItem> list = new ArrayList<>();
        int stardust = 0, starglitter = 0, silverSpirits = 0;

        for (int itemId : wonItems) {
            ItemExcel itemData = GameData.getItemExcelMap().get(itemId);
            if (itemData == null) {
                continue;
            }

            // Create gacha item
            GachaItem gachaItem = GachaItem.newInstance();
            gachaItem.setTransferItemList(ItemList.newInstance());
            gachaItem.setTokenItem(ItemList.newInstance());
            int addStardust = 0, addStarglitter = 0, addSilverSpirit = 0;

            // Dupe check
            if (itemData.getItemMainType() == ItemMainType.AvatarCard) {
                int avatarId = itemData.getId();
                GameAvatar avatar = player.getAvatars().getAvatarById(avatarId);
                if (avatar != null) {
                    int dupeLevel = avatar.getRank();
                    int dupeItemId = avatar.getExcel().getRankUpItemId(); 
                    GameItem dupeItem = player.getInventory().getMaterialByItemId(avatar.getExcel().getRankUpItemId());
                    if (dupeItem != null) {
                        dupeLevel += dupeItem.getCount();
                    }

                    if (dupeLevel < 6) {
                        // Not max const: 4-star -> 8 Starlight, 5-star -> 40 Starlight + Eidolon
                        addStarglitter = 8;
                        gachaItem.getTransferItemList().addItemList(Item.newInstance().setItemId(dupeItemId).setNum(1));
                        player.getInventory().addItem(dupeItemId, 1);
                    } else {
                        // Max rank (8th+ copy): 4-star -> 20 Starlight, 5-star -> 100 Starlight + 1 Silver Companion Spirit
                        addStarglitter = 20;
                        if (itemData.getRarity() == ItemRarity.SuperRare && GameData.getItemExcelMap().containsKey(SILVER_COMPANION_SPIRIT_ID)) {
                            addSilverSpirit = 1;
                        }
                    }

                    if (itemData.getRarity() == ItemRarity.SuperRare) {
                        addStarglitter *= 5;
                    }
                } else {
                    // New
                    gachaItem.setIsNew(true);
                }
            } else {
                // Is weapon
                switch (itemData.getRarity()) {
                    case SuperRare:
                        addStarglitter = 40;
                        break;
                    case VeryRare:
                        addStarglitter = 8;
                        break;
                    case Rare:
                        addStardust = 20;
                        break;
                    default:
                        break;
                }
            }

            // Create item
            GameItem item = new GameItem(itemData);
            gachaItem.setGachaItem(item.toProto());
            player.getInventory().addItem(item);

            // Add embers/starlight/silver companion spirit
            stardust += addStardust;
            starglitter += addStarglitter;
            silverSpirits += addSilverSpirit;

            if (addStardust > 0) {
                gachaItem.getTokenItem().addItemList(Item.newInstance().setItemId(embersId).setNum(addStardust));
            }
            if (addStarglitter > 0) {
                gachaItem.getTokenItem().addItemList(Item.newInstance().setItemId(starglightId).setNum(addStarglitter));
            }
            if (addSilverSpirit > 0) {
                gachaItem.getTokenItem().addItemList(Item.newInstance().setItemId(SILVER_COMPANION_SPIRIT_ID).setNum(addSilverSpirit));
            }
            
            // Add to gacha item list rsp
            list.add(gachaItem);
        }

        // Add stardust/starglitter/silver companion spirits
        if (stardust > 0) {
            player.getInventory().addItem(embersId, stardust);
        }
        if (starglitter > 0) {
            player.getInventory().addItem(starglightId, starglitter);
        }
        if (silverSpirits > 0) {
            player.getInventory().addItem(SILVER_COMPANION_SPIRIT_ID, silverSpirits);
        }

        // Persist updated pity, ceiling, newbie count, and granted rewards.
        player.save();

        // Packets
        player.sendPacket(new PacketDoGachaScRsp(player, banner, times, list));
    }
    
    public List<GameItem> exchangeGachaCeiling(Player player, int avatarId) {
        // Sanity check
        if (player.getGachaInfo().getCeilingNum() < GameConstants.GACHA_CEILING_MAX || player.getGachaInfo().isCeilingClaimed()) {
            return null;
        }
        
        // Make sure the player is getting a valid avatar
        if (!Utils.arrayContains(this.getYellowAvatars(), avatarId)) {
            return null;
        }
        
        // Add items
        List<GameItem> items = new ArrayList<>();
        
        if (player.getAvatars().hasAvatar(avatarId)) {
            // Add eidolon if player already has the avatar
            items.add(new GameItem(avatarId + 10000));
        } else {
            items.add(new GameItem(avatarId));
        }
        
        player.getInventory().addItems(items);
        player.getGachaInfo().setCeilingClaimed(true);
        player.save();
        
        return items;
    }

    public synchronized GetGachaInfoScRsp toProto(Player player) {
        var proto = GetGachaInfoScRsp.newInstance();

        for (GachaBanner banner : getGachaBanners().values()) {
            proto.addGachaInfoList(banner.toProto(this, player));
        }

        return proto;
    }
}
