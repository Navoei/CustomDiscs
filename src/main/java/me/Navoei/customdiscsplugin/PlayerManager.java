package me.Navoei.customdiscsplugin;

import me.Navoei.customdiscsplugin.language.Lang;
import me.Navoei.customdiscsplugin.utils.PCM16Downscaler;

import de.maxhenkel.voicechat.api.ServerPlayer;
import de.maxhenkel.voicechat.api.VoicechatServerApi;
import de.maxhenkel.voicechat.api.audiochannel.AudioChannel;
import de.maxhenkel.voicechat.api.audiochannel.AudioPlayer;
import de.maxhenkel.voicechat.api.audiochannel.LocationalAudioChannel;

import javazoom.spi.mpeg.sampled.convert.MpegFormatConversionProvider;
import javazoom.spi.mpeg.sampled.file.MpegAudioFileReader;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;

import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;

import org.jflac.sound.spi.Flac2PcmAudioInputStream;
import org.jflac.sound.spi.FlacAudioFileReader;

import javax.annotation.Nullable;
import javax.sound.sampled.*;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Path;
import java.util.Collection;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.logging.Level;
import java.util.logging.Logger;

public class PlayerManager {

    CustomDiscs plugin = CustomDiscs.getInstance();
    private final Map<UUID, PlayerReference> playerMap;
    private final ExecutorService executorService;
    // Windowed-sinc resampling instead of the default linear interpolation, which rolls off high frequencies and adds aliasing.
    // It can go above the maximum sound level, so the audio is kept in 32-bit float until it is fixed in floatToPcm16.
    private static final AudioFormat FORMAT = new AudioFormat(AudioFormat.Encoding.PCM_FLOAT, 48000F, 32, 1, 4, 48000F, false, Map.of("interpolation", "sinc"));
    private final Logger pluginLogger = plugin.getLogger();

    public PlayerManager() {
        this.playerMap = new ConcurrentHashMap<>();
        this.executorService = Executors.newSingleThreadExecutor(r -> {
            Thread thread = new Thread(r, "AudioPlayerThread");
            thread.setDaemon(true);
            return thread;
        });
    }

    public void playAudio(VoicechatServerApi api, Path soundFilePath, Block block, String songName, float range) {
        UUID id = UUID.nameUUIDFromBytes(block.getLocation().toString().getBytes());
        if (playerMap.containsKey(id)) return;

        LocationalAudioChannel audioChannel = api.createLocationalAudioChannel(id, api.fromServerLevel(block.getWorld()), api.createPosition(block.getLocation().getX() + 0.5d, block.getLocation().getY() + 0.5d, block.getLocation().getZ() + 0.5d));

        if (audioChannel == null) {
            JukeboxStateManager.unmarkJukeboxPending(block.getLocation());
            return;
        }

        audioChannel.setCategory(VoicePlugin.MUSIC_DISC_CATEGORY);
        audioChannel.setDistance(range);

        Collection<ServerPlayer> playersInRange = api.getPlayersInRange(api.fromServerLevel(block.getWorld()), audioChannel.getLocation(), range);

        if (CustomDiscs.isMusicDiscPlayingEnable()) {
            String displayName = (songName == null || songName.isBlank()) ? "Unknown" : songName;
            for (ServerPlayer serverPlayer : playersInRange) {
                Player bukkitPlayer = (Player) serverPlayer.getPlayer();
                bukkitPlayer.sendActionBar(LegacyComponentSerializer.legacyAmpersand().deserialize(Lang.NOW_PLAYING.forPlayer(bukkitPlayer).replace("%song_name%", displayName)));
            }
        }

        AtomicBoolean stopped = new AtomicBoolean();
        AtomicReference<de.maxhenkel.voicechat.api.audiochannel.AudioPlayer> player = new AtomicReference<>();
        PlayerReference playerReference = new PlayerReference(() -> {
            synchronized (stopped) {
                stopped.set(true);
                de.maxhenkel.voicechat.api.audiochannel.AudioPlayer audioPlayer = player.get();
                if (audioPlayer != null) {
                    audioPlayer.stopPlaying();
                }
            }
        }, player, soundFilePath);

        playerMap.put(id, playerReference);

        executorService.execute(() -> {
            AudioPlayer audioPlayer = null;
            AudioInputStream inputStream = null;
            try {
                inputStream = getAudioInputStream(soundFilePath, FORMAT);
                audioPlayer = playChannel(api, audioChannel, block, inputStream, playersInRange);
            } catch (Exception e) {
                playerMap.remove(id);
                pluginLogger.severe("An error did occur while trying to play a music disc!");
                pluginLogger.info("Error occurred at: " + block.getLocation());
                if (CustomDiscs.isDebugMode()) {
                    pluginLogger.log(Level.SEVERE, "Exception output: ", e);
                }
                return;
            }
            if (audioPlayer == null) {
                playerMap.remove(id);
                return;
            }
            AudioInputStream finalInputStream = inputStream;
            audioPlayer.setOnStopped(() -> {
                try {
                    finalInputStream.close();
                } catch (IOException e) {
                    throw new RuntimeException(e);
                }
                if (playerMap.containsValue(playerReference)) {
                    playerMap.remove(id);
                }
            });
            synchronized (stopped) {
                if (!stopped.get()) {
                    player.set(audioPlayer);
                } else {
                    audioPlayer.stopPlaying();
                }
            }
        });

    }

    public void playAudioHorn(VoicechatServerApi api, Path soundFilePath, Player hornPlayer, String songName, float range) {
        UUID id = UUID.nameUUIDFromBytes(hornPlayer.getLocation().toString().getBytes());

        LocationalAudioChannel audioChannel = api.createLocationalAudioChannel(id, api.fromServerLevel(hornPlayer.getWorld()), api.createPosition(hornPlayer.getLocation().getX() + 0.5d, hornPlayer.getLocation().getY() + 0.5d, hornPlayer.getLocation().getZ() + 0.5d));

        if (audioChannel == null) return;

        audioChannel.setCategory(VoicePlugin.GOAT_HORN_CATEGORY);
        audioChannel.setDistance(range);

        Collection<ServerPlayer> playersInRange = api.getPlayersInRange(api.fromServerLevel(hornPlayer.getWorld()), audioChannel.getLocation(), range);

        if (CustomDiscs.isCustomHornPlayingEnable()) {
            String displayName = (songName == null || songName.isBlank()) ? "Unknown" : songName;
            for (ServerPlayer serverPlayer : playersInRange) {
                Player bukkitPlayer = (Player) serverPlayer.getPlayer();
                bukkitPlayer.sendActionBar(LegacyComponentSerializer.legacyAmpersand().deserialize(Lang.NOW_PLAYING.forPlayer(bukkitPlayer).replace("%song_name%", displayName)));
            }
        }

        AtomicBoolean stopped = new AtomicBoolean();
        AtomicReference<de.maxhenkel.voicechat.api.audiochannel.AudioPlayer> player = new AtomicReference<>();
        PlayerReference playerReference = new PlayerReference(() -> {
            synchronized (stopped) {
                stopped.set(true);
                de.maxhenkel.voicechat.api.audiochannel.AudioPlayer audioPlayer = player.get();
                if (audioPlayer != null) {
                    audioPlayer.stopPlaying();
                }
            }
        }, player, soundFilePath);

        playerMap.put(id, playerReference);

        executorService.execute(() -> {
            AudioPlayer audioPlayer = null;
            AudioInputStream inputStream = null;
            try {
                inputStream = getAudioInputStream(soundFilePath, FORMAT);
                audioPlayer = playChannelHorn(api, audioChannel, hornPlayer, inputStream, playersInRange);
            } catch (Exception e) {
                playerMap.remove(id);
                pluginLogger.severe("An error did occur while trying to play a goat horn!");
                pluginLogger.info("Error occurred at: " + hornPlayer.getLocation());
                if (CustomDiscs.isDebugMode()) {
                    pluginLogger.log(Level.SEVERE, "Exception output: ", e);
                }
                return;
            }
            if (audioPlayer == null) {
                playerMap.remove(id);
                return;
            }
            AudioInputStream finalInputStream = inputStream;
            audioPlayer.setOnStopped(() -> {
                try {
                    finalInputStream.close();
                } catch (IOException e) {
                    throw new RuntimeException(e);
                }
                if (playerMap.containsValue(playerReference)) {
                    playerMap.remove(id);
                }
            });
            synchronized (stopped) {
                if (!stopped.get()) {
                    player.set(audioPlayer);
                } else {
                    audioPlayer.stopPlaying();
                }
            }
        });

    }

    public void playAudioHead(VoicechatServerApi api, Path soundFilePath, Block block, String songName, float range) {
        UUID id = UUID.nameUUIDFromBytes(block.getLocation().toString().getBytes());

        LocationalAudioChannel audioChannel = api.createLocationalAudioChannel(id, api.fromServerLevel(block.getWorld()), api.createPosition(block.getLocation().getX() + 0.5d, block.getLocation().getY() + 0.5d, block.getLocation().getZ() + 0.5d));

        if (audioChannel == null) return;

        audioChannel.setCategory(VoicePlugin.PLAYER_HEAD_CATEGORY);
        audioChannel.setDistance(range);

        Collection<ServerPlayer> playersInRange = api.getPlayersInRange(api.fromServerLevel(block.getWorld()), audioChannel.getLocation(), range);

        if (CustomDiscs.isCustomHeadPlayingEnable()) {
            String displayName = (songName == null || songName.isBlank()) ? "Unknown" : songName;
            for (ServerPlayer serverPlayer : playersInRange) {
                Player bukkitPlayer = (Player) serverPlayer.getPlayer();
                bukkitPlayer.sendActionBar(LegacyComponentSerializer.legacyAmpersand().deserialize(Lang.NOW_PLAYING.forPlayer(bukkitPlayer).replace("%song_name%", displayName)));
            }
        }

        AtomicBoolean stopped = new AtomicBoolean();
        AtomicReference<de.maxhenkel.voicechat.api.audiochannel.AudioPlayer> player = new AtomicReference<>();
        PlayerReference playerReference = new PlayerReference(() -> {
            synchronized (stopped) {
                stopped.set(true);
                de.maxhenkel.voicechat.api.audiochannel.AudioPlayer audioPlayer = player.get();
                if (audioPlayer != null) {
                    audioPlayer.stopPlaying();
                }
            }
        }, player, soundFilePath);

        playerMap.put(id, playerReference);

        executorService.execute(() -> {
            AudioPlayer audioPlayer = null;
            AudioInputStream inputStream = null;
            try {
                inputStream = getAudioInputStream(soundFilePath, FORMAT);
                audioPlayer = playChannelHead(api, audioChannel, block, inputStream, playersInRange);
            } catch (Exception e) {
                playerMap.remove(id);
                pluginLogger.severe("An error did occur while trying to play a player head!");
                pluginLogger.info("Error occurred at: " + block.getLocation());
                if (CustomDiscs.isDebugMode()) {
                    pluginLogger.log(Level.SEVERE, "Exception output: ", e);
                }
                return;
            }
            if (audioPlayer == null) {
                playerMap.remove(id);
                return;
            }
            AudioInputStream finalInputStream = inputStream;
            audioPlayer.setOnStopped(() -> {
                try {
                    finalInputStream.close();
                } catch (IOException e) {
                    throw new RuntimeException(e);
                }
                if (playerMap.containsValue(playerReference)) {
                    playerMap.remove(id);
                }
            });
            synchronized (stopped) {
                if (!stopped.get()) {
                    player.set(audioPlayer);
                } else {
                    audioPlayer.stopPlaying();
                }
            }
        });

    }

    @Nullable
    private de.maxhenkel.voicechat.api.audiochannel.AudioPlayer playChannel(VoicechatServerApi api, AudioChannel audioChannel, Block block, AudioInputStream inputStream, Collection<ServerPlayer> playersInRange) throws UnsupportedAudioFileException, IOException {
        AudioPlayer audioPlayer = api.createAudioPlayer(audioChannel, api.createEncoder(plugin.musicDiscOpusMode), () -> {
            try {
                return readSoundFile(inputStream);
            } catch (Exception e) {
                pluginLogger.severe("An error did occur while trying to play a music disc!");
                pluginLogger.info("Error Occurred At: " + block.getLocation());
                for (ServerPlayer serverPlayer : playersInRange) {
                    Player bukkitPlayer = (Player) serverPlayer.getPlayer();
                    TextComponent textComponent = Component.text("An error has occurred while trying to play this disc.").color(NamedTextColor.RED);
                    bukkitPlayer.sendMessage(textComponent);
                }
                if(CustomDiscs.isDebugMode()) {
                    pluginLogger.log(Level.SEVERE, "Exception output: ", e);
                }
                return null;
            }
        });
        audioPlayer.startPlaying();
        return audioPlayer;
    }

    @Nullable
    private de.maxhenkel.voicechat.api.audiochannel.AudioPlayer playChannelHorn(VoicechatServerApi api, AudioChannel audioChannel, Player hornPlayer, AudioInputStream inputStream, Collection<ServerPlayer> playersInRange) throws UnsupportedAudioFileException, IOException {
        AudioPlayer audioPlayer = api.createAudioPlayer(audioChannel, api.createEncoder(plugin.customHornOpusMode), () -> {
            try {
                return readSoundFile(inputStream);
            } catch (Exception e) {
                pluginLogger.severe("An error did occur while trying to play a goat horn!");
                pluginLogger.info("Error Occurred At: " + hornPlayer.getLocation());
                for (ServerPlayer serverPlayer : playersInRange) {
                    Player bukkitPlayer = (Player) serverPlayer.getPlayer();
                    TextComponent textComponent = Component.text("An error has occurred while trying to play this goat horn.").color(NamedTextColor.RED);
                    bukkitPlayer.sendMessage(textComponent);
                }
                if(CustomDiscs.isDebugMode()) {
                    pluginLogger.log(Level.SEVERE, "Exception output: ", e);
                }
                return null;
            }
        });
        audioPlayer.startPlaying();
        return audioPlayer;
    }

    @Nullable
    private de.maxhenkel.voicechat.api.audiochannel.AudioPlayer playChannelHead(VoicechatServerApi api, AudioChannel audioChannel, Block block, AudioInputStream inputStream, Collection<ServerPlayer> playersInRange) throws UnsupportedAudioFileException, IOException {
        AudioPlayer audioPlayer = api.createAudioPlayer(audioChannel, api.createEncoder(plugin.customHeadOpusMode), () -> {
            try {
                return readSoundFile(inputStream);
            } catch (Exception e) {
                pluginLogger.severe("An error did occur while trying to play a player head!");
                pluginLogger.info("Error Occurred At: " + block.getLocation());
                for (ServerPlayer serverPlayer : playersInRange) {
                    Player bukkitPlayer = (Player) serverPlayer.getPlayer();
                    TextComponent textComponent = Component.text("An error has occurred while trying to play this player head.").color(NamedTextColor.RED);
                    bukkitPlayer.sendMessage(textComponent);
                }
                if(CustomDiscs.isDebugMode()) {
                    pluginLogger.log(Level.SEVERE, "Exception output: ", e);
                }
                return null;
            }
        });
        audioPlayer.startPlaying();
        return audioPlayer;
    }

    public AudioInputStream getAudioInputStream(Path file, AudioFormat audioFormat) throws UnsupportedAudioFileException, IOException {
        AudioInputStream finalInputStream = null;
        if (getFileExtension(file.toFile().toString()).equals("wav")) {
            AudioInputStream inputStream = AudioSystem.getAudioInputStream(file.toFile());
            AudioFormat baseFormat = inputStream.getFormat();
            // PCM16 preconversion, only for U-law and A-law encoded files.
            if (baseFormat.getEncoding().equals(AudioFormat.Encoding.ULAW) || baseFormat.getEncoding().equals(AudioFormat.Encoding.ALAW)) {
                AudioFormat decodedFormat = new AudioFormat(AudioFormat.Encoding.PCM_SIGNED, baseFormat.getSampleRate(), 16, baseFormat.getChannels(), baseFormat.getChannels() * 2, baseFormat.getFrameRate(), false);
                inputStream = AudioSystem.getAudioInputStream(decodedFormat, inputStream);
            }
            finalInputStream = AudioSystem.getAudioInputStream(audioFormat, inputStream);
        } else if (getFileExtension(file.toFile().toString()).equals("mp3")) {
            AudioInputStream inputStream = new MpegAudioFileReader().getAudioInputStream(file.toFile());
            AudioFormat baseFormat = inputStream.getFormat();
            AudioFormat decodedFormat = new AudioFormat(AudioFormat.Encoding.PCM_SIGNED, baseFormat.getSampleRate(), 16, baseFormat.getChannels(), baseFormat.getChannels() * 2, baseFormat.getFrameRate(), false);
            AudioInputStream convertedInputStream = new MpegFormatConversionProvider().getAudioInputStream(decodedFormat, inputStream);
            finalInputStream = AudioSystem.getAudioInputStream(audioFormat, convertedInputStream);
        } else if (getFileExtension(file.toFile().toString()).equals("flac")) {
            AudioInputStream inputStream = getCorrectSampleSizeInBits(new FlacAudioFileReader().getAudioInputStream(file.toFile()));
            finalInputStream = AudioSystem.getAudioInputStream(audioFormat, inputStream);
        } else {
            throw new UnsupportedAudioFileException("Unsupported file extension: " + file.getFileName());
        }
        return finalInputStream;
    }

    private static AudioInputStream getCorrectSampleSizeInBits(AudioInputStream inputStream) {
        AudioFormat baseFormat = inputStream.getFormat();
        // Decode FLAC to PCM, keeping the original Sample Size in Bits
        AudioFormat decodedFormat = new AudioFormat(AudioFormat.Encoding.PCM_SIGNED, baseFormat.getSampleRate(), baseFormat.getSampleSizeInBits(), baseFormat.getChannels(), (baseFormat.getSampleSizeInBits() / 8) * baseFormat.getChannels(), baseFormat.getFrameRate(), false);
        AudioInputStream decodedBasePcm = new Flac2PcmAudioInputStream(inputStream, decodedFormat, inputStream.getFrameLength());
        // If the "Sample Size in Bits" is greater than 16, we pass it through our PCM16Downscaler Utils to get a more accurate and compatible audio output else we keep the original one
        AudioInputStream pcm16ConvertedStream;
        if (baseFormat.getSampleSizeInBits() > 16) {
            AudioFormat decodedFinalFormat = new AudioFormat(AudioFormat.Encoding.PCM_SIGNED, baseFormat.getSampleRate(), 16, baseFormat.getChannels(), baseFormat.getChannels() * 2, baseFormat.getFrameRate(), false);
            pcm16ConvertedStream = new AudioInputStream(new PCM16Downscaler(decodedBasePcm), decodedFinalFormat, decodedBasePcm.getFrameLength());
        } else {
            pcm16ConvertedStream = decodedBasePcm;
        }
        return pcm16ConvertedStream;
    }

    private static short[] readSoundFile(AudioInputStream inputStream) throws IOException {
        byte[] audioPacket = getAudioPacket(inputStream);
        if (audioPacket == null) return null;
        return VoicePlugin.voicechatApi.getAudioConverter().bytesToShorts(audioPacket);
    }

    private static byte[] getAudioPacket(AudioInputStream inputStream) throws IOException {
        byte[] audioPacket = inputStreamToPackets(inputStream);
        return adjustVolume(audioPacket, CustomDiscs.getInstance().musicDiscVolume);
    }

    private static byte[] inputStreamToPackets(AudioInputStream inputStream) throws IOException {
        int FRAME_SIZE_BYTES = 3840;
        byte[] buffer = new byte[FRAME_SIZE_BYTES];  // Buffer to hold 960 samples of audio data
        int bytesRead = inputStream.read(buffer);
        // If fewer than 960 samples are read, pad with zeros
        if (bytesRead == -1) return null;
        if (bytesRead < FRAME_SIZE_BYTES) {
            for (int i = bytesRead; i < FRAME_SIZE_BYTES; i++) {
                buffer[i] = 0;  // Pad with zero
            }
        }
        return floatToPcm16(buffer);
    }

    private static byte[] floatToPcm16(byte[] floatSamples) {
        ByteBuffer floatBuffer = ByteBuffer.wrap(floatSamples).order(ByteOrder.LITTLE_ENDIAN);

        byte[] array = new byte[floatSamples.length / 2];
        for (int i = 0; i < array.length; i+=2) {
            float sample = floatBuffer.getFloat(i * 2);
            int res = Math.round(sample > 0 ? sample * 32767 : sample * 32768);

            if (res > Short.MAX_VALUE) res = Short.MAX_VALUE;
            if (res < Short.MIN_VALUE) res = Short.MIN_VALUE;

            array[i] = (byte) res;
            array[i+1] = (byte) (res >> 8);
        }
        return array;
    }

    private static byte[] adjustVolume(byte[] audioSamples, double volume) {

        if (audioSamples == null) return null;

        if (volume > 1d || volume < 0d) {
            CustomDiscs.getInstance().getLogger().info("Error: The volume must be between 0 and 1 in the config!");
            return null;
        }

        byte[] array = new byte[audioSamples.length];
        for (int i = 0; i < array.length; i+=2) {
            // convert byte pair to int
            short buf1 = audioSamples[i+1];
            short buf2 = audioSamples[i];

            buf1 = (short) ((buf1 & 0xff) << 8);
            buf2 = (short) (buf2 & 0xff);

            short res= (short) (buf1 | buf2);
            res = (short) (res * volume);

            // convert back
            array[i] = (byte) res;
            array[i+1] = (byte) (res >> 8);

        }
        return array;
    }


    public void stopLocationalAudio(Location blockLocation) {
        UUID id = UUID.nameUUIDFromBytes(blockLocation.toString().getBytes());
        PlayerReference playerReference = playerMap.get(id);
        if (playerReference != null) {
            playerReference.onStop.stop();
            playerMap.remove(id, playerReference);
        }
    }

    // DISABLED FOR NOW, MAY BE REUSED LATER IF WE DECIDE TO IMPLEMENT IT
    /*public static float getLengthSeconds(Path file) throws UnsupportedAudioFileException, IOException {
        short[] audio = readSoundFile(file);
        return (float) audio.length / FORMAT.getSampleRate();
    }*/

    public boolean isAudioPlayerPlaying(Location blockLocation) {
        UUID id = UUID.nameUUIDFromBytes(blockLocation.toString().getBytes());
        return playerMap.containsKey(id);
    }

    private static String getFileExtension(String filename) {
        int dotIndex = filename.lastIndexOf(".");
        if (dotIndex > 0) {
            return filename.substring(dotIndex + 1);
        } else {
            return "";
        }
    }

    public void stopDisc(Block block) {
        this.stopLocationalAudio(block.getLocation());
    }

    private static PlayerManager instance;

    public static PlayerManager instance() {
        if (instance == null) {
            instance = new PlayerManager();
        }
        return instance;
    }

    private interface Stoppable {
        void stop();
    }

    private record PlayerReference(Stoppable onStop,
                                   AtomicReference<de.maxhenkel.voicechat.api.audiochannel.AudioPlayer> player,
                                   Path soundFilePath) {
    }

}