package net.voidsmp.packs;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;
import net.kyori.adventure.resource.ResourcePackInfo;
import net.kyori.adventure.resource.ResourcePackRequest;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.NotNull;

/** Pushes several server resource packs at once (vanilla server.properties only supports one). */
public final class ServerPacksPlugin extends JavaPlugin implements Listener, CommandExecutor {

    private static final Pattern SHA1 = Pattern.compile("[0-9a-fA-F]{40}");

    private ResourcePackRequest request;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        load();
        Bukkit.getPluginManager().registerEvents(this, this);
        var command = getCommand("serverpacks");
        if (command != null) {
            command.setExecutor(this);
        }
    }

    private void load() {
        reloadConfig();
        List<ResourcePackInfo> packs = new ArrayList<>();
        for (Map<?, ?> entry : getConfig().getMapList("packs")) {
            Object url = entry.get("url");
            Object sha1 = entry.get("sha1");
            if (url == null || sha1 == null) {
                getLogger().warning("Skipping pack entry without url/sha1: " + entry);
                continue;
            }
            String hash = sha1.toString().trim();
            if (!SHA1.matcher(hash).matches()) {
                getLogger().warning("Skipping pack " + url + ": sha1 must be 40 hexadecimal characters, got \"" + hash + "\"");
                continue;
            }
            URI uri;
            try {
                uri = URI.create(url.toString().trim());
            } catch (IllegalArgumentException e) {
                getLogger().warning("Skipping pack with an invalid url " + url + ": " + e.getMessage());
                continue;
            }
            String scheme = uri.getScheme();
            if (scheme == null || !(scheme.equalsIgnoreCase("http") || scheme.equalsIgnoreCase("https"))) {
                getLogger().warning("Skipping pack " + url + ": the url must start with http:// or https://");
                continue;
            }
            UUID id = UUID.nameUUIDFromBytes(url.toString().getBytes(StandardCharsets.UTF_8));
            packs.add(ResourcePackInfo.resourcePackInfo(id, uri, hash.toLowerCase(Locale.ROOT)));
        }
        if (packs.isEmpty()) {
            request = null;
            getLogger().warning("No packs configured.");
            return;
        }
        request = ResourcePackRequest.resourcePackRequest()
                .packs(packs)
                .required(getConfig().getBoolean("required", true))
                .replace(true)
                .prompt(Component.text(getConfig().getString("prompt", ""), NamedTextColor.GOLD))
                .build();
        getLogger().info("Sending " + packs.size() + " resource pack(s) to joining players.");
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        if (request != null) {
            event.getPlayer().sendResourcePacks(request);
        }
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (args.length != 1 || !args[0].equalsIgnoreCase("reload")) {
            sender.sendMessage("Usage: /serverpacks reload");
            return true;
        }
        load();
        if (request == null) {
            sender.sendMessage("No packs configured; nothing sent.");
            return true;
        }
        int sent = 0;
        for (Player player : Bukkit.getOnlinePlayers()) {
            player.sendResourcePacks(request);
            sent++;
        }
        sender.sendMessage("Reloaded " + request.packs().size() + " pack(s) and sent them to " + sent + " player(s).");
        return true;
    }
}
