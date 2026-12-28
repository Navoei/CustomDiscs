package me.Navoei.customdiscsplugin.utils;

import me.Navoei.customdiscsplugin.CustomDiscs;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import io.papermc.paper.threadedregions.scheduler.ScheduledTask;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.concurrent.TimeUnit;
import java.util.logging.Logger;

public class UpdateChecker {

    private final CustomDiscs plugin;
    private final Logger pluginLogger;
    private final String versionChannel;

    private static final String MODRINTH_API_URL = "https://api.modrinth.com/v2/project/customdiscs-plugin/version";
    public static final String MODRINTH_PAGE_URL = "https://modrinth.com/plugin/customdiscs-plugin";

    private static final long CHECK_INTERVAL_HOURS = 24;

    private volatile String latestVersion = null;
    private ScheduledTask scheduledCheckTask = null;

    public UpdateChecker(CustomDiscs plugin, String versionChannel) {
        this.plugin = plugin;
        this.pluginLogger = plugin.getLogger();
        this.versionChannel = versionChannel;
    }

    public void start() {
        plugin.getServer().getAsyncScheduler().runNow(plugin, task -> runCheck());
        scheduledCheckTask = plugin.getServer().getAsyncScheduler().runAtFixedRate(plugin, task -> runCheck(), CHECK_INTERVAL_HOURS, CHECK_INTERVAL_HOURS, TimeUnit.HOURS);
    }

    public void stop() {
        if (scheduledCheckTask != null) {
            scheduledCheckTask.cancel();
        }
    }

    private void runCheck() {
        try {
            HttpClient httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

            String apiUrl = versionChannel.equals("release") ? MODRINTH_API_URL + "?version_type=release" : MODRINTH_API_URL;

            HttpRequest request = HttpRequest.newBuilder().uri(URI.create(apiUrl)).header("User-Agent", "CustomDiscs/" + plugin.getPluginMeta().getVersion() + " (github.com/Navoei/CustomDiscs)").timeout(Duration.ofSeconds(10)).GET().build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());

            if (response.statusCode() != 200) {
                if (CustomDiscs.isDebugMode()) {
                    pluginLogger.warning("Modrinth API returned HTTP " + response.statusCode());
                }
                return;
            }

            JsonArray versions = JsonParser.parseString(response.body()).getAsJsonArray();
            if (versions.isEmpty()) return;

            String serverVersion = plugin.getServer().getMinecraftVersion();

            String retrievedVersion = null;
            for (JsonElement jsonElement : versions) {
                JsonObject readVersion = jsonElement.getAsJsonObject();
                String readVersionType = readVersion.get("version_type").getAsString();
                if (!readVersionType.equals("release") && !(versionChannel.equals("beta") && readVersionType.equals("beta"))) {
                    continue;
                }
                JsonArray gameVersions = readVersion.getAsJsonArray("game_versions");
                if (gameVersions != null && !gameVersions.isEmpty()) {
                    boolean compatible = false;
                    for (JsonElement gameVersion : gameVersions) {
                        if (gameVersion.getAsString().equals(serverVersion)) {
                            compatible = true;
                            break;
                        }
                    }
                    if (!compatible) continue;
                }
                retrievedVersion = readVersion.get("version_number").getAsString();
                break;
            }

            if (retrievedVersion == null) return;

            String currentVersion = plugin.getPluginMeta().getVersion();

            if (isNewer(retrievedVersion, currentVersion)) {
                latestVersion = retrievedVersion;
                TextColor brightOrange = TextColor.color(0xFF8700);
                Component updateMessage = Component.text("Update available: ", brightOrange)
                        .append(Component.text(retrievedVersion, NamedTextColor.GREEN))
                        .append(Component.text(" (current: " + currentVersion + ") — " + MODRINTH_PAGE_URL, brightOrange));
                plugin.getComponentLogger().info(updateMessage);
            } else {
                latestVersion = null;
                if (CustomDiscs.isDebugMode()) {
                    plugin.getComponentLogger().info(Component.text("Plugin is up to date (" + currentVersion + ").", NamedTextColor.GREEN));
                }
            }

        } catch (Exception e) {
            if (CustomDiscs.isDebugMode()) {
                pluginLogger.warning("Check failed: " + e.getMessage());
            }
        }
    }

    public String getLatestVersion() {
        return latestVersion;
    }

    private record VersionInfo(int[] base, boolean isBeta, int betaNumber) {}

    private VersionInfo parseVersion(String version) {
        boolean isBeta = false;
        int betaNumber = 0;

        int separatorIndex = version.indexOf('-');
        if (separatorIndex != -1) {
            isBeta = true;
            String suffix = version.substring(separatorIndex + 1);
            int numberSeparatorIndex = suffix.lastIndexOf('.');
            if (numberSeparatorIndex != -1) {
                try { betaNumber = Integer.parseInt(suffix.substring(numberSeparatorIndex + 1)); } catch (NumberFormatException ignored) {}
            }
            version = version.substring(0, separatorIndex);
        }

        String[] baseParts = version.split("\\.");
        int[] baseVersion = new int[baseParts.length];
        for (int i = 0; i < baseParts.length; i++) {
            baseVersion[i] = Integer.parseInt(baseParts[i].replaceAll("[^0-9].*", ""));
        }

        return new VersionInfo(baseVersion, isBeta, betaNumber);
    }

    private boolean isNewer(String remoteVersion, String currentVersion) {
        try {
            VersionInfo retrievedVersionInfo = parseVersion(remoteVersion);
            VersionInfo currentVersionInfo = parseVersion(currentVersion);

            int maxLength = Math.max(retrievedVersionInfo.base().length, currentVersionInfo.base().length);
            for (int i = 0; i < maxLength; i++) {
                int retrievedVersionDigit = i < retrievedVersionInfo.base().length ? retrievedVersionInfo.base()[i] : 0;
                int currentVersionDigit = i < currentVersionInfo.base().length ? currentVersionInfo.base()[i] : 0;
                if (retrievedVersionDigit != currentVersionDigit) return retrievedVersionDigit > currentVersionDigit;
            }

            if (!retrievedVersionInfo.isBeta() && currentVersionInfo.isBeta()) return true;
            if (retrievedVersionInfo.isBeta() && !currentVersionInfo.isBeta()) return false;
            if (retrievedVersionInfo.isBeta()) return retrievedVersionInfo.betaNumber() > currentVersionInfo.betaNumber();

            return false;
        } catch (Exception e) {
            return false;
        }
    }
}
