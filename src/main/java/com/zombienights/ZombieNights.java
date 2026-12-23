package com.zombienights;

import com.zombienights.network.Network;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

@Mod(ZombieNights.MODID)
public class ZombieNights {
    public static final String MODID = "zombienights";

    public static final DeferredRegister<EntityType<?>> ENTITY_TYPES =
            DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, MODID);

    /** Железный зомби: обычный зомби по поведению, но больше и сильнее. */
    public static final RegistryObject<EntityType<IronZombie>> IRON_ZOMBIE = ENTITY_TYPES.register("iron_zombie",
            () -> EntityType.Builder.<IronZombie>of(IronZombie::new, MobCategory.MONSTER)
                    .sized(0.6F, 1.95F)
                    .clientTrackingRange(8)
                    .build("iron_zombie"));

    public static final DeferredRegister<SoundEvent> SOUNDS =
            DeferredRegister.create(ForgeRegistries.SOUND_EVENTS, MODID);

    /** Музыка перед ордой (файл assets/zombienights/sounds/horde_music.ogg). */
    public static final RegistryObject<SoundEvent> HORDE_MUSIC = SOUNDS.register("horde_music",
            () -> SoundEvent.createVariableRangeEvent(new ResourceLocation(MODID, "horde_music")));

    /** Музыка волны зомби (файл assets/zombienights/sounds/wave_music.ogg). */
    public static final RegistryObject<SoundEvent> WAVE_MUSIC = SOUNDS.register("wave_music",
            () -> SoundEvent.createVariableRangeEvent(new ResourceLocation(MODID, "wave_music")));

    public ZombieNights() {
        IEventBus modBus = FMLJavaModLoadingContext.get().getModEventBus();
        ENTITY_TYPES.register(modBus);
        SOUNDS.register(modBus);
        modBus.addListener((FMLCommonSetupEvent event) -> event.enqueueWork(Network::register));
    }
}
