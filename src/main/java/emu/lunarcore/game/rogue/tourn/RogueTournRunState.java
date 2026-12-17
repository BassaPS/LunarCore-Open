package emu.lunarcore.game.rogue.tourn;

import java.util.*;

/** Deterministic state transitions shared by the real manager and detached regression checks. */
public final class RogueTournRunState {
    private RogueTournRunState() {}

    private static int nextAction(RogueTournProgress.Run run) {
        // v13 computed the next position without storing it. Recover only the
        // sequencing metadata from acknowledged state; never grant game progress.
        int known = run.formulas.isEmpty() ? 0 : Math.addExact(1, run.formulas.size());
        known = Math.addExact(known, run.buffs.size());
        for (var layer : run.layers) for (var room : layer.rooms)
            if (room.status != 0 && room != run.room()) known = Math.incrementExact(known);
        int previous = Math.max(run.actionSeq, known);
        if (run.pending != null) previous = Math.max(previous, run.pending.queue);
        return run.actionSeq = Math.incrementExact(previous);
    }

    public static int recordVictory(RogueTournProgress.Run run, Collection<Integer> configIds, int coinPerMonster) {
        var room=run.room();
        if(run.status!=1||room==null||room.status!=2)return 0;
        Set<Integer> expected=new HashSet<>();for(var m:room.monsters)expected.add(m.configId);
        if(configIds.isEmpty()||!expected.containsAll(configIds))return 0;
        List<Integer> fresh=configIds.stream().distinct().filter(id->!room.defeated.contains(id)).toList();
        int coin=Math.addExact(run.coin,Math.multiplyExact(fresh.size(),coinPerMonster));
        room.defeated.addAll(fresh);run.coin=coin;
        if(!expected.isEmpty()&&room.defeated.containsAll(expected)) {
            room.status=3;
            if(run.isLastRoom()){run.status=2;run.levelStatus=2;run.layer().status=2;}
        }
        return fresh.size();
    }

    public static void openBuffDraft(RogueTournProgress.Run run,List<RogueTournProgress.Buff> pool) {
        if(run.pending!=null)return;
        Set<Integer> owned=new HashSet<>();for(var b:run.buffs)owned.add(b.id);
        var options=pool.stream().filter(b->!owned.contains(b.id)).toList();if(options.isEmpty())return;
        var pending=new RogueTournProgress.Pending();pending.kind=1;pending.queue=nextAction(run);
        int start=Math.floorMod(run.actionSeq-1,options.size());
        for(int n=0;n<Math.min(3,options.size());n++){var source=options.get((start+n)%options.size());var b=new RogueTournProgress.Buff();b.id=source.id;b.level=source.level;pending.offers.add(b);}
        run.pending=pending;
    }

    public static boolean selectBuff(RogueTournProgress progress,int queue,int buffId) {
        var run=progress.run;var pending=run==null?null:run.pending;
        if(pending==null||pending.kind!=1||pending.queue!=queue)return false;
        var chosen=pending.offers.stream().filter(b->b.id==buffId).findFirst().orElse(null);
        if(chosen==null||run.buffs.stream().anyMatch(b->b.id==buffId))return false;
        run.actionSeq=Math.max(run.actionSeq,pending.queue);run.buffs.add(chosen);run.pending=null;
        if(!progress.discoveredBuffs.contains(buffId))progress.discoveredBuffs.add(buffId);
        return true;
    }
    public static void openFormula(RogueTournProgress.Run run,List<Integer> epicPool){if(run.pending!=null||!run.formulas.isEmpty()||epicPool.isEmpty())return;var p=new RogueTournProgress.Pending();p.kind=3;p.queue=nextAction(run);p.options.addAll(epicPool.subList(0,Math.min(3,epicPool.size())));run.pending=p;}
    public static void openStyle(RogueTournProgress.Run run,int style){if(run.pending!=null||style<=0)return;run.personaStyle=style;var p=new RogueTournProgress.Pending();p.kind=4;p.queue=nextAction(run);p.options.add(style);run.pending=p;}
    public static boolean selectStyle(RogueTournProgress progress,int queue,int style){var run=progress.run;var p=run==null?null:run.pending;if(p==null||p.kind!=4||p.queue!=queue||!p.options.contains(style))return false;run.actionSeq=Math.max(run.actionSeq,p.queue);run.personaStyle=style;progress.selectedStyle=style;run.pending=null;return true;}
    public static boolean selectFormula(RogueTournProgress progress,int queue,RogueTournGameData.Formula source){var run=progress.run;var p=run==null?null:run.pending;if(p==null||p.kind!=3||p.queue!=queue||source==null||!p.options.contains(source.id())||run.formulas.stream().anyMatch(f->f.id==source.id()))return false;run.actionSeq=Math.max(run.actionSeq,p.queue);var formula=new RogueTournProgress.Equation();formula.id=source.id();formula.mazeBuffId=source.mazeBuffId();formula.mainType=source.mainType();formula.mainCount=source.mainCount();formula.subType=source.subType();formula.subCount=source.subCount();run.formulas.add(formula);if(!progress.discoveredFormulas.contains(formula.id))progress.discoveredFormulas.add(formula.id);run.pending=null;
        // Only the resource-proven Guide setup room is completed by its actual Equation acknowledgement.
        if(run.room()!=null&&run.room().guideSetup&&run.room().type==14&&run.room().compositionType==22&&run.room().monsters.isEmpty()&&run.room().status==2)run.room().status=3;
        return true;}

    public static RogueTournProgress.Room next(RogueTournProgress.Run run) {
        var layer=run.layer();if(layer==null)return null;
        if(layer.currentRoom<layer.rooms.size())return layer.rooms.get(layer.currentRoom);
        if(run.currentLayer<run.layers.size())return run.layers.get(run.currentLayer).rooms.get(0);
        return null;
    }

    public static boolean openExit(RogueTournProgress.Run run) {
        if(run.status!=1||run.pending!=null||run.room()==null||run.room().status!=3)return false;
        var next=next(run);if(next==null)return false;
        var p=new RogueTournProgress.Pending();p.kind=2;p.nextRoom=next.uniqueId;p.queue=nextAction(run);run.pending=p;return true;
    }

    public static boolean advance(RogueTournProgress.Run run,int queue,int uniqueId) {
        var pending=run.pending;var next=next(run);
        if(run.status!=1||run.room()==null||run.room().status!=3||pending==null||pending.kind!=2||pending.queue!=queue||pending.nextRoom!=uniqueId||next==null||next.uniqueId!=uniqueId)return false;
        var layer=run.layer();boolean newLayer=layer.currentRoom==layer.rooms.size();
        int version=Math.addExact(run.sceneVersion,newLayer?2:1);
        if(newLayer){layer.status=2;run.currentLayer++;run.layer().status=1;}else layer.currentRoom++;
        run.room().status=2;run.actionSeq=Math.max(run.actionSeq,pending.queue);run.pending=null;run.sceneVersion=version;return true;
    }

    public static int score(RogueTournProgress.Run run,int perRoom) {
        int completed=0;for(var layer:run.layers)for(var room:layer.rooms)if(room.status==3&&room.type>=1&&room.type<=3)completed++;
        return Math.multiplyExact(completed,perRoom);
    }
}
