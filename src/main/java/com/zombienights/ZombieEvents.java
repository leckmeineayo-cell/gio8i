package com.zombienights;

import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.monster.ZombifiedPiglin;
import net.minecraft.world.entity.player.Player;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.living.LivingDropsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.List;

/** Кожаная шапка у всех зомби, особые способности топоров и кирок, свой список добычи. */
@Mod.EventBusSubscriber(modid = ZombieNights.MODID)
public final class ZombieEvents {

    private ZombieEvents() {
    }

    private static boolean isOurZombie(Object entity) {
        return entity instanceof Zombie && !(entity instanceof ZombifiedPiglin);
    }

    @SubscribeEvent
    public static void onJoin(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide() || !isOurZombie(event.getEntity())) {
            return;
        }
        Zombie zombie = (Zombie) event.getEntity();

        // Все зомби появляются в кожаной шапке
        if (!event.loadedFromDisk() && zombie.getItemBySlot(EquipmentSlot.HEAD).isEmpty()) {
            zombie.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.LEATHER_HELMET));
            zombie.setDropChance(EquipmentSlot.HEAD, 0.0F);
        }

        // Зомби с топором или киркой (в том числе после загрузки мира) умеют ломать стены
        BreakBlockGoal.Kind kind = BreakBlockGoal.Kind.fromTag(
                zombie.getPersistentData().getString(BreakBlockGoal.TAG_TOOL));
        if (kind != null) {
            zombie.goalSelector.addGoal(1, new BreakBlockGoal(zombie, kind));
        }
    }

    /** Свои дропы: ванильные убираем. Добыча падает, только если зомби убил игрок. */
    @SubscribeEvent
    public static void onDrops(LivingDropsEvent event) {
        if (!isOurZombie(event.getEntity())) {
            return;
        }
        Zombie zombie = (Zombie) event.getEntity();
        event.getDrops().clear();
        if (!(event.getSource().getEntity() instanceof Player)) {
            return;
        }

        Level level = zombie.level();
        RandomSource random = level.getRandom();
        List<ItemStack> loot = new ArrayList<>();

        if (zombie instanceof IronZombie) {
            loot.add(new ItemStack(Items.IRON_INGOT, 10 + random.nextInt(11)));
        } else {
            if (random.nextFloat() < 0.05F) {
                loot.add(new ItemStack(Items.GOLD_INGOT));
            }
            if (random.nextFloat() < 0.05F) {
                loot.add(new ItemStack(Items.GUNPOWDER));
            }
            if (random.nextFloat() < 0.04F) {
                loot.add(new ItemStack(Items.IRON_INGOT, 2));
            }
            if (random.nextFloat() < 0.01F) {
                loot.add(new ItemStack(Items.DIAMOND));
            }

            BreakBlockGoal.Kind kind = BreakBlockGoal.Kind.fromTag(
                    zombie.getPersistentData().getString(BreakBlockGoal.TAG_TOOL));
            if (kind != null) {
                ItemStack tool = new ItemStack(kind == BreakBlockGoal.Kind.AXE ? Items.STONE_AXE : Items.IRON_PICKAXE);
                // Остаётся 10% прочности
                tool.setDamageValue(tool.getMaxDamage() - Math.max(1, tool.getMaxDamage() / 10));
                loot.add(tool);
            }
        }

        for (ItemStack stack : loot) {
            event.getDrops().add(new ItemEntity(level, zombie.getX(), zombie.getY(), zombie.getZ(), stack));
        }
    }
}
