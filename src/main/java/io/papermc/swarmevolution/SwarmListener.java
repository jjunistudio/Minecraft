package io.papermc.swarmevolution;

import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.player.PlayerMoveEvent;

/**
 * 플레이어의 행동을 "목격"하고 군체에게 가르치는 리스너.
 *
 * 핵심 아이디어: 군체는 스스로 뭘 할지 모른다.
 * 오직 플레이어가 하는 걸 봐야만 그 행동을 배운다(모방 학습).
 */
public class SwarmListener implements Listener {

    private final SwarmEvolution plugin;

    public SwarmListener(SwarmEvolution plugin) {
        this.plugin = plugin;
    }

    /**
     * 플레이어가 무언가를 때릴 때.
     * 군체 몹을 직접 공격하는 걸 목격하면 -> ATTACK(공격) 학습.
     */
    @EventHandler
    public void onPlayerAttack(EntityDamageByEntityEvent event) {
        // 공격한 주체가 플레이어인가?
        if (!(event.getDamager() instanceof Player player)) {
            return;
        }
        // 맞은 대상이 우리 군체 몹인가?
        if (event.getEntity() instanceof Mob mob && plugin.getSwarm().contains(mob)) {
            // 플레이어가 "때린다"는 개념을 군체가 목격 -> 공격 학습
            plugin.onLearn(SwarmKnowledge.Ability.ATTACK, player);
            // 공격을 배우면 추적도 자연히 따라온다(쫓아가서 때려야 하니까)
            plugin.onLearn(SwarmKnowledge.Ability.TRACK, player);
        }
    }

    /**
     * 플레이어가 이동할 때.
     * 군체 근처에서 빠르게 움직이는(도망/회피) 걸 목격하면 -> TRACK(추적) 학습.
     *
     * PlayerMoveEvent는 매우 자주 발생하므로, 실제 위치가 바뀐 경우만,
     * 그리고 아직 추적을 못 배운 경우에만 가볍게 검사한다.
     */
    @EventHandler
    public void onPlayerMove(PlayerMoveEvent event) {
        // 이미 추적을 배웠으면 더 볼 필요 없음
        if (plugin.getKnowledge().knows(SwarmKnowledge.Ability.TRACK)) {
            return;
        }
        // 블록 단위 이동이 없으면 무시(미세한 시선 이동 등)
        if (event.getTo() == null
                || event.getFrom().getBlockX() == event.getTo().getBlockX()
                && event.getFrom().getBlockZ() == event.getTo().getBlockZ()) {
            return;
        }

        Player player = event.getPlayer();
        // 군체 중 한 마리라도 10칸 이내에서 이 움직임을 "봤다면" 추적 학습
        for (Mob mob : plugin.getSwarm()) {
            if (!mob.isValid()) continue;
            if (mob.getWorld() != player.getWorld()) continue;
            if (mob.getLocation().distanceSquared(player.getLocation()) <= 10 * 10) {
                plugin.onLearn(SwarmKnowledge.Ability.TRACK, player);
                break;
            }
        }
    }
}
