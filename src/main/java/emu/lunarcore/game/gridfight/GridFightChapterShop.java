package emu.lunarcore.game.gridfight;

import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import static emu.lunarcore.game.gridfight.GridFightCatalog.*;
import static emu.lunarcore.game.gridfight.GridFightProgress.*;
import static emu.lunarcore.game.gridfight.GridFightInvestments.*;

/** A saved, distinct-cost shop generated on acquisition and once per later chapter. */
final class GridFightChapterShop {
    private GridFightChapterShop() {}

    private static List<Integer> pool(Run run,GridFightEngine engine,int cost) {
        return engine.data().rolePool.stream()
                .filter(id->number(engine.data().roles.get(id),"Rarity")==cost&&!excludedFromShop(run,id))
                .distinct().sorted().toList();
    }

    static boolean supported(Run run,GridFightEngine engine,int id,JsonObject rule) {
        int count=value(engine,id,rule,"count"),cost=value(engine,id,rule,"cost");
        return count>0&&count<=engine.data().constant("GridFight_CardNumberPerRefresh")
                &&cost>=1&&cost<=5&&value(engine,id,rule,"gold")>=0&&pool(run,engine,cost).size()>=count;
    }

    static boolean generate(Run run,GridFightEngine engine,int id,JsonObject rule) {
        var node=engine.node(run);if(node==null)return false;
        var receipt=state(run,id);if(receipt.lastShopChapter>=node.chapter())return false;
        if(!supported(run,engine,id,rule))throw new IllegalStateException("Chapter shop has insufficient eligible roles");
        int balance=Math.addExact(run.gold,value(engine,id,rule,"gold"));
        var candidates=new ArrayList<>(pool(run,engine,value(engine,id,rule,"cost")));
        var goods=new ArrayList<Goods>();
        for(int i=0;i<value(engine,id,rule,"count");i++){
            var item=new Goods();item.roleId=candidates.remove(GridFightEngine.next(run,candidates.size()));
            item.price=engine.data().price(item.roleId,1,false);goods.add(item);
        }
        run.shop=goods;run.gold=balance;receipt.lastShopChapter=node.chapter();
        // Chapter entry precedes the round-open RPC. Preserve this concrete roll across that RPC/reconnect.
        // Acquisition occurs after round-open and needs no exemption for the following node.
        receipt.preparedShopNode=run.phase==GridFightEngine.ROUND?run.node:-1;
        return true;
    }

    static void nodeEntered(Run run,GridFightEngine engine,int id,JsonObject rule,Node previous) {
        var current=engine.node(run);if(previous==null||current==null||previous.chapter()==current.chapter())return;
        var before=copy(run);if(generate(run,engine,id,rule))run.investmentEffects.add(new Effect(id,before,copy(run)));
    }

    static boolean consumePrepared(Run run) {
        boolean prepared=false;
        for(var receipt:run.investmentStates){
            if(receipt.preparedShopNode==run.node)prepared=true;
            receipt.preparedShopNode=-1;
        }
        return prepared;
    }
}
