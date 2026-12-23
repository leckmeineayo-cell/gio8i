package com.zombienights;

import com.zombienights.network.Network;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/**
 * Ночные орды. Орда приходит ровно в 00:00 (полночь по игровым часам, это 18000-й тик суток).
 * Чем больше прошло ночей, тем больше зомби возле каждого игрока.
 * Каждую 10-ю ночь к игроку приходит железный зомби.
 * <p>
 * Орда приходит волнами: в 00:00 сразу вся волна, а когда игрок её победил (все зомби волны убиты),
 * через {@link #WAVE_PAUSE} тиков приходит следующая, и так до 05:00. Пока волна жива, у игрока сверху
 * полоска «Волна зомби» и играет музыка.
 */
@Mod.EventBusSubscriber(modid = ZombieNights.MODID)
public final class NightSpawner {

    /** Полночь (00:00): тик суток, когда приходит орда. */
    public static final long HORDE_START = 18000L;
    /** До этого тика (05:00) орда пополняется, дальше зомби уже горят на рассвете. */
    public static final long HORDE_END = 23000L;

    /** Сколько зомби возле игрока в первую ночь. */
    private static final int BASE_ZOMBIES = 6;
    /** На сколько больше зомби с каждой следующей ночью. */
    private static final int PER_NIGHT = 3;
    /** Предел, чтобы игра не зависла. */
    private static final int MAX_ZOMBIES = 60;
    /** Сколько зомби добавляем за один заход (раз в секунду), если волна не смогла заспавниться сразу вся. */
    private static final int SPAWN_PER_CYCLE = 4;
    /** Сколько тиков после начала волны ещё добираем недостающих зомби. */
    private static final long FILL_TICKS = 600L;
    /** Пауза между победой над волной и приходом следующей: 20 секунд. */
    private static final long WAVE_PAUSE = 400L;
    /** Каждую какую ночь приходит железный зомби. */
    private static final int IRON_EVERY = 10;

    private static final String KEY_HORDE_NIGHT = "zombienights_horde_night";
    private static final String KEY_IRON_NIGHT = "zombienights_iron_night";

    /** Сколько зомби с топором и киркой ещё осталось заспавнить в эту ночь: игрок -> {топоры, кирки}. */
    private static final Map<UUID, int[]> PENDING_TOOLS = new HashMap<>();

    /** Одна волна зомби возле игрока. */
    private static final class Wave {
        final String tag;
        final long start;
        final int target;
        int total;
        boolean ironPending;
        int lastTotal = -1;
        int lastAlive = -1;
        long lastSend;

        Wave(String tag, long start, int target) {
            this.tag = tag;
            this.start = start;
            this.target = target;
        }
    }

    /** Текущая волна каждого игрока. */
    private static final Map<UUID, Wave> WAVES = new HashMap<>();
    /** Когда (по игровому времени) игроку можно запускать следующую волну. */
    private static final Map<UUID, Long> NEXT_WAVE = new HashMap<>();
    private static long nextWaveId = System.currentTimeMillis();

    private NightSpawner() {
    }

    @SubscribeEvent
    public static void onLevelTick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || event.side.isClient()
                || !(event.level instanceof ServerLevel level)
                || level.dimension() != Level.OVERWORLD) {
            return;
        }

        long dayTime = level.getDayTime();
        long timeOfDay = dayTime % 24000L;
        if (timeOfDay < HORDE_START || timeOfDay > HORDE_END) {
            // не ночь (или уже рассвет): все волны заканчиваются
            if (!WAVES.isEmpty() || !NEXT_WAVE.isEmpty()) {
                endAllWaves(level);
            }
            return;
        }
        int night = (int) (dayTime / 24000L) + 1;
        long now = level.getGameTime();

        // игроки, которые вышли из Верхнего мира, из игры или стали наблюдателями
        if (!WAVES.isEmpty()) {
            Iterator<Map.Entry<UUID, Wave>> it = WAVES.entrySet().iterator();
            while (it.hasNext()) {
                UUID id = it.next().getKey();
                ServerPlayer p = level.getServer().getPlayerList().getPlayer(id);
                if (p == null || p.level() != level || p.isSpectator()) {
                    it.remove();
                    if (p != null) {
                        Network.sendWave(p, 0, 0);
                    }
                }
            }
        }

        for (ServerPlayer player : level.players()) {
            if (player.isSpectator()) {
                continue;
            }
            UUID id = player.getUUID();
            CompoundTag data = player.getPersistentData();

            // Первый тик новой ночи для этого игрока: выбираем топоры и кирки, первая волна приходит сразу
            if (data.getInt(KEY_HORDE_NIGHT) != night) {
                data.putInt(KEY_HORDE_NIGHT, night);
                rollTools(level, player, night);
                NEXT_WAVE.remove(id);
            }

            Wave wave = WAVES.get(id);
            if (wave == null) {
                if (now >= NEXT_WAVE.getOrDefault(id, 0L)) {
                    startWave(level, player, night, now);
                }
            } else if (now % 5L == 0L) {
                updateWave(level, player, wave, now);
            }
        }
    }

    /** Приходит новая волна: сразу все зомби. */
    private static void startWave(ServerLevel level, ServerPlayer player, int night, long now) {
        UUID id = player.getUUID();
        CompoundTag data = player.getPersistentData();
        int cap = Math.min(MAX_ZOMBIES, BASE_ZOMBIES + night * PER_NIGHT);
        int[] pending = PENDING_TOOLS.get(id);
        int toolCount = pending == null ? 0 : pending[0] + pending[1];
        boolean iron = night % IRON_EVERY == 0 && data.getInt(KEY_IRON_NIGHT) != night;
        int target = Math.max(cap, toolCount + (iron ? 1 : 0));

        Wave wave = new Wave("zombienights_wave_" + (nextWaveId++), now, target);

        // Каждая 10-я ночь: железный зомби (один раз за ночь на игрока)
        if (iron) {
            if (spawnIronZombie(level, player, wave.tag)) {
                data.putInt(KEY_IRON_NIGHT, night);
                wave.total++;
                level.playSound(null, player.blockPosition(), SoundEvents.ZOMBIE_VILLAGER_CONVERTED,
                        SoundSource.HOSTILE, 1.0F, 0.6F);
            } else {
                wave.ironPending = true;
            }
        }

        // Зомби с топорами и кирками (первая волна ночи)
        spawnTools(level, player, wave, 40);

        // Обычные зомби: чем больше ночей, тем больше
        for (int i = 0; i < target * 2 && wave.total < target; i++) {
            if (spawnZombie(level, player, null, wave.tag)) {
                wave.total++;
            }
        }

        if (wave.total <= 0) {
            // негде появиться (пещера, море): попробуем через 10 секунд
            NEXT_WAVE.put(id, now + 200L);
            return;
        }
        level.playSound(null, player.blockPosition(), SoundEvents.ZOMBIE_AMBIENT,
                SoundSource.HOSTILE, 2.0F, 0.5F);
        WAVES.put(id, wave);
        sendWave(player, wave, countAlive(level, player, wave), now);
    }

    /** Раз в 5 тиков: добираем недостающих зомби, считаем живых, обновляем полоску, заканчиваем волну. */
    private static void updateWave(ServerLevel level, ServerPlayer player, Wave wave, long now) {
        boolean filling = now - wave.start < FILL_TICKS && (wave.total < wave.target || wave.ironPending);
        if (filling && now % 20L == 0L) {
            if (wave.ironPending && spawnIronZombie(level, player, wave.tag)) {
                wave.ironPending = false;
                wave.total++;
                player.getPersistentData().putInt(KEY_IRON_NIGHT, (int) (level.getDayTime() / 24000L) + 1);
            }
            spawnTools(level, player, wave, 2);
            int spawned = 0;
            for (int i = 0; i < SPAWN_PER_CYCLE && wave.total < wave.target && spawned < SPAWN_PER_CYCLE; i++) {
                if (spawnZombie(level, player, null, wave.tag)) {
                    wave.total++;
                    spawned++;
                }
            }
        }

        int alive = countAlive(level, player, wave);
        if (alive == 0 && !filling) {
            // вся волна повержена
            UUID id = player.getUUID();
            WAVES.remove(id);
            NEXT_WAVE.put(id, now + WAVE_PAUSE);
            Network.sendWave(player, 0, 0);
            return;
        }
        sendWave(player, wave, alive, now);
    }

    /** Шлём клиенту данные только если они изменились (и раз в 2 секунды на всякий случай). */
    private static void sendWave(ServerPlayer player, Wave wave, int alive, long now) {
        if (alive != wave.lastAlive || wave.total != wave.lastTotal || now - wave.lastSend >= 40L) {
            wave.lastAlive = alive;
            wave.lastTotal = wave.total;
            wave.lastSend = now;
            Network.sendWave(player, wave.total, alive);
        }
    }

    private static int countAlive(ServerLevel level, ServerPlayer player, Wave wave) {
        return level.getEntitiesOfClass(Zombie.class, player.getBoundingBox().inflate(200.0D, 256.0D, 200.0D),
                z -> z.isAlive() && z.getTags().contains(wave.tag)).size();
    }

    private static void spawnTools(ServerLevel level, ServerPlayer player, Wave wave, int limit) {
        int[] pending = PENDING_TOOLS.get(player.getUUID());
        if (pending == null) {
            return;
        }
        for (int i = 0; i < limit && (pending[0] > 0 || pending[1] > 0); i++) {
            BreakBlockGoal.Kind kind = pending[0] > 0 ? BreakBlockGoal.Kind.AXE : BreakBlockGoal.Kind.PICKAXE;
            if (spawnZombie(level, player, kind, wave.tag)) {
                if (kind == BreakBlockGoal.Kind.AXE) {
                    pending[0]--;
                } else {
                    pending[1]--;
                }
                wave.total++;
            }
        }
    }

    private static void endAllWaves(ServerLevel level) {
        for (UUID id : WAVES.keySet()) {
            ServerPlayer p = level.getServer().getPlayerList().getPlayer(id);
            if (p != null) {
                Network.sendWave(p, 0, 0);
            }
        }
        WAVES.clear();
        NEXT_WAVE.clear();
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        WAVES.remove(event.getEntity().getUUID());
        NEXT_WAVE.remove(event.getEntity().getUUID());
    }

    /** Сколько зомби с топорами и кирками придёт в эту ночь (выбирается один раз за ночь). */
    private static void rollTools(ServerLevel level, ServerPlayer player, int night) {
        RandomSource random = level.getRandom();
        int axes = night > 15 ? 1 + random.nextInt(8) : random.nextInt(3);
        int picks = night > 20 ? 1 + random.nextInt(5) : (night > 10 ? 1 + random.nextInt(2) : 0);
        PENDING_TOOLS.put(player.getUUID(), new int[]{axes, picks});
    }

    private static boolean spawnZombie(ServerLevel level, ServerPlayer player, BreakBlockGoal.Kind kind, String waveTag) {
        BlockPos pos = findSpawnPos(level, player);
        if (pos == null) {
            return false;
        }
        Zombie zombie = EntityType.ZOMBIE.create(level);
        if (zombie == null) {
            return false;
        }
        zombie.moveTo(pos.getX() + 0.5D, pos.getY(), pos.getZ() + 0.5D, level.getRandom().nextFloat() * 360.0F, 0.0F);
        if (!level.noCollision(zombie)) {
            return false;
        }
        zombie.finalizeSpawn(level, level.getCurrentDifficultyAt(pos), MobSpawnType.EVENT, null, null);
        if (kind != null) {
            zombie.setBaby(false);
            zombie.setItemSlot(EquipmentSlot.MAINHAND,
                    new ItemStack(kind == BreakBlockGoal.Kind.AXE ? Items.STONE_AXE : Items.IRON_PICKAXE));
            zombie.setDropChance(EquipmentSlot.MAINHAND, 0.0F);
            zombie.getPersistentData().putString(BreakBlockGoal.TAG_TOOL, kind.tag);
        }
        zombie.addTag(waveTag);
        zombie.setTarget(player);
        level.addFreshEntity(zombie);
        return true;
    }

    private static boolean spawnIronZombie(ServerLevel level, ServerPlayer player, String waveTag) {
        BlockPos pos = findSpawnPos(level, player);
        if (pos == null) {
            return false;
        }
        IronZombie zombie = ZombieNights.IRON_ZOMBIE.get().create(level);
        if (zombie == null) {
            return false;
        }
        zombie.moveTo(pos.getX() + 0.5D, pos.getY(), pos.getZ() + 0.5D, level.getRandom().nextFloat() * 360.0F, 0.0F);
        if (!level.noCollision(zombie)) {
            return false;
        }
        zombie.equipIron();
        zombie.setHealth(zombie.getMaxHealth());
        zombie.addTag(waveTag);
        zombie.setTarget(player);
        level.addFreshEntity(zombie);
        return true;
    }

    /** Ищем место на поверхности в 22-36 блоках от игрока (с землёй под ногами и небом над головой). */
    private static BlockPos findSpawnPos(ServerLevel level, ServerPlayer player) {
        RandomSource random = level.getRandom();
        int py = player.blockPosition().getY();
        for (int attempt = 0; attempt < 12; attempt++) {
            double angle = random.nextDouble() * Math.PI * 2.0D;
            double dist = 22.0D + random.nextDouble() * 14.0D;
            int x = Mth.floor(player.getX() + Math.cos(angle) * dist);
            int z = Mth.floor(player.getZ() + Math.sin(angle) * dist);
            for (int y = py + 8; y >= py - 8; y--) {
                BlockPos pos = new BlockPos(x, y, z);
                if (!level.hasChunkAt(pos)) {
                    break;
                }
                BlockPos below = pos.below();
                if (level.getBlockState(pos).isAir()
                        && level.getBlockState(pos.above()).isAir()
                        && level.getBlockState(below).isFaceSturdy(level, below, Direction.UP)
                        && level.getFluidState(pos).isEmpty()
                        && level.canSeeSky(pos)) {
                    return pos;
                }
            }
        }
        return null;
    }

    /** После смерти запоминаем, для какой ночи орда и железный зомби уже приходили. */
    @SubscribeEvent
    public static void onClone(PlayerEvent.Clone event) {
        CompoundTag from = event.getOriginal().getPersistentData();
        CompoundTag to = event.getEntity().getPersistentData();
        to.putInt(KEY_IRON_NIGHT, from.getInt(KEY_IRON_NIGHT));
        to.putInt(KEY_HORDE_NIGHT, from.getInt(KEY_HORDE_NIGHT));
    }
}
