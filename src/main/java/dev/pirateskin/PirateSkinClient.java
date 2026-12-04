package dev.pirateskin;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

public final class PirateSkinClient implements ClientModInitializer {
    private static final Logger LOGGER = LoggerFactory.getLogger("PirateSkin");
    private static final Pattern USERNAME = Pattern.compile("[A-Za-z0-9_]{1,16}");
    private static final Path CONFIG = FabricLoader.getInstance().getConfigDir().resolve("pirateskin.txt");

    private static SkinPreview activeSkin;
    private String selectedName;
    private long request;
    private boolean publishing;

    @Override
    public void onInitializeClient() {
        selectedName = readSelection();
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> loadConfiguredSkin(client));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            request++;
            activeSkin = null;
        });

        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> dispatcher.register(
            LiteralArgumentBuilder.<FabricClientCommandSource>literal("pirateskin")
                .executes(context -> {
                    context.getSource().sendFeedback(Component.literal("PirateSkin: set <ник> — примерить, publish <ник> — сменить скин аккаунта, reset — вернуть поиск по своему нику."));
                    return 1;
                })
                .then(LiteralArgumentBuilder.<FabricClientCommandSource>literal("set")
                    .then(RequiredArgumentBuilder.<FabricClientCommandSource, String>argument("nickname", StringArgumentType.word())
                        .executes(context -> select(context.getSource(), StringArgumentType.getString(context, "nickname")))))
                .then(LiteralArgumentBuilder.<FabricClientCommandSource>literal("publish")
                    .then(RequiredArgumentBuilder.<FabricClientCommandSource, String>argument("nickname", StringArgumentType.word())
                        .executes(context -> publish(context.getSource(), StringArgumentType.getString(context, "nickname")))))
                .then(LiteralArgumentBuilder.<FabricClientCommandSource>literal("reset").executes(context -> reset(context.getSource())))
        ));
    }

    public static SkinPreview activeSkin() {
        return activeSkin;
    }

    private void loadConfiguredSkin(Minecraft client) {
        String name = selectedName == null ? client.getUser().getName() : selectedName;
        if (USERNAME.matcher(name).matches()) {
            load(client, name, null, MinecraftSkins.find(name));
        }
    }

    private int select(FabricClientCommandSource source, String name) {
        if (!validateName(source, name)) {
            return 0;
        }
        source.sendFeedback(Component.literal("PirateSkin: ищу скин игрока " + name + "…"));
        load(source.getClient(), name, source, MinecraftSkins.find(name));
        return 1;
    }

    private int publish(FabricClientCommandSource source, String name) {
        if (!validateName(source, name)) {
            return 0;
        }
        if (publishing) {
            source.sendError(Component.literal("PirateSkin: дождитесь завершения текущей смены скина."));
            return 0;
        }
        Minecraft client = source.getClient();
        String token = client.getUser().getAccessToken();
        if (token == null || token.isBlank() || "0".equals(token)) {
            source.sendError(Component.literal("PirateSkin: войдите в аккаунт Minecraft Java в лаунчере и перезапустите игру."));
            return 0;
        }

        publishing = true;
        long originalRequest = request;
        var connection = client.getConnection();
        source.sendFeedback(Component.literal("PirateSkin: устанавливаю скин игрока " + name + " в ваш профиль Minecraft…"));
        MinecraftSkins.find(name).thenCompose(skin -> MinecraftSkins.publish(skin, token).thenApply(unused -> skin))
            .whenCompleteAsync((skin, error) -> {
                publishing = false;
                if (error != null) {
                    reportFailure(connection == client.getConnection() ? source : null, name, error);
                    return;
                }
                if (connection == client.getConnection()) {
                    source.sendFeedback(Component.literal("PirateSkin: скин профиля обновлён. Перезапустите игру и снова войдите на сервер."));
                    if (originalRequest == request) {
                        load(client, name, source, CompletableFuture.completedFuture(skin));
                    }
                }
            }, client);
        return 1;
    }

    private static boolean validateName(FabricClientCommandSource source, String name) {
        if (USERNAME.matcher(name).matches()) {
            return true;
        }
        source.sendError(Component.literal("PirateSkin: в нике допустимы латинские буквы, цифры и подчёркивания (до 16 символов)."));
        return false;
    }

    private int reset(FabricClientCommandSource source) {
        try {
            Files.deleteIfExists(CONFIG);
        } catch (IOException exception) {
            LOGGER.warn("Could not clear PirateSkin selection", exception);
            source.sendError(Component.literal("PirateSkin: не удалось сбросить настройку."));
            return 0;
        }
        request++;
        selectedName = null;
        activeSkin = null;
        loadConfiguredSkin(source.getClient());
        source.sendFeedback(Component.literal("PirateSkin: восстановлен поиск скина по вашему нику."));
        return 1;
    }

    private void load(Minecraft client, String name, FabricClientCommandSource source,
                      CompletableFuture<MinecraftSkins.Skin> lookup) {
        long currentRequest = ++request;
        lookup.thenComposeAsync(skin -> SkinPreview.load(client, skin), client)
            .orTimeout(30, TimeUnit.SECONDS)
            .whenCompleteAsync((skin, error) -> {
                if (currentRequest != request) {
                    return;
                }
                if (error != null) {
                    reportFailure(source, name, error);
                    return;
                }
                if (skin.isEmpty()) {
                    reportFailure(source, name, new MinecraftSkins.SkinException("Игра не смогла загрузить текстуру скина."));
                    return;
                }
                activeSkin = skin.get();
                if (source != null) {
                    selectedName = name;
                    source.sendFeedback(Component.literal("PirateSkin: применён скин игрока " + name + "."));
                    try {
                        Files.createDirectories(CONFIG.getParent());
                        Files.writeString(CONFIG, name + "\n");
                    } catch (IOException exception) {
                        LOGGER.warn("Could not save PirateSkin selection", exception);
                        source.sendError(Component.literal("PirateSkin: не удалось сохранить ник для следующего запуска."));
                    }
                }
            }, client);
    }

    private static void reportFailure(FabricClientCommandSource source, String name, Throwable error) {
        Throwable cause = error instanceof CompletionException ? error.getCause() : error;
        if (!(cause instanceof MinecraftSkins.SkinException)) {
            LOGGER.warn("Minecraft skin request failed for {} ({})", name, cause.getClass().getSimpleName());
        }
        if (source != null) {
            String message = cause instanceof MinecraftSkins.SkinException ? cause.getMessage() : "Не удалось выполнить запрос к Minecraft.";
            source.sendError(Component.literal("PirateSkin: " + message));
        }
    }

    private static String readSelection() {
        try {
            if (Files.isRegularFile(CONFIG)) {
                String name = Files.readString(CONFIG).strip();
                if (USERNAME.matcher(name).matches()) {
                    return name;
                }
            }
        } catch (IOException exception) {
            LOGGER.warn("Could not read PirateSkin selection", exception);
        }
        return null;
    }
}
