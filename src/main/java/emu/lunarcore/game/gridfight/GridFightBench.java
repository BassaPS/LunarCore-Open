package emu.lunarcore.game.gridfight;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import static emu.lunarcore.game.gridfight.GridFightCatalog.*;
import static emu.lunarcore.game.gridfight.GridFightProgress.*;
import static emu.lunarcore.game.gridfight.GridFightInvestments.*;

/** Temporary bench limits never delete already-owned overflow roles or forge offers. */
final class GridFightBench {
    private GridFightBench() {}
    private static InvestmentState active(Run run,GridFightEngine engine) {
        for(var state:run.investmentStates){var rule=economy(state.id);
            if(rule!=null&&"BenchLimit".equals(rule.get("kind").getAsString())&&state.nodes<value(engine,state.id,rule,"nodes"))return state;
        }return null;
    }
    static boolean limited(Run run,GridFightEngine engine){return active(run,engine)!=null;}
    static int capacity(Run run,GridFightEngine engine){var state=active(run,engine);return state==null?engine.data().constant("GridFight_Bench_AvatarNum"):value(engine,state.id,economy(state.id),"count");}

    private record Member(int position,int id,Role role,Forge forge) {
        void move(int position){if(role!=null)role.position=position;else forge.position=position;}
    }
    static boolean compact(Run run,GridFightEngine engine) {
        if(!limited(run,engine))return false;
        int end=14+capacity(run,engine);var occupied=new HashSet<Integer>();var overflow=new ArrayList<Member>();
        for(var role:run.roles){occupied.add(role.position);if(role.position>=end)overflow.add(new Member(role.position,role.id,role,null));}
        for(var forge:run.forges){occupied.add(forge.position);if(forge.position>=end)overflow.add(new Member(forge.position,forge.id,null,forge));}
        overflow.sort(Comparator.comparingInt(Member::position).thenComparingInt(Member::id));int index=0;
        for(int position=14;position<end&&index<overflow.size();position++)if(!occupied.contains(position))overflow.get(index++).move(position);
        return index>0;
    }
    static void reconcile(Run run,GridFightEngine engine) {
        var state=active(run,engine);if(state==null)return;
        var before=copy(run);if(compact(run,engine))run.investmentEffects.add(new Effect(state.id,before,copy(run)));
    }
}
