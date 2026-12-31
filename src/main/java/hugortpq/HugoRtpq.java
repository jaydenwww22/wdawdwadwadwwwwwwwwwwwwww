package hugortpq;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Properties;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public class HugoRtpq implements ClientModInitializer {
    private static final long WARTEZEIT = 5 * 60 * 1000;
    private static final long INVSEE_ZEIT = 5 * 1000;

    private Pattern gegner;
    private String abbrechen;
    private long sucheBis;
    private long invseeBis;
    private String name = "";

    @Override
    public void onInitializeClient() {
        ladeEinstellungen();

        ClientSendMessageEvents.COMMAND.register(command -> {
            String c = command.toLowerCase();
            if (c.equals("rtpq") || c.startsWith("rtpq ") || c.startsWith("rtpqueue")) {
                sucheBis = System.currentTimeMillis() + WARTEZEIT;
            }
        });

        // Nur Servernachrichten, keine Spielernachrichten
        ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            if (overlay || System.currentTimeMillis() > sucheBis) return;
            Matcher m = gegner.matcher(message.getString());
            Minecraft mc = Minecraft.getInstance();
            if (!m.find() || mc.player == null) return;
            String gefunden = m.group(1);
            if (gefunden.equalsIgnoreCase(mc.player.getGameProfile().name())) return;
            name = gefunden;
            sucheBis = 0;
            invseeBis = System.currentTimeMillis() + INVSEE_ZEIT;
            mc.execute(() -> mc.player.connection.sendCommand("invsee " + name));
        });

        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
            if (!(screen instanceof AbstractContainerScreen<?> inv)) return;
            if (System.currentTimeMillis() > invseeBis) return;
            Screens.getButtons(screen).add(Button.builder(Component.literal("Abbrechen"), b -> {
                client.player.closeContainer();
                client.player.connection.sendCommand(abbrechen);
                sucheBis = 0;
                invseeBis = 0;
            }).bounds(width - 130, height - 40, 120, 20).build());
            ScreenEvents.afterRender(screen).register((s, g, mx, my, delta) -> zeichne(g, inv, width));
        });
    }

    private void zeichne(GuiGraphics g, AbstractContainerScreen<?> screen, int width) {
        int totems = 0;
        Map<String, Integer> items = new LinkedHashMap<>();
        for (Slot slot : screen.getMenu().slots) {
            // eigenes Inventar nicht mitzählen
            if (slot.container instanceof Inventory) continue;
            ItemStack stack = slot.getItem();
            if (stack.isEmpty()) continue;
            if (stack.is(Items.TOTEM_OF_UNDYING)) totems += stack.getCount();
            else items.merge(stack.getHoverName().getString(), stack.getCount(), Integer::sum);
        }
        Minecraft mc = Minecraft.getInstance();
        int x = width - 130;
        int y = 10;
        g.fill(x - 5, y - 5, width - 5, y + 30 + Math.min(items.size(), 15) * 10, 0xC0000000);
        g.drawString(mc.font, name, x, y, 0xFFFFFF55);
        g.drawString(mc.font, "Totems: " + totems, x, y + 12, 0xFFFF5555);
        int zeile = y + 26;
        int anzahl = 0;
        for (Map.Entry<String, Integer> e : items.entrySet()) {
            if (anzahl++ == 15) break;
            g.drawString(mc.font, mc.font.plainSubstrByWidth(e.getValue() + "x " + e.getKey(), 120), x, zeile, 0xFFFFFFFF);
            zeile += 10;
        }
    }

    private void ladeEinstellungen() {
        Path datei = FabricLoader.getInstance().getConfigDir().resolve("hugortpq.properties");
        Properties p = new Properties();
        p.setProperty("gegner_regex", "(?i)(?:gegen|gegner:?|vs\\.?)\\s+(\\.?[A-Za-z0-9_]{3,16})");
        p.setProperty("abbrechen_befehl", "rtpq");
        try {
            if (Files.exists(datei)) {
                try (Reader r = Files.newBufferedReader(datei, StandardCharsets.UTF_8)) { p.load(r); }
            } else {
                try (Writer w = Files.newBufferedWriter(datei, StandardCharsets.UTF_8)) { p.store(w, "Hugo RTPQ Helfer"); }
            }
        } catch (IOException e) {
            System.err.println("hugortpq: " + e.getMessage());
        }
        gegner = Pattern.compile(p.getProperty("gegner_regex"));
        abbrechen = p.getProperty("abbrechen_befehl");
    }
}
