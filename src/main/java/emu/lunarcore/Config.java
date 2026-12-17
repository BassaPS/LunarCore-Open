package emu.lunarcore;

import java.util.Date;
import java.util.List;
import java.util.Set;

import com.google.gson.annotations.SerializedName;

import emu.lunarcore.data.common.ItemParam;
import lombok.Getter;

@Getter
public class Config {
    public DatabaseInfo accountDatabase = new DatabaseInfo();
    public DatabaseInfo gameDatabase = new DatabaseInfo();
    public InternalMongoInfo internalMongoServer = new InternalMongoInfo();
    public boolean useSameDatabase = true;

    public KeystoreInfo keystore = new KeystoreInfo();

    public HttpServerConfig httpServer = new HttpServerConfig(21000);
    public GameServerConfig gameServer = new GameServerConfig(23301);
    
    public ServerOptions serverOptions = new ServerOptions();
    public ServerTime serverTime = new ServerTime();
    public ServerRates serverRates = new ServerRates();
    public LogOptions logOptions = new LogOptions();
    public LoginOptions loginOptions = new LoginOptions();
    public SrToolsOptions srTools = new SrToolsOptions();
    public RegisterBridgeOptions registerBridge = new RegisterBridgeOptions();

    public RegisterBridgeOptions getRegisterBridge() {
        if (registerBridge == null) {
            registerBridge = new RegisterBridgeOptions();
        }
        return registerBridge;
    }

    public String resourceDir = "./resources";
    public String dataDir = "./data";

    @Getter
    public static class RegisterBridgeOptions {
        public boolean enabled = true;
        public String bridgeSecret = "";
        public boolean allowLoopbackWithoutSecret = true;
        public boolean requireDeviceId = true;
        public boolean allowLauncherTokenLogin = true;
        public String launcherAuthVerifyUrl = "https://register.bassaps.com/api/launcher/me";
        public List<Integer> adminUids = List.of();
        public String adminApiKey = "";
    }

    @Getter
    public static class SrToolsOptions {
        public boolean enabled = false;
        public boolean allowRemote = false;
        public boolean buildsOnly = true;
        public String credentialFile = "./data/srtools-access.json";
    }

    @Getter
    public static class DatabaseInfo {
        public String uri = "mongodb://localhost:27017";
        public String collection = "lunarcore";
        public boolean useInternal = true;
    }

    @Getter
    public static class InternalMongoInfo {
        public String address = "localhost";
        public int port = 27017;
        public String filePath = "database.mv";
    }

    @Getter
    public static class KeystoreInfo {
        public String path = "./keystore.p12";
        public String password = "";
    }

    @Getter
    private static class ServerConfig {
        public String bindAddress = "0.0.0.0";
        @SerializedName(value = "bindPort", alternate = {"port"})
        public int bindPort;
        
        // Will return bindAddress if publicAddress is null
        public String publicAddress = "127.0.0.1";
        // Will return bindPort if publicPort is null
        public Integer publicPort;
        
        public ServerConfig(int port) {
            this.bindPort = port;
        }
        
        public String getPublicAddress() {
            if (this.publicAddress != null && !this.publicAddress.isEmpty()) {
                return this.publicAddress;
            }
            
            return this.bindAddress;
        }
        
        public int getPublicPort() {
            if (this.publicPort != null && this.publicPort != 0) {
                return this.publicPort;
            }
            
            return this.bindPort;
        }
    }
    
    @Getter
    public static class HttpServerConfig extends ServerConfig {
        public boolean useSSL = false;
        public long regionListRefresh = 60_000; // Time in milliseconds to wait before refreshing region list cache again

        public HttpServerConfig(int port) {
            super(port);
        }
        
        public String getDisplayAddress() {
            return (useSSL ? "https" : "http") + "://" + getPublicAddress() + ":" + getPublicPort();
        }
    }

    @Getter
    public static class GameServerConfig extends ServerConfig {
        public String id = "bassaps";
        public String name = "bassaps";
        public String description = "BassaPS Private Server";
        public int kcpInterval = 40;
        public Integer kcpTimeout = 30;

        public GameServerConfig(int port) {
            super(port);
        }
        
        public int getKcpTimeout() {
            return kcpTimeout.intValue();
        }
    }
    
    @Getter 
    public static class ServerTime {
        public boolean spoofTime = false;
        public Date spoofDate = new Date(1705276800000L); // January 15, 2024 12:00:00 AM (GMT)
    }
    
    @Getter
    public static class ServerOptions {
        public boolean autoCreateAccount = true;
        public int sceneMaxEntites = 500;
        public int maxCustomRelicLevel = 15; // Maximum level of a relic that the player can create with the /give command
        public boolean unlockAllChallenges = true;
        // Explicit private-server policy: mark universe-mode tutorials complete without granting their rewards.
        public boolean completeUniverseTutorials = false;
        public boolean spendStamina = true;
        public int staminaRecoveryRate = 5 * 60;
        public int staminaReserveRecoveryRate = 18 * 60;
        public int startTrailblazerLevel = 1; // Starting trailblazer level for new players
        public boolean autoUpgradeWorldLevel = true; // Automatically upgrades world level when the player reaches a certain TB level
        public String language = "EN";
        public Set<String> defaultPermissions = Set.of("*");
        public int maxPlayers = -1;
        public ServerProfile serverFriendInfo = new ServerProfile();
        public WelcomeMail welcomeMail = new WelcomeMail();
        public WatermarkConfig watermark = new WatermarkConfig();

        public WatermarkConfig getWatermark() {
            if (watermark == null) {
                watermark = new WatermarkConfig();
            }
            return watermark;
        }
        
        public int getStaminaRecoveryRate() {
            return staminaRecoveryRate > 0 ? staminaRecoveryRate : 1;
        }
        
        public int getStaminaReserveRecoveryRate() {
            return staminaReserveRecoveryRate > 0 ? staminaReserveRecoveryRate : 1;
        }
    }
    
    @Getter
    public static class WatermarkConfig {
        public boolean enabled = true;
        public String line1Template = "{nickname}｜BASSAPS";
        public String line2Template = "{version}｜UID:{uid}";
        public int fontSize = 76;
        public boolean useGradient = true;
        public String gradientStartColor = "#54C3F7";
        public String gradientEndColor = "#C673AA";
    }

    @Getter
    public static class ServerRates {
        public double exp = 1.0;
        public double credit = 1.0;
        public double jade = 1.0;
        public double material = 1.0;
        public double equip = 1.0;
    }
    
    @Getter
    public static class ServerProfile {
        public String name = "BASSAPS";
        public String signature = "/help でコマンド一覧、/id でID検索";
        public int level = 70;
        public int headIcon = 200150;
        public int headIconFrameId = 226004;
        public int personalCardId = 253003;
        public int chatBubbleId = 220000;
        public List<ServerDisplayAvatar> displayAvatars = List.of(new ServerDisplayAvatar(1307, 80), new ServerDisplayAvatar(1217, 80));
        
        @Getter
        public static class ServerDisplayAvatar {
            public int avatarId;
            public int level;
            
            public ServerDisplayAvatar(int avatarId, int level) {
                this.avatarId = avatarId;
                this.level = level;
            }
        }
    }
    
    @Getter
    public static class WelcomeMail {
        public String title;
        public String sender;
        public String content;
        public List<ItemParam> attachments;
        
        public WelcomeMail() {
            this.title = "BASSAPS へようこそ！";
            this.sender = "bassaps";
            this.content = "開拓者様、BASSAPS サーバーへようこそ！\n\n"
                    + "星穹列車の旅をサポートするため、スタートダッシュ用の物資をお届けします。\n"
                    + "ゲーム内のチャット欄にいる「bassaps」にコマンドを送ることで、育成・装備・装飾などを自由に調整できます。\n\n"
                    + "【おすすめコマンド】\n"
                    + "・/help … コマンド一覧を表示\n"
                    + "・/id <キーワード> … キャラ・光円錐・アイテムIDを日本語検索\n"
                    + "・/cosmetic … スマホ壁紙・吹き出し・フレーム・開拓コーデ等を全解放\n"
                    + "・/craft … 遺物合成・リロール素材を一括付与\n"
                    + "・/jade … 星玉＆跳躍チケットを補充\n"
                    + "・/maxavatar … 編成キャラのLv・軌跡・星魂を最大強化\n"
                    + "・/bp max ＋ /time bp … ナナシの勲功をLv.70＆プレミアム解放\n\n"
                    + "エンドコンテンツ（忘却の庭・虚構叙事・末日の幻影・異相の仲裁）や SRTools 連携もぜひお楽しみください！";
            this.attachments = List.of(
                new ItemParam(2, 1000000),
                new ItemParam(1, 16000),
                new ItemParam(101, 100),
                new ItemParam(102, 100),
                new ItemParam(235, 2000),
                new ItemParam(236, 10)
            );
        }
    }
    
    @Getter
    public static class LogOptions {
        public boolean commands = true;
        public boolean connections = true;
        public boolean packets = false;
        public boolean filterLoopingPackets = false;
    }
    
    @Getter
    public static class LoginOptions {
        public String accountName = "player";
    }

    public void validate() {
        if (this.gameServer.kcpTimeout == null) {
            this.gameServer.kcpTimeout = 30;
        }
    }

}
