package emu.lunarcore.command.commands;

import java.util.Locale;

import emu.lunarcore.command.Command;
import emu.lunarcore.command.CommandArgs;
import emu.lunarcore.command.CommandHandler;
import emu.lunarcore.game.memoir.MemoirManager;
import emu.lunarcore.game.memoir.MemoirProgress;
import emu.lunarcore.game.player.Player;
import emu.lunarcore.server.packet.send.PacketGetActivityScheduleConfigScRsp;

@Command(
        label = "memoir",
        aliases = {"event", "memoirs"},
        permission = "player.memoir",
        requireTarget = true,
        desc = "/memoir [info | sync | tp <drink|heliobus|museum|aether>] - 常時略伝（大型常設イベント4種）の状態確認・同期・会場ワープ"
)
public class MemoirCommand implements CommandHandler {

    @Override
    public void execute(CommandArgs args) {
        Player target = args.getTarget();
        if (target == null || target.getSession() == null) {
            args.sendMessage("対象プレイヤーがオンラインではありません。");
            return;
        }
        String sub = args.size() > 0 ? args.get(0).toLowerCase(Locale.ROOT) : "info";
        switch (sub) {
            case "info", "status", "list" -> showInfo(args, target);
            case "sync", "refresh" -> {
                target.getMemoirManager().ensureInitialData();
                target.sendPacket(new PacketGetActivityScheduleConfigScRsp(target));
                args.sendMessage("常時略伝4種（杯の中の逸話 / 狐斎志異 / ベロブルグ博物館 / エーテル戦線）のスケジュールを再同期しました。旅記録の『常時略伝』を開き直してください。");
            }
            case "unlock" -> {
                target.getMemoirManager().ensureInitialData();
                int[] preMissions = {1011503, 2011901, 2010203, 8014101, 1021702, 8015191, 1032101, 8021100};
                for (int mid : preMissions) {
                    target.getMissionManager().finishMainMission(mid);
                }
                target.sendPacket(new PacketGetActivityScheduleConfigScRsp(target));
                args.sendMessage("常時略伝4種の前提任務を完了済みにし、スケジュールを再同期しました！旅記録の『常時略伝』から各イベントへ参加できます。");
            }
            case "tp", "warp", "go" -> handleTeleport(args, target);
            default -> showUsage(args);
        }
    }

    private void showInfo(CommandArgs args, Player player) {
        MemoirManager mgr = player.getMemoirManager();
        MemoirProgress p = mgr.getProgress();
        var dm = p.drinkMaker;
        var hb = p.heliobus;
        var ms = p.museum;
        var ad = p.aetherDivide;

        String msg = "【常時略伝（常設大型イベント4種）進行状況】\n"
                + "1. 杯の中の逸話 (DrinkMaker / 50009): Lv." + dm.level + " | チップ " + dm.tips
                + " | レシピ " + dm.unlockedFormulas.size() + "種 | チャレンジ " + dm.clearedChallenges.size() + "済\n"
                + "2. 狐斎志異 (Heliobus / 50006): Phase " + hb.phase + " | Lv." + hb.level
                + " | フォロワー " + hb.fans + " | 投稿 " + hb.posts.size() + "件 | 妖魔術 " + hb.unlockedSkills.size() + "種\n"
                + "3. ベロブルグ歴史文化博物館 (Museum / 50002): Phase " + ms.level + " | 資金 " + ms.funds
                + " | Turn " + ms.curTurn + " | スタッフ " + ms.ownedStaffIds.size() + "名 | 展示品 " + ms.ownedExhibitIds.size() + "点\n"
                + "4. エーテル戦線 (AetherDivide / 50005): トレーナーLv." + ad.trainerLevel
                + " | エーテル体 " + ad.spirits.size() + "体 | チップ " + ad.passiveSkillBag.size()
                + "種 | 挑戦済 " + ad.finishedChallengeIds.size() + "件\n"
                + "※会場ワープ: /memoir tp <drink | heliobus | museum | aether> | スケジュール再同期: /memoir sync";
        args.sendMessage(msg);
    }

    private void handleTeleport(CommandArgs args, Player player) {
        if (args.size() < 2) {
            args.sendMessage("使い方: /memoir tp <drink | heliobus | museum | aether>");
            return;
        }
        String key = args.get(1).toLowerCase(Locale.ROOT);
        int planeId;
        int floorId;
        String label;
        switch (key) {
            case "drink", "drinkmaker", "bar", "杯" -> {
                planeId = 20311;
                floorId = 20311001;
                label = "ホテル・レバリー（夢境 / 杯の中の逸話エリア）";
            }
            case "heliobus", "suien", "fox", "狐" -> {
                planeId = 20223;
                floorId = 20223001;
                label = "綏園（狐斎志異エリア）";
            }
            case "museum", "belobog", "博物館" -> {
                planeId = 10101;
                floorId = 10101001;
                label = "ベロブルグ行政区（歴史文化博物館エリア）";
            }
            case "aether", "aetherdivide", "ether", "エーテル" -> {
                planeId = 20131;
                floorId = 20131001;
                label = "ヤリーロ-VI シルバーメイン禁区（エーテル戦線エリア）";
            }
            default -> {
                args.sendMessage("不明なイベント名です: " + key + " (drink / heliobus / museum / aether から指定してください)");
                return;
            }
        }
        player.loadScene(planeId, floorId, 0, null, null, true);
        args.sendMessage(label + " へワープしました (" + planeId + "/" + floorId + ")。");
    }

    private void showUsage(CommandArgs args) {
        args.sendMessage("【/memoir コマンド一覧】\n"
                + "・/memoir info : 常設大型イベント4種の進行状況を表示\n"
                + "・/memoir sync : 旅記録（常時略伝）のスケジュールをクライアントへ再送信\n"
                + "・/memoir tp <drink | heliobus | museum | aether> : 各イベント会場へワープ");
    }
}
