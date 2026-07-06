package io.papermc.swarmevolution;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.entity.Zombie;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 군체 진화 플러그인 메인 클래스.
 *
 * 흐름:
 *  1) /swarm start  -> 백지상태 몹들을 스폰. 아무것도 못 함(그냥 배회).
 *  2) 플레이어가 몹을 때림 -> SwarmListener가 감지 -> ATTACK 학습.
 *  3) 학습 후엔 매 틱마다 도는 행동 루프가 "배운 능력"만 골라 실행.
 */
public class SwarmEvolution extends JavaPlugin {

    // 군체가 학습한 지식 (전체 공유)
    private final SwarmKnowledge knowledge = new SwarmKnowledge();

    // 현재 살아있는 군체 몹들
    private final List<Mob> swarm = new ArrayList<>();

    // 게임 진행 중 반복 실행되는 행동 루프 핸들
    private BukkitTask behaviorTask;

    @Override
    public void onEnable() {
        // 플레이어 행동을 감시하는 리스너 등록
        getServer().getPluginManager().registerEvents(new SwarmListener(this), this);
        getLogger().info("SwarmEvolution 활성화됨. /swarm start 로 시작하세요.");
    }

    @Override
    public void onDisable() {
        stopGame();
        getLogger().info("SwarmEvolution 비활성화됨.");
    }

    // ---- 외부(리스너)에서 접근하는 메서드들 ----

    public SwarmKnowledge getKnowledge() {
        return knowledge;
    }

    public List<Mob> getSwarm() {
        return swarm;
    }

    /**
     * 능력을 새로 학습했을 때 호출. 처음 배우는 거면 전체에게 연출/알림을 띄운다.
     */
    public void onLearn(SwarmKnowledge.Ability ability, Player from) {
        boolean isNew = knowledge.learn(ability);
        if (isNew) {
            String msg = "§c[군체] §f새로운 능력을 학습했습니다: §e" + abilityName(ability);
            Bukkit.broadcastMessage(msg);
            // 학습한 모든 몹 위에 파티클로 "진화" 연출
            for (Mob mob : swarm) {
                if (mob.isValid()) {
                    mob.getWorld().spawnParticle(
                            org.bukkit.Particle.WITCH, // 마법 같은 파티클
                            mob.getLocation().add(0, 1.0, 0),
                            15, 0.3, 0.5, 0.3, 0.0);
                }
            }
        }
    }

    private String abilityName(SwarmKnowledge.Ability a) {
        return switch (a) {
            case ATTACK -> "공격";
            case TRACK  -> "추적";
            case RANGED -> "원거리 공격";
            case BUILD  -> "건축";
            case BREAK  -> "파괴";
        };
    }

    // ---- 게임 제어 ----

    /** 백지상태 군체를 스폰하고 행동 루프를 시작. */
    private void startGame(Player player) {
        stopGame(); // 이전 게임 정리
        knowledge.reset();

        World world = player.getWorld();
        Location base = player.getLocation();

        // 플레이어 주변에 좀비 5마리 스폰 (외형은 좀비지만 능력은 백지)
        int spawnCount = 5;
        for (int i = 0; i < spawnCount; i++) {
            Location loc = base.clone().add(
                    ThreadLocalRandom.current().nextInt(-8, 9),
                    0,
                    ThreadLocalRandom.current().nextInt(-8, 9));
            loc.setY(world.getHighestBlockYAt(loc) + 1);

            Zombie zombie = (Zombie) world.spawnEntity(loc, EntityType.ZOMBIE);
            zombie.setCustomName("§7군체");
            zombie.setCustomNameVisible(true);
            // 햇빛에 안 타게 (낮에도 테스트 가능하도록)
            zombie.setShouldBurnInDay(false);
            // 백지상태: 일단 플레이어를 인식/추적하지 못하게 타겟 제거
            zombie.setTarget(null);
            swarm.add(zombie);
        }

        // 1초에 4번(5틱마다) 행동을 갱신하는 루프 시작
        behaviorTask = Bukkit.getScheduler().runTaskTimer(this, this::behaviorTick, 0L, 5L);

        player.sendMessage("§a군체가 깨어났습니다. 그들은 아직 아무것도 모릅니다...");
        player.sendMessage("§7몹을 공격해보세요. 그들이 당신을 따라 배우기 시작합니다.");
    }

    /** 게임 종료: 루프 중단 + 몹 제거. */
    private void stopGame() {
        if (behaviorTask != null) {
            behaviorTask.cancel();
            behaviorTask = null;
        }
        for (Mob mob : swarm) {
            if (mob.isValid()) {
                mob.remove();
            }
        }
        swarm.clear();
    }

    /**
     * 행동 루프: 군체가 "배운 능력"에 따라 매번 행동을 갱신한다.
     * 안 배운 능력은 실행하지 않는다.
     */
    private void behaviorTick() {
        // 죽은 몹은 목록에서 제거
        swarm.removeIf(mob -> !mob.isValid());

        if (swarm.isEmpty()) {
            return;
        }

        // 가장 가까운 플레이어를 찾기 위한 기준
        for (Mob mob : swarm) {
            Player nearest = findNearestPlayer(mob);
            if (nearest == null) {
                continue;
            }

            // TRACK을 배웠으면 플레이어를 타겟으로 설정(추적 시작).
            // 안 배웠으면 타겟을 비워 둬서 멍하니 배회하게 한다.
            if (knowledge.knows(SwarmKnowledge.Ability.TRACK)) {
                mob.setTarget(nearest);
            } else {
                mob.setTarget(null);
            }
        }
    }

    /** 몹 기준 가장 가까운(50칸 이내) 플레이어 찾기. */
    private Player findNearestPlayer(Mob mob) {
        Player best = null;
        double bestDist = 50 * 50; // 거리 제곱으로 비교(빠름)
        for (Player p : mob.getWorld().getPlayers()) {
            if (p.getGameMode() == org.bukkit.GameMode.SPECTATOR) continue;
            double d = p.getLocation().distanceSquared(mob.getLocation());
            if (d < bestDist) {
                bestDist = d;
                best = p;
            }
        }
        return best;
    }

    // ---- 명령어 처리: /swarm start|stop|status ----

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!command.getName().equalsIgnoreCase("swarm")) {
            return false;
        }
        if (!(sender instanceof Player player)) {
            sender.sendMessage("이 명령어는 게임 내 플레이어만 사용할 수 있습니다.");
            return true;
        }
        if (args.length == 0) {
            player.sendMessage("§e사용법: /swarm <start|stop|status>");
            return true;
        }

        switch (args[0].toLowerCase()) {
            case "start" -> startGame(player);
            case "stop" -> {
                stopGame();
                player.sendMessage("§c군체를 정지시켰습니다.");
            }
            case "status" -> {
                player.sendMessage("§b군체 상태:");
                player.sendMessage("§7- 생존 개체: §f" + swarm.size());
                player.sendMessage("§7- 학습한 능력 수: §f" + knowledge.count());
                player.sendMessage("§7- 공격: " + yn(knowledge.knows(SwarmKnowledge.Ability.ATTACK))
                        + " §7추적: " + yn(knowledge.knows(SwarmKnowledge.Ability.TRACK)));
            }
            default -> player.sendMessage("§e사용법: /swarm <start|stop|status>");
        }
        return true;
    }

    private String yn(boolean b) {
        return b ? "§a[O]" : "§c[X]";
    }
}
