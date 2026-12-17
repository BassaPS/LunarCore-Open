package emu.lunarcore.game.gridfight;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import static emu.lunarcore.game.gridfight.GridFightCatalog.*;
import static emu.lunarcore.game.gridfight.GridFightProgress.*;

/** Deterministic board/economy rules ported from pinned M7H; no account inventory mutations. */
public final class GridFightEngine {
    public static final int PORTAL=0, ROUND=1, RETURN=2, PREPARING=3, IN_BATTLE=4, INVESTMENT=5, SUPPLY=6, FINISHED=7, ENCOUNTER=8, RECOMMEND=9, ROLE_FORGE=10, SPOTLIGHT=11;
    private final GridFightCatalog data;
    private final java.util.function.LongSupplier clock;
    public GridFightEngine(GridFightCatalog data) { this(data,System::currentTimeMillis); }
    GridFightEngine(GridFightCatalog data,java.util.function.LongSupplier clock) { this.data=data;this.clock=java.util.Objects.requireNonNull(clock); }
    long nowMillis() { return clock.getAsLong(); }
    public GridFightCatalog data() { return data; }
    public int benchCapacity(Run r){return GridFightBench.capacity(r,this);}
    public int capacity(Run r){return Math.min(13,Math.addExact(battleCapacity(r),GridFightInvestmentHooks.crownCapacityBonus(r,this)));}
    public int battleCapacity(Run r){return Math.min(13,Math.addExact(data.capacity(r.level),GridFightEquipment.activeBonus(r,data,false)+GridFightInvestmentHooks.capacityBonus(r,this)));}
    public int offFieldCapacity(Run r){return Math.min(9,Math.addExact(data.constant("GridFight_Back_AvatarInitialNum"),GridFightEquipment.crownBonus(r)+GridFightNpcs.count(r)));}

    public Run start(int id,int season,int division,boolean overlock,int tutorialTask,long seed) {
        var d=data.divisions.get(division);
        if(season!=data.season || d==null || !data.tutorial(division)&&number(d,"SeasonID")!=season) return null;
        var route=data.route(division); if(route==null||route.isEmpty())return null;
        var r=new Run();r.id=id;r.season=season;r.divisionId=division;r.overlock=overlock;r.routeId=data.tutorial(division)?division*100:data.routeId;
        r.investmentDifficultyVersion=1;
        if(season==2&&!data.tutorial(division)){r.spotLightPolicyVersion=1;r.xianzhouPolicyVersion=1;r.trailblaze.version=1;}
        r.randomState=seed==0?0x4d595df4d0f33173L:seed;r.level=data.constant("GridFight_LotteryShopStartLevel");
        r.hp=r.maxHp=data.constant("GridFight_InitGlobalPlayerHP");r.tutorialTask=tutorialTask;
        // Only the three fully implemented guard variants are currently in the partner roll pool.
        var guards=ints(data.petPals.get(2),"EffIDList").stream().filter(v->v>=102001&&v<=102003&&data.petPalEffects.containsKey(v)).toList();
        if(season==2&&!guards.isEmpty()){r.petPalId=2;r.petPalEffectId=guards.get(next(r,guards.size()));}
        if(data.tutorial(division)&&number(data.tutorials.get(division),"IsPortal")==0) { r.phase=ROUND; }
        else {r.phase=PORTAL;rollPortals(r);}
        if(!data.tutorial(division)&&!GridFightBattlePlans.prepareForecast(r,this))return null;
        if(!data.tutorial(division)&&!GridFightBattlePlans.preparePreview(r,this))return null;
        return r;
    }

    /** Only fully implemented portal effects are offered; all choices are saved before delivery. */
    private void rollPortals(Run r) {
        r.portalOffers.clear();for(int id:List.of(138,144,147))if(data.seasonPortals.contains(id))r.portalOffers.add(id);
        shuffle(r,r.portalOffers);
    }

    public List<Node> route(Run r) { return GridFightRewardRoute.route(r,this); }
    public Node node(Run r) { var route=route(r);return route!=null&&r.node>=0&&r.node<route.size()?route.get(r.node):null; }
    /** Advance only through real route entries. A truce skips combat, not its node-entry hooks. */
    private void advance(Run r){
        do{
            GridFightOwlbert.reconcile(r,this);
            var previous=node(r);r.node++;r.queue++;r.phase=node(r)==null?FINISHED:ROUND;
            if(!data.tutorial(r.divisionId))GridFightBattlePlans.preparePreview(r,this);
            GridFightInvestments.nodeEntered(r,this,previous);
            GridFightSpotLights.nodeEntered(r,this);
        }while(GridFightInvestmentHooks.skipCombat(r,this));
    }
    public boolean pending(Run r) { return r!=null&&!r.settled&&r.phase!=PREPARING&&r.phase!=IN_BATTLE&&r.phase!=FINISHED; }
    public boolean portal(Run r,int queue,int portal) {
        if(r==null||r.phase!=PORTAL||queue!=r.queue||!r.portalOffers.contains(portal))return false;
        r.portal=portal;initialRoles(r);r.phase=ROUND;r.queue++;return true;
    }
    public boolean rerollPortal(Run r,int queue) {
        if(r==null||r.phase!=PORTAL||r.queue!=queue||r.portalRerolls>=1)return false;
        r.portalRerolls++;rollPortals(r);return true;
    }
    private void initialRoles(Run r) {
        if(!r.roles.isEmpty())return;
        // Ordinary reference opening: four one-star roles with total cost six; 144 replaces it with three three-cost roles.
        if(r.portal==144)for(int i=0;i<3;i++)addRole(r,rollRole(r,3),1);
        else {
            List<Integer> picked=new ArrayList<>();
            for(int attempt=0;attempt<512;attempt++) {
                picked.clear();int sum=0;for(int i=0;i<4;i++){int id=data.rolePool.get(next(r,data.rolePool.size()));picked.add(id);sum+=number(data.roles.get(id),"Rarity");}
                if(sum==6)break;
            }
            if(picked.stream().mapToInt(id->number(data.roles.get(id),"Rarity")).sum()!=6) {
                picked=List.of(rollRole(r,1),rollRole(r,1),rollRole(r,1),rollRole(r,3));
            }
            for(int id:picked)addRole(r,id,1);
        }
        r.gold=3; // M7H's capture-backed ordinary opening, not a pre-granted permanent account reward.
    }
    public boolean round(Run r,int queue) {
        if(r==null||r.phase!=ROUND||r.queue!=queue)return false;
        if(node(r)==null)return false;
        var node=node(r);List<Integer> offers=null;
        var encounter="EliteBranch".equals(node.type())?(r.encounter!=null&&r.encounter.node==r.node&&GridFightEncounters.valid(r,this)?new GridFightEncounters.Prepared(r.encounter,r.randomState):GridFightEncounters.prepare(r,this,0)):null;
        if("EliteBranch".equals(node.type())&&(encounter==null||node.augment()!=0))return false;
        if(node.augment()!=0 || r.portal==147&&node.chapter()==3&&node.section()==5){
            long before=r.randomState;offers=investmentOffers(r,node.chapter());
            if(offers.isEmpty()){r.randomState=before;return false;}
        }
        if("Supply".equals(node.type())&&data.basicEquipmentPool.isEmpty())return false;
        if(encounter!=null){r.encounter=encounter.encounter();r.randomState=encounter.randomState();}
        initialRoles(r);
        if(!GridFightChapterShop.consumePrepared(r)&&!r.shopLocked)refresh(r);r.shopLocked=false;
        r.queue++;
        if(encounter!=null)r.phase=ENCOUNTER;
        else if("Supply".equals(node.type())) { r.phase=SUPPLY;r.choiceOffers=distinctRoles(r,GridFightInvestmentHooks.supplyCount(r,this));r.choiceEquipmentIds.clear();for(int ignored:r.choiceOffers)r.choiceEquipmentIds.add(data.basicEquipmentPool.get(next(r,data.basicEquipmentPool.size()))); }
        else if(offers!=null) {r.choiceOffers=offers;r.phase=INVESTMENT;r.investmentMaxRerolls=GridFightInvestmentHooks.has(r,"Foresight")?0:1;r.investmentRerolls.clear();r.excludedInvestmentOffers.clear();} else r.phase=RETURN;
        if(r.portal==138 && r.level>=portalParam(138,0) && r.portalExpNodes<portalParam(138,1)){r.portalExpNodes++;addExp(r,portalParam(138,2));}
        beginBonusInvestment(r);
        return true;
    }
    public boolean returnPreparation(Run r,int queue) { if(r==null||r.phase!=RETURN||r.queue!=queue)return false;
        // A truce acquired in this node (possibly through a nested choice) also covers its combat.
        if(GridFightInvestmentHooks.skipCombat(r,this)){advance(r);return true;}
        int bonus=0;for(var role:r.roles)for(int id:role.equipmentIds){var item=GridFightEquipment.item(r,id);var row=item==null?null:data.equipment.get(item.equipmentId);if(row!=null&&"AvatarMaxNumberAdd".equals(row.get("EquipFunc").getAsString())){var params=row.getAsJsonArray("EffectParamList");int interval=params.size()>0?params.get(0).getAsJsonObject().get("Value").getAsInt():0,amount=params.size()>1?params.get(1).getAsJsonObject().get("Value").getAsInt():0;if(interval>0&&(r.battlesFinished+1)%interval==0)bonus=Math.addExact(bonus,amount);}}
        int balance=Math.addExact(r.gold,bonus);r.gold=balance;r.phase=PREPARING;r.queue++;GridFightInvestmentTimers.preparing(r,this);return true; }
    public boolean rerollEncounter(Run r,int queue){
        if(r==null||r.phase!=ENCOUNTER||r.queue!=queue||r.encounter==null||r.encounter.rerolls!=0)return false;
        var prepared=GridFightEncounters.prepare(r,this,1);if(prepared==null)return false;r.encounter=prepared.encounter();r.randomState=prepared.randomState();return true;
    }
    public boolean selectEncounter(Run r,int queue,int id,boolean update){
        if(r==null||r.queue!=queue||!GridFightEncounters.valid(r,this)||r.encounter.rewardGranted||!(update?(r.phase==RETURN||r.phase==PREPARING):r.phase==ENCOUNTER))return false;
        if(r.encounter.options.stream().noneMatch(option->option.id==id))return false;r.encounter.selectedId=id;if(!update){r.phase=RETURN;r.queue++;}return true;
    }

    /** Supported strategies have complete server-side effects or the reference's client-only battle effect. */
    private List<Integer> investmentOffers(Run r,int chapter) {
        var byQuality=investmentPools(r,chapter);
        if(GridFightInvestmentHooks.has(r,"Foresight")){
            var pool=byQuality.getOrDefault("Prismatic",List.of());
            return pool.isEmpty()?new ArrayList<>():new ArrayList<>(List.of(pool.get(next(r,pool.size()))));
        }
        var qualities=byQuality.entrySet().stream().filter(entry->entry.getValue().size()>=3).toList();if(qualities.isEmpty())return new ArrayList<>();
        var selected=qualities.get(next(r,qualities.size()));String quality=selected.getKey();
        if(r.investmentUpgrade){String upgraded=switch(quality){case "Silver"->"Gold";case "Gold"->"Prismatic";default->quality;};if(byQuality.getOrDefault(upgraded,List.of()).size()>=3)quality=upgraded;r.investmentUpgrade=false;}
        var result=new ArrayList<>(byQuality.get(quality));shuffle(r,result);return new ArrayList<>(result.subList(0,3));
    }
    private Map<String,List<Integer>> investmentPools(Run r,int chapter) {
        return investmentPools(r,chapter,null);
    }
    private Map<String,List<Integer>> investmentPools(Run r,int chapter,String onlyQuality) {
        var byQuality=new java.util.TreeMap<String,List<Integer>>();
        var supported=new ArrayList<>(List.of(100201,100401,100402,100403,103301,103401,103402,253101));supported.addAll(GridFightRewards.strategyIds().stream().sorted().toList());
        supported.addAll(GridFightInvestments.ids().stream().sorted().toList());
        for(int id:supported) {
            var a=data.augments.get(id);if(a==null||!data.seasonAugments.contains(id)||r.investments.contains(id))continue;
            if(onlyQuality!=null&&!onlyQuality.equals(a.get("Quality").getAsString()))continue;
            var chapters=ints(a,"ChapterLimitList");if(!chapters.isEmpty()&&!chapters.contains(chapter))continue;
            if(GridFightRewards.strategyIds().contains(id)&&!GridFightRewards.strategy(r,this,id,false))continue;
            if(GridFightInvestments.ids().contains(id)&&!GridFightInvestments.supported(r,this,id))continue;
            byQuality.computeIfAbsent(a.get("Quality").getAsString(),k->new ArrayList<>()).add(id);
        }
        return byQuality;
    }
    /** Quality is filtered before support checks, avoiding recursive Foresight eligibility. */
    List<Integer> bonusGoldPool(Run r){
        var current=node(r);if(current==null)return List.of();
        var pool=new ArrayList<>(investmentPools(r,current.chapter(),"Gold").getOrDefault("Gold",List.of()));
        pool.removeAll(r.choiceOffers);if(r.investmentResume!=null)pool.removeAll(r.investmentResume.offers);return pool;
    }
    private void beginBonusInvestment(Run r){
        if(r.investmentResume!=null||r.queuedInvestmentChoices.isEmpty())return;
        var choice=r.queuedInvestmentChoices.getFirst();var pool=new ArrayList<>(investmentPools(r,node(r).chapter()).getOrDefault(choice.quality,List.of()));
        if(r.phase==INVESTMENT)pool.removeAll(r.choiceOffers);
        if(pool.size()<3)throw new IllegalStateException("Bonus investment has fewer than three eligible choices");
        shuffle(r,pool);var resume=new InvestmentResume();resume.phase=r.phase;resume.offers=new ArrayList<>(r.choiceOffers);resume.equipment=new ArrayList<>(r.choiceEquipmentIds);resume.rerolls=new ArrayList<>(r.investmentRerolls);resume.excluded=new ArrayList<>(r.excludedInvestmentOffers);resume.maxRerolls=r.investmentMaxRerolls;
        r.investmentResume=resume;r.queuedInvestmentChoices.removeFirst();r.investmentSource=choice.source;r.investmentMaxRerolls=choice.rerolls;r.choiceOffers=new ArrayList<>(pool.subList(0,3));r.choiceEquipmentIds.clear();r.investmentRerolls.clear();r.excludedInvestmentOffers.clear();r.phase=INVESTMENT;
    }
    public boolean rerollInvestment(Run r,int queue,int id){
        if(r==null||r.phase!=INVESTMENT||queue!=r.queue||!r.choiceOffers.contains(id))return false;
        int slot=r.choiceOffers.indexOf(id),used=slot<r.investmentRerolls.size()?r.investmentRerolls.get(slot):0;if(used>=r.investmentMaxRerolls)return false;
        String quality=data.augments.get(id).get("Quality").getAsString();var pool=investmentPools(r,node(r).chapter()).getOrDefault(quality,List.of()).stream().filter(candidate->!r.choiceOffers.contains(candidate)&&!r.excludedInvestmentOffers.contains(candidate)&&(r.investmentResume==null||r.investmentResume.phase!=INVESTMENT||!r.investmentResume.offers.contains(candidate))).toList();if(pool.isEmpty())return false;
        while(r.investmentRerolls.size()<r.choiceOffers.size())r.investmentRerolls.add(0);r.choiceOffers.set(slot,pool.get(next(r,pool.size())));r.investmentRerolls.set(slot,used+1);r.excludedInvestmentOffers.add(id);return true;
    }
    public boolean investment(Run r,int queue,int id) {
        if(r==null||r.phase!=INVESTMENT||r.queue!=queue||!r.choiceOffers.contains(id)||r.investments.contains(id))return false;
        boolean exempt=GridFightInvestmentHooks.has(r,"Foresight");
        if(!acquireInvestment(r,id))return false;
        if(exempt)r.difficultyExemptInvestments.add(id);
        if(GridFightInvestments.economy(id)!=null&&"Foresight".equals(GridFightInvestments.economy(id).get("kind").getAsString())){
            var pool=bonusGoldPool(r);if(pool.isEmpty())throw new IllegalStateException("No eligible bonus gold investment");
            int bonus=pool.get(next(r,pool.size()));if(!acquireInvestment(r,bonus))throw new IllegalStateException("Bonus investment could not be applied");
        }
        r.choiceOffers.clear();r.phase=RETURN;r.queue++;
        if(r.investmentResume!=null){var resume=r.investmentResume;r.phase=resume.phase;r.choiceOffers=resume.offers;r.choiceEquipmentIds=resume.equipment;r.investmentRerolls=resume.rerolls;r.excludedInvestmentOffers=resume.excluded;r.investmentMaxRerolls=resume.maxRerolls;r.investmentResume=null;r.investmentSource=0;}
        beginBonusInvestment(r);GridFightInvestmentTimers.preparing(r,this);GridFightRoleForges.begin(r,this);return true;
    }
    private boolean acquireInvestment(Run r,int id){
        GridFightInvestments.initialize(r,this);
        switch(id) {
            case 100201 -> addExp(r,param(id,0));
            case 100401,100402,100403 -> {int cost=id==100401?2:id==100402?3:4;for(int i=0;i<param(id,0);i++){int role=rollRole(r,cost);addRole(r,role,1);merge(r,role);}}
            case 103301 -> {int hp=param(id,0);r.hp=Math.addExact(r.hp,hp);r.maxHp=Math.addExact(r.maxHp,hp);}
            case 103401,103402 -> r.gold=Math.addExact(r.gold,param(id,0));
            case 253101 -> {} // Front-row eidolon effect is executed by the client from battle sync_augment_info.
            default -> {if(GridFightInvestments.ids().contains(id)){if(!GridFightInvestments.select(r,this,id))return false;}else if(!GridFightRewards.strategy(r,this,id,true))return false;}
        }
        r.investments.add(id);if(r.portal==147)r.gold=Math.addExact(r.gold,portalParam(147,0)*r.investments.size());
        GridFightInvestments.selected(r,this);
        return true;
    }
    private int param(int id,int index){return data.augments.get(id).getAsJsonArray("EffectParamList").get(index).getAsJsonObject().get("Value").getAsInt();}
    private int portalParam(int id,int index){return data.portals.get(id).getAsJsonArray("EffectParamList").get(index).getAsJsonObject().get("Value").getAsInt();}
    public boolean supply(Run r,int queue,int index) {
        if(r==null||r.phase!=SUPPLY||r.queue!=queue||index<0||index>=r.choiceOffers.size()||freeBench(r)==0)return false;
        if(r.choiceEquipmentIds.size()!=r.choiceOffers.size())return false;
        int roleId=r.choiceOffers.get(index);addRole(r,roleId,1);merge(r,roleId);GridFightEquipment.award(r,this,r.choiceEquipmentIds.get(index));
        GridFightInvestmentHooks.supplySelected(r,this,index);
        r.choiceOffers.clear();r.choiceEquipmentIds.clear();advance(r);return true;
    }

    public boolean buy(Run r,List<Integer> slots) {
        if(!preparing(r)||GridFightInvestmentHooks.shopClosed(r,this)||slots.isEmpty()||new HashSet<>(slots).size()!=slots.size())return false;
        int cost=0;
        for(int index:slots) {if(index<0||index>=r.shop.size()||r.shop.get(index).sold||GridFightInvestments.excludedFromShop(r,r.shop.get(index).roleId))return false;cost=Math.addExact(cost,r.shop.get(index).price);}
        // Validate the whole transaction before debiting. Merge capacity is evaluated after acquisition, with overflow limited to one purchase batch.
        if(cost>r.gold)return false;
        if(GridFightBench.limited(r,this)){
            var preview=GridFightInvestments.copy(r);
            for(int slot:slots){var goods=preview.shop.get(slot);if(!acquireRole(preview,goods.roleId,GridFightInvestments.purchaseStar(preview,this,goods)))return false;}
        }else if(r.roles.size()+slots.size()>data.constant("GridFight_Bench_AvatarNum")+13)return false;
        var purchased=slots.stream().map(r.shop::get).toList();
        r.gold-=cost;GridFightInvestments.spent(r,cost);for(var g:purchased){int star=GridFightInvestments.purchaseStar(r,this,g);if(!acquireRole(r,g.roleId,star))return false;g.sold=true;}GridFightInvestments.purchased(r,this,purchased);GridFightInvestmentHooks.purchased(r,this,purchased);for(var goods:r.shop)if(GridFightInvestments.excludedFromShop(r,goods.roleId))goods.sold=true;return true;
    }
    public int shopRefreshCost(Run r){return r!=null&&r.freeShopRefreshes>0?0:data.constant("GridFight_LotteryRefreshGold");}
    public boolean refreshShop(Run r) {int cost=shopRefreshCost(r);if(!preparing(r)||GridFightInvestmentHooks.shopClosed(r,this)||r.gold<cost)return false;if(r.freeShopRefreshes>0)r.freeShopRefreshes--;else r.gold-=cost;GridFightInvestments.spent(r,cost);refresh(r,GridFightInvestmentHooks.fixedRefreshCost(r,this));GridFightInvestmentHooks.refreshed(r,this,cost);return true;}
    public boolean lockShop(Run r,boolean lock) {if(!preparing(r))return false;r.shopLocked=lock;return true;}
    public boolean buyExp(Run r) {if(!preparing(r)||r.level>=GridFightInvestmentHooks.maxLevel(r,this))return false;int hp=GridFightInvestmentHooks.hpXpCost(r,this),cost=GridFightInvestments.expCost(r,this);if(hp>0){if(r.hp<=hp)return false;r.hp-=hp;}else{if(r.gold<cost)return false;r.gold-=cost;GridFightInvestments.spent(r,cost);}addExp(r,data.constant("GridFight_LevelUpExp"));GridFightInvestments.boughtExp(r,this);return true;}
    public void addExp(Run r,int amount) {GridFightInvestments.initialize(r,this);int before=r.level,max=GridFightInvestmentHooks.maxLevel(r,this);r.exp=Math.addExact(r.exp,amount);while(r.level<max){int need=number(data.levels.get(r.level),"LevelUpExp");if(need<=0||r.exp<need)break;r.exp-=need;r.level++;}if(r.level>=max)r.exp=0;if(r.level!=before&&!r.deferInvestmentLevels){GridFightInvestments.levelChanged(r,this);GridFightInvestmentHooks.levelChanged(r,this,before);}}
    void refresh(Run r) {refresh(r,0);}
    private void refresh(Run r,int forcedCost) {r.shop.clear();for(int i=0;i<data.constant("GridFight_CardNumberPerRefresh");i++){var g=new Goods();g.roleId=forcedCost>0?rollRole(r,forcedCost):rollShopRole(r);g.price=data.price(g.roleId,1,false);r.shop.add(g);}GridFightInvestmentHooks.shopGenerated(r,this);GridFightSpotLights.shopGenerated(r,this);}
    private int rollShopRole(Run r) {
        var weights=data.levels.get(r.level);int total=0;for(int i=1;i<=5;i++)if(hasCost(r,i))total+=number(weights,"Rarity"+i+"Weight");
        if(total<=0)throw new IllegalStateException("No supported GridFight shop rarity");int roll=next(r,total);
        for(int i=1;i<=5;i++){if(!hasCost(r,i))continue;int weight=number(weights,"Rarity"+i+"Weight");if(roll<weight)return rollRole(r,i);roll-=weight;}throw new IllegalStateException();
    }
    private boolean hasCost(Run r,int cost){return data.rolePool.stream().anyMatch(id->number(data.roles.get(id),"Rarity")==cost&&!GridFightInvestments.excludedFromShop(r,id));}
    private int rollRole(Run r,int cost){var pool=data.rolePool.stream().filter(id->number(data.roles.get(id),"Rarity")==cost&&!GridFightInvestments.excludedFromShop(r,id)).toList();if(pool.isEmpty())throw new IllegalStateException("Missing GridFight cost "+cost);return pool.get(next(r,pool.size()));}
    private List<Integer> distinctRoles(Run r,int count){var pool=new ArrayList<>(data.rolePool);shuffle(r,pool);return new ArrayList<>(pool.subList(0,Math.min(count,pool.size())));}
    private Role addRole(Run r,int id,int star){var role=new Role();role.id=r.nextRoleId;r.nextRoleId=Math.addExact(r.nextRoleId,1);role.roleId=id;role.star=star;role.position=freeBench(r);r.roles.add(role);GridFightInvestmentHooks.roleAcquired(r,this,id,star);return role;}
    int freeBench(Run r){int limit=benchCapacity(r)+(GridFightBench.limited(r,this)?0:data.constant("GridFight_Bench_OverFlow_AvatarNum"));for(int pos=14;pos<14+limit;pos++){int p=pos;if(r.roles.stream().noneMatch(x->x.position==p)&&r.forges.stream().noneMatch(x->x.position==p))return pos;}return 0;}
    boolean acquireRole(Run r,int id,int star){if(!data.rolePool.contains(id)||!data.roleStars.containsKey(id*16+star)||freeBench(r)==0&&(!data.roleStars.containsKey(id*16+star+1)||r.roles.stream().filter(x->x.roleId==id&&x.star==star).count()<2))return false;addRole(r,id,star);merge(r,id);return true;}
    /** Only a pinned seasonal shop may grant its excluded fake Pam King role. */
    boolean acquireTrailblazeRole(Run r,int id,int star){
        if(id!=GridFightTrailblaze.UNLOCK_ROLE)return acquireRole(r,id,star);
        if(!data.roles.containsKey(id)||number(data.roles.get(id),"SeasonID")!=r.season||!data.roleStars.containsKey(id*16+star)
                ||freeBench(r)==0&&(!data.roleStars.containsKey(id*16+star+1)||r.roles.stream().filter(x->x.roleId==id&&x.star==star).count()<2))return false;
        addRole(r,id,star);merge(r,id);return true;
    }
    void merge(Run r,int id) {
        for(int star=1;star<4;star++){
            int s=star;var candidates=r.roles.stream().filter(x->x.roleId==id&&x.star==s).sorted(Comparator.comparingInt((Role x)->x.position>=1&&x.position<=4?0:x.position<=13&&x.position>0?1:2).thenComparingInt(x->x.id)).toList();
            while(candidates.size()>=3&&data.roleStars.containsKey(id*16+star+1)){
                var keep=candidates.get(0);keep.star++;
                for(var lost:candidates.subList(1,3)){GridFightEquipment.inherit(r,data,keep,lost);GridFightInvestmentProperties.inherit(keep,lost);GridFightSpotLights.inherit(r,keep,lost);r.roles.remove(lost);}
                GridFightInvestmentHooks.roleMerged(r,this,keep.star);
                candidates=r.roles.stream().filter(x->x.roleId==id&&x.star==s).sorted(Comparator.comparingInt(x->x.id)).toList();
            }
        }
    }
    public boolean positions(Run r,Map<Integer,Integer> changes) {
        if(!preparing(r)||changes.isEmpty())return false;
        for(var role:r.roles)if(role.employmentLocked&&changes.getOrDefault(role.id,role.position)>=14)return false;
        var positions=new HashMap<Integer,Integer>();for(var role:r.roles)positions.put(role.id,role.position);
        for(var e:changes.entrySet()){int p=e.getValue();if(!positions.containsKey(e.getKey())||!(p>=1&&p<=4+offFieldCapacity(r)||p>=14&&p<14+benchCapacity(r))||GridFightCameo.occupied(r,p)||r.forges.stream().anyMatch(forge->forge.position==p))return false;positions.put(e.getKey(),p);}
        long active=positions.values().stream().filter(p->p>=1&&p<=13).count();
        long previous=r.roles.stream().filter(role->role.position>=1&&role.position<=13).count();
        // A newly lowered cap must still let the player bench surplus roles one at a time.
        if(new HashSet<>(positions.values()).size()!=positions.size()||active>capacity(r)&&active>=previous)return false;
        for(var role:r.roles)role.position=positions.get(role.id);return true;
    }
    public boolean sell(Run r,int uniqueId) {
        if(!preparing(r)||data.tutorial(r.divisionId))return false;
        var role=r.roles.stream().filter(x->x.id==uniqueId).findFirst().orElse(null);if(role==null||role.employmentLocked||!role.equipmentIds.isEmpty())return false;
        r.gold=Math.addExact(r.gold,data.price(role.roleId,role.star,true));r.roles.remove(role);return true;
    }
    public boolean canBattle(Run r){var n=node(r);return preparing(r)&&r.phase==PREPARING&&r.spotLightChoice==null&&!GridFightSpotLights.due(r,this)&&n!=null&&data.nodeType(n)>=1&&data.nodeType(n)<=4&&r.roles.stream().anyMatch(x->x.position>=1&&x.position<=4)&&r.roles.stream().filter(x->x.position>=1&&x.position<=13).count()<=capacity(r);}
    private boolean preparing(Run r){return preparationEditable(r);}
    static boolean preparationEditable(Run r){return r!=null&&!r.settled&&(r.phase==PREPARING||r.phase==SPOTLIGHT&&r.spotLightChoice!=null);}
    public record Settlement(int progress,int previousHp,int basicGold,int interestGold,int streakGold,int previousWins,int previousLevel,int previousExp,boolean ended,boolean victory) {}
    public Settlement finish(Run r,int progress,boolean normalEnd) {
        return finish(r,progress,normalEnd,null);
    }
    Settlement finish(Run r,int progress,boolean normalEnd,emu.lunarcore.proto.gridfight4752.GridFightProtocol4752.GridFightBattleResultStatistics completedStats) {
        return finish(r,progress,normalEnd,completedStats,true);
    }
    Settlement finish(Run r,int progress,boolean normalEnd,emu.lunarcore.proto.gridfight4752.GridFightProtocol4752.GridFightBattleResultStatistics completedStats,boolean noAvatarDied) {
        if(r==null||r.phase!=IN_BATTLE||progress<0||progress>100)throw new IllegalStateException("Invalid GridFight battle settlement");
        var n=node(r);int hp=r.hp,previousWins=r.wins,previousLevel=r.level,previousExp=r.exp;
        var encounterReward="EliteBranch".equals(n.type())?GridFightEncounters.selected(r):null;
        if("EliteBranch".equals(n.type())&&(!GridFightEncounters.valid(r,this)||encounterReward==null||r.encounter.rewardGranted||!GridFightEncounters.canGrant(r,this,encounterReward)))throw new IllegalStateException("Invalid saved encounter reward plan");
        GridFightOwlbert.reconcile(r,this);
        if(!normalEnd)progress=Math.min(progress,99);
        int guardChapter=switch(r.petPalEffectId){case 102001->1;case 102002->2;case 102003->3;default->0;};
        if(progress<100&&!r.petPalGuardUsed&&guardChapter>0&&n.chapter()>=guardChapter){r.petPalGuardUsed=true;progress=100;}
        var penalty=data.penalties.get(GridFightEncounters.penalty(r,this));if(penalty==null)throw new IllegalStateException("Missing GridFight penalty rule");
        if(progress<100){long loss=number(penalty,"ThresholdPassBasicPlayerHPPenalty")+(long)(100-progress)*number(penalty,"ProgressPenaltyCoefficient")/100;
            if(progress<number(penalty,"ThresholdPosition"))loss+=number(penalty,"ThresholdFailPlayerHPPenalty");loss=GridFightInvestmentHooks.hpLoss(r,this,loss);r.hp=(int)Math.max(0,r.hp-loss);}
        boolean hpDecreased=r.hp<hp;
        GridFightInvestmentBattle.countdownRewards(r,this,completedStats);
        if(!"Monster".equals(n.type()))r.wins=progress==100?r.wins+1:GridFightInvestmentHooks.preserveStreak(r)?r.wins:0;
        int interest=Math.min(GridFightInvestments.interestCap(r,this),r.gold/data.constant("GridFight_DepositPerInterest"));
        int streak=data.victoryBonuses.keySet().stream().filter(count->count<=r.wins).max(Integer::compareTo).map(count->number(data.victoryBonuses.get(count),"GoldBonus")).orElse(0);
        streak=Math.multiplyExact(streak,GridFightInvestmentHooks.multiplier(r,this,"StreakMultiplier"));
        r.gold=Math.addExact(r.gold,Math.addExact(n.basicGold(),Math.addExact(interest,streak)));addExp(r,data.constant("GridFight_GainExpWhenWaveEnd"));
        if(encounterReward!=null&&progress>=number(penalty,"ThresholdPosition"))GridFightEncounters.grant(r,this,encounterReward);
        GridFightInvestmentHooks.battleFinished(r,this,n,hp,normalEnd&&progress==100,hpDecreased,noAvatarDied);
        if(normalEnd||completedStats!=null)GridFightTrailblaze.battleFinished(r,this);
        r.battlesFinished++;r.battleId=0;
        boolean last=r.node+1>=data.routes.get(r.routeId).size(),ended=r.hp==0||last;
        if(ended){if(last&&r.hp>0)GridFightInvestments.terminalBossFinished(r,this,n);r.settled=true;r.phase=FINISHED;}else advance(r);
        return new Settlement(progress,hp,n.basicGold(),interest,streak,previousWins,previousLevel,previousExp,ended,last&&r.hp>0&&progress==100);
    }
    static int next(Run r,int bound){if(bound<=0)throw new IllegalArgumentException();long x=r.randomState;x^=x<<13;x^=x>>>7;x^=x<<17;r.randomState=x;return (int)Long.remainderUnsigned(x,bound);}
    private static <T> void shuffle(Run r,List<T> a){for(int i=a.size()-1;i>0;i--){int j=next(r,i+1);T t=a.get(i);a.set(i,a.get(j));a.set(j,t);}}
}
