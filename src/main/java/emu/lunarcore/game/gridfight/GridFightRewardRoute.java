package emu.lunarcore.game.gridfight;

import java.util.*;
import emu.lunarcore.proto.gridfight4752.GridFightProtocol4752.GridFightSyncResultData;
import static emu.lunarcore.game.gridfight.GridFightCatalog.*;
import static emu.lunarcore.game.gridfight.GridFightProgress.*;

/** Explicit compatibility policy: future non-boss nodes reuse the chapter's last reward template.
 * Monster is a reward battle, not Supply. The battle being entered and all past nodes stay intact.
 * Original boss ordinals remain authoritative for enemy scaling. No historical activation is inferred. */
final class GridFightRewardRoute {
    private GridFightRewardRoute() {}
    static final int INVESTMENT=302301;
    private static Map<Integer,Node> templates(List<Node> route) {
        var result=new HashMap<Integer,Node>();
        for(var node:route)if("Monster".equals(node.type()))result.put(node.chapter(),node);
        return result;
    }
    static boolean supported(Run run,GridFightEngine engine) {
        var route=engine.data().routes.get(run.routeId);
        if(route==null||run.season!=2||engine.data().tutorial(run.divisionId))return false;
        var templates=templates(route);
        return route.stream().filter(n->!"Boss".equals(n.type())).allMatch(n->{
            var target=templates.get(n.chapter());
            return target!=null&&!target.parameters().isEmpty()&&target.parameters().getFirst()>=900
                &&target.parameters().getFirst()<=904&&target.stageId()>0&&engine.data().penalties.containsKey(target.penalty());
        });
    }
    static List<Node> route(Run run,GridFightEngine engine) {
        var base=engine.data().routes.get(run.routeId);
        if(run.rewardRouteVersion==0)return base;
        var rule=GridFightInvestments.economy(INVESTMENT);
        if(run.rewardRouteVersion!=1||!run.investments.contains(INVESTMENT)||!supported(run,engine)
                ||run.rewardRouteStart<=0||run.rewardRouteStart>base.size()||run.rewardRouteStart>run.node+1
                ||run.rewardRouteGold<GridFightInvestments.value(engine,INVESTMENT,rule,"threshold"))
            throw new IllegalStateException("Invalid saved reward route activation");
        var targets=templates(base);var result=new ArrayList<Node>(base.size());
        for(int i=0;i<base.size();i++){
            var node=base.get(i);
            if(i>=run.rewardRouteStart&&!"Boss".equals(node.type())){
                var target=targets.get(node.chapter());
                // Investments still occur at the original coordinates; only the encounter template changes.
                node=new Node(node.chapter(),node.section(),target.templateId(),target.stageId(),target.type(),
                    target.penalty(),target.basicGold(),node.augment(),target.parameters());
            }
            result.add(node);
        }
        return List.copyOf(result);
    }
    /** Runs on the detached battle candidate before its single save. Never spends the threshold gold. */
    static void entered(Run run,GridFightEngine engine) {
        if(run.rewardRouteVersion!=0||!run.investments.contains(INVESTMENT))return;
        var rule=GridFightInvestments.economy(INVESTMENT);
        if(run.gold<GridFightInvestments.value(engine,INVESTMENT,rule,"threshold"))return;
        if(!supported(run,engine))throw new IllegalStateException("Unsupported reward route");
        run.rewardRouteVersion=1;run.rewardRouteStart=Math.addExact(run.node,1);run.rewardRouteGold=run.gold;
    }
    /** Native node-param replacement. One delta per changed coordinate, after the activation is durable. */
    static void transition(GridFightSyncResultData result,Run before,Run after,GridFightEngine engine) {
        if(before.rewardRouteVersion==after.rewardRouteVersion&&before.rewardRouteStart==after.rewardRouteStart)return;
        var old=route(before,engine);var next=route(after,engine);
        for(int i=0;i<next.size();i++)if(!next.get(i).equals(old.get(i))){
            var node=next.get(i);var row=result.getMutableUpdateDynamicList().next().getMutableKBHOBGHKIBA()
                .getMutableDBIIPEEDBHI().setDCAHJELNJNP(node.chapter()).setSectionId(node.section());
            var param=row.getMutableParam().setStageId(node.stageId()).setIFIIOIIKJHO(node.penalty())
                .setPFEMDGNFHNH(node.augment()).setPICMDONCKCO(node.basicGold()).setNodeType(engine.data().nodeType(node))
                .setHPNNLMBHOPF(GridFightSpotLights.nodePending(after,engine,node));
            for(int value:node.parameters())param.addParamList(value);
        }
    }
}
