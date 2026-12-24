package emu.lunarcore.game.avatar;

import java.util.ArrayList;
import java.util.List;

import dev.morphia.annotations.Entity;
import emu.lunarcore.data.GameData;
import emu.lunarcore.data.excel.AvatarExcel;
import emu.lunarcore.game.inventory.GameItem;
import emu.lunarcore.game.player.Player;
import it.unimi.dsi.fastutil.ints.Int2IntMap;
import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import lombok.Getter;
import lombok.Setter;

/**
 * A helper class that contains information about an avatar's rank.
 */
@Getter
@Entity(useDiscriminator = false)
public class AvatarData {
    @Setter
    private int rank;               // Eidolons
    private Int2IntMap skillTree;   // Skill tree
    private int skinId;             // Avatar skin id
    private int enhanceId;          // Enhance state
    private List<Integer> exRankIdList = new ArrayList<>();

    public List<Integer> getExRankIdList() {
        return exRankIdList == null ? List.of() : List.copyOf(exRankIdList);
    }

    void replaceExRankIds(List<Integer> ids) {
        this.exRankIdList = new ArrayList<>(ids);
    }
    
    @Deprecated
    private Int2IntMap skills;      // Skill tree (old)
    
    @Setter
    private transient BaseAvatar baseAvatar;
    private transient Int2ObjectMap<GameItem> equips;
        
    @Deprecated // Morphia only
    public AvatarData() {
        this.equips = new Int2ObjectOpenHashMap<>();
    }
    
    public AvatarData(AvatarExcel excel) {
        this();
        this.skillTree = new Int2IntOpenHashMap();
        this.addDefaultSkills(excel);
    }
    
    public Player getOwner() {
        return this.getBaseAvatar().getOwner();
    }
    
    private void addDefaultSkills(AvatarExcel excel) {
        if (excel == null) return;
        for (var skillExcel : excel.getDefaultSkillTrees()) {
            // Check enhance id
            if (skillExcel.getEnhancedID() != this.getEnhanceId()) {
                continue;
            }
            
            // Add skill tree
            this.skillTree.put(skillExcel.getAnchorId(), skillExcel.getLevel());
        }
    }

    /** Backfills any newly introduced default-unlocked skill tree anchors (e.g. Finality Point24) on existing saves. */
    public void ensureDefaultSkills(AvatarExcel excel) {
        if (excel == null) return;
        if (this.skillTree == null) {
            this.skillTree = new Int2IntOpenHashMap();
        }
        for (var skillExcel : excel.getDefaultSkillTrees()) {
            if (skillExcel.getEnhancedID() != this.getEnhanceId()) continue;
            int anchor = skillExcel.getAnchorId();
            if (anchor > 0 && !this.skillTree.containsKey(anchor)) {
                this.skillTree.put(anchor, Math.max(1, skillExcel.getLevel()));
            }
        }
    }
    
    public boolean setEnhanceId(int enhanceId) {
        // Sanity check
        if (this.enhanceId == enhanceId) {
            return false;
        }
        
        // Update enhance state
        this.enhanceId = enhanceId;
        
        // Success
        return true;
    }
    
    public void setSkinId(int skinId) {
        this.skinId = skinId;
    }
    
    /**
     * Converts skilltrees to skill anchor types
     */
    public void fixSkills() {
        // Check skills
        if (this.skills == null || this.skills.isEmpty()) {
            return;
        }
        
        // Create skill tree
        this.skillTree = new Int2IntOpenHashMap();
        
        // Convert from point id to anchor id
        for (var entry : this.skills.int2IntEntrySet()) {
            int pointId = entry.getIntKey();
            int level = entry.getIntValue();
            
            var excel = GameData.getAvatarSkillTreeExcelMap().get(pointId, level);
            if (excel == null) continue;
            
            // Add skill tree
            this.skillTree.put(excel.getAnchorId(), excel.getLevel());
        }
        
        // Clear old skills
        this.skills = null;
    }
}
