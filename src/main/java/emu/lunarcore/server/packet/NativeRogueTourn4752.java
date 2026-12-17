package emu.lunarcore.server.packet;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Path;
import java.util.*;
import emu.lunarcore.game.player.Player;
import emu.lunarcore.game.rogue.tourn.*;
import emu.lunarcore.proto.rogue4752.RogueProtocol4752.OFEDNNJIJFL;
import us.hebi.quickbuf.ProtoSink;
import us.hebi.quickbuf.ProtoSource;
import us.hebi.quickbuf.Utf8String;

/** Finite native4.7.52 DU boundary. Tags proven by protocol.pb706226cb and pinned M7H445ac346. */
public final class NativeRogueTourn4752 {
    private NativeRogueTourn4752() {}
    private static final byte[] EMPTY = new byte[0];
    public record Avatar(int id,int type) {}
    public record Start(int area,List<Avatar> avatars) {}
    public record Confirm(int area,int slot,String name) {}
    public record Selection(int queue,int buffId,int roomId,int formulaId,int styleId,int presetId,boolean supported) {}
    public record ExpClaim(int main,List<Integer> levels) {}

    public static Start start(byte[] body)throws IOException {
        var in=ProtoSource.newInstance(body);int area=0;List<Avatar> avatars=new ArrayList<>();
        for(int tag;(tag=in.readTag())!=0;)switch(tag){
            case 64->area=in.readUInt32();
            case 114->{if(avatars.size()==4)throw new IOException("DU roster exceeds four avatars");int length=in.readLength();if(length>4096)throw new IOException("DU avatar too large");int limit=in.pushLimit(length);int id=0,type=0;try{for(int t;(t=in.readTag())!=0;)switch(t){case 8->type=in.readEnum();case 48->id=in.readUInt32();default->skip(in,t);}}finally{in.popLimit(limit);}avatars.add(new Avatar(id,type));}
            default->skip(in,tag);
        }
        return new Start(area,List.copyOf(avatars));
    }
    public static Confirm confirm(byte[] body)throws IOException {var in=ProtoSource.newInstance(body);int area=0,slot=0;var name=Utf8String.newEmptyInstance();for(int t;(t=in.readTag())!=0;)switch(t){case 18->in.readString(name);case 64->area=in.readUInt32();case 104->slot=in.readUInt32();default->skip(in,t);}if(name.getString().length()>24)throw new IOException("DU archive name exceeds24 characters");return new Confirm(area,slot,name.getString());}
    public static int roomIndex(byte[] body)throws IOException {var in=ProtoSource.newInstance(body);int index=0;for(int t;(t=in.readTag())!=0;)if(t==96)index=in.readUInt32();else skip(in,t);return index;}
    public static Selection selection(byte[] body)throws IOException {var req=OFEDNNJIJFL.parseFrom(body);int buff=req.hasDLKIKBIDJDB()?req.getDLKIKBIDJDB().getBAOFIGFFMLN():0;int room=req.hasEKNBICFHDJP()?req.getEKNBICFHDJP().getUniqueId():0;int preset=req.hasEKNBICFHDJP()?req.getEKNBICFHDJP().getJAMNNBEPPKE():0;int formula=req.hasPOHIHFCHKNP()?req.getPOHIHFCHKNP().getJMNMFMHPCKD():req.hasFMDNOHNKHDP()?req.getFMDNOHNKHDP().getJMNMFMHPCKD():0;int style=req.hasDPAMEGCFNAJ()?req.getDPAMEGCFNAJ().getEOOLCIACHFJ():0;return new Selection(req.getMPLGEEGOAMC(),buff,room,formula,style,preset,buff>0||room>0||formula>0||style>0);}
    public static ExpClaim expClaim(byte[] body)throws IOException {var in=ProtoSource.newInstance(body);int main=0;List<Integer> levels=new ArrayList<>();for(int t;(t=in.readTag())!=0;)switch(t){case 32->levels.add(in.readUInt32());case 34->{int limit=in.pushLimit(in.readLength());try{while(!in.isAtEnd())levels.add(in.readUInt32());}finally{in.popLimit(limit);}}case 64->main=in.readUInt32();default->skip(in,t);}if(levels.size()>100)throw new IOException("Too many DU exp claims");return new ExpClaim(main,List.copyOf(levels));}

    public static byte[] query(RogueTournGameData data,RogueTournProgress progress) {
        if(data==null)return NativeRogueLobby4752.tournQuery();
        if(WeeklyCalendar.RULES==null)return ret(12,9);
        long weekEnd=nextWeeklyReset(System.currentTimeMillis()/1000);
        return msg(o->{o.c(10,msg(q->{
            q.c(4,msg(p->p.u(5,1)));
            q.c(5,seasonTalentInfo(data,progress));
            q.c(13,permanentTalentInfo(data,progress));
            q.c(6,msg(p->{for(int b:progress.discoveredBuffs)p.u(2,b);for(int f:progress.discoveredFormulas)p.u(14,f);}));q.c(8,msg(p->{p.u(2,2);p.u(6,3);}));q.c(10,msg(p->p.ul(5,weekEnd)));
            q.c(15,msg(p->{p.u(2,progress.exp);for(int key:progress.claimedExpRewards)if((key>>>16)==3)p.u(5,key&65535);}));
            for(var area:data.queryAreas())q.c(7,msg(p->{p.u(10,area.id());p.u(11,1);if(progress.completedAreas.contains(area.id())||area.guide()&&progress.policyCompletedGuides.contains(area.id()))p.u(2,1);}));
            for(var a:progress.archives)q.c(11,archive(a));
        }));if(progress.run!=null)o.c(14,run(progress.run));});
    }
    // Primary cycle date/refresh with the existing M7H UTC+8 convention; cached once, never per query.
    private static final class WeeklyCalendar {
        private static final NativeCycleScore4752.Rules RULES=load();
        private static NativeCycleScore4752.Rules load() {
            try{return NativeCycleScore4752.readRules(Path.of(emu.lunarcore.LunarCore.getConfig().getResourceDir(),"ExcelOutput","ConstValueCommon.json"));}
            catch(IOException|RuntimeException unavailable){
                emu.lunarcore.LunarCore.getLogger().warn("DU availability calendar unavailable: {}",unavailable.getClass().getSimpleName());
                return null;
            }
        }
    }
    // Client >=end rejects equality, so publish the next period start rather than CycleScore's inclusive end.
    // This does not grant weekly participation, bonus experience, rewards, or a supported weekly challenge ID.
    static long nextWeeklyReset(long nowSeconds) {
        var rules=WeeklyCalendar.RULES;
        if(rules==null)throw new IllegalStateException("DU availability calendar unavailable");
        return Math.addExact(rules.at(nowSeconds).end(),1);
    }
    public static byte[] enterInfo(Player player) {return msg(o->{o.c(2,player.getScene().toProto().toByteArray());o.c(10,player.getCurrentLineup().toProto().toByteArray());o.c(11,EMPTY);});}
    public static byte[] sceneResult(Player player,int queue) {return msg(o->{o.u(11,301);o.u(13,1);o.c(6,msg(row->{row.c(10,msg(detail->detail.c(389,msg(pair->pair.c(7,msg(info->{info.c(4,player.getCurrentLineup().toProto().toByteArray());info.c(6,player.getScene().toProto().toByteArray());info.c(10,EMPTY);}))))));}));});}
    public static byte[] startResponse(int ret,RogueTournProgress.Run run,byte[] enter) {return msg(o->{o.u(6,ret);if(ret==0){o.c(7,run(run));o.c(12,enter);}});}
    public static byte[] enterResponse(int ret,RogueTournProgress.Run run,byte[] enter) {return msg(o->{o.u(12,ret);if(ret==0){o.c(9,run(run));o.c(15,enter);}});}
    public static byte[] sceneResponse(int retField,int sceneField,int ret,byte[] scene) {return msg(o->{o.u(retField,ret);if(ret==0&&scene!=null)o.c(sceneField,scene);});}
    public static byte[] ret(int field,int code) {return msg(o->o.u(field,code));}
    public static byte[] selectionResponse(int queue,int code) {return msg(o->{o.u(4,queue);o.u(5,queue);o.u(9,code);});}
    public static byte[] levelNotify(RogueTournProgress.Run r) {return msg(o->{o.u(1,r.currentLayer);o.u(6,r.levelStatus==3?1:0);o.u(11,r.levelStatus);if(r.layer()!=null)o.c(14,layer(r.layer()));});}
    public static byte[] pendingNotify(RogueTournProgress.Run r) {return msg(o->{o.u(3,301);o.c(7,pending(r));});}
    public static byte[] pending(RogueTournProgress.Run r) {return msg(o->{var p=r.pending;if(p==null)return;o.u(1,p.queue);o.c(9,msg(detail->{
        if(p.kind==1)detail.c(409,msg(b->{b.u(1,1);b.u(2,1);b.u(3,1);for(var offer:p.offers)b.c(9,buff(offer));}));
        else if(p.kind==3)detail.c(871,msg(f->{for(int id:p.options)f.u(7,id);}));
        else if(p.kind==4)detail.c(131,msg(s->{s.u(4,1);for(int id:p.options)s.u(12,id);}));
        else if(p.kind==2)detail.c(1084,msg(exit->{exit.u(12,2);exit.u(7,p.nextRoom);exit.c(2,msg(level->{level.u(1,p.nextRoom);var next=RogueTournRunState.next(r);level.u(2,next==null?1:next.level);}));exit.c(6,deck(r));}));
    }));});}
    private static byte[] deck(RogueTournProgress.Run r) {return msg(o->{for(var l:r.layers)for(var room:l.rooms)o.u(room.status==0?14:4,room.uniqueId);});}
    // Primary common-result arm1224 adds/updates a buff; arm699 removes it.
    public static byte[] buffResult(RogueTournProgress.Buff b,int queue) {return msg(o->{o.u(11,301);o.u(13,2);o.c(6,msg(row->{row.u(5,1);row.u(7,queue);row.c(10,msg(d->d.c(1224,buff(b))));}));});}
    public static byte[] buffGrant(RogueTournProgress.Buff b){return msg(o->o.c(8,msg(change->{change.u(15,(6<<20)|1);change.c(11,msg(info->{info.u(15,b.id);info.u(8,b.level);info.u(14,-1);info.f(11,-1);info.ul(13,System.currentTimeMillis());}));})));}
    public static byte[] formulaResult(RogueTournProgress.Equation f,int queue){return msg(o->{o.u(11,301);o.u(13,1);o.c(6,msg(row->{row.u(5,1);row.u(7,queue);row.c(10,msg(d->d.c(1031,msg(p->p.c(7,formula(f))))));}));});}
    public static byte[] styleResult(int style,int queue){return msg(o->{o.u(11,301);o.u(13,1);o.c(6,msg(row->{row.u(7,queue);row.c(10,msg(d->d.c(651,msg(p->{p.u(3,style);p.u(5,style);})))) ;}));});}
    public static byte[] buffTypesResult(Map<Integer,Integer> counts,int queue){return msg(o->{o.u(11,301);o.u(13,2);o.c(6,msg(row->{row.u(5,12);row.u(7,queue);row.c(10,msg(d->d.c(1463,msg(value->value.c(13,msg(types->{for(var entry:counts.entrySet())types.c(1,msg(pair->{pair.u(1,entry.getKey());pair.u(2,entry.getValue());}));}))))));}));});}
    public static byte[] roomRegistrations(RogueTournProgress.Run r) {return msg(o->{o.u(11,301);o.u(13,1);for(var l:r.layers)for(var room:l.rooms)o.c(6,msg(row->{row.u(5,16);row.c(10,msg(d->d.c(573,msg(reg->{reg.c(1,card(room));reg.u(14,1);})))) ;}));});}
    public static byte[] run(RogueTournProgress.Run r) {return msg(o->{
        o.c(15,msg(b->{b.s(4,r.transNo);b.u(7,r.areaId);b.u(9,301);b.c(6,msg(bb->bb.c(11,EMPTY)));b.c(11,EMPTY);b.c(13,pending(r));}));
        o.c(12,msg(g->{g.c(1,msg(f->{f.c(6,EMPTY);for(var equation:r.formulas)f.c(15,formula(equation));}));g.c(2,msg(c->c.c(1,msg(v->{v.u(1,31);v.u(2,r.coin);}))));
            g.c(7,msg(l->{l.c(7,msg(cost->cost.c(4,msg(item->item.c(12,msg(pile->{pile.u(1,r.coin);pile.u(4,31);}))))));for(int id:r.avatars)l.c(11,msg(a->{a.u(5,id);a.u(8,1);}));}));
            g.c(8,EMPTY);g.c(9,msg(w->w.u(13,105)));g.c(10,msg(b->b.c(1,msg(zone->{for(var buff:r.buffs)zone.c(15,buff(buff));}))));g.c(11,EMPTY);
            g.c(12,msg(m->m.c(13,msg(ml->{if(r.miracles!=null)for(int mid:r.miracles)ml.c(15,msg(mi->{mi.u(9,mid);mi.u(1,1);}));}))));
            g.c(14,level(r));g.c(15,msg(f->f.u(1,1)));
        }));o.c(314,msg(p->p.c(2,msg(style->{if(r.personaStyle>0){style.u(1,r.personaStyle);style.u(5,r.personaStyle);}}))));
    });}
    private static byte[] level(RogueTournProgress.Run r) {return msg(o->{o.u(6,r.currentLayer);o.u(8,r.levelStatus==3?1:0);o.u(14,r.levelStatus);o.c(11,msg(p->p.c(8,msg(zone->{zone.u(7,10);zone.u(8,40);zone.u(11,3);for(var l:r.layers)for(var room:l.rooms){zone.u(room.status==0?5:6,room.uniqueId);zone.c(13,card(room));}}))));for(var l:r.layers)o.c(1,layer(l));});}
    private static byte[] layer(RogueTournProgress.Layer l) {return msg(o->{o.u(5,l.layerId);o.u(7,l.currentRoom);o.u(9,l.status);o.u(15,l.index);for(var room:l.rooms)o.c(14,msg(r->{r.u(8,room.index);r.c(1,room.status==0?EMPTY:msg(p->{p.u(6,room.compositionType);p.u(15,room.level);}));if(room.status!=0){r.u(3,room.status);r.u(9,room.roomId);r.u(11,room.type);}}));});}
    private static byte[] card(RogueTournProgress.Room room) {return msg(o->{o.u(2,room.compositionType);o.u(6,room.level);o.u(10,room.uniqueId);});}
    private static byte[] formula(RogueTournProgress.Equation f){return msg(o->{o.u(3,f.active?1:0);o.u(9,f.id);if(f.mainType>0)o.c(12,msg(p->{p.u(9,f.mainCount);p.u(15,f.mainType);}));if(f.subType>0)o.c(12,msg(p->{p.u(9,f.subCount);p.u(15,f.subType);}));});}
    private static byte[] buff(RogueTournProgress.Buff b) {return msg(o->{o.u(3,b.id);o.u(12,b.level);});}
    public static byte[] archive(RogueTournProgress.Archive a) {return msg(o->{o.s(4,a.name);o.c(5,msg(d->{d.u(12,a.run.coin);for(var b:a.run.buffs)d.c(10,buff(b));}));o.c(6,run(a.run));o.c(7,msg(s->{s.u(2,2);s.u(6,3);}));o.ul(9,a.time);o.u(13,a.slot);o.ul(14,a.time);for(int id:a.run.avatars)o.c(15,msg(v->{v.u(1,3);v.u(6,id);}));});}
    public static byte[] archives(RogueTournProgress p) {return msg(o->{for(var a:p.archives)o.c(7,archive(a));});}
    /** Permanent talent tree state (MDLPIFCHFPJ: field 6 talent_info_list, field 9 points). */
    public static byte[] permanentTalentInfo(RogueTournGameData data,RogueTournProgress progress) {
        return msg(info->{
            info.c(6,talentStatusList(data==null?Map.of():data.permanentTalents(),progress.permanentTalents));
            info.u(9,Math.max(0,progress.permanentTalentPoints));
        });
    }
    public static byte[] seasonTalentInfo(RogueTournGameData data,RogueTournProgress progress) {
        return msg(info->{
            info.c(1,talentStatusList(data==null?Map.of():data.seasonTalents(),progress.seasonTalents));
            info.u(9,Math.max(0,progress.seasonTalentPoints));
        });
    }
    private static byte[] talentStatusList(Map<Integer,RogueTournGameData.Talent> defs,List<Integer> enabled) {
        var set=enabled==null?Set.<Integer>of():Set.copyOf(enabled);
        return msg(list->{
            for(var t:defs.values()){
                int status=set.contains(t.id())?3:(t.prereqs().isEmpty()||t.prereqs().stream().anyMatch(set::contains)?2:1);
                list.c(9,msg(row->{row.u(4,t.id());row.u(14,status);}));
            }
        });
    }
    public static byte[] permanentTalents(int points) {
        if(points<0)throw new IllegalArgumentException("Negative DU talent currency");
        return msg(o->o.c(1,msg(info->{info.c(6,EMPTY);info.u(9,points);})));
    }
    public static byte[] permanentTalentsRsp(int retField,int infoField,int ret,RogueTournGameData data,RogueTournProgress progress,int totalPoints) {
        return msg(o->{
            if(ret!=0)o.u(retField,ret);
            o.c(infoField,msg(info->{
                info.c(6,talentStatusList(data==null?Map.of():data.permanentTalents(),progress.permanentTalents));
                info.u(9,Math.max(0,totalPoints));
            }));
        });
    }
    public static byte[] seasonTalentsRsp(int retField,int infoField,int ret,RogueTournGameData data,RogueTournProgress progress,int totalPoints) {
        return msg(o->{
            if(ret!=0)o.u(retField,ret);
            o.c(infoField,msg(info->{
                info.c(1,talentStatusList(data==null?Map.of():data.seasonTalents(),progress.seasonTalents));
                info.u(9,Math.max(0,totalPoints));
            }));
        });
    }
    public static byte[] buildReferences() {return ret(1,0);}
    public static byte[] buildReferences(RogueTournProgress progress) {
        return msg(o->{
            if(progress.buildRefs!=null)for(var ref:progress.buildRefs){
                o.c(3,msg(b->{
                    if(ref.payload!=null&&ref.payload.length>0)b.c(1,ref.payload);
                    if(ref.name!=null&&!ref.name.isEmpty())b.s(8,ref.name);
                    b.ul(10,ref.createdAt);b.u(12,ref.slot);b.ul(13,ref.updatedAt);
                }));
            }
        });
    }
    public record SlotName(int slot,String name) {}
    public static SlotName decodeSlotName(byte[] body,int slotField,int nameField)throws IOException {
        var in=ProtoSource.newInstance(body);int slot=0;var name=Utf8String.newEmptyInstance();
        for(int t;(t=in.readTag())!=0;){int f=t>>>3;if(f==slotField)slot=in.readUInt32();else if(f==nameField)in.readString(name);else skip(in,t);}
        return new SlotName(slot,name.getString());
    }
    public record SaveBuildRefReq(int slot,String name,byte[] payload) {}
    public static SaveBuildRefReq decodeSaveBuildRef(byte[] body)throws IOException {
        var in=ProtoSource.newInstance(body);int slot=0;var name=Utf8String.newEmptyInstance();byte[] payload=EMPTY;
        for(int t;(t=in.readTag())!=0;){int f=t>>>3;if(f==5)slot=in.readUInt32();else if(f==9)in.readString(name);else if(f==10){var buf=us.hebi.quickbuf.RepeatedByte.newEmptyInstance();in.readBytes(buf);payload=buf.toArray();}else skip(in,t);}
        return new SaveBuildRefReq(slot,name.getString(),payload);
    }
    public static int decodeUint32(byte[] body,int field)throws IOException {
        var in=ProtoSource.newInstance(body);int v=0;
        for(int t;(t=in.readTag())!=0;)if((t>>>3)==field)v=in.readUInt32();else skip(in,t);
        return v;
    }
    public static List<Integer> decodeUint32List(byte[] body,int field)throws IOException {
        var in=ProtoSource.newInstance(body);var list=new ArrayList<Integer>();
        for(int t;(t=in.readTag())!=0;){
            if((t>>>3)==field){
                if((t&7)==2){int lim=in.pushLimit(in.readLength());try{while(!in.isAtEnd())list.add(in.readUInt32());}finally{in.popLimit(lim);}}
                else list.add(in.readUInt32());
            }else skip(in,t);
        }
        return list;
    }
    public static byte[] renameArchiveRsp(int ret,int slot,String name){return msg(o->{if(ret!=0)o.u(8,ret);o.u(11,slot);if(name!=null&&!name.isEmpty())o.s(14,name);});}
    public static byte[] deleteArchiveRsp(int ret,int slot){return msg(o->{o.u(3,slot);if(ret!=0)o.u(9,ret);});}
    public static byte[] saveBuildRefRsp(int ret,int slot,String name){return msg(o->{if(name!=null&&!name.isEmpty())o.s(2,name);if(ret!=0)o.u(11,ret);o.u(14,slot);});}
    public static byte[] renameBuildRefRsp(int ret,int slot,String name){return msg(o->{if(ret!=0)o.u(2,ret);o.u(7,slot);if(name!=null&&!name.isEmpty())o.s(11,name);});}
    public static byte[] deleteBuildRefRsp(int ret,List<Integer> slots){return msg(o->{for(int s:slots)o.u(6,s);if(ret!=0)o.u(15,ret);});}
    public static byte[] reviveAvatarRsp(int ret){return msg(o->{if(ret!=0)o.u(1,ret);o.c(13,EMPTY);});}
    public record SuperKeyReq(int cocoonId,int difficulty,int count) {}
    public static SuperKeyReq decodeSuperKey(byte[] body)throws IOException {
        var in=ProtoSource.newInstance(body);int cid=0,diff=0,cnt=1;
        for(int t;(t=in.readTag())!=0;){int f=t>>>3;if(f==9)cid=in.readUInt32();else if(f==11)diff=in.readUInt32();else if(f==15)cnt=in.readUInt32();else skip(in,t);}
        return new SuperKeyReq(cid,diff,Math.max(1,cnt));
    }
    public static byte[] superKeyRsp(int ret,byte[] dropItems,byte[] rewardItems){return msg(o->{if(ret!=0)o.u(3,ret);if(dropItems!=null&&dropItems.length>0)o.c(4,dropItems);if(rewardItems!=null&&rewardItems.length>0)o.c(7,rewardItems);o.c(13,EMPTY);});}
    public record CocoonEnterReq(int cocoonId,int archiveSlot,int difficulty,int challengeCount,List<Integer> avatarIds) {}
    public static CocoonEnterReq decodeCocoonEnter(byte[] body)throws IOException {
        var in=ProtoSource.newInstance(body);int cid=0,slot=0,diff=1,cnt=1;var avs=new ArrayList<Integer>();
        for(int t;(t=in.readTag())!=0;){
            int f=t>>>3;
            if(f==4)cid=in.readUInt32();else if(f==5)slot=in.readUInt32();else if(f==10)diff=in.readUInt32();else if(f==13)cnt=in.readUInt32();
            else if(f==6){int lim=in.pushLimit(in.readLength());int aid=0;try{for(int st;(st=in.readTag())!=0;)if((st>>>3)==6||(st>>>3)==9)aid=in.readUInt32();else skip(in,st);}finally{in.popLimit(lim);}if(aid>0)avs.add(aid);}
            else skip(in,t);
        }
        return new CocoonEnterReq(cid,slot,Math.max(1,diff),Math.max(1,cnt),avs);
    }
    public static byte[] cocoonBattleRsp(int ret,byte[] battleInfo){return msg(o->{if(ret==0&&battleInfo!=null&&battleInfo.length>0)o.c(8,battleInfo);if(ret!=0)o.u(11,ret);});}
    public static byte[] curCocoonInfoRsp(RogueTournProgress.CocoonSession s){return msg(o->{if(s!=null){o.u(1,s.cocoonId);o.u(2,s.difficulty);o.u(8,s.challengeCount);o.u(15,s.archiveSlot);}});}
    /** Matched live-counter composition required by the exit UI, even with no accrued counters. */
    public static byte[] miscRealTimeData() {
        // Pinned FillMiscRealTimeData initializes every singular arm. These are
        // read-only reference counters; settlement rewards remain a separate path.
        return msg(o->{o.c(3,msg(p->p.u(5,1)));o.c(5,EMPTY);o.c(9,EMPTY);o.c(12,EMPTY);o.c(15,msg(p->p.u(9,18000)));});
    }
    public static byte[] settlePayload(RogueTournProgress.Run r,int score,int gain,int total) {return msg(o->{o.c(1,msg(p->p.u(4,score)));o.c(2,run(r));o.c(3,msg(p->p.u(13,1)));o.c(8,msg(p->p.u(5,1)));o.c(9,msg(p->{p.u(5,total);p.u(12,gain);}));o.c(14,msg(p->{p.u(9,18000);p.u(14,1);}));});}
    public static byte[] settleResponse(int field,int ret,int payloadField,byte[] payload,int sceneField,byte[] scene) {return msg(o->{o.u(field,ret);if(ret==0){o.c(payloadField,payload);if(scene!=null)o.c(sceneField,scene);}});}
    public static byte[] confirmResponse(int ret,byte[] scene,RogueTournProgress.Archive archive) {return msg(o->{o.u(2,ret);if(ret==0){o.c(3,EMPTY);o.c(6,EMPTY);o.c(5,scene);if(archive!=null)o.c(13,archive(archive));}});}
    public static byte[] expNotify(int exp) {return msg(o->o.u(8,exp));}
    public static byte[] expResponse(int ret,int exp,List<Integer> levels,byte[] items) {return msg(o->{o.u(11,ret);o.u(12,exp);for(int level:levels)o.u(1,level);o.c(9,items);});}

    @FunctionalInterface private interface Body {void write(Writer out)throws IOException;}
    private static byte[] msg(Body body){var bytes=new ByteArrayOutputStream();try{body.write(new Writer(ProtoSink.newInstance(bytes)));}catch(IOException e){throw new IllegalStateException("Could not encode native DU",e);}return bytes.toByteArray();}
    private record Writer(ProtoSink out) {
        void u(int tag,int value)throws IOException{out.writeUInt32(tag,value);}
        void ul(int tag,long value)throws IOException{out.writeUInt64(tag,value);}
        void f(int tag,float value)throws IOException{out.writeFloat(tag,value);}
        void s(int tag,String value)throws IOException{out.writeString(tag,value);}
        void c(int tag,byte[] value)throws IOException{out.writeUInt32NoTag((tag<<3)|2);out.writeUInt32NoTag(value.length);out.writeRawBytes(value);}
    }
    private static void skip(ProtoSource in,int tag)throws IOException{if(!in.skipField(tag))throw new IOException("Unexpected DU end group");}
}
