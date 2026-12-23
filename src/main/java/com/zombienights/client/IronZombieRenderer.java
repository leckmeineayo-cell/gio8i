package com.zombienights.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.zombienights.IronZombie;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.ZombieRenderer;
import net.minecraft.world.entity.monster.Zombie;

/** Рисует железного зомби в 1.5 раза больше обычного. */
public class IronZombieRenderer extends ZombieRenderer {

    public IronZombieRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.shadowRadius = 0.5F * IronZombie.SCALE;
    }

    @Override
    protected void scale(Zombie zombie, PoseStack pose, float partialTick) {
        pose.scale(IronZombie.SCALE, IronZombie.SCALE, IronZombie.SCALE);
    }
}
