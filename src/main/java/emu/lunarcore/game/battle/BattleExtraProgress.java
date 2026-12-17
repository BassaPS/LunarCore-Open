package emu.lunarcore.game.battle;

import java.util.LinkedHashSet;
import java.util.Set;

import dev.morphia.annotations.Entity;
import lombok.Getter;
import lombok.Setter;

/** Persisted battle-adjacent progression (Battle College completions & stamina claimed). */
@Getter
@Setter
@Entity(useDiscriminator = false)
public class BattleExtraProgress {
    private Set<Integer> finishedBattleCollegeIds = new LinkedHashSet<>();
    private int battleCollegeStamina;

    public Set<Integer> getFinishedBattleCollegeIds() {
        if (finishedBattleCollegeIds == null) finishedBattleCollegeIds = new LinkedHashSet<>();
        return finishedBattleCollegeIds;
    }
}
