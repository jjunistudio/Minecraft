package io.papermc.swarmevolution;

import java.util.EnumSet;
import java.util.Set;

/**
 * 군체가 지금까지 학습한 능력들을 저장하는 "공유 지식".
 * 개체 하나하나가 아니라 군체 전체가 이 지식을 공유한다.
 * 플레이어 행동을 목격하면 해당 능력이 여기에 추가(잠금 해제)된다.
 */
public class SwarmKnowledge {

    /** 군체가 배울 수 있는 능력 목록. 앞으로 여기에 계속 추가하면 된다. */
    public enum Ability {
        ATTACK,   // 근접 공격 (플레이어가 몹을 때리는 걸 보면 학습)
        TRACK,    // 플레이어 추적 (플레이어가 도망/이동하는 걸 보면 학습)
        RANGED,   // 원거리 공격 (플레이어가 활 쏘는 걸 보면 학습)
        BUILD,    // 블록 쌓기 (플레이어가 블록 놓는 걸 보면 학습)
        BREAK     // 블록 부수기 (플레이어가 블록 부수는 걸 보면 학습)
    }

    // 현재까지 학습된 능력들. 처음엔 텅 비어 있다 = 백지상태.
    private final Set<Ability> learned = EnumSet.noneOf(Ability.class);

    /** 능력을 새로 학습한다. 처음 배우는 거면 true를 반환(연출용). */
    public boolean learn(Ability ability) {
        return learned.add(ability);
    }

    /** 이 능력을 이미 배웠는지 확인. */
    public boolean knows(Ability ability) {
        return learned.contains(ability);
    }

    /** 모든 학습 내용을 초기화 (게임 재시작 시). */
    public void reset() {
        learned.clear();
    }

    /** 지금까지 배운 능력 개수. */
    public int count() {
        return learned.size();
    }
}
