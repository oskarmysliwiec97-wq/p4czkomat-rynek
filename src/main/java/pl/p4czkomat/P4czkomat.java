package pl.p4czkomat;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.LoreComponent;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.screen.slot.Slot;
import net.minecraft.text.Text;
import pl.p4czkomat.mixin.ScreenAccessor;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class P4czkomat implements ClientModInitializer {
    static class Config {
        String slowoCeny = "cena";
        // id przedmiotu -> maksymalna cena za 1 sztukę
        Map<String, Double> ceny = new LinkedHashMap<>();
    }

    private static final Pattern LICZBA =
            Pattern.compile("(\\d[\\d ., \u00a0]*)\\s*(mld|k|m)?(?![a-z])");
    static Config config = new Config();

    @Override
    public void onInitializeClient() {
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, access) ->
                dispatcher.register(ClientCommandManager.literal("p4").executes(ctx -> {
                    MinecraftClient mc = MinecraftClient.getInstance();
                    wczytaj();
                    // otwieramy dopiero po zamknięciu czatu
                    mc.send(() -> mc.setScreen(new Ustawienia()));
                    return 1;
                })));
        ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
            if (!(screen instanceof HandledScreen<?> hs)) return;
            wczytaj(); // zmiany w pliku działają po ponownym otwarciu /ah
            ScreenEvents.afterRender(screen).register((s, ctx, mx, my, delta) -> rysuj(hs, ctx));
        });
    }

    static void wczytaj() {
        Path plik = FabricLoader.getInstance().getConfigDir().resolve("p4czkomat.json");
        Gson gson = new GsonBuilder().setPrettyPrinting().create();
        try {
            if (Files.notExists(plik)) {
                Config c = new Config();
                c.ceny.put("minecraft:diamond", 100.0);
                c.ceny.put("minecraft:netherite_ingot", 5000.0);
                Files.writeString(plik, gson.toJson(c));
            }
            Config c = gson.fromJson(Files.readString(plik), Config.class);
            if (c != null && c.ceny != null && c.slowoCeny != null) config = c;
        } catch (Exception e) {
            System.err.println("[P4czkomat] Błąd configu: " + e.getMessage());
        }
    }

    static void zapisz() {
        Path plik = FabricLoader.getInstance().getConfigDir().resolve("p4czkomat.json");
        try {
            Files.writeString(plik, new GsonBuilder().setPrettyPrinting().create().toJson(config));
        } catch (Exception e) {
            System.err.println("[P4czkomat] Błąd zapisu: " + e.getMessage());
        }
    }

    private Double cena(ItemStack stack) {
        LoreComponent lore = stack.get(DataComponentTypes.LORE);
        if (lore == null) return null;
        for (Text linia : lore.lines()) {
            String t = linia.getString().toLowerCase();
            int i = t.indexOf(config.slowoCeny.toLowerCase());
            if (i < 0) continue;
            Matcher m = LICZBA.matcher(t.substring(i + config.slowoCeny.length()));
            if (!m.find()) continue;
            String n = m.group(1).replaceAll("[ \u00a0]", "").replaceAll("[.,]+$", "");
            String s = m.group(2);
            if (s == null && n.matches("\\d{1,3}([.,]\\d{3})+")) n = n.replaceAll("[.,]", "");
            else n = n.replace(',', '.');
            try {
                double v = Double.parseDouble(n);
                if ("k".equals(s)) v *= 1e3;
                if ("m".equals(s)) v *= 1e6;
                if ("mld".equals(s)) v *= 1e9;
                return v;
            } catch (NumberFormatException ignored) { }
        }
        return null;
    }

    private void rysuj(HandledScreen<?> screen, DrawContext ctx) {
        int gx = ((ScreenAccessor) screen).p4_x(), gy = ((ScreenAccessor) screen).p4_y();
        TextRenderer font = MinecraftClient.getInstance().textRenderer;
        double puls = (Math.sin(System.currentTimeMillis() / 220.0) + 1) / 2;
        int alfa = (int) (140 + 115 * puls) << 24;
        int okazje = 0, najlepsza = 0;

        for (Slot slot : screen.getScreenHandler().slots) {
            ItemStack stack = slot.getStack();
            if (stack.isEmpty()) continue;
            Double max = config.ceny.get(Registries.ITEM.getId(stack.getItem()).toString());
            Double c = cena(stack);
            if (max == null || max <= 0 || c == null) continue;
            double sztuka = c / stack.getCount();
            if (sztuka > max) continue;

            int taniej = (int) Math.round((1 - sztuka / max) * 100);
            okazje++;
            najlepsza = Math.max(najlepsza, taniej);
            // turkus = okazja, złoto = co najmniej 30% taniej
            int kolor = taniej >= 30 ? 0xFFC83D : 0x2EF2D0;
            int x = gx + slot.x, y = gy + slot.y;
            ramka(ctx, x - 1, y - 1, 18, alfa | kolor);
            // jaśniejsze narożniki
            for (int dx : new int[]{-1, 14}) {
                for (int dy : new int[]{-1, 14}) ctx.fill(x + dx, y + dy, x + dx + 3, y + dy + 3, 0xFF000000 | kolor);
            }
        }

        int px = Math.max(2, gx - 96);
        ctx.fillGradient(px, gy, px + 90, gy + 46, 0xF02A1650, 0xF00B1026);
        ctx.fill(px, gy, px + 90, gy + 2, 0xFF9B5CFF);
        ctx.fill(px, gy + 44, px + 90, gy + 46, 0xFF2EF2D0);
        ctx.drawText(font, "P4CZKOMAT", px + 6, gy + 7, 0xFFFFC83D, true);
        ctx.drawText(font, "Okazje: " + okazje, px + 6, gy + 20, 0xFFFFFFFF, false);
        ctx.drawText(font, "Max: -" + najlepsza + "%", px + 6, gy + 31, 0xFF2EF2D0, false);
    }

    private void ramka(DrawContext ctx, int x, int y, int r, int kolor) {
        ctx.fill(x, y, x + r, y + 1, kolor);
        ctx.fill(x, y + r - 1, x + r, y + r, kolor);
        ctx.fill(x, y + 1, x + 1, y + r - 1, kolor);
        ctx.fill(x + r - 1, y + 1, x + r, y + r - 1, kolor);
    }
}
