package dev.pirateskin;

import com.google.common.collect.ImmutableMultimap;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import com.mojang.authlib.properties.PropertyMap;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.PlayerSkin;

import java.util.Optional;
import java.util.concurrent.CompletableFuture;

public record SkinPreview(PlayerSkin skin) {
    static CompletableFuture<Optional<SkinPreview>> load(Minecraft client, MinecraftSkins.Skin source) {
        var property = new Property("textures", source.textureProperty(), source.signature());
        var properties = new PropertyMap(ImmutableMultimap.of("textures", property));
        var profile = new GameProfile(source.id(), source.name(), properties);
        return client.getSkinManager().get(profile).thenApply(result -> result.map(SkinPreview::new));
    }

    public PlayerSkin applyTo(PlayerSkin original) {
        return PlayerSkin.insecure(skin.body(), original.cape(), original.elytra(), skin.model());
    }
}
